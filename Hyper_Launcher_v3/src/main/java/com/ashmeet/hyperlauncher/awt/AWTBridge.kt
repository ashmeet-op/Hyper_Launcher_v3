package com.ashmeet.hyperlauncher.awt

import android.view.Surface
import com.ashmeet.hyperbackend.CallbackBridge
import com.ashmeet.hyperbackend.game.platform.Platform
import com.ashmeet.hyperlauncher.utils.HyperUtils

object AWTBridge {
    private var enableRunnable: Runnable? = null
    private var windowCreated = false

    @JvmStatic
    @Suppress("unused")
    fun queryClipboardString() {
        HyperUtils.runOnUiThread {
            val text = Platform.getClipboard().clipboardString
            nativeClipboardReceived(text, "plain")
        }
    }

    @JvmStatic
    @Suppress("unused")
    fun putClipboardString(data: String?) {
        HyperUtils.runOnUiThread {
            Platform.getClipboard().setClipboardString(data)
        }
    }

    @JvmStatic
    @Suppress("unused")
    fun openLink(data: String?) {
        CallbackBridge.openLink(data)
    }

    @JvmStatic
    @Suppress("unused")
    fun notifyWindowOpened() {
        if (enableRunnable == null) return
        if (windowCreated) return
        windowCreated = true
        enableRunnable?.run()
    }

    @JvmStatic
    fun setEnableCallback(runnable: Runnable?) {
        enableRunnable = runnable
    }

    @JvmStatic
    external fun nativeClipboardReceived(data: String?, mimeTypeSub: String?)

    @JvmStatic
    external fun nativeMoveWindow(xoff: Int, yoff: Int)

    @JvmStatic
    external fun nativeBeginRendering(surface: Surface?, bridgeWidth: Int, bridgeHeight: Int)

    @JvmStatic
    external fun nativeEndRendering()

    @JvmStatic
    external fun nativeSendCursorPos(x: Int, y: Int)

    @JvmStatic
    external fun nativeSendKeyEvent(keycode: Int, state: Int, mods: Int, codepoint: Int): Boolean

    @JvmStatic
    external fun nativeSendMouseEvent(button: Int, state: Int, mods: Int)

    @JvmStatic
    external fun nativeResize(bridgeWidth: Int, bridgeHeight: Int)

    @JvmStatic
    external fun nativeTypeChars(chars: String?)
}
