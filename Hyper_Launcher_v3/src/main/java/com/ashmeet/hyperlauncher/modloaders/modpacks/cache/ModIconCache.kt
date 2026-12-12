package com.ashmeet.hyperlauncher.modloaders.modpacks.cache

import android.graphics.BitmapFactory
import android.util.Log
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class ModIconCache {
    val cacheLoaderPool = ThreadPoolExecutor(
        10,
        10,
        1000,
        TimeUnit.MILLISECONDS,
        LinkedBlockingQueue()
    )
    val cachePath: File = getImageCachePath()
    private val mCancelledReceivers = ArrayList<WeakReference<ImageReceiver>>()

    init {
        if (!FileUtils.ensureDirectorySilently(cachePath)) {
            throw RuntimeException("Failed to create icon cache directory")
        }
    }

    companion object {
        @JvmStatic
        fun getImageCachePath(): File {
            return File(HyperUtils.DIR_CACHE, "mod_icons")
        }

        @JvmStatic
        fun writeInstanceImage(instance: Instance, imageTag: String) {
            val imagePath = File(HyperUtils.DIR_CACHE, "mod_icons/$imageTag.ca")
            Log.i("IconCache", "Creating base64 version of icon $imageTag")
            if (!imagePath.canRead() || !imagePath.isFile) {
                Log.i("IconCache", "Icon does not exist")
                return
            }
            try {
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(imagePath.absolutePath, options)
                options.inSampleSize = calculateInSampleSize(options, 128, 128)
                options.inJustDecodeBounds = false

                val bitmap = BitmapFactory.decodeFile(imagePath.absolutePath, options) ?: return
                instance.encodeNewIcon(bitmap)
            } catch (e: IOException) {
                Log.i("ModIconCache", "Failed to reencode icon for instance")
                e.printStackTrace()
            }
        }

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

    fun checkCancelled(imageReceiver: ImageReceiver): Boolean {
        var isCanceled = false
        synchronized(mCancelledReceivers) {
            val iterator = mCancelledReceivers.iterator()
            while (iterator.hasNext()) {
                val reference = iterator.next()
                if (reference.get() == null) {
                    iterator.remove()
                    continue
                }
                if (reference.get() == imageReceiver) {
                    isCanceled = true
                }
            }
        }
        if (isCanceled) Log.i("IconCache", "checkCancelled(${imageReceiver.hashCode()}) == true")
        return isCanceled
    }
}
