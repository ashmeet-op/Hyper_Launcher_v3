package com.ashmeet.hyperlauncher.vulkan

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.ashmeet.hyperlauncher.activity.HyperApplication.Companion.sExecutorService
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils.runOnUiThread
import net.ashmeet.hyperlauncher.R
import java.io.IOException

object DriverInstaller {
    @JvmStatic
    fun installDriverFromUri(context: Context, uri: Uri, callback: Runnable) {
        sExecutorService.execute {
            val target: String?
            TrackerLayout.setTracker(TrackerLayout.DRIVER_INSTALL, 0, R.string.driver_progress_validate)
            try {
                context.contentResolver.openInputStream(uri)?.use { isStream ->
                    target = DriverManager.validateDriver(isStream)
                    if (target == null) {
                        runOnUiThread { Toast.makeText(context, R.string.driver_config_import_invalid, Toast.LENGTH_LONG).show() }
                        TrackerLayout.clearTracker(TrackerLayout.DRIVER_INSTALL)
                        return@execute
                    }
                } ?: run {
                    TrackerLayout.clearTracker(TrackerLayout.DRIVER_INSTALL)
                    return@execute
                }
            } catch (e: IOException) {
                TrackerLayout.clearTracker(TrackerLayout.DRIVER_INSTALL)
                HyperUtils.showErrorRemote(e)
                return@execute
            }

            val resolvedTarget = target ?: return@execute
            TrackerLayout.setTracker(TrackerLayout.DRIVER_INSTALL, 50, R.string.driver_progress_install)
            try {
                context.contentResolver.openInputStream(uri)?.use { isStream ->
                    DriverManager.installDriverContent(resolvedTarget, isStream, true)
                }
            } catch (e: IOException) {
                TrackerLayout.clearTracker(TrackerLayout.DRIVER_INSTALL)
                HyperUtils.showErrorRemote(e)
                return@execute
            }

            runOnUiThread(callback)
            TrackerLayout.clearTracker(TrackerLayout.DRIVER_INSTALL)
        }
    }
}
