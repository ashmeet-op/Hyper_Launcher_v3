

package net.kdt.pojavlaunch.discord

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

@Suppress("KotlinJniMissingFunction", "unused")
object DiscordSdkBridge {

    private const val TAG = "DiscordSdkBridge"

    @Volatile
    @JvmStatic
    var isLibraryLoaded: Boolean = false
        private set

    @Volatile
    @JvmStatic
    var isInitialized: Boolean = false
        private set

    private var sCallbackTicker: ScheduledExecutorService? = null

    const val DISPLAY_NAME = 0
    @Suppress("unused")
    const val DISPLAY_STATE = 1
    @Suppress("unused")
    const val DISPLAY_DETAILS = 2

    init {
        try {
            System.loadLibrary("discord_partner_sdk")
            System.loadLibrary("discord_bridge")
            isLibraryLoaded = true
            Log.i(TAG, "Discord Social SDK native libraries loaded")
        } catch (t: Throwable) {
            isLibraryLoaded = false
            Log.w(TAG, "Could not load Discord Social SDK native libraries", t)
        }
    }

    @JvmStatic
    @Synchronized
    fun initialize(context: Context, applicationId: Long): Boolean {
        if (!isLibraryLoaded) {
            Log.w(TAG, "Native library not loaded; skipping Discord SDK init")
            return false
        }
        if (isInitialized) {
            return true
        }

        try {
            var engineAct: Activity? = null
            try {
                engineAct = com.discord.socialsdk.DiscordSocialSdkInit.getEngineActivity()
            } catch (_: Throwable) {}

            if (engineAct == null && context is Activity) {
                try {
                    com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(context)
                } catch (t: Throwable) {
                    Log.w(TAG, "setEngineActivity failed", t)
                }
                try {
                    engineAct = com.discord.socialsdk.DiscordSocialSdkInit.getEngineActivity()
                } catch (_: Throwable) {}
            }

            if (engineAct == null) {
                Log.w(TAG, "DiscordSocialSdkInit has no engine Activity yet; deferring init")
                return false
            }

            val ok = nativeInit(applicationId)
            isInitialized = ok
            if (ok) {
                Log.i(TAG, "Discord Social SDK client initialized for ID $applicationId")
                startCallbackTicker()
            }
            return ok
        } catch (t: Throwable) {
            Log.e(TAG, "Error initializing Discord Social SDK native client", t)
            return false
        }
    }

    @JvmStatic
    @Synchronized
    private fun startCallbackTicker() {
        if (sCallbackTicker != null && sCallbackTicker?.isShutdown == false) return
        sCallbackTicker = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "DiscordSdk-Callbacks").apply { isDaemon = true }
        }
        sCallbackTicker?.scheduleWithFixedDelay(
            { runCallbacks() },
            50, 100, TimeUnit.MILLISECONDS
        )
    }

    @JvmStatic
    fun runCallbacks() {
        if (!isInitialized) return
        try {
            nativeRunCallbacks()
        } catch (_: Throwable) {}
    }

    @JvmStatic
    @Synchronized
    fun shutdown() {
        sCallbackTicker?.let { ticker ->
            ticker.shutdownNow()
            try {
                ticker.awaitTermination(400, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {}
            sCallbackTicker = null
        }
        if (isInitialized) {
            try {
                nativeShutdown()
            } catch (_: Throwable) {}
            isInitialized = false
        }
    }

    @JvmStatic
    fun updateRichPresence(
        name: String?,
        details: String?,
        state: String?,
        largeImage: String?,
        largeText: String?,
        smallImage: String?,
        smallText: String?,
        startTimestampMs: Long,
        statusDisplayType: Int,
        largeUrl: String?,
        detailsUrl: String?,
        button1Label: String?, button1Url: String?,
        button2Label: String?, button2Url: String?
    ) {
        if (!isInitialized) return
        try {
            nativeUpdateRichPresence(
                name, details, state, largeImage, largeText,
                smallImage, smallText, startTimestampMs, statusDisplayType,
                largeUrl, detailsUrl,
                button1Label, button1Url, button2Label, button2Url
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Error in nativeUpdateRichPresence", t)
        }
    }

    @JvmStatic
    fun isDiscordAppInstalled(context: Context): Boolean {
        val pm: PackageManager = context.packageManager
        for (pkg in arrayOf("com.discord", "com.discord.canary", "com.discord.ptb")) {
            try {
                pm.getPackageInfo(pkg, 0)
                return true
            } catch (_: Throwable) {}
        }
        return false
    }

    @JvmStatic
    fun clearRichPresence() {
        if (!isInitialized) return
        try {
            nativeClearRichPresence()
        } catch (_: Throwable) {}
    }

    @JvmStatic
    private external fun nativeInit(applicationId: Long): Boolean

    @JvmStatic
    private external fun nativeShutdown()

    @JvmStatic
    private external fun nativeRunCallbacks()

    @JvmStatic
    private external fun nativeUpdateRichPresence(
        name: String?,
        details: String?,
        state: String?,
        largeImage: String?,
        largeText: String?,
        smallImage: String?,
        smallText: String?,
        startTimestampMs: Long,
        statusDisplayType: Int,
        largeUrl: String?,
        detailsUrl: String?,
        button1Label: String?, button1Url: String?,
        button2Label: String?, button2Url: String?
    ): Boolean

    @JvmStatic
    private external fun nativeClearRichPresence()
}
