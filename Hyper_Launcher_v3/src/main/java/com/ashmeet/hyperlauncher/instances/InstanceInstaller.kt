package com.ashmeet.hyperlauncher.instances

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.os.Bundle
import com.ashmeet.hyperlauncher.downloader.DownloaderWrapper
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.activity.LauncherActivity
import com.ashmeet.hyperlauncher.awt.AWTActivity
import com.ashmeet.hyperlauncher.context.ContextExecutor
import com.ashmeet.hyperlauncher.context.ContextExecutorTask
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.instances.profiles.ProfileWatcher
import com.ashmeet.hyperlauncher.modloaders.optifine.OFDownloadPageScraper
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.ashmeet.hyperlauncher.utils.NotificationUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.util.Objects

class InstanceInstaller : ContextExecutorTask {
    @JvmField
    var installerJar: String? = null
    private var installerJarFile: File? = null
    private var mTransformedUrl: String? = null
    @JvmField
    var commandLineArgs: List<String>? = null
    @JvmField
    var installerUrlTransformer: String? = null
    @JvmField
    var installerDownloadUrl: String? = null
    @JvmField
    var installerSha1: String? = null

    private fun installerJar(): File {
        if (installerJarFile == null) installerJarFile = File(installerJar!!)
        return installerJarFile!!
    }

    @Throws(IOException::class)
    private fun installerDownloadUrl(): String {
        if (mTransformedUrl != null) return mTransformedUrl!!
        val newUrl = if ("optifine" == installerUrlTransformer) {
            OFDownloadPageScraper.run(installerDownloadUrl) ?: installerDownloadUrl!!
        } else {
            installerDownloadUrl!!
        }
        mTransformedUrl = newUrl
        return newUrl
    }

    @Throws(IOException::class)
    private fun writeLastInstaller() {
        JSONUtils.writeToFile(sLastInstallInfo, this)
    }

    @Throws(IOException::class)
    fun threadedStart() {
        try {
            val buffer = ByteArray(8192)
            val wrapper = DownloaderWrapper(
                R.string.mcl_launch_downloading_progress, TrackerLayout.INSTANCE_INSTALL,
            )
            wrapper.extraString = installerJar().name
            DownloadUtils.ensureSha1(installerJar(), installerSha1) {
                DownloadUtils.downloadFileMonitored(installerDownloadUrl(), installerJar(), buffer, wrapper)
                null
            }
            ContextExecutor.execute(this)
        } finally {
            TrackerLayout.clearTracker(TrackerLayout.INSTANCE_INSTALL)
        }
    }

    fun start() {
        TrackerLayout.setTracker(TrackerLayout.INSTANCE_INSTALL, 0)
        HyperApplication.sExecutorService.execute {
            try {
                threadedStart()
            } catch (e: Exception) {
                HyperUtils.showErrorRemote(e)
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        val otherInstance = (other as? InstanceInstaller) ?: return false
        return (installerJar == otherInstance.installerJar &&
                commandLineArgs == otherInstance.commandLineArgs &&
                installerDownloadUrl == otherInstance.installerDownloadUrl &&
                installerUrlTransformer == otherInstance.installerUrlTransformer &&
                installerSha1 == otherInstance.installerSha1)
    }

    override fun hashCode(): Int {
        return Objects.hash(installerJar, commandLineArgs, installerDownloadUrl, installerUrlTransformer, installerSha1)
    }

    private val isTrustedInstaller: Boolean
        get() {
            for (frontTrusted in TRUSTED_URLS) {
                if (installerDownloadUrl!!.startsWith(frontTrusted)) return true
            }
            return false
        }

    override fun executeWithActivity(activity: Activity) {
        try {
            ProfileWatcher.installDefaultProfiles(activity.assets)
            writeLastInstaller()
        } catch (e: Exception) {
            HyperUtils.showError(activity, e)
            return
        }
        val intent = Intent(activity, AWTActivity::class.java)
        val extras = Bundle()
        extras.putStringArrayList("javaArgs", commandLineArgs?.let { ArrayList(it) })
        extras.putString("modPath", installerJar)
        extras.putBoolean("trusted", isTrustedInstaller)
        intent.putExtras(extras)
        activity.startActivity(intent)
    }

    override fun executeWithApplication(context: Context) {
        HyperUtils.runOnUiThread {
            NotificationUtils.sendBasicNotification(
                context,
                R.string.modpack_install_notification_title,
                R.string.modpack_install_notification_success,
                Intent(context, LauncherActivity::class.java),
                NotificationUtils.PENDINGINTENT_CODE_DOWNLOAD_SERVICE,
                NotificationUtils.NOTIFICATION_ID_DOWNLOAD_LISTENER,
            )
        }
    }

    companion object {
        private val sLastInstallInfo = File(HyperUtils.DIR_CACHE, "last_installer.json")

        private val TRUSTED_URLS = arrayOf(
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/",
            "https://maven.minecraftforge.net/net/minecraftforge/forge/",
            "https://optifine.net/adloadx",
        )

        @Throws(IOException::class)
        @JvmStatic
        fun postInstallCheck(assetManager: AssetManager) {
            if (!sLastInstallInfo.exists() || !sLastInstallInfo.isFile) return
            val lastInstaller = JSONUtils.readFromFile(sLastInstallInfo, InstanceInstaller::class.java)
            if (!sLastInstallInfo.delete()) throw IOException("Failed to delete mod installer info")
            val targetVersionId = ProfileWatcher.consumePendingVersion(assetManager) ?: return
            for (instance in Instances.loadAllInstances()) {
                if (lastInstaller != instance.installer) continue
                instance.installer = null
                instance.versionId = targetVersionId
                instance.write()
            }
            ExtraCore.setValue(ExtraConstants.REFRESH_VERSION_SPINNER, null)
        }

        @JvmStatic
        fun postInstallCheck(context: Context) {
            try {
                postInstallCheck(context.assets)
            } catch (e: Exception) {
                HyperUtils.showError(context, e)
            }
        }
   }
}
