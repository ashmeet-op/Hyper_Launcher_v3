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
import java.util.HashSet;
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

    public static void performClick(int button) {
        double ox = Platform.cursorX, oy = Platform.cursorY;
        sendMouseButton(button, true);
        getMainHandler().postDelayed(() -> {
            Platform.cursorX = ox;
            Platform.cursorY = oy;
            sendMouseButton(button, false);
        }, 33);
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

    private static boolean sInResetMouseButtons = false;

    public static void resetMouseButtons() {
        Set<Integer> buttonsToReset;
        synchronized (sPressedMouseButtons) {
            if (sInResetMouseButtons) {
                return;
            }
            sInResetMouseButtons = true;
            try {
                buttonsToReset = new HashSet<>(sPressedMouseButtons);
                sPressedMouseButtons.clear();
            } finally {
                sInResetMouseButtons = false;
            }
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

    public static void setModifiers(int keyCode, boolean isDown){
        switch (keyCode){
            case KeyEvent.KEYCODE_SHIFT_LEFT:
                CallbackBridge.holdingShift = isDown;
                return;

            case KeyEvent.KEYCODE_CTRL_LEFT:
                CallbackBridge.holdingCtrl = isDown;
                return;

            case KeyEvent.KEYCODE_ALT_LEFT:
                CallbackBridge.holdingAlt = isDown;
                return;

            case KeyEvent.KEYCODE_CAPS_LOCK:
                CallbackBridge.holdingCapslock = isDown;
                return;

            case KeyEvent.KEYCODE_NUM_LOCK:
                CallbackBridge.holdingNumlock = isDown;
        }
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
