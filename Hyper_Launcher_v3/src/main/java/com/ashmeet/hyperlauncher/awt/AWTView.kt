package com.ashmeet.hyperlauncher.awt

import android.content.Context
import android.util.AttributeSet
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.ashmeet.hyperbackend.game.platform.Platform

class AWTView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    init {
        holder.addCallback(this)
        post { refreshSize() }
    }

    private fun refreshSize() {
        val layoutParams = layoutParams

        if (height < width) {
            layoutParams.width = (AWT_CANVAS_WIDTH * height) / AWT_CANVAS_HEIGHT
        } else {
            layoutParams.height = (AWT_CANVAS_HEIGHT * width) / AWT_CANVAS_WIDTH
        }

        setLayoutParams(layoutParams)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        refreshSize()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        holder.setFixedSize(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT)
        Platform.PLATFORM.surfaceCreated(holder.surface)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Platform.PLATFORM.surfaceDestroyed()
    }

    companion object {
        const val AWT_CANVAS_WIDTH = 1024
        const val AWT_CANVAS_HEIGHT = 768
    }
}
