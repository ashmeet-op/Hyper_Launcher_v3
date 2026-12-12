package com.ashmeet.hyperlauncher.cropper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import androidx.core.graphics.createBitmap
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.modloaders.modpacks.SelfReferencingFuture
import com.ashmeet.hyperlauncher.utils.MatrixUtils
import java.util.concurrent.Future
import kotlin.math.floor

open class RegionDecoderCropBehaviour(hostView: CropperView) : BitmapCropBehaviour(hostView) {
    private var mBitmapDecoder: BitmapRegionDecoder? = null
    private var mOverlayBitmap: Bitmap? = null
    private val mOverlayDst = RectF(0f, 0f, 0f, 0f)
    private var mRequiresOverlayBitmap = false
    private val mDecoderPrescaleMatrix = Matrix()
    private val mHiresLoadHandler = Handler(Looper.getMainLooper())
    private var mDecodeFuture: Future<*>? = null
    private val mHiresLoadRunnable = Runnable {
        val subsectionRect = RectF(0f, 0f, mHostView.width.toFloat(), mHostView.height.toFloat())
        val overlayDst = RectF()
        discardDecodeFuture()
        mDecodeFuture = SelfReferencingFuture { myFuture ->
            val overlayBitmap = decodeRegionBitmap(overlayDst, subsectionRect)
            mHiresLoadHandler.post {
                requireNotNull(myFuture)
                if (myFuture.isCancelled) return@post
                mOverlayBitmap = overlayBitmap
                mOverlayDst.set(overlayDst)
                mHostView.invalidate()
            }
        }.startOnExecutor(HyperApplication.sExecutorService)
    }

    private fun decodeRegionBitmap(targetDrawRect: RectF, subsectionRect: RectF): Bitmap? {
        val decoder = mBitmapDecoder ?: return null
        val decoderRect = RectF(0f, 0f, decoder.width.toFloat(), decoder.height.toFloat())
        val matrix = createDecoderImageMatrix()
        val inverse = Matrix()
        MatrixUtils.inverse(matrix, inverse)
        MatrixUtils.transformRect(subsectionRect, inverse)

        if (subsectionRect.width() > decoderRect.width() || subsectionRect.height() > decoderRect.height()) {
            return null
        }

        if (!subsectionRect.setIntersect(decoderRect, subsectionRect)) {
            return null
        }

        if (subsectionRect.width() < 16f || subsectionRect.height() < 16f) {
            return null
        }

        val bitmapRegionRect = Rect(
            subsectionRect.left.toInt(),
            subsectionRect.top.toInt(),
            subsectionRect.right.toInt(),
            subsectionRect.bottom.toInt()
        )
        MatrixUtils.transformRect(subsectionRect, matrix)
        targetDrawRect.set(subsectionRect)
        return decoder.decodeRegion(bitmapRegionRect, null)
    }

    private fun discardDecodeFuture() {
        mDecodeFuture?.cancel(false)
    }

    open fun setRegionDecoder(bitmapRegionDecoder: BitmapRegionDecoder?) {
        mBitmapDecoder = bitmapRegionDecoder
    }

    override fun getLargestImageSide(): Int {
        val decoder = mBitmapDecoder ?: return 0
        return maxOf(decoder.width, decoder.height)
    }

    override fun drawPreHighlight(canvas: Canvas) {
        val overlay = mOverlayBitmap
        if (overlay != null) {
            canvas.drawBitmap(overlay, null, mOverlayDst, null)
        } else {
            super.drawPreHighlight(canvas)
        }
    }

    override fun refresh() {
        mOverlayBitmap?.recycle()
        mOverlayBitmap = null
        mHiresLoadHandler.removeCallbacks(mHiresLoadRunnable)
        discardDecodeFuture()
        if (mRequiresOverlayBitmap) {
            mHiresLoadHandler.postDelayed(mHiresLoadRunnable, 200)
        }
        super.refresh()
    }

    override fun applyImage() {
        createScaledSourceBitmap()
        computeDecoderPrescaleMatrix()
        super.applyImage()
    }

    override fun onSelectionRectUpdated() {
        createScaledSourceBitmap()
        computeDecoderPrescaleMatrix()
        super.onSelectionRectUpdated()
    }

    private fun createScaledSourceBitmap() {
        val decoder = mBitmapDecoder ?: return
        val width = mHostView.width
        val height = mHostView.height
        val imageWidth = decoder.width
        val imageHeight = decoder.height
        val hRatio = width.toFloat() / imageWidth
        val vRatio = height.toFloat() / imageHeight
        var ratio = maxOf(hRatio, vRatio)
        val options = BitmapFactory.Options()
        if (ratio < 1f && ratio != 0f) {
            ratio = 1f / ratio
            options.inSampleSize = floor(ratio.toDouble()).toInt()
            mRequiresOverlayBitmap = true
        } else {
            mRequiresOverlayBitmap = false
        }
        mOriginalBitmap = decoder.decodeRegion(
            Rect(0, 0, imageWidth, imageHeight),
            options
        )
    }

    private fun computeDecoderPrescaleMatrix() {
        val decoder = mBitmapDecoder ?: return
        computePrescaleMatrix(
            mDecoderPrescaleMatrix,
            decoder.width,
            decoder.height
        )
    }

    private fun createDecoderImageMatrix(): Matrix {
        val decoderImageMatrix = Matrix(mDecoderPrescaleMatrix)
        decoderImageMatrix.postConcat(mZoomMatrix)
        decoderImageMatrix.postConcat(mTranslateMatrix)
        return decoderImageMatrix
    }

    override fun crop(targetMaxSide: Int): Bitmap? {
        val hostSelection = mHostView.mSelectionRect
        val drawRect = RectF()
        val regionBitmap =
            decodeRegionBitmap(drawRect, RectF(hostSelection)) ?: return super.crop(targetMaxSide)

        drawRect.offset(-hostSelection.left.toFloat(), -hostSelection.top.toFloat())
        val selectionDims = Rect(mHostView.mSelectionRect)
        selectionDims.offsetTo(0, 0)

        val maxSide = maxOf(selectionDims.width(), selectionDims.height())
        val scaleFactor = targetMaxSide.toFloat() / maxSide

        val drawRectScaleMatrix = Matrix()
        drawRectScaleMatrix.setScale(scaleFactor, scaleFactor)

        MatrixUtils.transformRect(drawRect, drawRectScaleMatrix)
        MatrixUtils.transformRect(selectionDims, drawRectScaleMatrix)

        val config = regionBitmap.config ?: Bitmap.Config.ARGB_8888
        val returnBitmap = createBitmap(selectionDims.width(), selectionDims.height(), config)
        val canvas = Canvas(returnBitmap)
        canvas.drawBitmap(regionBitmap, null, drawRect, null)
        regionBitmap.recycle()
        return returnBitmap
    }
}
