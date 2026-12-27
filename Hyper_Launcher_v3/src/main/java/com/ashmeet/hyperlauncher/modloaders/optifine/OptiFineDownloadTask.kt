package com.ashmeet.hyperlauncher.modloaders.optifine

import com.ashmeet.hyperlauncher.downloader.metadata.JVersionList
import com.ashmeet.hyperlauncher.tasks.HyperDownloader
import com.ashmeet.hyperlauncher.tasks.HyperExtras
import java.io.File
import java.util.regex.Pattern

class OptiFineDownloadTask(private val mOptiFineVersion: OptiFineUtils.OptiFineVersion) : HyperExtras.DoneListener {
    companion object {
        private val sGameVersionPattern = Pattern.compile("([0-9]+)\\.([0-9]+)\\.?([0-9]+)?")
    }

    private val mDownloadLock = Any()
    private var mDownloaderThrowable: Throwable? = null

    @Throws(Exception::class)
    fun prepareForInstall() {
        val gameVersion = determineGameVersion() ?: return
        if (!downloadGame(gameVersion)) {
            val throwable = mDownloaderThrowable
            if (throwable is Exception) {
                throw throwable
            } else {
                throw Exception(throwable)
            }
        }
    }

    fun determineGameVersion(): String? {
        val matcher = sGameVersionPattern.matcher(mOptiFineVersion.gameVersion)
        return if (matcher.find()) {
            val mcVersionBuilder = StringBuilder()
            mcVersionBuilder.append(matcher.group(1))
            mcVersionBuilder.append('.')
            mcVersionBuilder.append(matcher.group(2))
            val thirdGroup = matcher.group(3)
            if (thirdGroup != null && thirdGroup.isNotEmpty() && "0" != thirdGroup) {
                mcVersionBuilder.append('.')
                mcVersionBuilder.append(thirdGroup)
            }
            mcVersionBuilder.toString()
        } else {
            null
        }
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    fun downloadGame(gameVersion: String): Boolean {
        val versionMeta: JVersionList.Version =
            HyperExtras.getListedVersion(gameVersion) ?: return false
        try {
            synchronized(mDownloadLock) {
                HyperDownloader().start(null, versionMeta, gameVersion, this)
                (mDownloadLock as java.lang.Object).wait()
            }
        } catch (e: InterruptedException) {
            e.printStackTrace()
        }
        return mDownloaderThrowable == null
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    override fun onDownloadDone(classpath: Array<File>?) {
        synchronized(mDownloadLock) {
            mDownloaderThrowable = null
            (mDownloadLock as java.lang.Object).notifyAll()
        }
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    override fun onDownloadFailed(throwable: Throwable?) {
        synchronized(mDownloadLock) {
            mDownloaderThrowable = throwable
            (mDownloadLock as java.lang.Object).notifyAll()
        }
    }
}
