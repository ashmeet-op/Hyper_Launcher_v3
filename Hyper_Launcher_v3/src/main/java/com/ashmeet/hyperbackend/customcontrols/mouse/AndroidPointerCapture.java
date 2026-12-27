package com.ashmeet.hyperbackend.customcontrols.mouse;

import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;

import com.ashmeet.hyperbackend.CallbackBridge;
import com.ashmeet.hyperbackend.game.platform.Platform;
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences;
import com.ashmeet.hyperlauncher.utils.HyperUtils;


public class AndroidPointerCapture implements ViewTreeObserver.OnWindowFocusChangeListener, View.OnCapturedPointerListener, View.OnFocusChangeListener {
    private static final float TOUCHPAD_SCROLL_THRESHOLD = 1;
    private final View mTouchpadView;
    private final View mHostView;
    private final float mMousePrescale = HyperUtils.dpToPx(1);
    private final PointerTracker mPointerTracker = new PointerTracker();
    private final Scroller mScroller = new Scroller(TOUCHPAD_SCROLL_THRESHOLD);
    private final float[] mVector = mPointerTracker.getMotionVector();

    private int mInputDeviceIdentifier;
    private boolean mDeviceSupportsRelativeAxis;

    public AndroidPointerCapture(View touchpad, View hostView) {
        this.mTouchpadView = touchpad;
        this.mHostView = hostView;
        hostView.setOnFocusChangeListener(this);
        hostView.setOnCapturedPointerListener(this);
        hostView.getViewTreeObserver().addOnWindowFocusChangeListener(this);
    }

    private void enableTouchpadIfNecessary() {
        if(mTouchpadView.getVisibility() != View.VISIBLE) mTouchpadView.setVisibility(View.VISIBLE);
    }

    public void handleAutomaticCapture() {
        if(mHostView.hasPointerCapture()) return;
        if(!mHostView.hasWindowFocus()) return;
        if(!mHostView.hasFocus()) {
            mHostView.requestFocus();
        } else {
            mHostView.requestPointerCapture();
        }
    }

    private void accumulateHistoricalValues(MotionEvent motionEvent, int axisX, int axisY) {
        float relX = motionEvent.getAxisValue(axisX),
                relY = motionEvent.getAxisValue(axisY);

        for (int i = 0; i < motionEvent.getHistorySize(); i++) {
            relX += motionEvent.getHistoricalAxisValue(axisX, i);
            relY += motionEvent.getHistoricalAxisValue(axisY, i);
        }

        mVector[0] = relX;
        mVector[1] = relY;
    }

    @Override
    public boolean onCapturedPointer(View view, MotionEvent event) {
        checkSameDevice(event.getDevice());

        if ((event.getSource() & InputDevice.SOURCE_CLASS_TRACKBALL) != 0) {
            // Relative device (mouse)
            if (mDeviceSupportsRelativeAxis) {
                accumulateHistoricalValues(event, MotionEvent.AXIS_RELATIVE_X, MotionEvent.AXIS_RELATIVE_Y);
            } else {
                accumulateHistoricalValues(event, MotionEvent.AXIS_X, MotionEvent.AXIS_Y);
            }
        } else {
            // Absolute device (touchpad), the tracker writes into mVector
            mPointerTracker.trackEvent(event);
        }

        if (Platform.PLATFORM instanceof com.ashmeet.hyperbackend.game.platform.backend.HyperBackend) {
            com.ashmeet.hyperbackend.game.platform.backend.HyperBackend.sendMouseMotion(mVector[0], mVector[1]);
        } else if (!Platform.isGrabbing()) {
            enableTouchpadIfNecessary();
            mVector[0] *= mMousePrescale;
            mVector[1] *= mMousePrescale;
            if (event.getPointerCount() < 2) {
                applyMotionVector(LauncherPreferences.PREF_MOUSESPEED);
                mScroller.resetScrollOvershoot();
            } else {
                mScroller.performScroll(mVector);
            }
        } else {
            applyMotionVector(1);
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                return true;
            case MotionEvent.ACTION_BUTTON_PRESS: {
                int button = event.getActionButton();
                if (button == 0) {
                    int buttonState = event.getButtonState();
                    if ((buttonState & MotionEvent.BUTTON_SECONDARY) != 0) {
                        button = MotionEvent.BUTTON_SECONDARY;
                    } else if ((buttonState & MotionEvent.BUTTON_TERTIARY) != 0) {
                        button = MotionEvent.BUTTON_TERTIARY;
                    } else {
                        button = MotionEvent.BUTTON_PRIMARY;
                    }
                }
                CallbackBridge.sendMouseButton(button, true);
                return true;
            }
            case MotionEvent.ACTION_BUTTON_RELEASE: {
                int button = event.getActionButton();
                if (button == 0) button = MotionEvent.BUTTON_PRIMARY;
                CallbackBridge.sendMouseButton(button, false);
                return true;
            }
            case MotionEvent.ACTION_UP:
                mPointerTracker.cancelTracking();
                return true;
            case MotionEvent.ACTION_SCROLL:
                CallbackBridge.sendScroll(
                        event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                        event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                );
                return true;
            default:
                return false;
        }
    }

    private void applyMotionVector(float speed) {
        Platform.cursorX += mVector[0] * speed;
        Platform.cursorY += mVector[1] * speed;
        Platform.sendCursorPosition();
    }

    private void checkSameDevice(InputDevice inputDevice) {
        int newIdentifier;
        if(inputDevice != null) newIdentifier = inputDevice.getId();
        else newIdentifier = Integer.MAX_VALUE;
        if(mInputDeviceIdentifier != newIdentifier) {
            reinitializeDeviceSpecificProperties(inputDevice);
            mInputDeviceIdentifier = newIdentifier;
        }
    }

    private void reinitializeDeviceSpecificProperties(InputDevice inputDevice) {
        mPointerTracker.cancelTracking();
        if(inputDevice == null) {
            mDeviceSupportsRelativeAxis = false;
            return;
        }
        boolean relativeXSupported = inputDevice.getMotionRange(MotionEvent.AXIS_RELATIVE_X) != null;
        boolean relativeYSupported = inputDevice.getMotionRange(MotionEvent.AXIS_RELATIVE_Y) != null;
        mDeviceSupportsRelativeAxis = relativeXSupported && relativeYSupported;
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        if(!hasWindowFocus) return;
        if(!mHostView.hasFocus()) mHostView.requestFocus();
        else mHostView.requestPointerCapture();
    }

    public void detach() {
        mHostView.setOnCapturedPointerListener(null);
        mHostView.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        mHostView.setOnFocusChangeListener(null);
    }

    @Override
    public void onFocusChange(View v, boolean hasFocus) {
        if(v != mHostView) return;
        if(hasFocus && mHostView.hasWindowFocus()) mHostView.requestPointerCapture();
        if(!hasFocus) mHostView.releasePointerCapture();
    }
}