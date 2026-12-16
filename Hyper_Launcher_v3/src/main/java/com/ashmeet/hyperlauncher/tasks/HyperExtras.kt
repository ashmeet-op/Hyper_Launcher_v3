package com.ashmeet.hyperlauncher.tasks

import com.ashmeet.hyperlauncher.downloader.metadata.JVersionList
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.instances.Instance
import java.io.File

class HyperExtras {
    companion object {
        fun normalizeVersionId(versionString: String?): String {
            if (versionString == null) return ""
            val versionList = ExtraCore.getValue(ExtraConstants.RELEASE_TABLE) as? JVersionList
            if (versionList?.versions == null) return versionString
            var result = versionString
            if (Instance.VERSION_LATEST_RELEASE == result) result = versionList.latest?.get("release") ?: versionString
            if (Instance.VERSION_LATEST_SNAPSHOT == result) result = versionList.latest?.get("snapshot") ?: versionString
            return result
        }

        fun getListedVersion(normalizedVersionString: String?): JVersionList.Version? {
            if (normalizedVersionString == null) return null
            val versionList = ExtraCore.getValue(ExtraConstants.RELEASE_TABLE) as? JVersionList
            if (versionList?.versions == null) return null
            for (version in versionList.versions!!) {
                if (version.id == normalizedVersionString) return version
            }
            return null
        }
    }

    interface DoneListener {
        fun onDownloadDone(classpath: Array<File>?)
        fun onDownloadFailed(throwable: Throwable?)
    }
}
