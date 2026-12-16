package com.ashmeet.hyperlauncher.modloaders.lwjgl3ify

import com.ashmeet.hyperlauncher.downloader.metadata.JVersionList
import com.ashmeet.hyperlauncher.tasks.HyperDownloader
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class Lwjgl3ifyUtils {
    companion object {
        private const val RELAUNCHER_JSON_PATH = "me/eigenraven/lwjgl3ify/relauncher/version.json"

        @JvmStatic
        @Throws(IOException::class)
        fun detectLwjgl3ifyJar(instanceDir: File): File? {
            val modsDir = File(instanceDir, "mods")
            val lwjgl3ifyJars = modsDir.listFiles { file ->
                if (!file.isFile) return@listFiles false
                val name = file.name
                name.startsWith("lwjgl3ify-") && name.endsWith(".jar")
            }
            if (lwjgl3ifyJars == null || lwjgl3ifyJars.isEmpty()) return null
            if (lwjgl3ifyJars.size > 1) {
                throw IOException("Malformed modpack: multiple lwjgl3ify JARs detected")
            }
            return lwjgl3ifyJars[0]
        }

        @JvmStatic
        @Throws(IOException::class)
        private fun findRelauncherEntry(zipInputStream: ZipInputStream): Boolean {
            var entry: ZipEntry?
            while (zipInputStream.nextEntry.also { entry = it } != null) {
                val entryName = entry?.name
                if (entryName == RELAUNCHER_JSON_PATH) return true
            }
            return false
        }

        @JvmStatic
        @Throws(IOException::class)
        fun installRelauncherVersionJson(jarPath: File): String? {
            val versionContent: String
            FileInputStream(jarPath).use { fileInputStream ->
                ZipInputStream(fileInputStream).use { zipInputStream ->
                    if (!findRelauncherEntry(zipInputStream)) {
                        throw IOException("Failed to find relauncher version.json")
                    }
                    versionContent = HyperUtils.read(zipInputStream)
                }
            }
            val properties = HyperUtils.GLOBAL_GSON.fromJson(versionContent, JVersionList.FileProperties::class.java)
            if (properties?.id == null) return null
            val versionFile = HyperDownloader.createGameJsonPath(properties.id)
            FileUtils.ensureParentDirectory(versionFile)
            HyperUtils.write(versionFile, versionContent)
            return properties.id
        }
    }
}
