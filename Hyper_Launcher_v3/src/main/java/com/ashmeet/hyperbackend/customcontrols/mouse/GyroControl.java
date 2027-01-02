package com.ashmeet.hyperbackend.customcontrols.mouse;

import android.app.Activity;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Display;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.WindowManager;

import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences;

import com.ashmeet.hyperbackend.game.GameView;
import com.ashmeet.hyperbackend.game.platform.input.PlatformGrabListener;
import com.ashmeet.hyperbackend.game.platform.Platform;
import com.ashmeet.hyperbackend.game.platform.backend.HyperBackend;

import java.util.Arrays;


public class GyroControl implements SensorEventListener, PlatformGrabListener {

    private static final float SINGLE_AXIS_LOW_PASS_THRESHOLD = 0.00113F;
    private static final float MULTI_AXIS_LOW_PASS_THRESHOLD = 0.0013F;


    private static final int ROTATION_VECTOR_WARMUP_PERIOD = 2;

    private final Activity mActivity;
    private final WindowManager mWindowManager;
    private int mSurfaceRotation;
    private final SensorManager mSensorManager;
    private final Sensor mSensor;
    private final OrientationCorrectionListener mCorrectionListener;
    private volatile boolean mShouldHandleEvents;
    private int mWarmup;
    private volatile float xFactor;
    private volatile float yFactor;
    private volatile boolean mSwapXY;

    private HandlerThread mGyroThread;
    private Handler mGyroHandler;

    private final float[] mPreviousRotation = new float[16];
    private final float[] mCurrentRotation = new float[16];
    private final float[] mAngleDifference = new float[3];



    private final float[][] mAngleBuffer = new float[
            LauncherPreferences.PREF_GYRO_SMOOTHING ? 2 : 1
            ][3];
    private float xTotal = 0;
    private float yTotal = 0;

    private float xAverage = 0;
    private float yAverage = 0;
    private int mHistoryIndex = -1;


    private float mStoredX = 0;
    private float mStoredY = 0;

    public GyroControl(Activity activity) {
        mActivity = activity;
        mWindowManager = activity.getWindowManager();
        mSurfaceRotation = -10;
        mSensorManager = (SensorManager) activity.getSystemService(Context.SENSOR_SERVICE);
        mSensor = mSensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        mCorrectionListener = new OrientationCorrectionListener(activity);
        updateOrientation();
    }

    public void enable() {
        if(mSensor == null) return;
        mWarmup = ROTATION_VECTOR_WARMUP_PERIOD;
        if (mGyroThread == null) {
            mGyroThread = new HandlerThread("GyroControlThread");
            mGyroThread.start();
            mGyroHandler = new Handler(mGyroThread.getLooper());
        }
        mSensorManager.registerListener(this, mSensor, 1000 * LauncherPreferences.PREF_GYRO_SAMPLE_RATE, mGyroHandler);
        mCorrectionListener.enable();

        mShouldHandleEvents = Platform.isGrabbing();
        Platform.addGrabListener(this);
    }

    public void disable() {
        if(mSensor == null) return;
        mSensorManager.unregisterListener(this);
        if (mGyroThread != null) {
            mGyroThread.quitSafely();
            mGyroThread = null;
            mGyroHandler = null;
        }
        mCorrectionListener.disable();
        mStoredX = mStoredY = 0;
        resetDamper();
    }

    @Override
    public void onSensorChanged(SensorEvent sensorEvent) {
        if (!mShouldHandleEvents) return;

        System.arraycopy(mCurrentRotation, 0, mPreviousRotation, 0, 16);
        SensorManager.getRotationMatrixFromVector(mCurrentRotation, sensorEvent.values);


        if(mWarmup > 0){
            mWarmup--;
            return;
        }
        SensorManager.getAngleChange(mAngleDifference, mCurrentRotation, mPreviousRotation);
        damperValue(mAngleDifference);
        mStoredX += xAverage * LauncherPreferences.PREF_GYRO_SENSITIVITY;
        mStoredY += yAverage * LauncherPreferences.PREF_GYRO_SENSITIVITY;

        float deltaX = 0f;
        float deltaY = 0f;
        boolean updatePosition = false;
        float absX = Math.abs(mStoredX);
        float absY = Math.abs(mStoredY);

        int width = GameView.getWindowWidth();
        int height = GameView.getWindowHeight();

        if (absX + absY > MULTI_AXIS_LOW_PASS_THRESHOLD) {
            deltaX = -((mSwapXY ? mStoredY : mStoredX) * xFactor) * width;
            deltaY = ((mSwapXY ? mStoredX : mStoredY) * yFactor) * height;
            mStoredX = 0;
            mStoredY = 0;
            updatePosition = true;
        } else {
            if (Math.abs(mStoredX) > SINGLE_AXIS_LOW_PASS_THRESHOLD) {
                deltaX = -((mSwapXY ? mStoredY : mStoredX) * xFactor) * width;
                mStoredX = 0;
                updatePosition = true;
            }

            if (Math.abs(mStoredY) > SINGLE_AXIS_LOW_PASS_THRESHOLD) {
                deltaY = ((mSwapXY ? mStoredX : mStoredY) * yFactor) * height;
                mStoredY = 0;
                updatePosition = true;
            }
        }

        if (updatePosition) {
            if (Platform.PLATFORM instanceof HyperBackend) {
                HyperBackend.sendMouseMotion(deltaX, deltaY);
            } else {
                Platform.cursorX += deltaX;
                Platform.cursorY += deltaY;
                Platform.sendCursorPosition();
            }
        }
    }

    @SuppressWarnings("deprecation")
    public void updateOrientation(){
        int rotation;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Display display = mActivity != null ? mActivity.getDisplay() : null;
            rotation = display != null ? display.getRotation() : mWindowManager.getDefaultDisplay().getRotation();
        } else {
            rotation = mWindowManager.getDefaultDisplay().getRotation();
        }
        mSurfaceRotation = rotation;

        float localXFactor;
        float localYFactor;
        boolean localSwapXY;

        switch (rotation){
            case Surface.ROTATION_0:
                localSwapXY = true;
                localXFactor = 1;
                localYFactor = 1;
                break;
            case Surface.ROTATION_90:
                localSwapXY = false;
                localXFactor = -1;
                localYFactor = 1;
                break;
            case Surface.ROTATION_180:
                localSwapXY = true;
                localXFactor = -1;
                localYFactor = -1;
                break;
            case Surface.ROTATION_270:
                localSwapXY = false;
                localXFactor = 1;
                localYFactor = -1;
                break;
            default:
                localSwapXY = mSwapXY;
                localXFactor = xFactor;
                localYFactor = yFactor;
                break;
        }

        if (LauncherPreferences.PREF_GYRO_INVERT_X) localXFactor *= -1;
        if (LauncherPreferences.PREF_GYRO_INVERT_Y) localYFactor *= -1;

        mSwapXY = localSwapXY;
        xFactor = localXFactor;
        yFactor = localYFactor;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int i) {}

    @Override
    public void onGrabState(boolean isGrabbing) {
        mWarmup = ROTATION_VECTOR_WARMUP_PERIOD;
        mShouldHandleEvents = isGrabbing;
    }



    private void damperValue(float[] newAngleDifference){
        mHistoryIndex ++;
        if(mHistoryIndex >= mAngleBuffer.length) mHistoryIndex = 0;

        xTotal -= mAngleBuffer[mHistoryIndex][1];
        yTotal -= mAngleBuffer[mHistoryIndex][2];

        System.arraycopy(newAngleDifference, 0, mAngleBuffer[mHistoryIndex], 0, 3);

        xTotal += mAngleBuffer[mHistoryIndex][1];
        yTotal += mAngleBuffer[mHistoryIndex][2];


        xAverage = xTotal / mAngleBuffer.length;
        yAverage = yTotal / mAngleBuffer.length;
    }


    private void resetDamper(){
        mHistoryIndex = -1;
        xTotal = 0;
        yTotal = 0;
        xAverage = 0;
        yAverage = 0;
        for(float[] oldAngle : mAngleBuffer){
            Arrays.fill(oldAngle, 0);
        }
    }

    class OrientationCorrectionListener extends OrientationEventListener {

        public OrientationCorrectionListener(Context context) {
            super(context, SensorManager.SENSOR_DELAY_NORMAL);
        }

        @Override
        public void onOrientationChanged(int i) {


            if(!mShouldHandleEvents) return;

            if(i == OrientationEventListener.ORIENTATION_UNKNOWN) {
                return;
            }

            float localXFactor = xFactor;
            float localYFactor = yFactor;
            boolean localSwapXY = mSwapXY;

            switch (mSurfaceRotation){
                case Surface.ROTATION_90:
                case Surface.ROTATION_270:
                    localSwapXY = false;
                    if(225 <  i && i < 315) {
                        localXFactor = -1;
                        localYFactor = 1;
                    }else if(45 < i && i < 135) {
                        localXFactor = 1;
                        localYFactor = -1;
                    }
                    break;

                case Surface.ROTATION_0:
                case Surface.ROTATION_180:
                    localSwapXY = true;
                    if((315 < i && i <= 360) || (i < 45) ) {
                        localXFactor = 1;
                        localYFactor = 1;
                    }else if(135 < i && i < 225) {
                        localXFactor = -1;
                        localYFactor = -1;
                    }
                    break;
            }

            if(LauncherPreferences.PREF_GYRO_INVERT_X) localXFactor *= -1;
            if(LauncherPreferences.PREF_GYRO_INVERT_Y) localYFactor *= -1;

            mSwapXY = localSwapXY;
            xFactor = localXFactor;
            yFactor = localYFactor;
        }
    }
}
