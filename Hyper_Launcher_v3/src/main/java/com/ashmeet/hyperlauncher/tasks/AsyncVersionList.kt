package com.ashmeet.hyperlauncher.tasks

import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.downloader.metadata.JVersionList
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils

class AsyncVersionList {
    private fun parseList(input: String?): JVersionList {
        try {
            return HyperUtils.GLOBAL_GSON.fromJson(input, JVersionList::class.java)
        } catch (e: Exception) {
            throw DownloadUtils.ParseException(e)
        }
    }

    private fun getVersionListAsync(versionDoneListener: VersionDoneListener?, retries: Int) {
        try {
            val versionList = DownloadUtils.downloadStringCached(
                LauncherPreferences.PREF_VERSION_REPOS,
                "version_list"
            ) { input -> parseList(input) }
            versionDoneListener?.onVersionDone(versionList)
        } catch (e: Exception) {
            if (retries < MAX_RETRIES) {
                getVersionListAsync(versionDoneListener, retries + 1)
            } else {
                versionDoneListener?.onVersionDone(null)
                HyperUtils.showErrorRemote(e)
            }
        }
    }

    fun getVersionList(listener: VersionDoneListener?) {
        HyperApplication.sExecutorService.execute { getVersionListAsync(listener, 0) }
    }

    fun interface VersionDoneListener {
        fun onVersionDone(versions: JVersionList?)
    }

    companion object {
        private const val MAX_RETRIES = 5
    }
}
