package com.ashmeet.hyperlauncher.touchcontroller

import android.os.Process
import android.system.Os
import android.util.Log
import android.util.SparseIntArray
import android.view.MotionEvent
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import top.fifthlight.touchcontroller.proxy.client.LauncherProxyClient
import top.fifthlight.touchcontroller.proxy.client.android.transport.UnixSocketTransport

object TouchControllerManager {
    private const val TAG = "TouchControllerManager"
    private var client: LauncherProxyClient? = null
    private var socketName: String? = null
    private val pointerIdMap = SparseIntArray()
    private var nextPointerId = 1

    @JvmStatic
    val isEnabled: Boolean
        get() = LauncherPreferences.PREF_TOUCH_CONTROLLER

    @JvmStatic
    fun prepareEnvironment(envMap: MutableMap<String, String>): String? {
        if (!isEnabled) return null
        val name = "touchcontroller_${Process.myPid()}_${System.currentTimeMillis()}"
        socketName = name
        envMap["TOUCH_CONTROLLER_PROXY_SOCKET"] = name
        return name
    }

    @JvmStatic
    fun startClient() {
        if (!isEnabled) return
        val name = socketName ?: run {
            val n = "touchcontroller_${Process.myPid()}_${System.currentTimeMillis()}"
            socketName = n
            try {
                Os.setenv("TOUCH_CONTROLLER_PROXY_SOCKET", n, true)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to setenv TOUCH_CONTROLLER_PROXY_SOCKET", e)
            }
            n
        }

        try {
            stopClient()
            val transport = UnixSocketTransport(name)
            val proxyClient = LauncherProxyClient(transport)
            proxyClient.run()
            client = proxyClient
            Log.i(TAG, "TouchController proxy client started on socket: $name")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start TouchController proxy client", e)
        }
    }

    @JvmStatic
    fun handleTouchEvent(event: MotionEvent, viewWidth: Int, viewHeight: Int): Boolean {
        val proxyClient = client ?: return false
        if (viewWidth <= 0 || viewHeight <= 0) return false

        val w = viewWidth.toFloat()
        val h = viewHeight.toFloat()
        val action = event.actionMasked
        val actionIndex = event.actionIndex

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val androidId = event.getPointerId(0)
                val pointerId = nextPointerId++
                pointerIdMap.put(androidId, pointerId)
                val x = (event.getX(0) / w).coerceIn(0f, 1f)
                val y = (event.getY(0) / h).coerceIn(0f, 1f)
                proxyClient.addPointer(pointerId, x, y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val androidId = event.getPointerId(actionIndex)
                val pointerId = nextPointerId++
                pointerIdMap.put(androidId, pointerId)
                val x = (event.getX(actionIndex) / w).coerceIn(0f, 1f)
                val y = (event.getY(actionIndex) / h).coerceIn(0f, 1f)
                proxyClient.addPointer(pointerId, x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val androidId = event.getPointerId(i)
                    val pointerId = pointerIdMap.get(androidId, 0)
                    if (pointerId != 0) {
                        val x = (event.getX(i) / w).coerceIn(0f, 1f)
                        val y = (event.getY(i) / h).coerceIn(0f, 1f)
                        proxyClient.addPointer(pointerId, x, y)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val androidId = event.getPointerId(actionIndex)
                val pointerId = pointerIdMap.get(androidId, 0)
                if (pointerId != 0) {
                    pointerIdMap.delete(androidId)
                    proxyClient.removePointer(pointerId)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                proxyClient.clearPointer()
                pointerIdMap.clear()
            }
        }
        return true
    }

    @JvmStatic
    fun clearPointers() {
        client?.clearPointer()
        pointerIdMap.clear()
    }

    @JvmStatic
    fun stopClient() {
        clearPointers()
        try {
            client?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing TouchController proxy client", e)
        }
        client = null
        socketName = null
    }
}
