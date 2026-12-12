package net.kdt.pojavlaunch.utils

import android.app.Activity
import android.util.Log
import com.ashmeet.hyperlauncher.context.ContextExecutor
import net.kdt.pojavlaunch.discord.DiscordSdkBridge
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

object DiscordRPC {

    private const val TAG = "DiscordRPC"

    const val DEFAULT_APP_ID = "1557366086293520466"
    const val APP_NAME = "Hyper Launcher"

    const val BUTTON1_LABEL = "Join Discord"
    const val BUTTON1_URL = "https://discord.gg/GxTY8Ckxry"
    const val BUTTON2_LABEL = "YouTube"
    const val BUTTON2_URL = "https://www.youtube.com/@Hyper-Launcher"

    @Volatile
    private var sInitialized = false

    @Volatile
    private var sState: String? = null

    @Volatile
    private var sDetails: String? = null

    @Volatile
    private var sLargeImage: String? = null

    @Volatile
    private var sLargeText: String? = null

    @Volatile
    private var sStartTimestampMs: Long = 0

    private var sPresenceTicker: ScheduledExecutorService? = null

    init {
        try {
            System.loadLibrary("discord_partner_sdk")
            System.loadLibrary("discord_bridge")
        } catch (_: Throwable) {}
    }

    @JvmStatic
    fun init(): Boolean {
        return init(ContextExecutor.getActivity(), DEFAULT_APP_ID)
    }

    @JvmStatic
    fun init(appId: String): Boolean {
        return init(ContextExecutor.getActivity(), appId)
    }

    @JvmStatic
    @JvmOverloads
    fun init(activity: Activity?, appId: String? = DEFAULT_APP_ID): Boolean {
        val act = activity ?: ContextExecutor.getActivity()
        if (act == null || appId == null) return false
        if (!DiscordSdkBridge.isLibraryLoaded) {
            Log.i(TAG, "Discord native libraries are unavailable; skipping presence")
            return false
        }
        if (!DiscordSdkBridge.isDiscordAppInstalled(act)) {
            Log.i(TAG, "Discord app is not installed; skipping presence")
            return false
        }
        return try {
            val id = appId.trim().toLong()
            val ok = DiscordSdkBridge.initialize(act, id)
            sInitialized = ok
            ok
        } catch (t: Throwable) {
            Log.w(TAG, "Discord presence init failed", t)
            sInitialized = false
            false
        }
    }

    @JvmStatic
    @JvmOverloads
    fun updatePresence(
        state: String?,
        details: String?,
        largeImage: String? = null,
        largeText: String? = null
    ) {
        sState = state
        sDetails = details
        sLargeImage = largeImage
        sLargeText = largeText
        if (sStartTimestampMs == 0L) {
            sStartTimestampMs = System.currentTimeMillis()
        }
        if (!sInitialized || !DiscordSdkBridge.isInitialized) {
            init(DEFAULT_APP_ID)
        }
        if (!sInitialized || !DiscordSdkBridge.isInitialized) return
        startTicker()
    }

    @JvmStatic
    @Synchronized
    private fun startTicker() {
        if (sPresenceTicker != null && sPresenceTicker?.isShutdown == false) return
        sPresenceTicker = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "DiscordRPC-Presence").apply { isDaemon = true }
        }
        sPresenceTicker?.scheduleWithFixedDelay({ pushLatest() }, 0, 60, TimeUnit.SECONDS)
        sPresenceTicker?.schedule({ pushLatest() }, 1500, TimeUnit.MILLISECONDS)
        sPresenceTicker?.schedule({ pushLatest() }, 4000, TimeUnit.MILLISECONDS)
    }

    private fun pushLatest() {
        if (!sInitialized || !DiscordSdkBridge.isInitialized) return
        try {
            DiscordSdkBridge.updateRichPresence(
                APP_NAME,
                sDetails,
                sState,
                sLargeImage,
                sLargeText,
                null, null,
                sStartTimestampMs,
                DiscordSdkBridge.DISPLAY_NAME,
                null, null,
                BUTTON1_LABEL, BUTTON1_URL,
                BUTTON2_LABEL, BUTTON2_URL
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Discord presence update failed", t)
        }
    }

    @JvmStatic
    @Synchronized
    fun clear() {
        sPresenceTicker?.let { ticker ->
            ticker.shutdownNow()
            sPresenceTicker = null
        }
        sInitialized = false
        sState = null
        sDetails = null
        sLargeImage = null
        sLargeText = null
        sStartTimestampMs = 0L
        try {
            DiscordSdkBridge.clearRichPresence()
        } catch (_: Throwable) {}
        try {
            DiscordSdkBridge.shutdown()
        } catch (_: Throwable) {}
    }
}
