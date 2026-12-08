package com.ashmeet.hyperlauncher.modloaders.modpacks.cache

import android.graphics.Bitmap

interface ImageReceiver {
    fun onImageAvailable(image: Bitmap?)
}
