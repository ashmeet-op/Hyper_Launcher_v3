package com.ashmeet.hyperbackend.game.platform.backend

import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import com.ashmeet.hyperbackend.LwjglGlfwKeycode
import com.ashmeet.hyperbackend.game.platform.Platform

class HyperBackend : PlatformBackend {

    @Volatile
    private var isLoaded = false

    override fun surfaceCreated(surface: Surface) {
        try {
            System.loadLibrary("horizon_android")
            isLoaded = true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to load horizon_android native library", e)
            isLoaded = false
        }
        Log.i(TAG, "surfaceCreated")
    }

    override fun surfaceUpdated() {
        Log.i(TAG, "surfaceUpdated")
    }

    override fun surfaceDestroyed() {
        Log.i(TAG, "surfaceDestroyed")
    }

    override fun sendMousePosition() {
        if (!isLoaded) return
        try {
            nativeSendMousePosition(Platform.cursorX, Platform.cursorY)
        } catch (e: Throwable) {
            Log.e(TAG, "Error sending mouse position", e)
        }
    }

    override fun sendMouseEvent(button: Int, state: Int, mods: Int) {
        if (!isLoaded) return
        val glfwButton = when (button) {
            MotionEvent.BUTTON_PRIMARY, 0 -> 0
            MotionEvent.BUTTON_SECONDARY, 1 -> 1
            MotionEvent.BUTTON_TERTIARY, 2 -> 2
            MotionEvent.BUTTON_BACK, 3 -> 3
            MotionEvent.BUTTON_FORWARD, 4 -> 4
            else -> button
        }
        try {
            nativeSendMouseEvent(glfwButton, state, mods)
        } catch (e: Throwable) {
            Log.e(TAG, "Error sending mouse event", e)
        }
    }

    // Physical keys arrive here, always as Android key codes
    override fun sendKeyEvent(key: Int, state: Int, mods: Int, codepoint: Char): Boolean =
        sendGlfwKey(androidToGlfw(key), state, mods, codepoint)

    override fun sendKeyEvent(key: Int, state: Int, mods: Int): Boolean =
        sendGlfwKey(eitherToGlfw(key), state, mods, '\u0000')

    override fun sendKeyEvent(key: Int, state: Boolean, mods: Int): Boolean =
        sendGlfwKey(eitherToGlfw(key), if (state) 1 else 0, mods, '\u0000')

    private fun sendGlfwKey(glfwKey: Int, state: Int, mods: Int, codepoint: Char): Boolean {
        if (glfwKey == 0 || !isLoaded) return false
        return try {
            nativeSendRawKeyEvent(glfwKey, state, mods, codepoint) != 0.toByte()
        } catch (e: Throwable) {
            Log.e(TAG, "Error sending raw key event", e)
            false
        }
    }

    override fun sendScrollEvent(x: Double, y: Double) {
        if (!isLoaded) return
        try {
            nativeSendScrollEvent(x, y)
        } catch (e: Throwable) {
            Log.e(TAG, "Error sending scroll event", e)
        }
    }

    override fun sendBulkUnicodeEvent(text: String?, mods: Int) {
        if (!text.isNullOrEmpty() && isLoaded) {
            try {
                nativeSendBulkUnicodeEvent(text, mods)
            } catch (e: Throwable) {
                Log.e(TAG, "Error sending bulk unicode event", e)
            }
        }
    }

    override fun backendName(): String = "HyperBackend"

    override fun setHovered(hovered: Boolean) {}

    override fun setVisible(visible: Boolean) {}

    @Suppress("KotlinJniMissingFunction")
    companion object {
        private const val TAG = "HyperBackend"

        @JvmStatic
        private external fun nativeSendMousePosition(x: Double, y: Double)

        @JvmStatic
        private external fun nativeSendMouseMotion(dx: Float, dy: Float)

        @JvmStatic
        private external fun nativeSendMouseEvent(button: Int, state: Int, mods: Int)

        @JvmStatic
        private external fun nativeSendScrollEvent(x: Double, y: Double)

        @JvmStatic
        private external fun nativeSendRawKeyEvent(
            key: Int,
            state: Int,
            mods: Int,
            codepoint: Char
        ): Byte

        @JvmStatic
        private external fun nativeSendBulkUnicodeEvent(text: String, mods: Int)

        @JvmStatic
        fun sendMouseMotion(dx: Float, dy: Float) {
            Platform.cursorX += dx.toDouble()
            Platform.cursorY += dy.toDouble()
            try {
                nativeSendMouseMotion(dx, dy)
            } catch (e: Throwable) {
                Log.e(TAG, "Error sending mouse motion", e)
            }
        }

        /** Android codes, except 256..349 which are GLFW special keys (Enter, Backspace, etc). */
        private fun eitherToGlfw(key: Int): Int =
            if (key in 256..<350) key else androidToGlfw(key)

        /** For callers that may already pass a GLFW code. */
        @Suppress("unused")
        @JvmStatic
        fun toGlfwKeycode(key: Int): Int =
            if (key in 32..<350) key else androidToGlfw(key)

        /** For Android KeyEvent codes. Returns 0 if there is no GLFW equivalent. */
        @JvmStatic
        fun androidToGlfw(key: Int): Int = when (key) {
            KeyEvent.KEYCODE_SPACE -> LwjglGlfwKeycode.GLFW_KEY_SPACE.toInt()
            KeyEvent.KEYCODE_APOSTROPHE -> LwjglGlfwKeycode.GLFW_KEY_APOSTROPHE.toInt()
            KeyEvent.KEYCODE_COMMA -> LwjglGlfwKeycode.GLFW_KEY_COMMA.toInt()
            KeyEvent.KEYCODE_MINUS -> LwjglGlfwKeycode.GLFW_KEY_MINUS.toInt()
            KeyEvent.KEYCODE_PERIOD -> LwjglGlfwKeycode.GLFW_KEY_PERIOD.toInt()
            KeyEvent.KEYCODE_SLASH -> LwjglGlfwKeycode.GLFW_KEY_SLASH.toInt()
            KeyEvent.KEYCODE_0 -> LwjglGlfwKeycode.GLFW_KEY_0.toInt()
            KeyEvent.KEYCODE_1 -> LwjglGlfwKeycode.GLFW_KEY_1.toInt()
            KeyEvent.KEYCODE_2 -> LwjglGlfwKeycode.GLFW_KEY_2.toInt()
            KeyEvent.KEYCODE_3 -> LwjglGlfwKeycode.GLFW_KEY_3.toInt()
            KeyEvent.KEYCODE_4 -> LwjglGlfwKeycode.GLFW_KEY_4.toInt()
            KeyEvent.KEYCODE_5 -> LwjglGlfwKeycode.GLFW_KEY_5.toInt()
            KeyEvent.KEYCODE_6 -> LwjglGlfwKeycode.GLFW_KEY_6.toInt()
            KeyEvent.KEYCODE_7 -> LwjglGlfwKeycode.GLFW_KEY_7.toInt()
            KeyEvent.KEYCODE_8 -> LwjglGlfwKeycode.GLFW_KEY_8.toInt()
            KeyEvent.KEYCODE_9 -> LwjglGlfwKeycode.GLFW_KEY_9.toInt()
            KeyEvent.KEYCODE_SEMICOLON -> LwjglGlfwKeycode.GLFW_KEY_SEMICOLON.toInt()
            KeyEvent.KEYCODE_EQUALS -> LwjglGlfwKeycode.GLFW_KEY_EQUAL.toInt()
            KeyEvent.KEYCODE_A -> LwjglGlfwKeycode.GLFW_KEY_A.toInt()
            KeyEvent.KEYCODE_B -> LwjglGlfwKeycode.GLFW_KEY_B.toInt()
            KeyEvent.KEYCODE_C -> LwjglGlfwKeycode.GLFW_KEY_C.toInt()
            KeyEvent.KEYCODE_D -> LwjglGlfwKeycode.GLFW_KEY_D.toInt()
            KeyEvent.KEYCODE_E -> LwjglGlfwKeycode.GLFW_KEY_E.toInt()
            KeyEvent.KEYCODE_F -> LwjglGlfwKeycode.GLFW_KEY_F.toInt()
            KeyEvent.KEYCODE_G -> LwjglGlfwKeycode.GLFW_KEY_G.toInt()
            KeyEvent.KEYCODE_H -> LwjglGlfwKeycode.GLFW_KEY_H.toInt()
            KeyEvent.KEYCODE_I -> LwjglGlfwKeycode.GLFW_KEY_I.toInt()
            KeyEvent.KEYCODE_J -> LwjglGlfwKeycode.GLFW_KEY_J.toInt()
            KeyEvent.KEYCODE_K -> LwjglGlfwKeycode.GLFW_KEY_K.toInt()
            KeyEvent.KEYCODE_L -> LwjglGlfwKeycode.GLFW_KEY_L.toInt()
            KeyEvent.KEYCODE_M -> LwjglGlfwKeycode.GLFW_KEY_M.toInt()
            KeyEvent.KEYCODE_N -> LwjglGlfwKeycode.GLFW_KEY_N.toInt()
            KeyEvent.KEYCODE_O -> LwjglGlfwKeycode.GLFW_KEY_O.toInt()
            KeyEvent.KEYCODE_P -> LwjglGlfwKeycode.GLFW_KEY_P.toInt()
            KeyEvent.KEYCODE_Q -> LwjglGlfwKeycode.GLFW_KEY_Q.toInt()
            KeyEvent.KEYCODE_R -> LwjglGlfwKeycode.GLFW_KEY_R.toInt()
            KeyEvent.KEYCODE_S -> LwjglGlfwKeycode.GLFW_KEY_S.toInt()
            KeyEvent.KEYCODE_T -> LwjglGlfwKeycode.GLFW_KEY_T.toInt()
            KeyEvent.KEYCODE_U -> LwjglGlfwKeycode.GLFW_KEY_U.toInt()
            KeyEvent.KEYCODE_V -> LwjglGlfwKeycode.GLFW_KEY_V.toInt()
            KeyEvent.KEYCODE_W -> LwjglGlfwKeycode.GLFW_KEY_W.toInt()
            KeyEvent.KEYCODE_X -> LwjglGlfwKeycode.GLFW_KEY_X.toInt()
            KeyEvent.KEYCODE_Y -> LwjglGlfwKeycode.GLFW_KEY_Y.toInt()
            KeyEvent.KEYCODE_Z -> LwjglGlfwKeycode.GLFW_KEY_Z.toInt()
            KeyEvent.KEYCODE_LEFT_BRACKET -> LwjglGlfwKeycode.GLFW_KEY_LEFT_BRACKET.toInt()
            KeyEvent.KEYCODE_BACKSLASH -> LwjglGlfwKeycode.GLFW_KEY_BACKSLASH.toInt()
            KeyEvent.KEYCODE_RIGHT_BRACKET -> LwjglGlfwKeycode.GLFW_KEY_RIGHT_BRACKET.toInt()
            KeyEvent.KEYCODE_GRAVE -> LwjglGlfwKeycode.GLFW_KEY_GRAVE_ACCENT.toInt()
            KeyEvent.KEYCODE_ESCAPE -> LwjglGlfwKeycode.GLFW_KEY_ESCAPE.toInt()
            KeyEvent.KEYCODE_ENTER -> LwjglGlfwKeycode.GLFW_KEY_ENTER.toInt()
            KeyEvent.KEYCODE_TAB -> LwjglGlfwKeycode.GLFW_KEY_TAB.toInt()
            KeyEvent.KEYCODE_DEL -> LwjglGlfwKeycode.GLFW_KEY_BACKSPACE.toInt()
            KeyEvent.KEYCODE_INSERT -> LwjglGlfwKeycode.GLFW_KEY_INSERT.toInt()
            KeyEvent.KEYCODE_FORWARD_DEL -> LwjglGlfwKeycode.GLFW_KEY_DELETE.toInt()
            KeyEvent.KEYCODE_DPAD_RIGHT -> LwjglGlfwKeycode.GLFW_KEY_RIGHT.toInt()
            KeyEvent.KEYCODE_DPAD_LEFT -> LwjglGlfwKeycode.GLFW_KEY_LEFT.toInt()
            KeyEvent.KEYCODE_DPAD_UP -> LwjglGlfwKeycode.GLFW_KEY_UP.toInt()
            KeyEvent.KEYCODE_DPAD_DOWN -> LwjglGlfwKeycode.GLFW_KEY_DOWN.toInt()
            KeyEvent.KEYCODE_PAGE_UP -> LwjglGlfwKeycode.GLFW_KEY_PAGE_UP.toInt()
            KeyEvent.KEYCODE_PAGE_DOWN -> LwjglGlfwKeycode.GLFW_KEY_PAGE_DOWN.toInt()
            KeyEvent.KEYCODE_MOVE_HOME -> LwjglGlfwKeycode.GLFW_KEY_HOME.toInt()
            KeyEvent.KEYCODE_MOVE_END -> LwjglGlfwKeycode.GLFW_KEY_END.toInt()
            KeyEvent.KEYCODE_CAPS_LOCK -> LwjglGlfwKeycode.GLFW_KEY_CAPS_LOCK.toInt()
            KeyEvent.KEYCODE_SCROLL_LOCK -> LwjglGlfwKeycode.GLFW_KEY_SCROLL_LOCK.toInt()
            KeyEvent.KEYCODE_NUM_LOCK -> LwjglGlfwKeycode.GLFW_KEY_NUM_LOCK.toInt()
            KeyEvent.KEYCODE_SYSRQ -> LwjglGlfwKeycode.GLFW_KEY_PRINT_SCREEN.toInt()
            KeyEvent.KEYCODE_BREAK -> LwjglGlfwKeycode.GLFW_KEY_PAUSE.toInt()
            KeyEvent.KEYCODE_F1 -> LwjglGlfwKeycode.GLFW_KEY_F1.toInt()
            KeyEvent.KEYCODE_F2 -> LwjglGlfwKeycode.GLFW_KEY_F2.toInt()
            KeyEvent.KEYCODE_F3 -> LwjglGlfwKeycode.GLFW_KEY_F3.toInt()
            KeyEvent.KEYCODE_F4 -> LwjglGlfwKeycode.GLFW_KEY_F4.toInt()
            KeyEvent.KEYCODE_F5 -> LwjglGlfwKeycode.GLFW_KEY_F5.toInt()
            KeyEvent.KEYCODE_F6 -> LwjglGlfwKeycode.GLFW_KEY_F6.toInt()
            KeyEvent.KEYCODE_F7 -> LwjglGlfwKeycode.GLFW_KEY_F7.toInt()
            KeyEvent.KEYCODE_F8 -> LwjglGlfwKeycode.GLFW_KEY_F8.toInt()
            KeyEvent.KEYCODE_F9 -> LwjglGlfwKeycode.GLFW_KEY_F9.toInt()
            KeyEvent.KEYCODE_F10 -> LwjglGlfwKeycode.GLFW_KEY_F10.toInt()
            KeyEvent.KEYCODE_F11 -> LwjglGlfwKeycode.GLFW_KEY_F11.toInt()
            KeyEvent.KEYCODE_F12 -> LwjglGlfwKeycode.GLFW_KEY_F12.toInt()
            KeyEvent.KEYCODE_NUMPAD_0 -> LwjglGlfwKeycode.GLFW_KEY_KP_0.toInt()
            KeyEvent.KEYCODE_NUMPAD_1 -> LwjglGlfwKeycode.GLFW_KEY_KP_1.toInt()
            KeyEvent.KEYCODE_NUMPAD_2 -> LwjglGlfwKeycode.GLFW_KEY_KP_2.toInt()
            KeyEvent.KEYCODE_NUMPAD_3 -> LwjglGlfwKeycode.GLFW_KEY_KP_3.toInt()
            KeyEvent.KEYCODE_NUMPAD_4 -> LwjglGlfwKeycode.GLFW_KEY_KP_4.toInt()
            KeyEvent.KEYCODE_NUMPAD_5 -> LwjglGlfwKeycode.GLFW_KEY_KP_5.toInt()
            KeyEvent.KEYCODE_NUMPAD_6 -> LwjglGlfwKeycode.GLFW_KEY_KP_6.toInt()
            KeyEvent.KEYCODE_NUMPAD_7 -> LwjglGlfwKeycode.GLFW_KEY_KP_7.toInt()
            KeyEvent.KEYCODE_NUMPAD_8 -> LwjglGlfwKeycode.GLFW_KEY_KP_8.toInt()
            KeyEvent.KEYCODE_NUMPAD_9 -> LwjglGlfwKeycode.GLFW_KEY_KP_9.toInt()
            KeyEvent.KEYCODE_NUMPAD_DOT -> LwjglGlfwKeycode.GLFW_KEY_KP_DECIMAL.toInt()
            KeyEvent.KEYCODE_NUMPAD_DIVIDE -> LwjglGlfwKeycode.GLFW_KEY_KP_DIVIDE.toInt()
            KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> LwjglGlfwKeycode.GLFW_KEY_KP_MULTIPLY.toInt()
            KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> LwjglGlfwKeycode.GLFW_KEY_KP_SUBTRACT.toInt()
            KeyEvent.KEYCODE_NUMPAD_ADD -> LwjglGlfwKeycode.GLFW_KEY_KP_ADD.toInt()
            KeyEvent.KEYCODE_NUMPAD_ENTER -> LwjglGlfwKeycode.GLFW_KEY_KP_ENTER.toInt()
            KeyEvent.KEYCODE_NUMPAD_EQUALS -> LwjglGlfwKeycode.GLFW_KEY_KP_EQUAL.toInt()
            KeyEvent.KEYCODE_SHIFT_LEFT -> LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT.toInt()
            KeyEvent.KEYCODE_CTRL_LEFT -> LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL.toInt()
            KeyEvent.KEYCODE_ALT_LEFT -> LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT.toInt()
            KeyEvent.KEYCODE_META_LEFT -> LwjglGlfwKeycode.GLFW_KEY_LEFT_SUPER.toInt()
            KeyEvent.KEYCODE_SHIFT_RIGHT -> LwjglGlfwKeycode.GLFW_KEY_RIGHT_SHIFT.toInt()
            KeyEvent.KEYCODE_CTRL_RIGHT -> LwjglGlfwKeycode.GLFW_KEY_RIGHT_CONTROL.toInt()
            KeyEvent.KEYCODE_ALT_RIGHT -> LwjglGlfwKeycode.GLFW_KEY_RIGHT_ALT.toInt()
            KeyEvent.KEYCODE_META_RIGHT -> LwjglGlfwKeycode.GLFW_KEY_RIGHT_SUPER.toInt()
            KeyEvent.KEYCODE_MENU -> LwjglGlfwKeycode.GLFW_KEY_MENU.toInt()
            else -> 0
        }
    }
}