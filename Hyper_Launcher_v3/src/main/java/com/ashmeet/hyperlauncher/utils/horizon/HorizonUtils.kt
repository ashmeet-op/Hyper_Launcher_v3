package com.ashmeet.hyperlauncher.utils.horizon

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.android.HyperActivity
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.DiscordRpcManager
import com.ashmeet.hyperlauncher.utils.JavaRuntimeUtil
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
        LauncherPreferences.PREF_SHOW_FPS = false
        LauncherPreferences.prefs.edit { putBoolean("show_fps", false) }

        val name = instanceName?.takeIf { it.isNotBlank() } ?: "Horizon Instance"

        DiscordRpcManager.startRpc(
            details = name,
            state = "Horizon Engine"
        )

        val homeFile = Instances.SHARED_DATA_DIRECTORY
        val isVerified = homeFile.isDirectory
        val jre25Present = try {

            JavaRuntimeUtil.isJre25Present()
        } catch (_: Throwable) {
            false
        }

        if ((isVerified && jre25Present)) {
            startHorizonActivity(context, configureIntent)
            return
        }

        homeFile.mkdirs()
        Thread {
            try {
                JavaRuntimeUtil.ensureJre25(context.assets)
                com.ashmeet.hyperlauncher.utils.HyperUtils.runOnUiThread {
                    startHorizonActivity(context, configureIntent)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to set up JRE 25", e)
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
