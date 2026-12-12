package com.ashmeet.hyperlauncher.modloaders.optifine

import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File
import java.io.IOException
import java.util.Objects

class OptiFineUtils {
    class OptiFineVersions {
        var gameVersions: MutableList<String> = mutableListOf()
        var optifineVersions: MutableList<List<OptiFineVersion>> = mutableListOf()
    }

    class OptiFineVersion {
        var gameVersion: String = ""
        var versionName: String = ""
        var downloadUrl: String = ""
    }

    companion object {
        @Throws(IOException::class)
        fun downloadOptiFineVersions(): OptiFineVersions {
            return try {
                DownloadUtils.downloadStringCached(
                    "https://optifine.net/downloads",
                    "of_downloads_page",
                    OptiFineScraper()
                )
            } catch (e: DownloadUtils.ParseException) {
                e.printStackTrace()
                OptiFineVersions()
            }
        }

        fun createInstaller(version: OptiFineVersion): InstanceInstaller {
            val installerHash = Objects.hash(version.versionName, version.gameVersion)
            val installerLocation = File(HyperUtils.DIR_CACHE, "optifine-installer-$installerHash.jar")
            val instanceInstaller = InstanceInstaller()
            instanceInstaller.installerUrlTransformer = "optifine"
            instanceInstaller.installerDownloadUrl = version.downloadUrl
            instanceInstaller.installerJar = installerLocation.absolutePath
            instanceInstaller.commandLineArgs = listOf("-javaagent:" + HyperUtils.DIR_DATA + "/forge_installer/forge_installer.jar=OF")
            return instanceInstaller
        }
    }
}
