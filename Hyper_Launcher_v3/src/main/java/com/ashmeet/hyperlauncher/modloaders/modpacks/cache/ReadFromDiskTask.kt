package com.ashmeet.hyperlauncher.modloaders.modpacks.cache

import android.graphics.BitmapFactory
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File

class ReadFromDiskTask(
    val iconCache: ModIconCache,
    val imageReceiver: ImageReceiver,
    cacheTag: String,
    val imageUrl: String
) : Runnable {
    val cacheFile: File = File(iconCache.cachePath, "$cacheTag.ca")

    fun runDownloadTask() {
        iconCache.cacheLoaderPool.execute(DownloadImageTask(this))
    }

    override fun run() {
        if (cacheFile.isDirectory) {
            return
        }
        if (cacheFile.canRead()) {
            IconCacheJanitor.waitForJanitorToFinish()

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(cacheFile.absolutePath, options)
            options.inSampleSize = calculateInSampleSize(options, 256, 256)
            options.inJustDecodeBounds = false

            val bitmap = BitmapFactory.decodeFile(cacheFile.absolutePath, options)
            if (bitmap != null) {
                HyperUtils.runOnUiThread {
                    if (taskCancelled()) {
                        bitmap.recycle()
                        return@runOnUiThread
                    }
                    imageReceiver.onImageAvailable(bitmap)
                }
                return
            }
        }
        if (iconCache.cachePath.canWrite() && !taskCancelled()) {
            runDownloadTask()
        }
    }

    @Suppress("BooleanMethodAlwaysInverted")
    fun taskCancelled(): Boolean {
        return iconCache.checkCancelled(imageReceiver)
    }

    companion object {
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
}
