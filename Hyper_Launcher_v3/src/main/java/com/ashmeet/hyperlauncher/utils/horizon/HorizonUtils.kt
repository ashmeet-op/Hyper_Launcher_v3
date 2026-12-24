package com.ashmeet.hyperlauncher.utils.horizon

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.DiscordRpcManager
import com.ashmeet.hyperlauncher.utils.HyperUtils
import dev.horizon.android.HorizonActivity
import dev.horizon.android.HorizonInstaller
import java.io.File

object HorizonUtils {
    private const val TAG = "HorizonUtils"
    const val HORIZON_VERSION_ID = "horizon"
    const val HORIZON_RUNTIME = "horizon"

    @JvmStatic
    fun isHorizonInstance(instance: Instance?): Boolean {
        return instance != null && isHorizonInstance(instance.versionId, instance.selectedRuntime)
    }

    @JvmStatic
    fun isHorizonInstance(versionId: String?, runtimeName: String?): Boolean {
        if (versionId != null && versionId.equals(HORIZON_VERSION_ID, ignoreCase = true)) {
            return true
        }
        if (runtimeName != null && runtimeName.lowercase().contains(HORIZON_RUNTIME)) {
            return true
        }
        return false
    }

    @JvmStatic
    @JvmOverloads
    fun launchHorizon(context: Context, instanceName: String? = null, configureIntent: ((Intent) -> Unit)? = null) {
        val name = instanceName?.takeIf { it.isNotBlank() } ?: "Horizon Instance"
        DiscordRpcManager.startRpc(
            details = name,
            state = "Horizon Engine"
        )

        val selectedInstance = Instances.loadSelectedInstance()
        val force = selectedInstance?.forceHorizon == true

        val homeDir = Instances.SHARED_DATA_DIRECTORY.absolutePath
        val homeFile = Instances.SHARED_DATA_DIRECTORY

        val isVerified = HorizonInstaller.verify(homeDir) &&
                HorizonInstaller.verifyEngineData(homeDir) && HorizonInstaller.isReady(homeDir)

        if (isVerified || force) {
            if (!isVerified && force) {
                Log.w(TAG, "Force launching Horizon activity, bypassing failed verification/installer...")
            } else {
                Log.i(TAG, "Horizon engine & game data verified successfully on startup; launching activity instantly...")
            }
            startHorizonActivity(context, configureIntent)
            return
        }

        if (!homeFile.isDirectory) {
            homeFile.mkdirs()
        }

        runInstallerDialogAndInstall(context, configureIntent)
    }

    @JvmStatic
    @JvmOverloads
    fun runInstallerDialogAndInstall(context: Context, configureIntent: ((Intent) -> Unit)? = null) {
        val homeDir = Instances.SHARED_DATA_DIRECTORY.absolutePath
        val cacheDir = context.cacheDir.absolutePath
        val homeFile = Instances.SHARED_DATA_DIRECTORY
        if (!homeFile.isDirectory) {
            homeFile.mkdirs()
        }

        TrackerLayout.setTracker(TrackerLayout.HORIZON_INSTALL, 0, "Initializing Horizon verification & repair...")

        Thread {
            try {
                val homeDirFile = File(homeDir)
                if (!homeDirFile.isDirectory && !homeDirFile.mkdirs()) {
                    throw java.io.IOException("Cannot create $homeDirFile")
                }

                val engineZip = File(homeDir, "engine-data.zip")
                if (!engineZip.exists() || engineZip.length() == 0L) {
                    try {
                        val partialFile = File(homeDir, "engine-data.zip.partial")
                        context.assets.open("engine-data.zip").use { input ->
                            partialFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (partialFile.length() > 0L) {
                            if (engineZip.exists()) engineZip.delete()
                            partialFile.renameTo(engineZip)
                        } else {
                            partialFile.delete()
                        }
                    } catch (e: Throwable) {
                        Log.w(TAG, "Note: engine-data.zip not in APK assets or embedded in native library", e)
                    }
                }

                Log.i(TAG, "Horizon engine verification failed; installing/repairing engine resources...")
                val installError = HorizonInstaller.install(homeDir, cacheDir, object : HorizonInstaller.Listener {
                    override fun onProgress(stageIndex: Int, label: String?, done: Long, total: Long) {
                        val stageName = label ?: "Stage ${stageIndex + 1}/${HorizonInstaller.STAGE_COUNT}"
                        Log.d(TAG, "Horizon install progress [$stageIndex/${HorizonInstaller.STAGE_COUNT}]: $stageName ($done/$total)")
                        val stageRatio = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        val overall = ((stageIndex.toFloat() + stageRatio) / HorizonInstaller.STAGE_COUNT.toFloat()).coerceIn(0f, 1f)

                        TrackerLayout.setTracker(TrackerLayout.HORIZON_INSTALL, (overall * 100).toInt(), "$stageName (${(overall * 100).toInt()}%)")
                    }
                })

                TrackerLayout.clearTracker(TrackerLayout.HORIZON_INSTALL)

                HyperUtils.runOnUiThread {
                    if (installError != null) {
                        Log.e(TAG, "Horizon engine installation failed: $installError")
                        Toast.makeText(context, "Horizon installation failed: $installError", Toast.LENGTH_LONG).show()
                    } else {
                        Log.i(TAG, "Horizon engine installation completed successfully. Launching Horizon instantly...")
                        startHorizonActivity(context, configureIntent)
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error installing/launching Horizon instance", e)
                TrackerLayout.clearTracker(TrackerLayout.HORIZON_INSTALL)
                HyperUtils.runOnUiThread {
                    Toast.makeText(context, "Failed to initialize Horizon engine: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    @JvmStatic
    @JvmOverloads
    fun launchHorizonQuickPlayWorld(context: Context, instanceName: String?, worldName: String, gameDir: String? = null) {
        launchHorizon(context, instanceName) { intent ->
            intent.putExtra(HorizonActivity.EXTRA_QUICK_PLAY_WORLD, worldName)
            if (gameDir != null) {
                intent.putExtra(HorizonActivity.EXTRA_GAME_DIR, gameDir)
            }
        }
    }

    @Suppress("unused")
    @JvmStatic
    @JvmOverloads
    fun launchHorizonQuickPlayServer(context: Context, instanceName: String?, serverAddress: String, gameDir: String? = null) {
        launchHorizon(context, instanceName) { intent ->
            intent.putExtra(HorizonActivity.EXTRA_QUICK_PLAY_SERVER, serverAddress)
            if (gameDir != null) {
                intent.putExtra(HorizonActivity.EXTRA_GAME_DIR, gameDir)
            }
        }
    }

    private fun startHorizonActivity(context: Context, configureIntent: ((Intent) -> Unit)? = null) {
        try {
            val intent = Intent(context, HorizonActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(HorizonActivity.EXTRA_ENGINE_HOME, Instances.SHARED_DATA_DIRECTORY.absolutePath)
                try {
                    val selectedInstance = Instances.loadSelectedInstance()
                    if (selectedInstance != null) {
                        putExtra(HorizonActivity.EXTRA_RENDERER, selectedInstance.launchRenderer)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to load selected instance renderer for Horizon", e)
                }
                try {
                    val account = Accounts.getCurrent()
                    if (account != null) {
                        if (account.username.isNotBlank()) {
                            putExtra(HorizonActivity.EXTRA_ACCOUNT_NAME, account.username)
                        }
                        if (account.profileId.isNotBlank()) {
                            putExtra(HorizonActivity.EXTRA_ACCOUNT_UUID, account.profileId)
                        }
                        if (account.accessToken.isNotBlank()) {
                            putExtra(HorizonActivity.EXTRA_ACCOUNT_TOKEN, account.accessToken)
                        }
                        val type = if (account.isMicrosoft || account.authType == AuthType.MICROSOFT) "msa" else "legacy"
                        putExtra(HorizonActivity.EXTRA_ACCOUNT_TYPE, type)

                        account.skinPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { skin ->
                            putExtra(HorizonActivity.EXTRA_SKIN_PATH, skin)
                        }
                        account.capePath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { cape ->
                            putExtra(HorizonActivity.EXTRA_CAPE_PATH, cape)
                        }
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to load current account for Horizon", e)
                }

                configureIntent?.invoke(this)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start HorizonActivity", e)
        }
    }
}
