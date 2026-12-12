package com.ashmeet.hyperlauncher.modloaders.bta

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import coil.Coil
import coil.request.ImageRequest
import coil.target.Target
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.modloaders.common.ModloaderDownloadListener
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.tracker.state.TrackerKeeper
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BTADownloadTask(
    private val mListener: ModloaderDownloadListener,
    private val mBtaVersion: BTAUtils.BTAVersion
) : Runnable {
    companion object {
        private const val BASE_JSON =
            $$"{\"inheritsFrom\":\"b1.7.3\",\"mainClass\":\"net.minecraft.client.Minecraft\",\"libraries\":[{\"name\":\"bta-client:bta-client:%1$s\",\"downloads\":{\"artifact\":{\"path\":\"bta-client/bta-client-%1$s.jar\",\"url\":\"%2$s\"}}}],\"id\":\"%3$s\"}"
    }

    override fun run() {
        TrackerKeeper.submitProgress(TrackerLayout.INSTALL_MODPACK, 0, R.string.fabric_dl_progress, "BTA")
        try {
            runCatching()
            mListener.onDownloadFinished(null)
        } catch (e: IOException) {
            mListener.onDownloadError(e)
        }
        TrackerLayout.clearTracker(TrackerLayout.INSTALL_MODPACK)
    }

    private fun tryDownloadIcon(targetInstance: Instance) {
        val context = ContextExecutor.context ?: return
        val latch = CountDownLatch(1)
        val request = ImageRequest.Builder(context)
            .data(mBtaVersion.iconUrl)
            .allowHardware(false)
            .target(object : Target {
                override fun onStart(placeholder: Drawable?) {}

                override fun onSuccess(result: Drawable) {
                    if (result is BitmapDrawable) {
                        val iconBitmap = result.bitmap
                        try {
                            targetInstance.encodeNewIcon(iconBitmap)
                        } catch (e: IOException) {
                            Log.e("BTADownloadTask", "Failed to encode icon", e)
                        }
                    }
                    latch.countDown()
                }

                override fun onError(error: Drawable?) {
                    latch.countDown()
                }
            })
            .build()
        Coil.imageLoader(context).enqueue(request)
        try {
            latch.await(30, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Log.w("BTADownloadTask", "Interrupted while downloading bta icon", e)
        }
    }

    @Throws(IOException::class)
    private fun createJson(btaVersionId: String) {
        val btaJson = String.format(BASE_JSON, mBtaVersion.versionName, mBtaVersion.downloadUrl, btaVersionId)
        val jsonDir = File(HyperUtils.DIR_HOME_VERSION, btaVersionId)
        val jsonFile = File(jsonDir, "$btaVersionId.json")
        FileUtils.ensureDirectory(jsonDir)
        HyperUtils.write(jsonFile, btaJson)
    }

    @Throws(IOException::class)
    private fun removeOldClient() {
        val btaClientPath = File(HyperUtils.DIR_HOME_LIBRARY, String.format($$"bta-client/bta-client-%1$s.jar", mBtaVersion.versionName))
        if (btaClientPath.exists() && !btaClientPath.delete()) {
            throw IOException("Failed to delete old client jar")
        }
    }

    @Throws(IOException::class)
    private fun createProfile(btaVersionId: String) {
        val instance = Instances.createInstance({ i ->
            i.versionId = btaVersionId
            i.name = "Better than Adventure!"
        }, "BTA-$btaVersionId")
        tryDownloadIcon(instance)
    }

    @Throws(IOException::class)
    fun runCatching() {
        removeOldClient()
        val btaVersionId = "bta-" + mBtaVersion.versionName
        createJson(btaVersionId)
        createProfile(btaVersionId)
    }
}
