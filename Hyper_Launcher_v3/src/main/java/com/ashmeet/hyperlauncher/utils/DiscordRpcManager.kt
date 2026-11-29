package com.ashmeet.hyperlauncher.utils

import android.util.Log
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

object DiscordRpcManager {
    private const val TAG = "DiscordRpcManager"
    private var rpcJob: Job? = null

    fun startRpc(details: String = "Playing Minecraft", state: String = "HyperLauncher") {
        if (!LauncherPreferences.PREF_ENABLE_RPC) return

        stopRpc()

        val appId = 1557366086293520466L
        Discord.safeInit(appId)
        Discord.safeSetPresence(details, state)

        rpcJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                while (isActive) {
                    Discord.safeRunCallbacks()
                    delay(100.milliseconds)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed in native Discord RPC loop", e)
            }
        }
    }

    fun stopRpc() {
        rpcJob?.cancel()
        rpcJob = null
    }
}
