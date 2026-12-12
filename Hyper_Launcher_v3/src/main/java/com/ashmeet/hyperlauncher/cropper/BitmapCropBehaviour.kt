package com.ashmeet.hyperlauncher.cropper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import com.ashmeet.hyperlauncher.utils.MatrixUtils

open class BitmapCropBehaviour(protected val mHostView: CropperView) : CropperBehaviour {
    private val mTranslateInverse = Matrix()
    protected val mTranslateMatrix = Matrix()
    private val mPrescaleMatrix = Matrix()
    private val mImageMatrix = Matrix()
    protected val mZoomMatrix = Matrix()
    private var mTranslateInverseOutdated = true
    protected var mOriginalBitmap: Bitmap? = null

    override fun pan(dx: Float, dy: Float) {
        var pX = dx
        var pY = dy
        if (mHostView.horizontalLock) pX = 0f
        if (mHostView.verticalLock) pY = 0f
        if (pX != 0f || pY != 0f) {
            mTranslateMatrix.postTranslate(pX, pY)
            mTranslateInverseOutdated = true
            refresh()
        }
    }

    override fun zoom(dz: Float, originX: Float, originY: Float) {
        if (mTranslateInverseOutdated) {
            MatrixUtils.inverse(mTranslateMatrix, mTranslateInverse)
            mTranslateInverseOutdated = false
        }
        val zoomCenter = floatArrayOf(
            originX,
            originY
        )
        val realZoomCenter = FloatArray(2)
        mTranslateInverse.mapPoints(realZoomCenter, 0, zoomCenter, 0, 1)
        mZoomMatrix.postScale(dz, dz, realZoomCenter[0], realZoomCenter[1])
        refresh()
    }

    override fun getLargestImageSide(): Int {
        val bitmap = mOriginalBitmap ?: return 0
        return maxOf(bitmap.width, bitmap.height)
    }

    override fun drawPreHighlight(canvas: Canvas) {
        val bitmap = mOriginalBitmap ?: return
        canvas.drawBitmap(bitmap, mImageMatrix, null)
    }

    override fun onSelectionRectUpdated() {
        computeLocalPrescaleMatrix()
    }

    override fun applyImage() {
        mHostView.reset()
        computeLocalPrescaleMatrix()
        resetTransforms()
        refresh()
    }

    open fun setBitmap(bitmap: Bitmap?) {
        mOriginalBitmap = bitmap
    }

    protected open fun refresh() {
        mImageMatrix.set(mPrescaleMatrix)
        mImageMatrix.postConcat(mZoomMatrix)
        mImageMatrix.postConcat(mTranslateMatrix)
        mHostView.invalidate()
    }

    override fun crop(targetMaxSide: Int): Bitmap? {
        val bitmap = mOriginalBitmap ?: return null
        val imageInverse = Matrix()
        MatrixUtils.inverse(mImageMatrix, imageInverse)

        val targetRect = Rect()
        MatrixUtils.transformRect(mHostView.mSelectionRect, targetRect, imageInverse)

        val targetWidth: Int
        val targetHeight: Int
        val targetMinDimension = minOf(targetRect.width(), targetRect.height())
        if (targetMaxSide < targetMinDimension) {
            val ratio = targetMaxSide.toFloat() / targetMinDimension
            targetWidth = (targetRect.width() * ratio).toInt()
            targetHeight = (targetRect.height() * ratio).toInt()
        } else {
            targetWidth = targetRect.width()
            targetHeight = targetRect.height()
        }
        val config = bitmap.config ?: Bitmap.Config.ARGB_8888
        val croppedBitmap = createBitmap(targetWidth, targetHeight, config)

        val drawCanvas = Canvas(croppedBitmap)
        drawCanvas.drawBitmap(
            bitmap,
            targetRect,
            Rect(0, 0, targetWidth, targetHeight),
            null
        )

        return croppedBitmap
    }

    protected fun computePrescaleMatrix(inMatrix: Matrix, imageWidth: Int, imageHeight: Int) {
        if (mOriginalBitmap == null) return
        val selectionRectWidth = mHostView.mSelectionRect.width()
        val selectionRectHeight = mHostView.mSelectionRect.height()

        val hRatio = selectionRectWidth.toFloat() / imageWidth
        val vRatio = selectionRectHeight.toFloat() / imageHeight
        val ratio = minOf(hRatio, vRatio)
        var centerShiftX = (selectionRectWidth - imageWidth * ratio) / 2
        var centerShiftY = (selectionRectHeight - imageHeight * ratio) / 2
        centerShiftX += mHostView.mSelectionRect.left
        centerShiftY += mHostView.mSelectionRect.top

        inMatrix.setScale(ratio, ratio)
        inMatrix.postTranslate(centerShiftX, centerShiftY)
        refresh()
    }

    private fun computeLocalPrescaleMatrix() {
        val bitmap = mOriginalBitmap ?: return
        computePrescaleMatrix(
            mPrescaleMatrix,
            bitmap.width,
            bitmap.height
        )
    }

    override fun resetTransforms() {
        mTranslateMatrix.reset()
        mTranslateInverse.reset()
        mZoomMatrix.reset()
        refresh()
    }
}
