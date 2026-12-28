package com.ashmeet.hyperbackend;

import static com.ashmeet.hyperbackend.game.platform.Platform.PLATFORM;

import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import androidx.annotation.Keep;

import com.ashmeet.hyperlauncher.utils.NativeLibraryLoader;
import com.ashmeet.hyperlauncher.utils.HyperUtils;

import com.ashmeet.hyperlauncher.context.ContextExecutor;
import com.ashmeet.hyperbackend.game.platform.Platform;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class CallbackBridge {
    private static Handler sMainHandler;

    private static synchronized Handler getMainHandler() {
        if (sMainHandler == null) {
            sMainHandler = new Handler(Looper.getMainLooper());
        }
        return sMainHandler;
    }

    public static volatile int windowWidth, windowHeight;
    public static volatile float windowRate;
    public volatile static boolean holdingAlt, holdingCapslock, holdingCtrl,
            holdingNumlock, holdingShift;

    private static final Set<Integer> sPressedMouseButtons = Collections.synchronizedSet(new HashSet<>());
    private static final Map<Integer, Runnable> sPendingClicks = new HashMap<>();
    private static final Set<Integer> sHeldModifierKeys = Collections.synchronizedSet(new HashSet<>());

    public static void performClick(int button) {
        synchronized (sPendingClicks) {
            double x = Platform.cursorX, y = Platform.cursorY;
            Runnable pending = sPendingClicks.get(button);
            if (pending != null) {
                // Finish the previous click now so this one is not dropped
                getMainHandler().removeCallbacks(pending);
                pending.run();
                Platform.cursorX = x;
                Platform.cursorY = y;
            } else if (sPressedMouseButtons.contains(button)) {
                // Someone is holding the button, so do not release it for them
                return;
            }

            sendMouseButton(button, true);
            Runnable release = new Runnable() {
                @Override
                public void run() {
                    synchronized (sPendingClicks) {
                        if (sPendingClicks.get(button) != this) return;
                        sPendingClicks.remove(button);
                        Platform.cursorX = x;
                        Platform.cursorY = y;
                        sendMouseButton(button, false);
                    }
                }
            };
            sPendingClicks.put(button, release);
            getMainHandler().postDelayed(release, 33);
        }
    }


    public static void sendKeyPress(int keyCode) {
        PLATFORM.sendKeyEvent(keyCode, true, getCurrentMods());
        PLATFORM.sendKeyEvent(keyCode, false, getCurrentMods());
    }

    public static void sendMouseButton(int button, boolean status) {
        if (status) {
            if (!sPressedMouseButtons.add(button)) {
                return;
            }
        } else {
            if (!sPressedMouseButtons.remove(button)) {
                return;
            }
        }
        CallbackBridge.sendMouseKeycode(button, CallbackBridge.getCurrentMods(), status);
    }

    public static void resetMouseButtons() {
        Set<Integer> buttonsToReset;
        synchronized (sPressedMouseButtons) {
            buttonsToReset = new HashSet<>(sPressedMouseButtons);
            sPressedMouseButtons.clear();
        }
        if (!buttonsToReset.isEmpty()) {
            int mods = getCurrentMods();
            for (Integer button : buttonsToReset) {
                CallbackBridge.sendMouseKeycode(button, mods, false);
            }
        }
    }

    public static void sendMouseKeycode(int button, int modifiers, boolean isDown) {
        PLATFORM.sendMouseEvent(button, isDown ? 1 : 0, modifiers);
    }

    public static void sendScroll(double xoffset, double yoffset) {
        PLATFORM.sendScrollEvent(xoffset, yoffset);
    }

    public static int getCurrentMods() {
        int currMods = 0;
        if (holdingAlt) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_ALT;
        } if (holdingCapslock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CAPS_LOCK;
        } if (holdingCtrl) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CONTROL;
        } if (holdingNumlock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_NUM_LOCK;
        } if (holdingShift) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_SHIFT;
        }
        return currMods;
    }

    public static void setModifiers(KeyEvent keyEvent) {
        CallbackBridge.holdingAlt = keyEvent.isAltPressed();
        CallbackBridge.holdingCapslock = keyEvent.isCapsLockOn();
        CallbackBridge.holdingCtrl = keyEvent.isCtrlPressed();
        CallbackBridge.holdingNumlock = keyEvent.isNumLockOn();
        CallbackBridge.holdingShift = keyEvent.isShiftPressed();
    }

    public static synchronized void setModifiers(int keyCode, boolean isDown){
        // add() is true only on the first down event, so key repeat cannot re-toggle a lock
        boolean firstPress = false;
        if (isDown) {
            firstPress = sHeldModifierKeys.add(keyCode);
        } else {
            sHeldModifierKeys.remove(keyCode);
        }

        switch (keyCode){
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                holdingShift = isEitherHeld(KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT);
                return;

            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT:
                holdingCtrl = isEitherHeld(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT);
                return;

            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
                holdingAlt = isEitherHeld(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT);
                return;

            case KeyEvent.KEYCODE_CAPS_LOCK:
                if (firstPress) holdingCapslock = !holdingCapslock;
                return;

            case KeyEvent.KEYCODE_NUM_LOCK:
                if (firstPress) holdingNumlock = !holdingNumlock;
        }
    }

    private static boolean isEitherHeld(int left, int right) {
        return sHeldModifierKeys.contains(left) || sHeldModifierKeys.contains(right);
    }

    @Keep
    public static void openLink(String link) {
        ContextExecutor.executeActivity(ctx->{
            try {
                if (link.startsWith("file:")) {
                    int truncLength = 5;
                    if(link.startsWith("file://")) truncLength = 7;
                    String path = link.substring(truncLength);
                    HyperUtils.openPath(ctx, new File(path), false);
                } else {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(Uri.parse(link), "*/*");
                    ctx.startActivity(intent);
                }
            } catch (Throwable th) {
                HyperUtils.showError(ctx, th);
            }
        });
    }

    @Keep
    @SuppressWarnings("unused")
    public static void openPath(String path) {
        ContextExecutor.executeActivity(ctx->{
            try {
                HyperUtils.openPath(ctx, new File(path), false);
            } catch (Throwable th) {
                HyperUtils.showError(ctx, th);
            }
        });
    }

    public static native void minibridgeInit();

    static {
        NativeLibraryLoader.loadRuntime();
        minibridgeInit();
    }
}