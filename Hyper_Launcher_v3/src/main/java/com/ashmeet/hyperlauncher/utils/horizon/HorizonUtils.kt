package com.ashmeet.hyperlauncher.utils.horizon

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.android.HyperActivity
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.DiscordRpcManager
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JavaRuntimeUtil
import java.io.File
import java.io.IOException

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
        LauncherPreferences.PREF_SHOW_FPS = false
        LauncherPreferences.prefs.edit { putBoolean("show_fps", false) }

        val name = instanceName?.takeIf { it.isNotBlank() } ?: "Horizon Instance"
        DiscordRpcManager.startRpc(
            details = name,
            state = "Horizon Engine"
        )

        val selectedInstance = Instances.loadSelectedInstance()
        val force = selectedInstance?.forceHorizon == true

        val homeFile = Instances.SHARED_DATA_DIRECTORY

        val isVerified = homeFile.isDirectory
        val jre25Present = try {
            JavaRuntimeUtil.isJre25Present()
        } catch (_: Throwable) {
            false
        }

        if ((isVerified && jre25Present) || force) {
            if (!isVerified && force) {
                Log.w(TAG, "Force launching Horizon activity, bypassing failed verification/installer...")
            } else {
                Log.i(TAG, "Horizon engine & JRE 25 verified successfully on startup; launching activity instantly...")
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
        val homeFile = Instances.SHARED_DATA_DIRECTORY
        if (!homeFile.isDirectory) {
            homeFile.mkdirs()
        }

        TrackerLayout.setTracker(TrackerLayout.HORIZON_INSTALL, 0, "Initializing Horizon verification & JRE 25...")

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

                TrackerLayout.setTracker(TrackerLayout.UNPACK_RUNTIME, 0, "Verifying Java JRE 25 runtime...")
                try {
                    JavaRuntimeUtil.ensureJre25(context.assets)
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to ensure JRE 25 for Horizon", e)
                    throw IOException("Failed to download/verify JRE 25 runtime: ${e.message}", e)
                }

                Log.i(TAG, "Horizon engine & JRE 25 setup completed. Launching activity...")
                TrackerLayout.clearTracker(TrackerLayout.HORIZON_INSTALL)
                TrackerLayout.clearTracker(TrackerLayout.UNPACK_RUNTIME)

                HyperUtils.runOnUiThread {
                    Log.i(TAG, "Horizon engine setup completed successfully. Launching instantly...")
                    startHorizonActivity(context, configureIntent)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error installing/launching Horizon instance", e)
                TrackerLayout.clearTracker(TrackerLayout.HORIZON_INSTALL)
                TrackerLayout.clearTracker(TrackerLayout.UNPACK_RUNTIME)
                HyperUtils.runOnUiThread {
                    Toast.makeText(context, "Failed to initialize Horizon engine or JRE 25: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    @JvmStatic
    @JvmOverloads
    fun launchHorizonQuickPlayWorld(context: Context, instanceName: String?, worldName: String, gameDir: String? = null) {
        launchHorizon(context, instanceName) { intent ->
            intent.putExtra(HyperActivity.EXTRA_QUICK_PLAY_WORLD, worldName)
            if (gameDir != null) {
                intent.putExtra(HyperActivity.EXTRA_GAME_DIR, gameDir)
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun launchHorizonQuickPlayServer(context: Context, instanceName: String?, serverAddress: String, gameDir: String? = null) {
        launchHorizon(context, instanceName) { intent ->
            intent.putExtra(HyperActivity.EXTRA_QUICK_PLAY_SERVER, serverAddress)
            if (gameDir != null) {
                intent.putExtra(HyperActivity.EXTRA_GAME_DIR, gameDir)
            }
        }
    }

    private fun startHorizonActivity(context: Context, configureIntent: ((Intent) -> Unit)? = null) {
        try {
            val intent = Intent(context, HyperActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(HyperActivity.EXTRA_ENGINE_HOME, Instances.SHARED_DATA_DIRECTORY.absolutePath)
                try {
                    val selectedInstance = Instances.loadSelectedInstance()
                    if (selectedInstance != null) {
                        putExtra(HyperActivity.EXTRA_RENDERER, selectedInstance.launchRenderer)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to load selected instance renderer for Horizon", e)
                }
                try {
                    val account = Accounts.getCurrent()
                    if (account != null) {
                        if (account.username.isNotBlank()) {
                            putExtra(HyperActivity.EXTRA_ACCOUNT_NAME, account.username)
                        }
                        if (account.profileId.isNotBlank()) {
                            putExtra(HyperActivity.EXTRA_ACCOUNT_UUID, account.profileId)
                        }
                        if (account.accessToken.isNotBlank()) {
                            putExtra(HyperActivity.EXTRA_ACCOUNT_TOKEN, account.accessToken)
                        }
                        val type = if (account.isMicrosoft || account.authType == AuthType.MICROSOFT) "msa" else "legacy"
                        putExtra(HyperActivity.EXTRA_ACCOUNT_TYPE, type)

                        account.skinPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { skin ->
                            putExtra(HyperActivity.EXTRA_SKIN_PATH, skin)
                        }
                        account.capePath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { cape ->
                            putExtra(HyperActivity.EXTRA_CAPE_PATH, cape)
                        }
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to load current account for Horizon", e)
                }

                configureIntent?.invoke(this)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start HyperActivity", e)
        }
    }
}
