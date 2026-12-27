package com.ashmeet.hyperbackend.game.platform;


import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;
import android.view.InputDevice;
import android.view.Surface;
import android.view.View;

import com.ashmeet.hyperlauncher.awt.AWTBridge;
import com.ashmeet.hyperbackend.game.GameView;
import com.ashmeet.hyperbackend.game.GameActivity;
import com.ashmeet.hyperlauncher.utils.HyperUtils;
import com.ashmeet.hyperbackend.customcontrols.gamepad.DefaultDataProvider;
import com.ashmeet.hyperbackend.customcontrols.gamepad.Gamepad;
import com.ashmeet.hyperbackend.game.platform.backend.AWTBackend;
import com.ashmeet.hyperbackend.game.platform.backend.DummyBackend;
import com.ashmeet.hyperlauncher.context.ContextExecutor;
import com.ashmeet.hyperbackend.game.platform.backend.GLFWBackend;
import com.ashmeet.hyperbackend.game.platform.backend.PlatformBackend;
import com.ashmeet.hyperbackend.game.platform.backend.SDLBackend;
import com.ashmeet.hyperbackend.game.platform.clipboard.AndroidClipboard;
import com.ashmeet.hyperbackend.game.platform.cursor.PlatformCursor;
import com.ashmeet.hyperbackend.game.platform.cursor.PlatformCursorImplementor;
import com.ashmeet.hyperbackend.game.platform.input.PlatformGamepad;
import com.ashmeet.hyperbackend.game.platform.input.PlatformGrabListener;
import com.ashmeet.hyperbackend.game.platform.input.gamepad.GLFWGamepad;
import com.ashmeet.hyperbackend.game.platform.input.gamepad.GenericGamepad;
import com.ashmeet.hyperbackend.game.platform.input.gamepad.SDLGamepad;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import fr.spse.gamepad_remapper.RemapperManager;
import fr.spse.gamepad_remapper.RemapperView;
import git.artdeell.dnbootstrap.glfw.GLFW;
import git.mojo.sdl.SDLActivity;
import git.mojo.sdl.SDLControllerManager;


public class Platform {

    public static PlatformBackend PLATFORM = new DummyBackend();
    public static double cursorX;
    private static double savedCursorX = -1, savedCursorY = -1;

    public static double cursorY;
    private static final List<PlatformGrabListener> grabListeners = new ArrayList<>();
    private static PlatformCursorImplementor mCursorImplementor = null;
    private static boolean isGrabbing = false;
    private static Surface mPendingSurface;
    private static PlatformGamepad mPlatformGamepad = null;
    private static PlatformCursor mPlatformCursor = null;
    private static AndroidClipboard mClipboard;
    private static WeakReference<GameView> mHostView;
    private static RemapperManager mInputManager;

    public static GameView getHostView() {
        return mHostView != null ? mHostView.get() : null;
    }


    public static void initialize(Activity activity, GameView view) {
        Platform.mHostView = new WeakReference<>(view);
        Platform.mInputManager = createRemapperManager(view);
        mClipboard = new AndroidClipboard(activity.getApplicationContext());
        GLFW.setInitCallback(() -> onInit(new GLFWBackend()));
        SDLActivity.setInitCallback(() -> onInit(new SDLBackend()));
        AWTBridge.setEnableCallback(() -> onInit(new AWTBackend()));
        SDLActivity.setClipboard(mClipboard);
        GLFW.setClipboardImpl(mClipboard);



        SDLControllerManager.setEnabledCallback(() -> setPlatformGamepad(new SDLGamepad()));

        GLFW.setGamepadEnableHandler(() -> setPlatformGamepad(new GLFWGamepad(view.getContext(), mInputManager)));
        SDLBackend.initialize(activity);
    }

    public static void initializeMinimal(Context appContext) {
        Platform.mHostView = null;
        Platform.mInputManager = null;
        mClipboard = new AndroidClipboard(appContext);

    }

    private static void onInit(PlatformBackend impl) {

        Platform.setPlatformLibrary(impl);
        Log.i("Platform", "Init backend : " + impl.backendName());
        ContextExecutor.executeActivity(activity -> ((GameActivity) activity).hideLoadingScreen());
        resetCursorPosition();
    }


    public static boolean isGrabbing() {
        return isGrabbing;
    }

    public static void sendCursorPosition() {
        if (mCursorImplementor != null) mCursorImplementor.onCursorPosition();
        if (!isGrabbing) {
            clampCursorPosition();
            // Only your input comes through here, not the game's centring
            savedCursorX = cursorX;
            savedCursorY = cursorY;
        }
        PLATFORM.sendMousePosition();
    }

    public static void setCursorPosition(double x, double y) {
        cursorX = x;
        cursorY = y;
        clampCursorPosition();
        if (mCursorImplementor != null) mCursorImplementor.onCursorPosition();
    }

    public static void grabStateChanged(boolean grabbing) {
        boolean wasGrabbing = isGrabbing;
        isGrabbing = grabbing;
        com.ashmeet.hyperbackend.CallbackBridge.resetMouseButtons();

        HyperUtils.runOnUiThread(() -> {
            if (mCursorImplementor != null) mCursorImplementor.onGrabState(grabbing);
            for (PlatformGrabListener listener : grabListeners) {
                listener.onGrabState(grabbing);
            }
            if (wasGrabbing && !grabbing && savedCursorX >= 0) {
                cursorX = savedCursorX;
                cursorY = savedCursorY;
                sendCursorPosition();
            }
        });
    }


    public static PlatformGamepad getPlatformGamepad() {
        return mPlatformGamepad;
    }


    public static PlatformCursor getCursor() {
        return mPlatformCursor;
    }


    public static void setCursor(Bitmap bitmap, int xhot, int yhot) {
        mPlatformCursor = bitmap == null ? null : new PlatformCursor(bitmap, xhot, yhot);
        if (mCursorImplementor != null) {
            mCursorImplementor.onCursorChanged();
        }
    }


    public static PlatformCursorImplementor getCursorImplementor() {
        return mCursorImplementor;
    }


    public static void setCursorImplementor(PlatformCursorImplementor implementor) {
        mCursorImplementor = implementor;
    }

    private static void setPlatformGamepad(PlatformGamepad gamepad){
        if(mPlatformGamepad != null)
            mPlatformGamepad.onDestroy();
        mPlatformGamepad = gamepad;
    }


    public static void createGenericGamepad(InputDevice device, View touchpadView){
        GameView hostView = getHostView();
        if(hostView == null || mInputManager == null) return;
        Gamepad gamepad = new Gamepad(device, DefaultDataProvider.INSTANCE, touchpadView);
        setPlatformGamepad(new GenericGamepad(hostView.getContext(), mInputManager, gamepad));
    }


    public static void clampCursorPosition() {
        cursorX = Math.clamp(cursorX, 0, GameView.getWindowWidth());
        cursorY = Math.clamp(cursorY, 0f, GameView.getWindowHeight());
    }


    public static void resetCursorPosition() {
        int width = GameView.getWindowWidth();
        int height = GameView.getWindowHeight();
        if (width <= 0 || height <= 0) {
            GameView hostView = getHostView();
            if (hostView != null && hostView.getContext() instanceof Activity) {
                android.util.DisplayMetrics dm = HyperUtils.getDisplayMetrics((Activity) hostView.getContext());
                if (width <= 0) width = dm.widthPixels;
                if (height <= 0) height = dm.heightPixels;
            }
        }
        if (width <= 0) width = 1920;
        if (height <= 0) height = 1080;
        cursorX = (double) width / 2;
        cursorY = (double) height / 2;
        HyperUtils.runOnUiThread(Platform::sendCursorPosition);
    }


    public static void addGrabListener(PlatformGrabListener pgl) {
        grabListeners.add(pgl);
    }


    public static void updateSurface(Surface surface) {
        mPendingSurface = surface;
        PLATFORM.surfaceCreated(surface);
    }


    public static void setPlatformLibrary(PlatformBackend backend) {
        if(PLATFORM != null) PLATFORM.surfaceDestroyed();
        PLATFORM = backend;

        if (mPendingSurface != null)
            PLATFORM.surfaceCreated(mPendingSurface);
    }


    public static AndroidClipboard getClipboard() {
        return mClipboard;
    }

    private static RemapperManager createRemapperManager(View view){
        return new RemapperManager(view.getContext(), new RemapperView.Builder(null)
                .remapA(true)
                .remapB(true)
                .remapX(true)
                .remapY(true)
                .remapLeftJoystick(true)
                .remapRightJoystick(true)
                .remapStart(true)
                .remapSelect(true)
                .remapLeftShoulder(true)
                .remapRightShoulder(true)
                .remapLeftTrigger(true)
                .remapRightTrigger(true)
                .remapDpad(true));
    }
}