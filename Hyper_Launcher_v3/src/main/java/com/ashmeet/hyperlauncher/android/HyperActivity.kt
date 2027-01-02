package com.ashmeet.hyperlauncher.android

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ashmeet.hyperbackend.CallbackBridge
import com.ashmeet.hyperbackend.Logger
import com.ashmeet.hyperbackend.LwjglGlfwKeycode
import com.ashmeet.hyperbackend.customcontrols.ControlButtonMenuListener
import com.ashmeet.hyperbackend.customcontrols.ControlData
import com.ashmeet.hyperbackend.customcontrols.ControlDrawerData
import com.ashmeet.hyperbackend.customcontrols.ControlJoystickData
import com.ashmeet.hyperbackend.customcontrols.ControlLayout
import com.ashmeet.hyperbackend.customcontrols.CustomControls
import com.ashmeet.hyperbackend.customcontrols.EditorExitable
import com.ashmeet.hyperbackend.customcontrols.buttons.ControlInterface
import com.ashmeet.hyperbackend.customcontrols.gamepad.Gamepad
import com.ashmeet.hyperbackend.customcontrols.handleview.DrawerPullButton
import com.ashmeet.hyperbackend.customcontrols.keyboard.HyperTouchCharInput
import com.ashmeet.hyperbackend.customcontrols.mouse.GyroControl
import com.ashmeet.hyperbackend.customcontrols.mouse.HotbarView
import com.ashmeet.hyperbackend.game.GameActivity
import com.ashmeet.hyperbackend.game.GameCursorView
import com.ashmeet.hyperbackend.game.GameView
import com.ashmeet.hyperbackend.game.platform.Platform
import com.ashmeet.hyperbackend.game.platform.backend.HyperBackend
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.fragments.dialog.EditControlSideDialog
import com.ashmeet.hyperlauncher.fragments.dialog.QuickSettingSideDialog
import com.ashmeet.hyperlauncher.fragments.dialog.SideDialogView
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.game.LoggerView
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.tracker.services.GameService
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.KeycodeUtils
import com.ashmeet.hyperlauncher.utils.SideDialogUtils
import com.ashmeet.hyperlauncher.utils.helper.LauncherComposeHelper
import com.ashmeet.hyperlauncher.utils.horizon.HorizonEnvironment
import com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils
import com.ashmeet.hyperlauncher.utils.recorder.SurfaceRecorderHook
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import kotlin.math.abs

@Keep
@Suppress("KotlinJniMissingFunction")
open class HyperActivity : com.google.androidgamesdk.GameActivity(),
    ControlButtonMenuListener,
    EditorExitable,
    ServiceConnection {

    @JvmField
    var controlLayout: ControlLayout? = null
    private var loggerView: LoggerView? = null
    private var charInput: HyperTouchCharInput? = null
    private var hotbarView: HotbarView? = null

    private var pointerWanted = false

    private var gyroControl: GyroControl? = null
    private var mainComposeView: ComposeView? = null
    private var overlayView: View? = null
    private var drawerController: LauncherComposeHelper.DrawerController? = null
    private var quickSettingDialog: QuickSettingSideDialog? = null
    private var editControlDialog: EditControlSideDialog? = null
    private var mServiceBinder: GameService.LocalBinder? = null
    private var isInEditor = false
    private var textMirror: TextMirror? = null
    private val backend = HyperBackend()
    private val instance = Instances.loadSelectedInstance()

    private var cursorPointerId = MotionEvent.INVALID_POINTER_ID
    private val cameraPointerIds = mutableSetOf<Int>()
    private val cameraTouches = mutableMapOf<Int, Pair<Float, Float>>()
    private var lastCursorX = 0f
    private var lastCursorY = 0f
    private var lastGenericX = 0f
    private var lastGenericY = 0f
    private var isDraggingMouse = false

    private val grabStateRunnable = object : Runnable {
        override fun run() {
            weakCursor?.get()?.onCursorChanged()
            controlLayout?.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        try {
            HorizonEnvironment.apply(this, intent)
            loadGame(this)
        } catch (t: Throwable) {
            Log.e("Horizon", "Game startup failed", t)
            Toast.makeText(applicationContext, "Could not start the game: ${t.message}", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        try {

            onStorage(sharedFolder(this))

        }  catch (_: Throwable) {}

        WindowCompat.enableEdgeToEdge(window)

        resetNativeHandle()
        super.onCreate(savedInstanceState)

        if (HyperUtils.isAndroid8OrHigher()) {
            mSurfaceView?.setOnCapturedPointerListener { _, event -> handleCapturedPointer(event) }
        }
        mSurfaceView?.setOnGenericMotionListener { _, event -> handleGenericMotionEvent(event) }

        setOwners(window.decorView)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = cutoutMode() }

        }

        updateOrientation()
        hideSystemUI()

        LauncherPreferences.loadPreferences(this)
        LauncherPreferences.PREF_SHOW_FPS = false
        LauncherPreferences.prefs.edit { putBoolean("show_fps", false) }
        updateWindowSize()

        startLogger()

        initLayout()
        controlLayout?.post(grabStateRunnable)

        Platform.setPlatformLibrary(backend)
        Platform.grabStateChanged(false)
        gyroControl = GyroControl(this)
        ContextExecutor.setActivity(this)
        LauncherComposeHelper.setLoadingVisible(visible = false)

        val gameServiceIntent = Intent(this, GameService::class.java)

        ContextCompat.startForegroundService(this, gameServiceIntent)
        bindService(gameServiceIntent, this, 0)

        if (HorizonUtils.isHorizonInstance(instance) || intent.hasExtra(EXTRA_ENGINE_HOME)) {
            val inputManager = getSystemService(INPUT_SERVICE) as InputManager

            inputManager.registerInputDeviceListener(object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    val device = inputManager.getInputDevice(deviceId)
                    if (device != null && isMouseDevice(device)) {
                        runOnUiThread {
                            showMouseForExternalMouse()
                        }
                    }
                }
                override fun onInputDeviceRemoved(deviceId: Int) {}
                override fun onInputDeviceChanged(deviceId: Int) {}
            }, null)

            if (hasExternalMouse(inputManager)) {
                controlLayout?.post {
                    showMouseForExternalMouse()
                }
            }
        }
    }

    private fun isMouseDevice(device: InputDevice): Boolean {
        val sources = device.sources
        val isMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
                      (sources and InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
        return isMouse && !device.isVirtual
    }

    private fun hasExternalMouse(inputManager: InputManager): Boolean {
        for (id in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(id)
            if (device != null && isMouseDevice(device)) {
                return true
            }
        }
        return false
    }

    private fun showMouseForExternalMouse() {
        val cursor = weakCursor?.get() ?: return
        if (cursor.visibility != View.VISIBLE) {
            cursor.visibility = View.VISIBLE
            Toast.makeText(this, R.string.control_mouseon, Toast.LENGTH_SHORT).show()
        }
    }

    private fun getMouseButton(ev: MotionEvent): Int {
        val actionButton = ev.actionButton
        if (actionButton != 0) return actionButton
        val buttonState = ev.buttonState
        return when {
            (buttonState and MotionEvent.BUTTON_SECONDARY) != 0 -> MotionEvent.BUTTON_SECONDARY
            (buttonState and MotionEvent.BUTTON_TERTIARY) != 0 -> MotionEvent.BUTTON_TERTIARY
            (buttonState and MotionEvent.BUTTON_BACK) != 0 -> MotionEvent.BUTTON_BACK
            (buttonState and MotionEvent.BUTTON_FORWARD) != 0 -> MotionEvent.BUTTON_FORWARD
            else -> MotionEvent.BUTTON_PRIMARY
        }
    }

    private fun startLogger() {
        try {
            val log = File(HyperUtils.DIR_GAME_HOME, "latestlog.txt")
            if (!log.exists() && !log.createNewFile()) throw IOException("Failed to create a new log file")
            Logger.begin(log.absolutePath)
            Logger.appendToLog("--------- Starting Horizon Activity with Launcher Debug!")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize logger", e)
        }
    }

    private fun setOwners(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
    }

    @Keep
    @Suppress("unused")
    fun versionName(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "0.9.0"
        } catch (_: Throwable) {
            "0.9.0"
        }
    }

    @Keep
    @Suppress("unused")
    fun releaseBuild(): Boolean {
        return false
    }

    @Keep
    @Suppress("unused")
    fun setDisplayPreferences(width: Int, height: Int, refreshRate: Int, renderQuality: Int, colorSpace: Int) {
        runOnUiThread {
            updateWindowSize()
        }
    }

    @Keep
    @Suppress("unused")
    fun firstFrame() {
        runOnUiThread {
            LauncherComposeHelper.setLoadingVisible(visible = false)
        }
    }

    @Keep
    fun showTextMirror(text: String, cursor: Int, anchor: Int, maxLength: Int, flags: Int, generation: Int) {
        runOnUiThread {
            updateOverlayFocusableState(false)
            textMirror?.show(text, cursor, anchor, maxLength, flags, generation)
            Log.i(TAG, "showTextMirror generation=$generation text='$text'")
        }
    }

    @Keep
    fun updateTextMirror(text: String, cursor: Int, anchor: Int, maxLength: Int, flags: Int, generation: Int) {
        runOnUiThread {
            textMirror?.update(text, cursor, anchor, maxLength, flags, generation)
        }
    }

    @Keep
    fun hideTextMirror() {
        runOnUiThread { textMirror?.hide() }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun cutoutMode(): Int = if (Build.VERSION.SDK_INT >= 35) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )

    @Keep
    @Suppress("unused")
    fun onGrabStateChanged(grabbing: Boolean) {
        lastGenericX = 0f
        lastGenericY = 0f
        lastCursorX = 0f
        lastCursorY = 0f
        runOnUiThread {
            Platform.grabStateChanged(grabbing)
            Log.i(TAG, "game grab=$grabbing")
            updateOverlayFocusableState()
        }
    }

    @Keep
    fun capturePointer(capture: Boolean) {
        runOnUiThread {
            pointerWanted = capture
            val decor = window.decorView
            val surfaceView = mSurfaceView
            if (capture) {
                if (HyperUtils.isAndroid8OrHigher()) {
                    val listener = View.OnCapturedPointerListener { _, event -> handleCapturedPointer(event) }
                    decor.setOnCapturedPointerListener(listener)
                    surfaceView?.setOnCapturedPointerListener(listener)
                }
                if (surfaceView != null) {
                    surfaceView.isFocusable = true
                    surfaceView.isFocusableInTouchMode = true
                    surfaceView.requestFocus()
                    if (HyperUtils.isAndroid8OrHigher()) {
                        surfaceView.requestPointerCapture()
                    }
                }
                decor.requestPointerCapture()
            } else {
                if (HyperUtils.isAndroid8OrHigher()) {
                    surfaceView?.releasePointerCapture()
                    decor.releasePointerCapture()
                }
            }
            onGrabStateChanged(capture)
        }
    }

    @Keep
    @SuppressLint("MissingPermission")
    @Suppress("unused", "DEPRECATION")
    fun vibrate(milliseconds: Int) {
        if (milliseconds <= 0) return
        val vibrator = getSystemService(VIBRATOR_SERVICE) as? android.os.Vibrator ?: return
        vibrator.vibrate(
            android.os.VibrationEffect.createOneShot(
                milliseconds.toLong(),
                android.os.VibrationEffect.DEFAULT_AMPLITUDE
            )
        )
    }

    @Keep
    @Suppress("unused")
    fun horizonAndroidInstalled(): Boolean = false

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        super.onPointerCaptureChanged(hasCapture)
        onGrabStateChanged(hasCapture)
        if (!hasCapture && pointerWanted) {
            pointerWanted = false
            onPointerCaptureLost()
        }
    }

    @Keep
    fun quit() {
        Log.i(TAG, "Horizon native loop finished; removing task")
        runOnUiThread {
            try {
                finishAndRemoveTask()
            } catch (_: Throwable) {
                finish()
            }
        }
    }

    protected fun initLayout() {
        val layout = ControlLayout(this).apply {
            id = R.id.main_control_layout
            clipChildren = false
            clipToPadding = false
            setMenuListener(this@HyperActivity)
        }
        controlLayout = layout
        loggerView = LoggerView(this).apply {
            id = R.id.mainLoggerView
            visibility = View.GONE
        }

        addInputViews(layout)

        mainComposeView = ComposeView(this).apply {
            clipChildren = false
            clipToPadding = false
            LauncherComposeHelper.ensureViewTreeOwners(this)
            setOwners(this)
        }
        createOverlay()
        showMainContent()
        setControlEditListener(layout)
        setInsetsListener()

        layout.post {
            HyperUtils.getDisplayMetrics(this)
            loadControls()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addInputViews(layout: ControlLayout) {
        val input = HyperTouchCharInput(this).apply {
            id = R.id.mainTouchCharInput
            layoutParams = FrameLayout.LayoutParams(
                HyperUtils.dpToPx(1f).toInt(),
                HyperUtils.dpToPx(1f).toInt(),
            )
        }
        charInput = input
        touchCharInput = input

        val hotbar = HotbarView(this).apply {
            id = R.id.hotbar_view
            layoutParams = FrameLayout.LayoutParams(0, 0)
        }
        hotbarView = hotbar

        val cursor = GameCursorView(this).apply {
            id = R.id.main_cursorview
            visibility = if (LauncherPreferences.PREF_VIRTUAL_MOUSE_START) View.VISIBLE else View.GONE
            layoutParams = matchParent()
            isFocusable = false
            translationZ = HyperUtils.dpToPx(1f)
            setCursorScale(LauncherPreferences.PREF_MOUSESCALE)
        }
        if (LauncherPreferences.PREF_VIRTUAL_MOUSE_START) {
            cursor.post {
                Platform.resetCursorPosition()
            }
        }

        val touchCatcher = View(this).apply {
            layoutParams = matchParent()
            setOnTouchListener { _, _ -> (!isInEditor) && (charInput?.isEnabled != true) }
        }

        layout.addView(touchCatcher)
        layout.addView(input)
        layout.addView(hotbar)
        layout.addView(cursor)
        Platform.setCursorImplementor(cursor)
        weakCursor = WeakReference(cursor)

        textMirror = TextMirror(this).also {
            layout.addView(it, FrameLayout.LayoutParams(1, 1))
        }
    }

    private fun createOverlay() {
        val overlay = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            isFocusable = true
            isFocusableInTouchMode = true
            mainComposeView?.let { addView(it, matchParent()) }
        }
        LauncherComposeHelper.ensureViewTreeOwners(overlay)
        setOwners(overlay)
        overlayView = overlay

        window.decorView.post {
            if (isFinishing || isDestroyed || overlay.parent != null) return@post
            try {
                val content = window.decorView.findViewById(android.R.id.content) ?: (window.decorView as ViewGroup)
                content.addView(overlay, matchParent())
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to add mainComposeView overlay to view hierarchy", e)
            }
        }
    }

    private fun showMainContent() {
        LauncherComposeHelper.setBaseMainContent(
            mainComposeView!!,
            isInEditor,
            controlLayout!!,
            loggerView!!,
            null,
            hostViews = true,
            { updateOverlayFocusableState() },
            { controller -> drawerController = controller },
        ) { action -> onAction(action) }
    }

    private fun setControlEditListener(layout: ControlLayout) {
        layout.setOnControlEditListener(
            object : ControlLayout.OnControlEditListener {
                override fun onEditControl(button: ControlInterface) {
                    val dialog = editControlDialog ?: EditControlSideDialog().also { editControlDialog = it }
                    dialog.setCurrentlyEditedButton(button)
                    button.controlView?.let { view ->
                        SideDialogUtils.show(dialog, view.x + view.width / 2f < layout.width / 2f)
                        updateOverlayFocusableState()
                    }
                }

                override fun onDisappearLayer(): Boolean {
                    val result = editControlDialog?.disappearLayer() ?: true
                    updateOverlayFocusableState()
                    return result
                }
            },
        )
    }

    private fun setInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            val animator = window.decorView.animate().setDuration(100)
            if (!insets.isVisible(WindowInsetsCompat.Type.ime())) {
                animator.translationY(0f).start()
                GameActivity.mImeHeight = 0
                mImeHeight = 0
                mForcedPanningHeight = 0
                if (charInput?.isEnabled == true) charInput?.disable()
                return@setOnApplyWindowInsetsListener insets
            }
            val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            GameActivity.mImeHeight = imeHeight
            mImeHeight = imeHeight

            if (mForcedPanningHeight != 0 || LauncherPreferences.PREF_KEYBOARD_AUTOPANNING) {
                val offset = when (mForcedPanningHeight) {
                    0 -> cursorPanOffset(imeHeight)
                    -1 -> imeHeight
                    else -> (imeHeight - mForcedPanningHeight).coerceIn(0, imeHeight)
                }
                animator.translationY(-offset.toFloat()).start()
            }
            insets
        }
    }

    private fun cursorPanOffset(imeHeight: Int): Int = HyperUtils.getTranslationFromCursorY(
        (Platform.cursorY + 100).toInt(), resources.displayMetrics.heightPixels, imeHeight, 0
    )

    private fun loadControls() {
        try {
            controlLayout?.loadLayout(instance?.launchControls ?: HyperUtils.CTRLDEF_FILE)
        } catch (_: Exception) {
            try {
                controlLayout?.loadLayout(HyperUtils.CTRLDEF_FILE)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load default controls", e)
            }
        }
        controlLayout?.toggleControlVisible()
    }

    private fun updateWindowSize() {
        val dm = resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val scale = LauncherPreferences.PREF_SCALE_FACTOR
        val newWidth = HyperUtils.getDisplayFriendlyRes(w, scale)
        val newHeight = HyperUtils.getDisplayFriendlyRes(h, scale)
        CallbackBridge.windowWidth = newWidth
        CallbackBridge.windowHeight = newHeight
        val refreshRate = mSurfaceView?.display?.refreshRate ?: 60f
        CallbackBridge.windowRate = refreshRate
        git.artdeell.mojoexec.MojoExec.setDisplayParams(newWidth, newHeight, refreshRate)
        GameView.setWindowSize(newWidth, newHeight)
        mSurfaceView?.holder?.setFixedSize(newWidth, newHeight)
    }

    private fun updateOverlayFocusableState(forceFocusable: Boolean? = null) {
        val overlay = overlayView ?: return
        val needed = forceFocusable ?: (drawerController?.isOpen() == true ||
                SideDialogUtils.activeDialog?.isDisplaying == true ||
                loggerView?.visibility == View.VISIBLE ||
                isInEditor ||
                charInput?.isEnabled == true)

        overlay.isFocusable = needed
        overlay.isFocusableInTouchMode = needed
        if (needed) {
            overlay.requestFocus()
        }
    }

    private fun forceCloseApp() {
        try {
            HyperUtils.restartLauncherActivity(this)
            HyperUtils.fullyExit()
        } catch (_: Throwable) {
            finish()
        }
    }

    private inner class CustomKeySideDialog : SideDialogView() {
        init {
            setTitle(R.string.control_customkey)
            dialogWidth = 280.dp
        }

        @Composable
        override fun DialogContent() {
            val keyNames = remember { KeycodeUtils.generateKeyName() }
            val scrollState = rememberScrollState()

            Surface(
                color = androidx.compose.ui.graphics.Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    keyNames.forEachIndexed { index, name ->
                        Surface(
                            onClick = {
                                KeycodeUtils.execKeyIndex(index)
                                disappear(destroy = true)
                                updateOverlayFocusableState()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Text(
                                text = name,
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }

    private fun onAction(action: Int) {
        if (isInEditor) {
            when (action) {
                -1, 6 -> exitEditor()
                0 -> controlLayout?.addControlButton(ControlData("New"))
                1 -> controlLayout?.addDrawer(ControlDrawerData())
                2 -> controlLayout?.addJoystickButton(ControlJoystickData())
                3 -> controlLayout?.openLoadDialog()
                4 -> controlLayout?.openSaveDialog(this)
                5 -> controlLayout?.openSetDefaultDialog()
            }
        } else {
            when (action) {
                0 -> forceCloseApp()
                1 -> openLogOutput()
                2 -> dialogSendCustomKey()
                3 -> openQuickSettings()
                4 -> openCustomControls()
            }
        }
    }

    private fun openCustomControls() {
        isInEditor = true
        mainComposeView?.let { view ->
            LauncherComposeHelper.setControlsEditorContent(view, controlLayout!!) { onAction(it) }
        }
        controlLayout?.modifiable = true
        updateOverlayFocusableState()
    }

    private fun openLogOutput() {
        loggerView?.visibility = View.VISIBLE
        updateOverlayFocusableState()
    }

    private fun dialogSendCustomKey() {
        SideDialogUtils.show(CustomKeySideDialog(), true)
        updateOverlayFocusableState()
    }

    private fun openQuickSettings() {
        val dialog = quickSettingDialog ?: object : QuickSettingSideDialog() {
            override fun onResolutionChanged() {
                updateWindowSize()
                hotbarView?.onResolutionChanged()
            }

            override fun onGyroStateChanged() {
                gyroControl?.updateOrientation()
                if (LauncherPreferences.PREF_ENABLE_GYRO) gyroControl?.enable() else gyroControl?.disable()
            }

            override fun onButtonTransparencyChanged() {
                controlLayout?.updateButtonOpacity()
            }

            override fun onShowFpsChanged() {}
            override fun onForceClose() = forceCloseApp()
            override fun onViewOutput() = openLogOutput()
            override fun onCustomKey() = dialogSendCustomKey()
        }.also { quickSettingDialog = it }
        SideDialogUtils.show(dialog, true)
        updateOverlayFocusableState()
    }

    override fun onClickedMenu() {
        drawerController?.open()
        updateOverlayFocusableState(true)
    }

    override fun exitEditor() {
        try {
            controlLayout?.loadLayout(null as CustomControls?)
            controlLayout?.modifiable = false
            System.gc()
            controlLayout?.loadLayout(instance?.launchControls ?: HyperUtils.CTRLDEF_FILE)
        } catch (e: Exception) {
            Log.e(TAG, "exit failed", e)
        }
        isInEditor = false
        showMainContent()
        updateOverlayFocusableState()
    }

    override fun onStart() {
        super.onStart()
        isActivityActive = true
        Platform.PLATFORM.setVisible(true)
    }

    override fun onResume() {
        super.onResume()
        isActivityActive = true
        LauncherPreferences.loadPreferences(this)
        weakCursor?.get()?.setCursorScale(LauncherPreferences.PREF_MOUSESCALE)
        ContextExecutor.setActivity(this)
        if (LauncherPreferences.PREF_ENABLE_GYRO) gyroControl?.enable()
        Platform.setPlatformLibrary(backend)
        Platform.PLATFORM.setHovered(true)
        hideSystemUI()
        SurfaceRecorderHook.setRecorderSurfaceListener(recorderSurfaceListener)
    }

    override fun onPause() {
        SurfaceRecorderHook.setRecorderSurfaceListener(null)
        stopRecorderCaptureLoop()
        isActivityActive = false
        mServiceBinder?.isActive = false
        if (charInput?.isEnabled == true) charInput?.disable()
        ContextExecutor.clearActivity()
        gyroControl?.disable()
        releaseAllTouches()
        if (Platform.isGrabbing()) sendEscape()
        quickSettingDialog?.cancel()
        editControlDialog?.disappearLayer()
        Platform.PLATFORM.setHovered(false)
        super.onPause()
    }

    private var recorderThread: android.os.HandlerThread? = null
    private var recorderHandler: android.os.Handler? = null
    @Volatile
    private var isRecordingCaptureActive = false
    private var recorderBitmap: Bitmap? = null
    private val recorderPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    private val recorderSurfaceListener = object : SurfaceRecorderHook.RecorderSurfaceListener {
        override fun onRecorderSurfaceChanged(surface: Surface?, width: Int, height: Int) {
            if (surface != null && surface.isValid) {
                startRecorderCaptureLoop(surface, width, height)
            } else {
                stopRecorderCaptureLoop()
            }
        }
    }

    private fun startRecorderCaptureLoop(targetSurface: Surface, targetWidth: Int, targetHeight: Int) {
        stopRecorderCaptureLoop()
        isRecordingCaptureActive = true
        if (recorderThread == null) {
            recorderThread = android.os.HandlerThread("HyperActivityRecorderThread").apply { start() }
            recorderHandler = android.os.Handler(recorderThread!!.looper)
        }
        val handler = recorderHandler ?: return

        val captureRunnable = object : Runnable {
            override fun run() {
                if (!isRecordingCaptureActive || !targetSurface.isValid || mSurfaceView == null) return
                try {
                    val sv = mSurfaceView
                    if (sv?.holder != null && sv.holder.surface != null && sv.holder.surface.isValid) {
                        val w = if (sv.width > 0) sv.width else if (targetWidth > 0) targetWidth else 1280
                        val h = if (sv.height > 0) sv.height else if (targetHeight > 0) targetHeight else 720
                        if (recorderBitmap == null || recorderBitmap!!.width != w || recorderBitmap!!.height != h) {
                            recorderBitmap?.recycle()
                            recorderBitmap = createBitmap(w, h)
                        }
                        PixelCopy.request(sv, recorderBitmap!!, { copyResult ->
                            if (copyResult == PixelCopy.SUCCESS && recorderBitmap != null) {
                                try {
                                    recorderBitmap!!.setHasAlpha(false)
                                    val canvas = targetSurface.lockHardwareCanvas()
                                    if (canvas != null) {
                                        canvas.drawColor(Color.BLACK)
                                        canvas.drawBitmap(recorderBitmap!!, null, Rect(0, 0, canvas.width, canvas.height), recorderPaint)
                                        val cursor = weakCursor?.get()
                                        if (cursor != null && cursor.isVisible) {
                                            val scaleX = canvas.width.toFloat() / CallbackBridge.windowWidth.toFloat()
                                            val scaleY = canvas.height.toFloat() / CallbackBridge.windowHeight.toFloat()
                                            cursor.drawCursorToCanvas(canvas, scaleX, scaleY)
                                        }
                                        targetSurface.unlockCanvasAndPost(canvas)
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error rendering frame to surface recorder", e)
                                }
                            }
                            scheduleNextFrame()
                        }, handler)
                        return
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Capture frame error: ${e.message}")
                }
                scheduleNextFrame()
            }

            private fun scheduleNextFrame() {
                if (isRecordingCaptureActive && recorderHandler != null) {
                    recorderHandler?.postDelayed(this, 16)
                }
            }
        }
        recorderHandler?.post(captureRunnable)
    }

    private fun stopRecorderCaptureLoop() {
        isRecordingCaptureActive = false
        recorderHandler?.removeCallbacksAndMessages(null)
        recorderHandler = null
        recorderThread?.quitSafely()
        recorderThread = null
        recorderBitmap?.recycle()
        recorderBitmap = null
    }

    override fun onStop() {
        Platform.PLATFORM.setVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        controlLayout?.removeCallbacks(grabStateRunnable)
        isActivityActive = false
        mServiceBinder?.isActive = false
        if (charInput?.isEnabled == true) charInput?.disable()
        Platform.PLATFORM.setVisible(false)
        try {
            unbindService(this)
        } catch (_: Throwable) {}
        overlayView?.takeIf { it.parent != null }?.let {
            try {
                (it.parent as? ViewGroup)?.removeView(it)
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to remove View overlay", e)
            }
        }
        if (touchCharInput === charInput) touchCharInput = null
        ContextExecutor.clearActivity()
        resetNativeHandle()
        super.onDestroy()
    }

    override fun onServiceConnected(name: ComponentName, service: IBinder) {
        val localBinder = service as GameService.LocalBinder
        mServiceBinder = localBinder
        localBinder.isActive = true
    }

    private fun resetNativeHandle() {
        try {
            var clazz: Class<*>? = com.google.androidgamesdk.GameActivity::class.java
            while (clazz != null && clazz != Any::class.java) {
                for (field in clazz.declaredFields) {
                    if (field.type == Long::class.java || field.type == java.lang.Long.TYPE) {
                        field.isAccessible = true
                        val value = field.getLong(this)
                        if (value != 0L) {
                            field.setLong(this, 0L)
                            Log.i(TAG, "Reset native field ${field.name} from $value to 0")
                        }
                    }
                }
                clazz = clazz.superclass
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to reset native handle", e)
        }
    }

    override fun onServiceDisconnected(name: ComponentName) {
        mServiceBinder = null
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateWindowSize()
        gyroControl?.updateOrientation()
        controlLayout?.requestLayout()
        controlLayout?.post { controlLayout?.refreshControlButtonPositions() }
    }

    private fun isInside(view: View, x: Float, y: Float): Boolean {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return x >= location[0] && x <= location[0] + view.width &&
                y >= location[1] && y <= location[1] + view.height
    }

    private fun isTouchOnControlButton(x: Float, y: Float): Boolean {
        val layout = controlLayout
        if (layout != null && layout.isVisible) {
            val hit = layout.buttonChildren?.any { button ->
                val view = button.controlView
                view != null && view.isVisible && isInside(view, x, y)
            } == true
            if (hit) return true
        }
        return isTouchOnDrawerPullButton(overlayView, x, y)
    }

    private fun isTouchOnDrawerPullButton(view: View?, x: Float, y: Float): Boolean {
        return !(view == null || !view.isVisible) && ((view is DrawerPullButton && isInside(view, x, y)) ||
                (view is ViewGroup && (0 until view.childCount).any {
                    isTouchOnDrawerPullButton(view.getChildAt(it), x, y)
                }))
    }

    @Suppress("unused")
    fun notifyKeyboardState(active: Boolean) {
        updateOverlayFocusableState(if (active) true else null)
    }

    private fun isCursorShown() = weakCursor?.get()?.visibility == View.VISIBLE

    private fun releaseCursorFinger(click: Boolean) {
        if (cursorPointerId == MotionEvent.INVALID_POINTER_ID) return
        cursorPointerId = MotionEvent.INVALID_POINTER_ID
        try {
            if (isCursorShown()) {
                Platform.sendCursorPosition()
                if (click && !isDraggingMouse) CallbackBridge.performClick(MotionEvent.BUTTON_PRIMARY)
            } else {
                CallbackBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, false)
            }
        } catch (e: Throwable) {
            Log.e(HyperUtils.APP_NAME, "Failed to release touch input", e)
        }
        isDraggingMouse = false
    }

    private fun releaseAllTouches() {
        releaseCursorFinger(click = false)
        cameraPointerIds.clear()
        cameraTouches.clear()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val isMouse = ev.isFromSource(InputDevice.SOURCE_MOUSE) ||
                (ev.pointerCount > 0 && ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
        if (isMouse) {
            val action = ev.actionMasked
            val speed = LauncherPreferences.PREF_MOUSESPEED.let { if (it <= 0) 1f else it }
            when (action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_BUTTON_PRESS -> {
                    val button = getMouseButton(ev)
                    CallbackBridge.sendMouseButton(button, true)
                    lastCursorX = ev.x
                    lastCursorY = ev.y
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_BUTTON_RELEASE -> {
                    val button = getMouseButton(ev)
                    CallbackBridge.sendMouseButton(button, false)
                    if (ev.buttonState == 0) {
                        CallbackBridge.resetMouseButtons()
                    }
                    lastCursorX = 0f
                    lastCursorY = 0f
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val x = ev.x
                    val y = ev.y
                    if (Platform.isGrabbing()) {
                        if (lastCursorX != 0f || lastCursorY != 0f) {
                            val dx = (x - lastCursorX) * speed
                            val dy = (y - lastCursorY) * speed
                            if (dx != 0f || dy != 0f) {
                                HyperBackend.sendMouseMotion(dx, dy)
                                weakCursor?.get()?.onCursorPosition()
                            }
                        }
                    } else {
                        Platform.setCursorPosition(x.toDouble(), y.toDouble())
                        Platform.sendCursorPosition()
                        weakCursor?.get()?.onCursorPosition()
                    }
                    lastCursorX = x
                    lastCursorY = y
                    return true
                }
            }
        }

        val grabbing = Platform.isGrabbing()
        val action = ev.actionMasked
        val cursorLifted = action == MotionEvent.ACTION_CANCEL ||
                ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) &&
                        ev.getPointerId(ev.actionIndex) == cursorPointerId)
        if (cursorLifted) releaseCursorFinger(click = !grabbing && action != MotionEvent.ACTION_CANCEL)
        if (charInput?.isEnabled == true) return super.dispatchTouchEvent(ev)

        if (!isInEditor && SideDialogUtils.activeDialog?.isDisplaying != true && drawerController?.isOpen() != true) {
            CallbackBridge.setModifiers(KeyEvent.KEYCODE_UNKNOWN, false)
            val speed = LauncherPreferences.PREF_MOUSESPEED.let { if (it <= 0) 1f else it }
            if (grabbing) handleCameraTouch(ev, speed) else handleCursorTouch(ev, speed)
        } else {
            releaseAllTouches()
        }
        val handled = super.dispatchTouchEvent(ev)
        return cameraPointerIds.isNotEmpty() || handled
    }

    private fun handleCameraTouch(ev: MotionEvent, speed: Float) {
        val index = ev.actionIndex
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = ev.getX(index)
                val y = ev.getY(index)
                if (!isTouchOnControlButton(x, y)) {
                    val id = ev.getPointerId(index)
                    cameraPointerIds.add(id)
                    cameraTouches[id] = x to y
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until ev.pointerCount) {
                    val id = ev.getPointerId(i)
                    if (id !in cameraPointerIds) continue
                    val x = ev.getX(i)
                    val y = ev.getY(i)
                    cameraTouches[id]?.let { [lastX, lastY] ->
                        val dx = (x - lastX) * speed
                        val dy = (y - lastY) * speed
                        if (dx != 0f || dy != 0f) HyperBackend.sendMouseMotion(dx, dy)
                    }
                    cameraTouches[id] = x to y
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = ev.getPointerId(index)
                cameraPointerIds.remove(id)
                cameraTouches.remove(id)
            }
            MotionEvent.ACTION_CANCEL -> {
                cameraPointerIds.clear()
                cameraTouches.clear()
            }
        }
    }

    private fun handleCursorTouch(ev: MotionEvent, speed: Float) {
        cameraTouches.clear()
        val index = ev.actionIndex
        val mouseOn = isCursorShown()
        try {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                        cameraPointerIds.clear()
                        cursorPointerId = MotionEvent.INVALID_POINTER_ID
                    }
                    val x = ev.getX(index)
                    val y = ev.getY(index)
                    if (isTouchOnControlButton(x, y)) return
                    cameraPointerIds.add(ev.getPointerId(index))
                    if (cursorPointerId != MotionEvent.INVALID_POINTER_ID) return
                    cursorPointerId = ev.getPointerId(index)
                    lastCursorX = x
                    lastCursorY = y
                    isDraggingMouse = false
                    if (mouseOn) {
                        Platform.setCursorPosition(Platform.cursorX, Platform.cursorY)
                        Platform.sendCursorPosition()
                    } else {
                        Platform.setCursorPosition(x.toDouble(), y.toDouble())
                        Platform.sendCursorPosition()
                        CallbackBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, true)
                    }
                }
                MotionEvent.ACTION_MOVE -> moveCursor(ev, speed, mouseOn)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                    cameraPointerIds.remove(ev.getPointerId(index))
                MotionEvent.ACTION_CANCEL -> cameraPointerIds.clear()
            }
        } catch (e: Throwable) {
            Log.e(HyperUtils.APP_NAME, "Failed to send touch input", e)
        }
    }

    private fun moveCursor(ev: MotionEvent, speed: Float, mouseOn: Boolean) {
        val index = ev.findPointerIndex(cursorPointerId)
        if (index >= 0) {
            val x = ev.getX(index)
            val y = ev.getY(index)
            if (mouseOn) {
                val dx = (x - lastCursorX) * speed
                val dy = (y - lastCursorY) * speed
                if (abs(dx) > 0.5f || abs(dy) > 0.5f) isDraggingMouse = true
                Platform.setCursorPosition(
                    (Platform.cursorX + dx).coerceIn(0.0, GameView.getWindowWidth().toDouble()),
                    (Platform.cursorY + dy).coerceIn(0.0, GameView.getWindowHeight().toDouble())
                )
            } else {
                Platform.setCursorPosition(x.toDouble(), y.toDouble())
            }
            Platform.sendCursorPosition()
            lastCursorX = x
            lastCursorY = y
        }
        if (LauncherPreferences.PREF_KEYBOARD_AUTOPANNING && mImeHeight > 0) {
            val offset = -cursorPanOffset(mImeHeight).toFloat()
            if (mForcedPanningHeight != 0) {
                window.decorView.animate().setDuration(100).translationY(offset).start()
                mForcedPanningHeight = 0
            } else {
                window.decorView.translationY = offset
            }
        }
    }

    private fun sendEscape() {
        CallbackBridge.sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ESCAPE.toInt())
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode

        if (isInEditor) {
            if (code != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_DOWN) controlLayout?.askToExit(this)
            return true
        }

        if ((event.flags and KeyEvent.FLAG_SOFT_KEYBOARD) != 0) {
            if (code == KeyEvent.KEYCODE_ENTER) return true
            charInput?.dispatchKeyEvent(event)
            return true
        }

        if (code == KeyEvent.KEYCODE_UNKNOWN) return true
        val action = event.action
        @Suppress("DEPRECATION")
        if (action == KeyEvent.ACTION_MULTIPLE) return true
        if (action == KeyEvent.ACTION_UP && (event.flags and KeyEvent.FLAG_CANCELED) != 0) return true

        val dev = event.device
        val isMouseSource = dev != null && (
            (event.source and InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE ||
            (event.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
            (dev.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
        )
        if (isMouseSource && code == KeyEvent.KEYCODE_BACK) {
            CallbackBridge.sendMouseButton(MotionEvent.BUTTON_SECONDARY, action == KeyEvent.ACTION_DOWN)
            return true
        }

        if (code == KeyEvent.KEYCODE_BACK) {
            if (action == KeyEvent.ACTION_UP) {
                if (charInput?.isEnabled == true) charInput?.disable() else sendEscape()
            }
            return true
        }

        if (code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP) {
            if (LauncherPreferences.PREF_VOLUME_KEYS_CONTROL_ENABLED) {
                val mappedKey = if (code == KeyEvent.KEYCODE_VOLUME_UP)
                    LauncherPreferences.PREF_VOLUME_UP_KEYBIND
                else
                    LauncherPreferences.PREF_VOLUME_DOWN_KEYBIND

                CallbackBridge.setModifiers(event)
                Platform.PLATFORM.sendKeyEvent(mappedKey, action == KeyEvent.ACTION_DOWN, CallbackBridge.getCurrentMods())
                return true
            }
            return false
        }

        if (event.repeatCount != 0) return true

        if (Gamepad.isGamepadEvent(event)) {
            if (Platform.getPlatformGamepad() == null) {
                Platform.createGenericGamepad(dev, weakCursor?.get())
            }
            Platform.getPlatformGamepad()?.sendKeyEvent(event)
            return true
        }

        CallbackBridge.setModifiers(event)
        val codepoint = if (action == KeyEvent.ACTION_DOWN) event.getUnicodeChar(event.metaState).toChar() else '\u0000'
        val isDown = action == KeyEvent.ACTION_DOWN
        val handled = Platform.PLATFORM.sendKeyEvent(code, if (isDown) 1 else 0, CallbackBridge.getCurrentMods(), codepoint)

        if (handled) return true

        if ((event.flags and KeyEvent.FLAG_FALLBACK) == KeyEvent.FLAG_FALLBACK) {
            return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        try {
            nativeDocumentResult(requestCode, resultCode, data?.dataString)
        } catch (e: Throwable) {
            Log.e(TAG, "nativeDocumentResult failed", e)
        }
    }

    fun handleCapturedPointer(event: MotionEvent): Boolean {
        val speed = LauncherPreferences.PREF_MOUSESPEED.let { if (it <= 0) 1f else it }
        val action = event.actionMasked

        when (action) {
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_MOVE -> {
                var dx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X)
                var dy = event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y)

                for (i in 0 until event.historySize) {
                    dx += event.getHistoricalAxisValue(MotionEvent.AXIS_RELATIVE_X, i)
                    dy += event.getHistoricalAxisValue(MotionEvent.AXIS_RELATIVE_Y, i)
                }

                if (dx == 0f && dy == 0f) {
                    val x = event.x
                    val y = event.y
                    if (lastCursorX != 0f || lastCursorY != 0f) {
                        dx = x - lastCursorX
                        dy = y - lastCursorY
                    }
                    lastCursorX = x
                    lastCursorY = y
                }

                dx *= speed
                dy *= speed

                if (dx != 0f || dy != 0f) {
                    HyperBackend.sendMouseMotion(dx, dy)
                    weakCursor?.get()?.onCursorPosition()
                }
                return true
            }
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_DOWN -> {
                val button = getMouseButton(event)
                CallbackBridge.sendMouseButton(button, true)
                return true
            }
            MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.ACTION_UP -> {
                val button = getMouseButton(event)
                CallbackBridge.sendMouseButton(button, false)
                if (event.buttonState == 0) {
                    CallbackBridge.resetMouseButtons()
                }
                return true
            }
            MotionEvent.ACTION_SCROLL -> {
                val hscroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL).toDouble()
                val vscroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble()
                Platform.PLATFORM.sendScrollEvent(hscroll, vscroll)
                CallbackBridge.sendScroll(hscroll, vscroll)
                return true
            }
        }
        return false
    }

    @Keep
    @Suppress("unused")
    fun onCapturedPointerEvent(event: MotionEvent): Boolean {
        return handleCapturedPointer(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        return handleGenericMotionEvent(ev) || super.dispatchGenericMotionEvent(ev)
    }

    private fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        val isMouse = event.isFromSource(InputDevice.SOURCE_MOUSE) ||
                (event.source and InputDevice.SOURCE_CLASS_POINTER) != 0
        if (!isMouse) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_SCROLL -> {
                val hscroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL).toDouble()
                val vscroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble()
                Platform.PLATFORM.sendScrollEvent(hscroll, vscroll)
                CallbackBridge.sendScroll(hscroll, vscroll)
                return true
            }
            MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> {
                val speed = LauncherPreferences.PREF_MOUSESPEED.let { if (it <= 0) 1f else it }
                val x = event.x
                val y = event.y
                if (Platform.isGrabbing()) {
                    if (lastGenericX != 0f || lastGenericY != 0f) {
                        val dx = (x - lastGenericX) * speed
                        val dy = (y - lastGenericY) * speed
                        if (dx != 0f || dy != 0f) {
                            HyperBackend.sendMouseMotion(dx, dy)
                            weakCursor?.get()?.onCursorPosition()
                        }
                    } else {
                        Platform.setCursorPosition(x.toDouble(), y.toDouble())
                        Platform.sendCursorPosition()
                        weakCursor?.get()?.onCursorPosition()
                    }
                } else {
                    Platform.setCursorPosition(x.toDouble(), y.toDouble())
                    Platform.sendCursorPosition()
                    weakCursor?.get()?.onCursorPosition()
                }
                lastGenericX = x
                lastGenericY = y
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT, MotionEvent.ACTION_CANCEL -> {
                lastGenericX = 0f
                lastGenericY = 0f
                return false
            }
            MotionEvent.ACTION_BUTTON_PRESS -> {
                val button = getMouseButton(event)
                CallbackBridge.sendMouseButton(button, true)
                return true
            }
            MotionEvent.ACTION_BUTTON_RELEASE -> {
                val button = getMouseButton(event)
                CallbackBridge.sendMouseButton(button, false)
                if (event.buttonState == 0) {
                    CallbackBridge.resetMouseButtons()
                }
                return true
            }
        }
        return false
    }

    fun updateOrientation() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
    }

    private fun hideSystemUI() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to hide system UI", e)
            HyperUtils.setInsetsMode(this, noSystemBars = true, ignoreNotch = LauncherPreferences.PREF_IGNORE_NOTCH)
        }
    }

    @Suppress("KotlinJniMissingFunction")
    @Keep
    external fun nativeDocumentResult(requestCode: Int, resultCode: Int, data: String?)

    @Suppress("KotlinJniMissingFunction", "unused")
    @Keep
    external fun onImeHeight(pixels: Int)

    @Suppress("KotlinJniMissingFunction")
    external fun onSafeInsets(left: Int, top: Int, right: Int, bottom: Int)

    @Suppress("KotlinJniMissingFunction")
    external fun onStorage(folder: String?)

    @Suppress("KotlinJniMissingFunction", "unused")
    @Keep
    external fun onPointerCaptureLost()

    companion object {
        private const val TAG = "HyperActivity"

        const val EXTRA_ENGINE_HOME = "dev.horizon.android.extra.ENGINE_HOME"
        const val EXTRA_GAME_DIR = "dev.horizon.android.extra.GAME_DIR"
        const val EXTRA_QUICK_PLAY_WORLD = "dev.horizon.android.extra.QUICK_PLAY_WORLD"
        const val EXTRA_QUICK_PLAY_SERVER = "dev.horizon.android.extra.QUICK_PLAY_SERVER"
        const val EXTRA_RENDERER = "dev.horizon.android.extra.RENDERER"
        const val EXTRA_ACCOUNT_NAME = "dev.horizon.android.extra.ACCOUNT_NAME"
        const val EXTRA_ACCOUNT_UUID = "dev.horizon.android.extra.ACCOUNT_UUID"
        const val EXTRA_ACCOUNT_TOKEN = "dev.horizon.android.extra.ACCOUNT_TOKEN"
        const val EXTRA_ACCOUNT_TYPE = "dev.horizon.android.extra.ACCOUNT_TYPE"
        const val EXTRA_SKIN_PATH = "dev.horizon.android.extra.SKIN_PATH"
        const val EXTRA_CAPE_PATH = "dev.horizon.android.extra.CAPE_PATH"

        @JvmField
        var touchCharInput: HyperTouchCharInput? = null

        @JvmStatic
        var isActivityActive: Boolean = false
            private set

        @JvmStatic
        var mImeHeight: Int = 0

        @JvmField
        var mForcedPanningHeight: Int = 0

        private var weakCursor: WeakReference<GameCursorView>? = null

        @SuppressLint("UnsafeDynamicallyLoadedCode")
        fun loadGame(context: Context) {
            try {
                android.system.Os.setenv("RUST_MIN_STACK", if (android.os.Process.is64Bit()) "16777216" else "8388608", false)
            } catch (_: Throwable) {}

            val stamp = NativeMods.stamp(context)
            if (stamp != null) {
                try {
                    android.system.Os.setenv("STARLING_APK", stamp, true)
                    android.system.Os.setenv("HORIZON_APK", stamp, true)
                    android.system.Os.setenv("HYPER_HORIZON_APK", stamp, true)
                } catch (_: Throwable) {}
            }

            val version = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            } catch (_: Throwable) {
                null
            }

            val build = NativeMods.chosen(context, version)
            if (build != null) {
                try {
                    android.system.Os.setenv("STARLING_GAME_LIBRARY", build.absolutePath, true)
                    android.system.Os.setenv("HORIZON_GAME_LIBRARY", build.absolutePath, true)
                    android.system.Os.setenv("HYPER_HORIZON_GAME_LIBRARY", build.absolutePath, true)
                    System.load(build.absolutePath)
                    return
                } catch (e: Throwable) {
                    try {
                        android.system.Os.unsetenv("STARLING_GAME_LIBRARY")
                    } catch (_: Throwable) {}
                    NativeMods.failed(context, e.message ?: "unknown")
                }
            }

            val loaded = listOf("horizon_android").any { lib ->
                try {
                    System.loadLibrary(lib)
                    Log.i(TAG, "Successfully loaded lib$lib.so")
                    true
                } catch (_: Throwable) {
                    false
                }
            }
            if (!loaded) Log.e(TAG, "Failed to load HyperLing/Horizon native engine library")
        }

        fun sharedFolder(context: Context): String? {
            val allowed = if (Build.VERSION.SDK_INT >= 30) {
                android.os.Environment.isExternalStorageManager()
            } else {
                @Suppress("DEPRECATION")
                context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
            val id = context.packageName
            val name = when {
                id.endsWith(".dev") -> "StarlingDev"
                id.endsWith(".preview") -> "StarlingPreview"
                else -> "Starling"
            }
            return if (allowed) File(android.os.Environment.getExternalStorageDirectory(), name).path else null
        }

        @JvmStatic
        fun switchKeyboardState(panning: Boolean) {
            touchCharInput?.switchKeyboardState()
            mForcedPanningHeight = if (panning) -1 else 0
        }

        @JvmStatic
        fun toggleMouse(ctx: Context) {
            val cursor = weakCursor?.get() ?: return
            val show = cursor.visibility != View.VISIBLE
            cursor.visibility = if (show) View.VISIBLE else View.GONE
            val message = if (show) R.string.control_mouseon else R.string.control_mouseoff
            Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
        }
    }

    @Keep
    @Suppress("unused")
    fun reportCutout(left: Int, top: Int, right: Int, bottom: Int) {
        try {
            onSafeInsets(left, top, right, bottom)
        } catch (_: Throwable) {}
    }
}