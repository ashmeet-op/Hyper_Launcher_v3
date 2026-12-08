package com.ashmeet.hyperlauncher.modloaders.modpacks.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import java.io.FileOutputStream
import java.io.IOException

internal class DownloadImageTask(val mParentTask: ReadFromDiskTask) : Runnable {
    companion object {
        private const val BITMAP_FINAL_DIMENSION = 256f

        private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
            val height = options.outHeight
            val width = options.outWidth
            var inSampleSize = 1
            if (height > reqHeight || width > reqWidth) {
                val halfHeight = height / 2
                val halfWidth = width / 2
                while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }
    }

    private var mRetryCount: Int = 0

    override fun run() {
        var wasSuccessful = false
        while (mRetryCount < 5 && !runCatchingData().also { wasSuccessful = it }) {
            mRetryCount++
        }
        if (wasSuccessful && !mParentTask.taskCancelled()) {
            mParentTask.iconCache.cacheLoaderPool.execute(mParentTask)
        }
    }

    fun runCatchingData(): Boolean {
        try {
            IconCacheJanitor.waitForJanitorToFinish()
            DownloadUtils.downloadFile(mParentTask.imageUrl, mParentTask.cacheFile)

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(mParentTask.cacheFile.absolutePath, options)
            options.inSampleSize = calculateInSampleSize(options, BITMAP_FINAL_DIMENSION.toInt(), BITMAP_FINAL_DIMENSION.toInt())
            options.inJustDecodeBounds = false

            val bitmap = BitmapFactory.decodeFile(mParentTask.cacheFile.absolutePath, options) ?: return false
            val bitmapWidth = bitmap.width
            val bitmapHeight = bitmap.height
            if (bitmapWidth <= BITMAP_FINAL_DIMENSION && bitmapHeight <= BITMAP_FINAL_DIMENSION) {
                bitmap.recycle()
                return true
            }
            val imageRescaleRatio =
                (BITMAP_FINAL_DIMENSION / bitmapWidth).coerceAtMost(BITMAP_FINAL_DIMENSION / bitmapHeight)
            val resizedBitmap = bitmap.scale(
                (bitmapWidth * imageRescaleRatio).toInt(),
                (bitmapHeight * imageRescaleRatio).toInt()
            )
            bitmap.recycle()
            if (resizedBitmap == bitmap) return true
            FileOutputStream(mParentTask.cacheFile).use { fileOutputStream ->
                resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 80, fileOutputStream)
            }
            resizedBitmap.recycle()
            return true
        } catch (e: IOException) {
            e.printStackTrace()
            return false
        }
    }
}
