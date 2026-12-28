package com.ashmeet.hyperlauncher.awt

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.ashmeet.hyperbackend.CallbackBridge
import com.ashmeet.hyperbackend.Logger
import com.ashmeet.hyperbackend.customcontrols.keyboard.TouchCharInput
import com.ashmeet.hyperbackend.game.platform.Platform
import com.ashmeet.hyperbackend.game.platform.backend.AWTBackend
import com.ashmeet.hyperlauncher.activity.BaseActivity
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.runtime.Runtime
import com.ashmeet.hyperlauncher.runtime.RuntimeUtils
import com.ashmeet.hyperlauncher.screens.activity.JavaGuiLauncherScreen
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JREUtils
import com.ashmeet.hyperlauncher.utils.MathUtils
import com.ashmeet.hyperlauncher.utils.SingleTapConfirm
import com.ashmeet.hyperlauncher.utils.jre.JavaRunner
import net.ashmeet.hyperlauncher.R
import org.apache.commons.io.IOUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.jar.JarFile


class AWTActivity : BaseActivity() {

    private var mIsTrusted = false
    private lateinit var mGestureDetector: GestureDetector


    private var isMouseEnabled by mutableStateOf(false)
    private var isLoggerVisible by mutableStateOf(false)
    private var mousePosition by mutableStateOf(Offset.Zero)

    private var prevX = 0f
    private var prevY = 0f


    override fun updateOrientation() {
        val orientation = LauncherPreferences.PREF_SCREEN_ORIENTATION
        requestedOrientation = when (orientation) {
            "portrait" -> {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }

            "landscape" -> {
                ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            }

            else -> {
                ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            val latestLogFile = File(HyperUtils.DIR_GAME_HOME, "latestlog.txt")
            if (!latestLogFile.exists() && !latestLogFile.createNewFile())
                throw IOException("Failed to create a new log file")
            Logger.begin(latestLogFile.absolutePath)
        } catch (e: IOException) {
            HyperUtils.showError(this, e, true)
        }

        CallbackBridge.windowWidth = AWTView.AWT_CANVAS_WIDTH
        CallbackBridge.windowHeight = AWTView.AWT_CANVAS_HEIGHT

        Platform.PLATFORM = AWTBackend()
        Platform.initializeMinimal(applicationContext)

        mGestureDetector = GestureDetector(this, SingleTapConfirm())

        setContent {
            JavaGuiLauncherScreen(
                onForceClose = { HyperUtils.dialogForceClose(this) },
                onOpenLogOutput = { isLoggerVisible = true },
                onToggleVirtualMouse = { enabled ->
                    isMouseEnabled = enabled
                    if (enabled) {
                        val textureView = findViewById<View>(R.id.installmod_surfaceview)
                        if (textureView != null && textureView.width > 0 && textureView.height > 0) {
                            val location = IntArray(2)
                            textureView.getLocationOnScreen(location)
                            val touchpad = findViewById<View>(R.id.main_touchpad)
                            val touchpadLocation = IntArray(2)
                            touchpad?.getLocationOnScreen(touchpadLocation) ?: run {
                                touchpadLocation[0] = 0
                                touchpadLocation[1] = 0
                            }
                            val centerX = (location[0] - touchpadLocation[0]) + textureView.width / 2f
                            val centerY = (location[1] - touchpadLocation[1]) + textureView.height / 2f
                            mousePosition = Offset(centerX, centerY)
                            sendScaledMousePosition(centerX, centerY)
                        } else {
                            val dm = resources.displayMetrics
                            mousePosition = Offset(dm.widthPixels / 2f, dm.heightPixels / 2f)
                            sendScaledMousePosition(dm.widthPixels / 2f, dm.heightPixels / 2f)
                        }
                    }
                    Toast.makeText(this,
                        if (enabled) R.string.control_mouseon else R.string.control_mouseoff,
                        Toast.LENGTH_SHORT).show()
                },
                onToggleKeyboard = {
                    findViewById<TouchCharInput>(R.id.awt_touch_char)?.switchKeyboardState()
                },
                onPerformCopy = { performCopy() },
                onPerformPaste = { performPaste() },
                onMouseEvent = { button, isDown ->
                    Platform.PLATFORM.sendMouseEvent(button, if (isDown) 1 else 0, CallbackBridge.getCurrentMods())
                },
                onMoveWindow = { dx, dy ->
                    AWTBridge.nativeMoveWindow(dx, dy)
                },
                modifier = Modifier.fillMaxSize(),
                isMouseEnabled = isMouseEnabled,
                isLoggerVisible = isLoggerVisible,
                mousePosition = mousePosition,
                onAwtViewTouch = { v, event -> handleAwtViewTouch(v, event) },
                onTouchpadTouch = { v, event -> handleTouchpadTouch(v, event) }
            )
        }

        intent.extras?.let { extras ->
            mIsTrusted = extras.getBoolean("trusted", false)
            val javaArgs = extras.getStringArrayList("javaArgs")
            val resourceUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable("modUri", Uri::class.java)
            } else {
                extras.getParcelable("modUri")
            }
            val jarPath = extras.getString("modPath")

            if (jarPath != null) {
                startModInstaller(File(jarPath), javaArgs)
            } else {
                HyperApplication.sExecutorService.execute { startModInstallerWithUri(resourceUri, javaArgs) }
            }
            if (extras.getBoolean("openLogOutput", false)) isLoggerVisible = true
        } ?: finish()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                HyperUtils.dialogForceClose(this@AWTActivity)
            }
        })
    }



    private fun handleTouchpadTouch(v: View, event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y

        var mouseX = mousePosition.x
        var mouseY = mousePosition.y

        if (mGestureDetector.onTouchEvent(event)) {
            sendScaledMousePosition(mouseX, mouseY)
            CallbackBridge.performClick(MotionEvent.BUTTON_PRIMARY)
        } else {
            if (action == MotionEvent.ACTION_DOWN) {
                prevX = x
                prevY = y
            } else if (action == MotionEvent.ACTION_MOVE) {
                mouseX = (mouseX + x - prevX).coerceIn(0f, v.width.toFloat())
                mouseY = (mouseY + y - prevY).coerceIn(0f, v.height.toFloat())
                mousePosition = Offset(mouseX, mouseY)
                sendScaledMousePosition(mouseX, mouseY)
                prevX = x
                prevY = y
            }
        }

        return true
    }

    @Suppress("SameReturnValue")
    private fun handleAwtViewTouch(v: View, event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        if (mGestureDetector.onTouchEvent(event)) {
            sendScaledMousePositionDirect(v, x, y)
            CallbackBridge.performClick(MotionEvent.BUTTON_PRIMARY)
            return true
        }

        if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            sendScaledMousePositionDirect(v, x, y)
        }
        return true
    }

    private fun sendScaledMousePositionDirect(textureView: View, x: Float, y: Float) {
        val clampedX = x.coerceIn(0f, textureView.width.toFloat())
        val clampedY = y.coerceIn(0f, textureView.height.toFloat())

        Platform.cursorX = MathUtils.map(clampedX, 0f, textureView.width.toFloat(), 0f, CallbackBridge.windowWidth.toFloat()).toDouble()
        Platform.cursorY = MathUtils.map(clampedY, 0f, textureView.height.toFloat(), 0f, CallbackBridge.windowHeight.toFloat()).toDouble()
        Platform.PLATFORM.sendMousePosition()
    }

    private fun sendScaledMousePosition(x: Float, y: Float) {
        val textureView = findViewById<View>(R.id.installmod_surfaceview) ?: return
        val location = IntArray(2)
        textureView.getLocationOnScreen(location)

        val touchpad = findViewById<View>(R.id.main_touchpad)
        val touchpadLocation = IntArray(2)
        touchpad?.getLocationOnScreen(touchpadLocation) ?: run {
            touchpadLocation[0] = 0
            touchpadLocation[1] = 0
        }

        val textureLeft = (location[0] - touchpadLocation[0]).toFloat()
        val textureTop = (location[1] - touchpadLocation[1]).toFloat()

        val localX = (x - textureLeft).coerceIn(0f, textureView.width.toFloat())
        val localY = (y - textureTop).coerceIn(0f, textureView.height.toFloat())

        Platform.cursorX = MathUtils.map(localX, 0f, textureView.width.toFloat(), 0f, CallbackBridge.windowWidth.toFloat()).toDouble()
        Platform.cursorY = MathUtils.map(localY, 0f, textureView.height.toFloat(), 0f, CallbackBridge.windowHeight.toFloat()).toDouble()
        Platform.PLATFORM.sendMousePosition()
    }

    private fun performCopy() {
        CallbackBridge.setModifiers(KeyEvent.KEYCODE_CTRL_LEFT, true)
        Platform.PLATFORM.sendKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 1, CallbackBridge.getCurrentMods())
        CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_C)
        Platform.PLATFORM.sendKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 0, CallbackBridge.getCurrentMods())
        CallbackBridge.setModifiers(KeyEvent.KEYCODE_CTRL_LEFT, false)
    }

    private fun performPaste() {
        CallbackBridge.setModifiers(KeyEvent.KEYCODE_CTRL_LEFT, true)
        Platform.PLATFORM.sendKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 1, CallbackBridge.getCurrentMods())
        CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_V)
        Platform.PLATFORM.sendKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 0, CallbackBridge.getCurrentMods())
        CallbackBridge.setModifiers(KeyEvent.KEYCODE_CTRL_LEFT, false)
    }

    private fun startModInstallerWithUri(uri: Uri?, javaArgs: List<String>?) {
        if (uri == null) {
            startModInstaller(null, javaArgs)
            return
        }
        try {
            val cacheFile = File(cacheDir, "mod-installer-temp")
            contentResolver.openInputStream(uri)?.use { contentStream ->
                FileOutputStream(cacheFile).use { fileOutputStream ->
                    IOUtils.copy(contentStream, fileOutputStream)
                }
            }
            startModInstaller(cacheFile, javaArgs)
        } catch (e: IOException) {
            HyperUtils.showError(this, e, true)
        }
    }


    private fun startModInstaller(modFile: File?, javaArgs: List<String>?) {
        Thread({ runModInstaller(modFile, javaArgs) }, "JREMainThread").start()
    }

    private fun runModInstaller(modFile: File?, javaArgs: List<String>?) {
        if (modFile == null) return
        val props = try {
            JarFileProperties.read(modFile)
        } catch (e: IOException) {
            Log.i("JavaGUILauncherActivity", "Failed to read JarFileProperties", e)
            null
        }
        if (props == null) {
            finalErrorDialog(getString(R.string.execute_jar_failed_to_read_file))
            return
        }
        val selectedRuntime = selectRuntime(props.minJavaVersion) ?: return
        launchJavaRuntime(selectedRuntime, javaArgs, modFile, props.mainClass)
    }

    private fun selectRuntime(javaVersion: Int): Runtime? {
        if (javaVersion == -1) {
            finalErrorDialog(getString(R.string.execute_jar_failed_to_read_file))
            return null
        }
        val nearestRuntime = RuntimeUtils.getNearestJreName(javaVersion)
        if (nearestRuntime == null) {
            finalErrorDialog(getString(R.string.multirt_nocompatiblert, javaVersion))
            return null
        }
        return RuntimeUtils.forceReread(nearestRuntime)
    }

    private fun launchJavaRuntime(runtime: Runtime, javaArgs: List<String>?, modFile: File, mainClass: String) {
        JREUtils.redirectAndPrintJRELog()
        try {
            val javaArgList = mutableListOf<String>()
            javaArgs?.let { javaArgList.addAll(it) }

            if (LauncherPreferences.PREF_JAVA_SANDBOX && !mIsTrusted) {
                javaArgList.add(0, "-Xbootclasspath/a:" + HyperUtils.DIR_DATA + "/security/pro-grade.jar")
                javaArgList.add(1, "-Djava.security.manager=net.sourceforge.prograde.sm.ProGradeJSM")
                javaArgList.add(2, "-Djava.security.policy=" + HyperUtils.DIR_DATA + "/security/java_sandbox.policy")
            }

            Logger.appendToLog("Info: Java arguments: $javaArgList")

            JavaRunner.nativeSetupExit(applicationContext)
            JavaRunner.startJvm(runtime, javaArgList, listOf(modFile.absolutePath), mainClass, emptyList())

            JREUtils.launchJavaVM()
        } catch (th: Throwable) {
            HyperUtils.showError(this, th, true)
        }
    }

    private fun finalErrorDialog(msg: CharSequence) {
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle(R.string.global_error)
                .setMessage(msg)
                .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
                .setCancelable(false)
                .show()
        }
    }

    private class JarFileProperties(val mainClass: String, val minJavaVersion: Int) {
        companion object {
            fun read(file: File): JarFileProperties? {
                JarFile(file).use { jarFile ->
                    val manifest = jarFile.manifest ?: return null
                    val mainAttrs = manifest.mainAttributes ?: return null
                    val mainClass = mainAttrs.getValue("Main-Class") ?: return null
                    val javaVersion = getJavaVersion(jarFile, mainClass)
                    return JarFileProperties(mainClass, javaVersion)
                }
            }

            private fun getJavaVersion(jarFile: JarFile, mainClass: String): Int {
                val path = mainClass.trim().replace('.', '/') + ".class"
                val entry = jarFile.getEntry(path) ?: return -1
                val bytes = ByteArray(8)
                jarFile.getInputStream(entry).use { it.read(bytes) }
                val buffer = ByteBuffer.wrap(bytes)
                if (buffer.int != 0xCAFEBABE.toInt()) return -1
                buffer.short
                val major = buffer.short
                return classVersionToJavaVersion(major.toInt())
            }

            private fun classVersionToJavaVersion(majorVersion: Int): Int {
                return if (majorVersion < 46) 2 else majorVersion - 44
            }
        }
    }
}
