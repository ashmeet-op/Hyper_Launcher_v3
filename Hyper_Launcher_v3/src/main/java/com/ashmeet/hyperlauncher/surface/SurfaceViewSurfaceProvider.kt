package com.ashmeet.hyperlauncher.surface

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import com.ashmeet.hyperbackend.CallbackBridge.windowHeight
import com.ashmeet.hyperbackend.CallbackBridge.windowWidth

class SurfaceViewSurfaceProvider : SurfaceProvider {
    private lateinit var mSurfaceView: SurfaceView

    override fun create(context: Context, callback: SurfaceProvider.SurfaceCallback): View {
        mSurfaceView = SurfaceView(context)
        mSurfaceView.holder.addCallback(CallbackAdapter(callback))
        if (windowWidth != 0 && windowHeight != 0) {
            mSurfaceView.holder.setFixedSize(windowWidth, windowHeight)
        }
        return mSurfaceView
    }

    override fun updateSize() {
        mSurfaceView.holder.setFixedSize(windowWidth, windowHeight)
    }

    private class CallbackAdapter(private val mCallback: SurfaceProvider.SurfaceCallback) : SurfaceHolder.Callback {
        override fun surfaceChanged(surfaceHolder: SurfaceHolder, fmt: Int, width: Int, height: Int) {
            mCallback.onSurfaceResized()
        }

        override fun surfaceCreated(surfaceHolder: SurfaceHolder) {
            mCallback.onSurfaceAvailable(surfaceHolder.surface)
        }

        override fun surfaceDestroyed(surfaceHolder: SurfaceHolder) {
            mCallback.onSurfaceDestroyed()
        }
    }
}
