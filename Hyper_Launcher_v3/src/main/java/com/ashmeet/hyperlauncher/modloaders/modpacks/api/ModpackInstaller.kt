package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import android.util.Log
import com.ashmeet.hyperlauncher.downloader.DownloaderWrapper
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.cache.ModIconCache
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.util.Locale

object ModpackInstaller {

    @JvmStatic
    @Throws(IOException::class)
    fun installModpack(
        modpackName: String,
        title: String,
        modpackFile: File,
        icon: String,
        installFunction: InstallFunction
    ): LoaderInstaller {
        val shortName = modpackName.substring(0, 16.coerceAtMost(modpackName.length))
        val instance = Instances.createInstance({ i -> i.name = title }, shortName)
        val loaderInstaller: LoaderInstaller?
        try {
            loaderInstaller = installFunction.installModpack(modpackFile, instance.gameDirectory)
                ?: throw IOException("Unknown modpack mod loader information")

            if (loaderInstaller.requiresGuiInstallation()) {
                val instanceInstaller = loaderInstaller.createInstaller()
                    ?: throw IOException("Failed to prepare data for instance installation")
                instance.installer = instanceInstaller
            } else {
                val versionId = loaderInstaller.installHeadlessly()
                    ?: throw IOException("Unknown mod loader version")
                instance.versionId = versionId
            }
            instance.write()
            ModIconCache.writeInstanceImage(instance, icon)

            Instances.setSelectedInstance(instance)
            if (loaderInstaller.requiresGuiInstallation()) {
                instance.installer?.start()
            }
        } catch (e: IOException) {
            Instances.removeInstance(instance)
            throw e
        } finally {
            modpackFile.delete()
            TrackerLayout.clearTracker(TrackerLayout.INSTALL_MODPACK)
        }

        return loaderInstaller
    }

    @JvmStatic
    @Throws(IOException::class)
    fun downloadModpack(
        modDetail: ModDetail,
        selectedVersion: Int,
        installFunction: InstallFunction
    ): LoaderInstaller {
        val versionUrl = modDetail.versionUrls[selectedVersion]
        val versionHash = modDetail.versionHashes?.getOrNull(selectedVersion)
        var modpackName = (modDetail.title.lowercase(Locale.ROOT) + " " + modDetail.versionNames[selectedVersion])
            .trim().replace("[\\\\/:*?\"<>| \\t\\n]".toRegex(), "_")
        val name = modDetail.title
        val icon = modDetail.getIconCacheTag()

        val imageUrl = modDetail.imageUrl
        if (!imageUrl.isNullOrEmpty()) {
            val cacheDir = ModIconCache.getImageCachePath()
            val iconFile = File(cacheDir, "$icon.ca")
            if (!iconFile.exists()) {
                try {
                    FileUtils.ensureDirectorySilently(cacheDir)
                    DownloadUtils.downloadFile(imageUrl, iconFile)
                } catch (e: IOException) {
                    Log.e("ModpackInstaller", "Failed to download modpack icon", e)
                }
            }
        }

        if (versionHash != null) {
            modpackName += "_$versionHash"
        }

        if (modpackName.length > 255) {
            modpackName = modpackName.substring(0, 255)
        }

        val modpackFile = File(HyperUtils.DIR_CACHE, "$modpackName.cf")
        val downloadBuffer = ByteArray(8192)

        try {
            DownloadUtils.ensureSha1(modpackFile, versionHash) {
                DownloadUtils.downloadFileMonitored(
                    versionUrl,
                    modpackFile,
                    downloadBuffer,
                    DownloaderWrapper(
                        R.string.modpack_download_downloading_metadata,
                        TrackerLayout.INSTALL_MODPACK
                    )
                )
                null
            }
        } catch (e: IOException) {
            modpackFile.delete()
            throw e
        }

        return installModpack(modpackName, name, modpackFile, icon, installFunction)
    }

    fun interface InstallFunction {
        @Throws(IOException::class)
        fun installModpack(modpackFile: File, instanceDestination: File): LoaderInstaller?
    }
}
