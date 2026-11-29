package com.ashmeet.hyperlauncher.surface

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import com.ashmeet.hyperbackend.CallbackBridge.windowHeight
import com.ashmeet.hyperbackend.CallbackBridge.windowWidth
import com.ashmeet.hyperlauncher.utils.HyperUtils

class TextureViewSurfaceProvider : SurfaceProvider {
    private lateinit var mTextureView: TextureView
    private lateinit var mCallback: SurfaceProvider.SurfaceCallback

    override fun create(context: Context, callback: SurfaceProvider.SurfaceCallback): View {
        mCallback = callback
        mTextureView = TextureView(context).apply {
            isOpaque = true
            alpha = 1.0f
            surfaceTextureListener = CallbackAdapter()
        }
        return mTextureView
    }

    override fun updateSize() {
        val surfaceTexture = mTextureView.surfaceTexture
        if (surfaceTexture != null) {
            surfaceTexture.setDefaultBufferSize(windowWidth, windowHeight)
            HyperUtils.runOnUiThread { mCallback.onSurfaceResized() }
        }
    }

    private inner class CallbackAdapter : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, i: Int, i1: Int) {
            if (windowWidth != 0 && windowHeight != 0) {
                surfaceTexture.setDefaultBufferSize(windowWidth, windowHeight)
            }
            mCallback.onSurfaceAvailable(Surface(surfaceTexture))
        }

        override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
            mCallback.onSurfaceDestroyed()
            return true
        }

        override fun onSurfaceTextureSizeChanged(surfaceTexture: SurfaceTexture, i: Int, i1: Int) {
            mCallback.onSurfaceResized()
        }

        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
        }
    }
}
