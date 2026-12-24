package dev.horizon.android

import android.annotation.SuppressLint
import android.app.NativeActivity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.Toast
import androidx.annotation.Keep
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
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ashmeet.hyperbackend.CallbackBridge
import com.ashmeet.hyperbackend.Logger
import com.ashmeet.hyperbackend.customcontrols.ControlButtonMenuListener
import com.ashmeet.hyperbackend.customcontrols.ControlData
import com.ashmeet.hyperbackend.customcontrols.ControlDrawerData
import com.ashmeet.hyperbackend.customcontrols.ControlJoystickData
import com.ashmeet.hyperbackend.customcontrols.ControlLayout
import com.ashmeet.hyperbackend.customcontrols.CustomControls
import com.ashmeet.hyperbackend.customcontrols.EditorExitable
import com.ashmeet.hyperbackend.customcontrols.buttons.ControlInterface
import com.ashmeet.hyperbackend.customcontrols.handleview.DrawerPullButton
import com.ashmeet.hyperbackend.customcontrols.keyboard.TouchCharInput
import com.ashmeet.hyperbackend.customcontrols.mouse.GyroControl
import com.ashmeet.hyperbackend.customcontrols.mouse.HotbarView
import com.ashmeet.hyperbackend.game.GameActivity
import com.ashmeet.hyperbackend.game.GameView
import com.ashmeet.hyperbackend.game.platform.Platform
import com.ashmeet.hyperbackend.game.platform.backend.HorizonBackend
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.fragments.dialog.EditControlSideDialog
import com.ashmeet.hyperlauncher.fragments.dialog.QuickSettingSideDialog
import com.ashmeet.hyperlauncher.fragments.dialog.SideDialogView
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.game.LoggerView
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences.PREF_ENABLE_GYRO
import com.ashmeet.hyperlauncher.utils.Architecture
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.KeycodeUtils
import com.ashmeet.hyperlauncher.utils.SideDialogUtils
import com.ashmeet.hyperlauncher.utils.helper.LauncherComposeHelper
import com.ashmeet.hyperlauncher.utils.recorder.SurfaceRecorderHook
import net.ashmeet.hyperlauncher.R

@Keep
open class HorizonActivity : NativeActivity(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner,
    ControlButtonMenuListener,
    EditorExitable {

    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    private val lifecycleRegistry = LifecycleRegistry(this)

    @Suppress("ConvertToExplicitBackingFields")
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var loggerView: LoggerView? = null

    @JvmField
    var controlLayout: ControlLayout? = null
    private var touchCharInput: TouchCharInput? = null
    private var hotbarView: HotbarView? = null
    private var gyroControl: GyroControl? = null
    private var mainComposeView: ComposeView? = null
    private var overlayView: View? = null
    private var drawerController: LauncherComposeHelper.DrawerController? = null
    private var quickSettingSideDialog: QuickSettingSideDialog? = null
    private var editControlSideDialog: EditControlSideDialog? = null
    private var isInEditor = false

    private var cursorTouchPointerId = MotionEvent.INVALID_POINTER_ID
    private val activeCameraPointerIds = mutableSetOf<Int>()
    private val lastCameraTouchMap = mutableMapOf<Int, Pair<Float, Float>>()
    private val instance = Instances.loadSelectedInstance()

    private var lastCursorX = 0f
    private var lastCursorY = 0f
    private var isDraggingMouse = false
    private val grabStateRunnable = object : Runnable {
        override fun run() {
            weakCursor?.get()?.onCursorChanged()
            controlLayout?.postDelayed(this, 100)
        }
    }

    private var mRecorderThread: HandlerThread? = null
    private var mRecorderHandler: Handler? = null
    @Volatile
    private var mIsRecordingCaptureActive = false
    private var mRecorderBitmap: Bitmap? = null
    private val mRecorderPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    private val recorderSurfaceListener = object : SurfaceRecorderHook.RecorderSurfaceListener {
        override fun onRecorderSurfaceChanged(surface: Surface?, width: Int, height: Int) {
            if (surface != null && surface.isValid) {
                startRecorderCaptureLoop(surface, width, height)
            } else {
                stopRecorderCaptureLoop()
            }
        }
    }

    private fun findSurfaceView(view: View?): SurfaceView? {
        if (view == null) return null
        if (view is SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findSurfaceView(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun startRecorderCaptureLoop(targetSurface: Surface, targetWidth: Int, targetHeight: Int) {
        stopRecorderCaptureLoop()
        mIsRecordingCaptureActive = true
        if (mRecorderThread == null) {
            mRecorderThread = HandlerThread("HorizonRecorderThread").apply { start() }
            mRecorderHandler = Handler(mRecorderThread!!.looper)
        }

        val captureRunnable = object : Runnable {
            override fun run() {
                if (!mIsRecordingCaptureActive || !targetSurface.isValid) {
                    return
                }

                try {
                    val decorView = window.decorView
                    var windowSurface: Surface? = null
                    try {
                        val getViewRootMethod = decorView.javaClass.getMethod("getViewRootImpl")
                        val viewRootImpl = getViewRootMethod.invoke(decorView)
                        if (viewRootImpl != null) {
                            val surfaceField = viewRootImpl.javaClass.getDeclaredField("mSurface")
                            surfaceField.isAccessible = true
                            windowSurface = surfaceField.get(viewRootImpl) as? Surface
                        }
                    } catch (_: Throwable) {}

                    val captureSource: Any? = if (windowSurface != null && windowSurface.isValid) {
                        windowSurface
                    } else {
                        findSurfaceView(decorView)
                    }

                    if (captureSource != null) {
                        val w = if (decorView.width > 0) decorView.width else (if (targetWidth > 0) targetWidth else 1280)
                        val h = if (decorView.height > 0) decorView.height else (if (targetHeight > 0) targetHeight else 720)

                        if (mRecorderBitmap == null || mRecorderBitmap!!.width != w || mRecorderBitmap!!.height != h) {
                            mRecorderBitmap?.recycle()
                            mRecorderBitmap = createBitmap(w, h)
                        }

                        mRecorderHandler?.let { handler ->
                            val listener = PixelCopy.OnPixelCopyFinishedListener { copyResult ->
                                if (copyResult == PixelCopy.SUCCESS && mRecorderBitmap != null) {
                                    try {
                                        mRecorderBitmap!!.setHasAlpha(false)
                                        val canvas = targetSurface.lockHardwareCanvas()
                                        if (canvas != null) {
                                            canvas.drawColor(Color.BLACK)
                                            canvas.drawBitmap(
                                                mRecorderBitmap!!,
                                                null,
                                                Rect(0, 0, canvas.width, canvas.height),
                                                mRecorderPaint
                                            )
                                            targetSurface.unlockCanvasAndPost(canvas)
                                        }
                                    } catch (e: Exception) {
                                        Log.e("HorizonRecorder", "Error rendering frame to surface", e)
                                    }
                                }
                                scheduleNextFrame()
                            }

                            if (captureSource is Surface) {
                                PixelCopy.request(captureSource, mRecorderBitmap!!, listener, handler)
                            } else if (captureSource is SurfaceView) {
                                PixelCopy.request(captureSource, mRecorderBitmap!!, listener, handler)
                            }
                            return
                        }
                    }
                } catch (e: Exception) {
                    Log.e("HorizonRecorder", "Capture frame error: ${e.message}")
                }
                scheduleNextFrame()
            }

            private fun scheduleNextFrame() {
                if (mIsRecordingCaptureActive && mRecorderHandler != null) {
                    mRecorderHandler?.postDelayed(this, 16)
                }
            }
        }

        mRecorderHandler?.post(captureRunnable)
    }

    private fun stopRecorderCaptureLoop() {
        mIsRecordingCaptureActive = false
        mRecorderHandler?.removeCallbacksAndMessages(null)
        mRecorderHandler = null
        mRecorderThread?.quitSafely()
        mRecorderThread = null
        mRecorderBitmap?.recycle()
        mRecorderBitmap = null
    }

    companion object {
        const val EXTRA_ENGINE_HOME = "dev.horizon.android.extra.ENGINE_HOME"
        const val EXTRA_GAME_DIR = "dev.horizon.android.extra.GAME_DIR"
        const val EXTRA_SESSION_FILE = "dev.horizon.android.extra.SESSION_FILE"
        const val EXTRA_QUICK_PLAY_WORLD = "dev.horizon.android.extra.QUICK_PLAY_WORLD"
        const val EXTRA_QUICK_PLAY_SERVER = "dev.horizon.android.extra.QUICK_PLAY_SERVER"
        const val EXTRA_HOST_CONTROLS = "dev.horizon.android.extra.HOST_CONTROLS"
        const val EXTRA_RENDERER = "dev.horizon.android.extra.RENDERER"
        const val EXTRA_VULKAN_DRIVER_NAME = "dev.horizon.android.extra.VULKAN_DRIVER_NAME"
        const val EXTRA_VULKAN_DRIVER_DIR = "dev.horizon.android.extra.VULKAN_DRIVER_DIR"
        const val EXTRA_VULKAN_DRIVER_LIBRARY = "dev.horizon.android.extra.VULKAN_DRIVER_LIBRARY"
        const val EXTRA_VULKAN_DRIVER_TURNIP = "dev.horizon.android.extra.VULKAN_DRIVER_TURNIP"

        const val EXTRA_ACCOUNT_NAME = "dev.horizon.android.extra.ACCOUNT_NAME"
        const val EXTRA_ACCOUNT_UUID = "dev.horizon.android.extra.ACCOUNT_UUID"
        const val EXTRA_ACCOUNT_TOKEN = "dev.horizon.android.extra.ACCOUNT_TOKEN"
        const val EXTRA_ACCOUNT_TYPE = "dev.horizon.android.extra.ACCOUNT_TYPE"
        const val EXTRA_SKIN_PATH = "dev.horizon.android.extra.SKIN_PATH"
        const val EXTRA_CAPE_PATH = "dev.horizon.android.extra.CAPE_PATH"

        private const val ENV_HOME = "HYPER_HORIZON_HOME"
        private const val ENV_ENGINE_DATA_PATH = "HYPER_HORIZON_ENGINE_DATA_PATH"
        private const val ENV_GAME_DIR = "HYPER_HORIZON_GAME_DIR"
        private const val ENV_SESSION = "HYPER_HORIZON_SESSION"
        private const val ENV_QUICK_PLAY_WORLD = "HYPER_HORIZON_QUICK_PLAY_WORLD"
        private const val ENV_QUICK_PLAY_SERVER = "HYPER_HORIZON_QUICK_PLAY_SERVER"
        private const val ENV_AUTOPLAY = "HYPER_HORIZON_AUTOPLAY"
        private const val ENV_HOST_CONTROLS = "HYPER_HORIZON_HOST_CONTROLS"
        private const val ENV_RENDERER = "HYPER_HORIZON_RENDERER"
        private const val ENV_VULKAN_DRIVER = "HYPER_HORIZON_VULKAN_DRIVER"
        private const val ENV_LOCK_DIR = "HYPER_HORIZON_LOCK_DIR"
        private const val ENV_ACCOUNT_NAME = "HYPER_HORIZON_ACCOUNT_NAME"
        private const val ENV_ACCOUNT_UUID = "HYPER_HORIZON_ACCOUNT_UUID"
        private const val ENV_ACCOUNT_TOKEN = "HYPER_HORIZON_ACCOUNT_TOKEN"
        private const val ENV_ACCOUNT_TYPE = "HYPER_HORIZON_ACCOUNT_TYPE"
        private const val ENV_SKIN_PATH = "HYPER_HORIZON_SKIN_PATH"
        private const val ENV_CAPE_PATH = "HYPER_HORIZON_CAPE_PATH"
        private const val ENV_TELEMETRY_URL = "HORIZON_TELEMETRY_URL"
        private const val TAG = "HyperHorizon"

        @JvmField
        var touchCharInput: TouchCharInput? = null

        @JvmStatic
        var isActivityActive: Boolean = false
            private set

        @JvmStatic
        var mImeHeight: Int = 0

        private var weakCursor: java.lang.ref.WeakReference<HorizonCursorView>? = null


        @JvmStatic
        fun toggleMouse(ctx: android.content.Context) {
            val cursorView = weakCursor?.get() ?: return
            val toastString: Int
            when (cursorView.visibility) {
                View.VISIBLE -> {
                    toastString = R.string.control_mouseoff
                    cursorView.visibility = View.GONE
                }
                else -> {
                    toastString = R.string.control_mouseon
                    cursorView.visibility = View.VISIBLE
                }
            }
            if (toastString != 0) {
                Toast.makeText(ctx, toastString, Toast.LENGTH_SHORT).show()
            }
        }

        init {
            if (Architecture.is64BitsDevice()) {
                try {
                    System.loadLibrary("horizon_android")
                } catch (e: Throwable) {
                    Log.e("HorizonActivity", "Failed to load libhorizon_android.so", e)
                }
            } else {
                Log.e(HyperUtils.APP_NAME, "device not supported bruh")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        WindowCompat.enableEdgeToEdge(window)
        savedStateRegistryController.performRestore(savedInstanceState)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        super.onCreate(savedInstanceState)

        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeViewModelStoreOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 35) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        hideSystemUI()
        LauncherPreferences.loadPreferences(this)
        updateWindowSize()

        setupHorizonHandoffEnvironment()

        try {
            val latestLogFile = java.io.File(HyperUtils.DIR_GAME_HOME, "latestlog.txt")
            if (!latestLogFile.exists() && !latestLogFile.createNewFile()) {
                throw java.io.IOException("Failed to create a new log file")
            }
            Logger.begin(latestLogFile.absolutePath)
            Logger.appendToLog("--------- Starting Horizon Activity with Launcher Debug!")
        } catch (e: Exception) {
            Log.e("HorizonActivity", "Failed to initialize logger", e)
        }

        initLayout()
        controlLayout?.post(grabStateRunnable)

        Platform.setPlatformLibrary(HorizonBackend())
        HorizonInput.setKeyRepeat(true)
        Platform.grabStateChanged(false)
        gyroControl = GyroControl(this)
        ContextExecutor.setActivity(this)

        LauncherComposeHelper.setLoadingVisible(false)
    }

    @Keep
    @Suppress("unused")
    fun onGrabStateChanged(grabbing: Boolean) {
        Platform.grabStateChanged(grabbing)
        updateOverlayFocusableState()
    }

    private fun extra(intent: Intent?, key: String): String? {
        if (intent == null) return null
        val value = intent.getStringExtra(key)
        return if (value.isNullOrBlank()) null else value.trim()
    }

    private fun setEnv(key: String, value: String?) {
        try {
            if (value == null) {
                android.system.Os.unsetenv(key)
            } else {
                android.system.Os.setenv(key, value, true)
            }
        } catch (error: Throwable) {
            Log.w("HorizonActivity", "Could not set $key", error)
        }
    }

    private fun prepareVulkanDriver(intent: Intent?): String? {
        val name = extra(intent, EXTRA_VULKAN_DRIVER_NAME)
        val dir = extra(intent, EXTRA_VULKAN_DRIVER_DIR)
        val library = extra(intent, EXTRA_VULKAN_DRIVER_LIBRARY)
        val turnip = intent?.getBooleanExtra(EXTRA_VULKAN_DRIVER_TURNIP, false) ?: false
        val custom = name != null && dir != null && library != null
                && java.io.File(library).isFile && java.io.File(dir).isDirectory
        val libraryName = if (custom) java.io.File(library).name else null
        val supportDir = applicationInfo?.nativeLibraryDir
        setEnv(ENV_VULKAN_DRIVER, if (custom) "custom" else null)
        setEnv("HYPER_USE_SYSTEM_VULKAN", if (custom) "0" else "1")
        setEnv("HYPER_LOAD_CUSTOM_VULKAN", if (custom) "1" else null)
        setEnv("DRIVER_PATH", if (custom) dir else null)
        setEnv("HYPER_CUSTOM_VULKAN_DRIVER_DIR", if (custom) dir else null)
        setEnv("HYPER_CUSTOM_VULKAN_SUPPORT_DIR", if (custom) supportDir else null)
        setEnv("HYPER_CUSTOM_VULKAN_DRIVER", if (custom) library else null)
        setEnv("HYPER_CUSTOM_VULKAN_DRIVER_NAME", libraryName)
        setEnv("HYPER_TURNIP_DRIVER_DIR", if (custom && turnip) dir else null)
        setEnv("HYPER_TURNIP_DRIVER_LIBRARY", if (custom && turnip) library else null)
        setEnv("HYPER_LOAD_TURNIP", if (custom && turnip) "1" else null)
        setEnv("HYPER_USE_CUSTOM_TURNIP", if (custom && turnip) "1" else null)
        setEnv("HYPER_VULKAN_DRIVER_REPORT", if (custom) name else null)

        val cache = cacheDir
        setEnv("TMPDIR", cache?.absolutePath)

        val aliasDir = if (custom && cache != null) java.io.File(cache, "horizon-vulkan-loader") else null
        if (aliasDir != null) {
            aliasDir.mkdirs()
            val stale = java.io.File(aliasDir, "libvulkan.so")
            if (stale.isFile && !stale.delete()) {
                Log.w(TAG, "Could not delete the previous Vulkan loader alias $stale")
            }
        }
        setEnv("HYPER_KOPPER_FORCE_NAMESPACE_VULKAN", if (aliasDir != null) "1" else null)
        setEnv("HYPER_KOPPER_VULKAN_ALIAS_DIR", aliasDir?.absolutePath)
        if (custom) Log.i(TAG, "Vulkan driver for Horizon: $name ($library)")
        return if (custom) name else null
    }

    private fun setupHorizonHandoffEnvironment() {
        val intent = intent
        var home = extra(intent, EXTRA_ENGINE_HOME)
        if (home == null) {
            home = Instances.SHARED_DATA_DIRECTORY.absolutePath
        }
        val homeFile = java.io.File(home)
        homeFile.mkdirs()
        val absHome = homeFile.absoluteFile.absolutePath

        val gameDir = extra(intent, EXTRA_GAME_DIR) ?: HyperUtils.DIR_GAME_HOME
        val gameDirFile = java.io.File(gameDir)
        gameDirFile.mkdirs()
        val absGameDir = gameDirFile.absoluteFile.absolutePath

        try {
            val optionsFile = java.io.File(gameDirFile, "options.txt")
            if (optionsFile.exists()) {
                com.ashmeet.hyperlauncher.utils.MCOptionUtils.load(absGameDir)
                com.ashmeet.hyperlauncher.utils.MCOptionUtils.set("pauseOnLostFocus", "false")
                com.ashmeet.hyperlauncher.utils.MCOptionUtils.save()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update pauseOnLostFocus in options.txt", e)
        }

        val hostControls = intent?.getBooleanExtra(EXTRA_HOST_CONTROLS, true) ?: true
        val sessionFile = extra(intent, EXTRA_SESSION_FILE)
        val quickPlayWorld = extra(intent, EXTRA_QUICK_PLAY_WORLD)
        val quickPlayServer = extra(intent, EXTRA_QUICK_PLAY_SERVER)

        setEnv(ENV_HOME, absHome)
        setEnv(ENV_ENGINE_DATA_PATH, absHome)
        setEnv("HYPER_HORIZON_ENGINE_DATA", absHome)
        setEnv("HOME", absHome)
        setEnv("HORIZON_LAUNCHER_HOME", absHome)
        setEnv("XDG_RUNTIME_DIR", cacheDir?.absolutePath)
        setEnv("TMPDIR", cacheDir?.absolutePath)

        setEnv(ENV_GAME_DIR, absGameDir)
        setEnv(ENV_SESSION, sessionFile)
        setEnv("HORIZON_SESSION_FILE", sessionFile)

        setEnv(ENV_QUICK_PLAY_WORLD, quickPlayWorld)
        setEnv(ENV_QUICK_PLAY_SERVER, quickPlayServer)
        setEnv(ENV_AUTOPLAY, "1")
        setEnv(ENV_HOST_CONTROLS, if (hostControls) "1" else null)

        val accountName = extra(intent, EXTRA_ACCOUNT_NAME) ?: "Player"
        val accountUuid = extra(intent, EXTRA_ACCOUNT_UUID) ?: "00000000-0000-0000-0000-000000000000"
        val accountToken = extra(intent, EXTRA_ACCOUNT_TOKEN) ?: "0"
        val accountType = extra(intent, EXTRA_ACCOUNT_TYPE) ?: "local"

        java.io.File(homeFile, accountUuid).mkdirs()
        java.io.File(homeFile, accountName).mkdirs()
        java.io.File(homeFile, "accounts").mkdirs()
        java.io.File(homeFile, "accounts/$accountUuid").mkdirs()
        java.io.File(homeFile, ".minecraft").mkdirs()
        java.io.File(homeFile, "config").mkdirs()

        java.io.File(gameDirFile, "assets").mkdirs()
        java.io.File(gameDirFile, "resourcepacks").mkdirs()
        java.io.File(gameDirFile, "mods").mkdirs()
        java.io.File(gameDirFile, "saves").mkdirs()

        setEnv(ENV_ACCOUNT_NAME, accountName)
        setEnv("HORIZON_PLAYER_NAME", accountName)
        setEnv(ENV_ACCOUNT_UUID, accountUuid)
        setEnv(ENV_ACCOUNT_TOKEN, accountToken)
        setEnv(ENV_ACCOUNT_TYPE, accountType)
        setEnv(ENV_SKIN_PATH, extra(intent, EXTRA_SKIN_PATH))
        setEnv(ENV_CAPE_PATH, extra(intent, EXTRA_CAPE_PATH))
        setEnv(ENV_TELEMETRY_URL, "off")
        setEnv("HORIZON_NO_HEARTBEAT", "1")

        val lockDir = java.io.File(cacheDir, "horizon-world-locks")
        lockDir.mkdirs()
        setEnv(ENV_LOCK_DIR, lockDir.absolutePath)
        val rawRenderer = extra(intent, EXTRA_RENDERER) ?: LauncherPreferences.PREF_RENDERER
        val lowerRenderer = rawRenderer.lowercase()
        val [horizonRenderer, horizonApi] = when {
            lowerRenderer.contains("vulkan") || lowerRenderer.contains("zink") -> {
                if (lowerRenderer.contains("batching")) {
                    Pair("vulkan_batching", "vulkan")
                } else {
                    Pair("vulkan", "vulkan")
                }
            }
            lowerRenderer.contains("gl") || lowerRenderer.contains("gles") || lowerRenderer.contains("mesa") -> {
                Pair("opengl", "opengl")
            }
            else -> {
                Pair("vulkan", "vulkan")
            }
        }
        setEnv(ENV_RENDERER, horizonRenderer)
        setEnv("HYPER_HORIZON_GRAPHICS_API", horizonApi)
        setEnv("HORIZON_RENDERER", horizonRenderer)
        setEnv("HORIZON_GRAPHICS_API", horizonApi)
        prepareVulkanDriver(intent)
    }

    @Keep
    fun quit() {
        Log.i("HorizonActivity", "Horizon native loop finished; removing task")
        try {
            finishAndRemoveTask()
        } catch (_: Throwable) {
            finish()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    protected fun initLayout() {

        controlLayout = ControlLayout(this).apply {
            id = R.id.main_control_layout
            clipChildren = false
            clipToPadding = false
            setMenuListener(this@HorizonActivity)
        }

        loggerView = LoggerView(this).apply {
            id = R.id.mainLoggerView
            visibility = View.GONE
        }

        touchCharInput = TouchCharInput(this).apply {
            id = R.id.mainTouchCharInput
            isHorizonMode = true
            layoutParams = FrameLayout.LayoutParams(
                HyperUtils.dpToPx(1f).toInt(),
                HyperUtils.dpToPx(1f).toInt()
            )
            var opts = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
            opts = opts or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            imeOptions = opts
            inputType = InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                    InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE or
                    InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        }
        GameActivity.touchCharInput = touchCharInput
        HorizonActivity.touchCharInput = touchCharInput

        hotbarView = HotbarView(this).apply {
            id = R.id.hotbar_view
            layoutParams = FrameLayout.LayoutParams(0, 0)
        }

        val scale4x = LauncherPreferences.PREF_MOUSESCALE * 4f
        val cursorView = HorizonCursorView(this).apply {
            id = R.id.main_cursorview
            visibility = if (LauncherPreferences.PREF_VIRTUAL_MOUSE_START) View.VISIBLE else View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = false
            translationZ = HyperUtils.dpToPx(1f)
            setCursorScale(scale4x)
        }
        HorizonInput.setMouseScale(scale4x)
        HorizonInput.setMenuMouseScale(scale4x)

        // ControlLayout keeps the first finger for itself unless a child takes it.
        // A view that owns the touch never splits later fingers out to the buttons.
        val touchCatcher = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, _ -> !isInEditor && touchCharInput?.isEnabled != true }
        }

        controlLayout?.addView(touchCatcher)
        controlLayout?.addView(touchCharInput)
        controlLayout?.addView(hotbarView)
        controlLayout?.addView(cursorView)
        Platform.setCursorImplementor(cursorView)
        weakCursor = java.lang.ref.WeakReference(cursorView)

        mainComposeView = ComposeView(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        mainComposeView?.let { view ->
            LauncherComposeHelper.ensureViewTreeOwners(view)
            view.setViewTreeLifecycleOwner(this)
            view.setViewTreeViewModelStoreOwner(this)
            view.setViewTreeSavedStateRegistryOwner(this)
        }

        val overlay = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                this@HorizonActivity.dispatchTouchEvent(ev)
                return super.dispatchTouchEvent(ev)
            }

            override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
                this@HorizonActivity.dispatchGenericMotionEvent(ev)
                return super.dispatchGenericMotionEvent(ev)
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                return this@HorizonActivity.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
            }
        }.apply {
            clipChildren = false
            clipToPadding = false
            isFocusable = true
            isFocusableInTouchMode = true
            addView(
                mainComposeView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        LauncherComposeHelper.ensureViewTreeOwners(overlay)
        overlay.setViewTreeLifecycleOwner(this)
        overlay.setViewTreeViewModelStoreOwner(this)
        overlay.setViewTreeSavedStateRegistryOwner(this)
        overlayView = overlay

        window.decorView.post {
            if (!isFinishing && !isDestroyed && overlayView?.parent == null) {
                val params = WindowManager.LayoutParams().apply {
                    type = WindowManager.LayoutParams.TYPE_APPLICATION_PANEL
                    token = window.decorView.windowToken
                    format = PixelFormat.TRANSLUCENT
                    flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                    width = WindowManager.LayoutParams.MATCH_PARENT
                    height = WindowManager.LayoutParams.MATCH_PARENT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 35) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            @Suppress("DEPRECATION")
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }
                }
                try {
                    windowManager.addView(overlayView, params)
                } catch (e: Throwable) {
                    Log.e("HorizonActivity", "Failed to add mainComposeView overlay", e)
                }
            }
        }

        LauncherComposeHelper.setBaseMainContent(
            mainComposeView!!,
            isInEditor,
            controlLayout!!,
            loggerView!!,
            null,
            true,
            { updateOverlayFocusableState() },
            { controller -> drawerController = controller },
            { action -> onAction(action) }
        )

        controlLayout?.setOnControlEditListener(object : ControlLayout.OnControlEditListener {
            override fun onEditControl(button: ControlInterface) {
                if (editControlSideDialog == null) {
                    editControlSideDialog = EditControlSideDialog()
                }
                editControlSideDialog?.setCurrentlyEditedButton(button)
                button.controlView?.let { ctrlView ->
                    SideDialogUtils.show(
                        editControlSideDialog!!,
                        ctrlView.x + ctrlView.width / 2f < (controlLayout?.width ?: 0) / 2f
                    )
                    updateOverlayFocusableState()
                }
            }

            override fun onDisappearLayer(): Boolean {
                val result = editControlSideDialog?.disappearLayer() ?: true
                updateOverlayFocusableState()
                return result
            }
        })

        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            if (!insets.isVisible(WindowInsetsCompat.Type.ime())) {
                GameActivity.mImeHeight = 0
                mImeHeight = 0
                HorizonInput.setImeViewportBottomInset(0)
                if (touchCharInput?.isEnabled == true) {
                    touchCharInput?.disable()
                }
            } else {
                val imeHeight = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                GameActivity.mImeHeight = imeHeight
                mImeHeight = imeHeight
                HorizonInput.setImeViewportBottomInset(imeHeight)
            }
            insets
        }

        controlLayout?.post {
            HyperUtils.getDisplayMetrics(this)
            loadControls()
        }
    }

    private fun loadControls() {
        try {
            val ctrlPath = instance?.launchControls ?: HyperUtils.CTRLDEF_FILE
            controlLayout?.loadLayout(ctrlPath)
        } catch (_: Exception) {
            try {
                controlLayout?.loadLayout(HyperUtils.CTRLDEF_FILE)
            } catch (ioException: Exception) {
                Log.e("HorizonActivity", "Failed to load default controls", ioException)
            }
        }
        controlLayout?.toggleControlVisible()
    }

    private fun updateWindowSize() {
        val dm = resources.displayMetrics
        CallbackBridge.windowWidth = dm.widthPixels
        CallbackBridge.windowHeight = dm.heightPixels
        CallbackBridge.windowRate = dm.widthPixels.toFloat() / dm.heightPixels
    }

    private fun updateOverlayFocusableState(forceFocusable: Boolean? = null) {
        val overlay = overlayView ?: return
        val params = overlay.layoutParams as? WindowManager.LayoutParams ?: return
        val isDrawerOpen = drawerController?.isOpen() == true
        val isDialogActive = SideDialogUtils.activeDialog?.isDisplaying == true
        val isLoggerVisible = loggerView?.visibility == View.VISIBLE
        val isKeyboardActive = touchCharInput?.isEnabled == true
        val isFocusableNeeded = forceFocusable ?: (isDrawerOpen || isDialogActive || isLoggerVisible || isInEditor || isKeyboardActive)

        val newFlags = if (isFocusableNeeded) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }

        if (params.flags != newFlags) {
            params.flags = newFlags
            try {
                windowManager.updateViewLayout(overlay, params)
            } catch (e: Throwable) {
                Log.e("HorizonActivity", "Failed to update overlay view layout params", e)
            }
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
                                disappear(true)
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
            LauncherComposeHelper.setControlsEditorContent(
                view,
                controlLayout!!
            ) { action ->
                onAction(action)
            }
        }
        controlLayout?.setModifiable(true)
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
        if (quickSettingSideDialog == null) {
            quickSettingSideDialog = object : QuickSettingSideDialog() {
                override fun onResolutionChanged() {
                    updateWindowSize()
                    hotbarView?.onResolutionChanged()
                }

                override fun onGyroStateChanged() {
                    gyroControl?.updateOrientation()
                    if (PREF_ENABLE_GYRO) {
                        gyroControl?.enable()
                    } else {
                        gyroControl?.disable()
                    }
                }

                override fun onButtonTransparencyChanged() {
                    controlLayout?.updateButtonOpacity()
                }

                override fun onShowFpsChanged() {}

                override fun onForceClose() {
                    forceCloseApp()
                }

                override fun onViewOutput() {
                    openLogOutput()
                }

                override fun onCustomKey() {
                    dialogSendCustomKey()
                }
            }
        }
        SideDialogUtils.show(quickSettingSideDialog!!, true)
        updateOverlayFocusableState()
    }

    override fun onClickedMenu() {
        drawerController?.open()
        updateOverlayFocusableState(true)
    }

    override fun exitEditor() {
        try {
            controlLayout?.loadLayout(null as CustomControls?)
            controlLayout?.setModifiable(false)
            System.gc()
            val ctrlPath = instance?.launchControls ?: HyperUtils.CTRLDEF_FILE
            controlLayout?.loadLayout(ctrlPath)
        } catch (e: Exception) {
            Log.e("HorizonActivity", "exit failed", e)
        }

        isInEditor = false
        mainComposeView?.let { view ->
            LauncherComposeHelper.setBaseMainContent(
                view,
                isInEditor,
                controlLayout!!,
                loggerView!!,
                null,
                true,
                { updateOverlayFocusableState() },
                { controller -> drawerController = controller },
                { action -> onAction(action) }
            )
        }
        updateOverlayFocusableState()
    }

    override fun onStart() {
        super.onStart()
        isActivityActive = true
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        Platform.PLATFORM.setVisible(true)
        SurfaceRecorderHook.setRecorderSurfaceListener(recorderSurfaceListener)
    }

    override fun onResume() {
        super.onResume()
        isActivityActive = true
        LauncherPreferences.loadPreferences(this)
        val scale4x = LauncherPreferences.PREF_MOUSESCALE * 4f
        weakCursor?.get()?.setCursorScale(scale4x)
        HorizonInput.setMouseScale(scale4x)
        HorizonInput.setMenuMouseScale(scale4x)
        ContextExecutor.setActivity(this)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        if (PREF_ENABLE_GYRO) gyroControl?.enable()
        Platform.PLATFORM.setHovered(true)
        Platform.setPlatformLibrary(HorizonBackend())
        hideSystemUI()
    }

    override fun onPause() {
        isActivityActive = false
        ContextExecutor.clearActivity()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        gyroControl?.disable()
        if (Platform.isGrabbing()) {
            CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_ESCAPE)
        }
        quickSettingSideDialog?.cancel()
        Platform.PLATFORM.setHovered(false)
        super.onPause()
    }

    override fun onStop() {
        SurfaceRecorderHook.setRecorderSurfaceListener(null)
        stopRecorderCaptureLoop()
        Platform.PLATFORM.setVisible(false)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onStop()
    }

    override fun onDestroy() {
        controlLayout?.removeCallbacks(grabStateRunnable)
        isActivityActive = false
        if (overlayView?.parent != null) {
            try {
                windowManager.removeViewImmediate(overlayView)
            } catch (e: Throwable) {
                Log.e("HorizonActivity", "Failed to remove View overlay", e)
            }
        }
        Platform.PLATFORM.setVisible(false)
        ContextExecutor.clearActivity()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        savedStateRegistryController.performSave(outState)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        gyroControl?.updateOrientation()
        controlLayout?.requestLayout()
        controlLayout?.post {
            controlLayout?.refreshControlButtonPositions()
        }
    }

    private fun isTouchOnControlButton(x: Float, y: Float): Boolean {
        val layout = controlLayout
        if (layout != null && layout.isVisible) {
            val buttons = layout.buttonChildren
            if (buttons != null) {
                for (button in buttons) {
                    val ctrlView = button.controlView ?: continue
                    if (ctrlView.isVisible) {
                        val location = IntArray(2)
                        ctrlView.getLocationOnScreen(location)
                        val left = location[0]
                        val top = location[1]
                        val right = left + ctrlView.width
                        val bottom = top + ctrlView.height
                        if (x >= left.toFloat() && x <= right.toFloat() && y >= top.toFloat() && y <= bottom.toFloat()) {
                            return true
                        }
                    }
                }
            }
        }
        return isTouchOnDrawerPullButton(overlayView, x, y)
    }

    private fun isTouchOnDrawerPullButton(view: View?, x: Float, y: Float): Boolean {
        if (view == null || !view.isVisible) return false
        if (view is DrawerPullButton) {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            val left = location[0]
            val top = location[1]
            val right = left + view.width
            val bottom = top + view.height
            if (x >= left.toFloat() && x <= right.toFloat() && y >= top.toFloat() && y <= bottom.toFloat()) {
                return true
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (isTouchOnDrawerPullButton(view.getChildAt(i), x, y)) {
                    return true
                }
            }
        }
        return false
    }

    @Suppress("unused")
    fun notifyKeyboardState(active: Boolean) {
        updateOverlayFocusableState(if (active) true else null)
    }

    private fun releaseCursorFinger(click: Boolean) {
        if (cursorTouchPointerId == MotionEvent.INVALID_POINTER_ID) return
        cursorTouchPointerId = MotionEvent.INVALID_POINTER_ID
        try {
            if (weakCursor?.get()?.visibility == View.VISIBLE) {
                HorizonInput.cursor(Platform.cursorX.toFloat(), Platform.cursorY.toFloat())
                if (click && !isDraggingMouse) CallbackBridge.performClick(MotionEvent.BUTTON_PRIMARY)
            } else {
                CallbackBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, false)
            }
        } catch (e: Throwable) {
            Log.e(HyperUtils.APP_NAME, "Failed to release touch input", e)
        }
        isDraggingMouse = false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val isGrabbing = Platform.isGrabbing() || HorizonInput.isGrabbed
        val cursorFingerLifted = ev.actionMasked == MotionEvent.ACTION_CANCEL ||
                ((ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_POINTER_UP) &&
                        ev.getPointerId(ev.actionIndex) == cursorTouchPointerId)
        if (cursorFingerLifted) {
            releaseCursorFinger(click = !isGrabbing && ev.actionMasked != MotionEvent.ACTION_CANCEL)
        }
        if (touchCharInput?.isEnabled == true) {
            return super.dispatchTouchEvent(ev)
        }
        if (!isInEditor && SideDialogUtils.activeDialog?.isDisplaying != true && drawerController?.isOpen() != true) {
            CallbackBridge.setModifiers(KeyEvent.KEYCODE_UNKNOWN, false)
            val action = ev.actionMasked
            val pointerCount = ev.pointerCount
            val mouseSpeed = LauncherPreferences.PREF_MOUSESPEED.let { if (it <= 0) 1f else it }

            if (isGrabbing) {
                when (action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                        val index = ev.actionIndex
                        val pointerId = ev.getPointerId(index)
                        val x = ev.getX(index)
                        val y = ev.getY(index)
                        if (!isTouchOnControlButton(x, y)) {
                            activeCameraPointerIds.add(pointerId)
                            lastCameraTouchMap[pointerId] = Pair(x, y)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        for (i in 0 until pointerCount) {
                            val pointerId = ev.getPointerId(i)
                            if (activeCameraPointerIds.contains(pointerId)) {
                                val x = ev.getX(i)
                                val y = ev.getY(i)
                                val lastPos = lastCameraTouchMap[pointerId]
                                if (lastPos != null) {
                                    val dx = (x - lastPos.first) * mouseSpeed
                                    val dy = (y - lastPos.second) * mouseSpeed
                                    if (dx != 0f || dy != 0f) {
                                        HorizonInput.mouseMotion(dx, dy)
                                    }
                                }
                                lastCameraTouchMap[pointerId] = Pair(x, y)
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                        val index = ev.actionIndex
                        val pointerId = ev.getPointerId(index)
                        activeCameraPointerIds.remove(pointerId)
                        lastCameraTouchMap.remove(pointerId)
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        activeCameraPointerIds.clear()
                        lastCameraTouchMap.clear()
                    }
                }
            } else {
                lastCameraTouchMap.clear()
                val index = ev.actionIndex
                val isMouseOn = weakCursor?.get()?.visibility == View.VISIBLE
                try {
                    when (action) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                            if (action == MotionEvent.ACTION_DOWN) {
                                activeCameraPointerIds.clear()
                                cursorTouchPointerId = MotionEvent.INVALID_POINTER_ID
                            }
                            val x = ev.getX(index)
                            val y = ev.getY(index)
                            // Decide ownership once. A finger that starts on a button never moves the cursor.
                            if (!isTouchOnControlButton(x, y)) {
                                activeCameraPointerIds.add(ev.getPointerId(index))
                                if (cursorTouchPointerId == MotionEvent.INVALID_POINTER_ID) {
                                    cursorTouchPointerId = ev.getPointerId(index)
                                    lastCursorX = x
                                    lastCursorY = y
                                    isDraggingMouse = false
                                    if (isMouseOn) {
                                        HorizonInput.cursor(Platform.cursorX.toFloat(), Platform.cursorY.toFloat())
                                    } else {
                                        HorizonInput.cursor(x, y)
                                        CallbackBridge.sendMouseButton(MotionEvent.BUTTON_PRIMARY, true)
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val cursorIndex = ev.findPointerIndex(cursorTouchPointerId)
                            if (cursorIndex >= 0) {
                                val x = ev.getX(cursorIndex)
                                val y = ev.getY(cursorIndex)
                                if (isMouseOn) {
                                    val dx = (x - lastCursorX) * mouseSpeed
                                    val dy = (y - lastCursorY) * mouseSpeed
                                    if (kotlin.math.abs(dx) > 0.5f || kotlin.math.abs(dy) > 0.5f) {
                                        isDraggingMouse = true
                                    }
                                    val newX = (Platform.cursorX + dx).coerceIn(0.0, GameView.getWindowWidth().toDouble())
                                    val newY = (Platform.cursorY + dy).coerceIn(0.0, GameView.getWindowHeight().toDouble())
                                    Platform.setCursorPosition(newX, newY)
                                    Platform.sendCursorPosition()
                                    HorizonInput.cursor(newX.toFloat(), newY.toFloat())
                                } else {
                                    HorizonInput.cursor(x, y)
                                }
                                lastCursorX = x
                                lastCursorY = y
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                            activeCameraPointerIds.remove(ev.getPointerId(index))
                        }
                        MotionEvent.ACTION_CANCEL -> activeCameraPointerIds.clear()
                    }
                } catch (e: Throwable) {
                    Log.e(HyperUtils.APP_NAME, "Failed to send touch input", e)
                }
            }
        } else {
            releaseCursorFinger(click = false)
            activeCameraPointerIds.clear()
            lastCameraTouchMap.clear()
        }
        val superResult = super.dispatchTouchEvent(ev)
        return activeCameraPointerIds.isNotEmpty() || superResult
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        CallbackBridge.setModifiers(event)
        if (isInEditor) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    controlLayout?.askToExit(this)
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK && touchCharInput?.isEnabled == true) {
            if (event.action == KeyEvent.ACTION_UP) {
                touchCharInput?.disable()
            }
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK && touchCharInput?.isEnabled == false) {
            if (event.action == KeyEvent.ACTION_UP) {
                CallbackBridge.sendKeyPress(KeyEvent.KEYCODE_ESCAPE)
            }
            return true
        }
        if ((event.flags and KeyEvent.FLAG_SOFT_KEYBOARD) == KeyEvent.FLAG_SOFT_KEYBOARD) {
            if (event.keyCode == KeyEvent.KEYCODE_ENTER) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    touchCharInput?.let { input ->
                        val text = input.text
                        if (text != null && !text.endsWith("\n")) {
                            input.append("\n")
                        }
                    }
                }
                return true
            }
            touchCharInput?.dispatchKeyEvent(event)
            return true
        }
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val glfwKey = HorizonBackend.toGlfwKeycode(event.keyCode)
        HorizonInput.key(glfwKey, isDown)
        Platform.PLATFORM.sendKeyEvent(event.keyCode, isDown, CallbackBridge.getCurrentMods())
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTrackballEvent(ev: MotionEvent): Boolean {
        return super.dispatchTrackballEvent(ev)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        try {
            nativeDocumentResult(requestCode, resultCode, data?.dataString)
        } catch (e: Throwable) {
            Log.e("HorizonActivity", "nativeDocumentResult failed", e)
        }
    }

    @Keep
    @Suppress("unused")
    fun onCapturedPointerEvent(event: MotionEvent): Boolean {
        val dx = event.x
        val dy = event.y
        HorizonInput.mouseMotion(dx, dy)
        weakCursor?.get()?.onCursorPosition()
        return true
    }

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        super.onPointerCaptureChanged(hasCapture)
        Platform.grabStateChanged(hasCapture)
        updateOverlayFocusableState()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and android.view.InputDevice.SOURCE_CLASS_POINTER) != 0) {
            when (event.actionMasked) {
                MotionEvent.ACTION_SCROLL -> {
                    val scrollX = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
                    val scrollY = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    HorizonInput.scroll(scrollX, scrollY)
                    return true
                }
                MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> {
                    val x = event.x
                    val y = event.y
                    Platform.setCursorPosition(x.toDouble(), y.toDouble())
                    HorizonInput.cursor(x, y)
                    weakCursor?.get()?.onCursorPosition()
                    return true
                }
                MotionEvent.ACTION_BUTTON_PRESS -> {
                    val btn = when (event.actionButton) {
                        MotionEvent.BUTTON_SECONDARY -> MotionEvent.BUTTON_SECONDARY
                        MotionEvent.BUTTON_TERTIARY, 4 -> MotionEvent.BUTTON_TERTIARY
                        else -> MotionEvent.BUTTON_PRIMARY
                    }
                    CallbackBridge.sendMouseButton(btn, true)
                    return true
                }
                MotionEvent.ACTION_BUTTON_RELEASE -> {
                    val btn = when (event.actionButton) {
                        MotionEvent.BUTTON_SECONDARY -> MotionEvent.BUTTON_SECONDARY
                        MotionEvent.BUTTON_TERTIARY, 4 -> MotionEvent.BUTTON_TERTIARY
                        else -> MotionEvent.BUTTON_PRIMARY
                    }
                    CallbackBridge.sendMouseButton(btn, false)
                    return true
                }
            }
        }
        return super.onGenericMotionEvent(event)
    }

    private fun hideSystemUI() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } catch (e: Throwable) {
            Log.e("HorizonActivity", "Failed to hide system UI", e)
            HyperUtils.setInsetsMode(this, noSystemBars = true, ignoreNotch = LauncherPreferences.PREF_IGNORE_NOTCH)
        }
    }

    @Suppress("KotlinJniMissingFunction")
    @Keep
    external fun nativeDocumentResult(requestCode: Int, resultCode: Int, data: String?)
}