package com.ashmeet.hyperlauncher.instances

import android.util.Log
import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils
import com.ashmeet.hyperlauncher.modloaders.forge.ForgeUtils
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.FabricLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.ForgeLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.ashmeet.hyperlauncher.utils.ZipUtils
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

object MMCInstanceImporter {

    @JvmStatic
    fun isMMCInstance(zipFile: File): Boolean {
        try {
            ZipFile(zipFile).use { zip ->
                return findEntry(zip) != null
            }
        } catch (_: IOException) {
            return false
        }
    }

    private fun findEntry(zip: ZipFile): ZipEntry? {
        val entry = zip.getEntry("instance.cfg")
        if (entry != null) return entry

        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (!e.isDirectory && e.name.endsWith("/instance.cfg")) {
                return e
            }
        }
        return null
    }

    @Throws(IOException::class)
    @JvmStatic
    fun importInstance(suggestedName: String?, zipFile: File) {
        ZipFile(zipFile).use { zip ->
            val configEntry = findEntry(zip) ?: throw IOException("Not a valid MultiMC instance (instance.cfg missing)")

            var rootPath = ""
            if (configEntry.name.contains("/")) {
                rootPath = configEntry.name.substring(0, configEntry.name.lastIndexOf('/') + 1)
            }

            val config = parseConfig(zip.getInputStream(configEntry))
            var instanceName = config["name"]
            if (instanceName.isNullOrEmpty()) instanceName = suggestedName

            var mcVersion: String? = null
            var loaderInstaller: LoaderInstaller? = null

            val packEntry = zip.getEntry(rootPath + "mmc-pack.json")
            if (packEntry != null) {
                val pack = JSONUtils.readFromStream(zip.getInputStream(packEntry), MMCPack::class.java)
                if (pack.components != null) {
                    for (comp in pack.components!!) {
                        when (comp.uid) {
                            "net.minecraft" -> mcVersion = comp.version
                            "net.fabricmc.fabric-loader" -> {
                                checkNotNull(mcVersion)
                                loaderInstaller = FabricLoaderInstaller(FabricUtils.FABRIC_UTILS,
                                    mcVersion, comp.version!!)
                            }
                            "net.minecraftforge" -> {
                                checkNotNull(mcVersion)
                                loaderInstaller = ForgeLoaderInstaller(ForgeUtils.FORGE_UTILS,
                                    mcVersion, comp.version!!)
                            }
                            "org.quiltmc.quilt-loader" -> {
                                checkNotNull(mcVersion)
                                loaderInstaller = FabricLoaderInstaller(FabricUtils.QUILT_UTILS,
                                    mcVersion, comp.version!!)
                            }
                        }
                    }
                }
            }

            if (mcVersion == null) {
                mcVersion = config["IntendedVersion"]
                if (mcVersion == null) mcVersion = "1.20.1"
            }

            val finalMcVersion = mcVersion
            val finalLoaderInstaller = loaderInstaller
            val finalName = instanceName

            val instance = Instances.createInstance({ i ->
                i.name = finalName
                i.versionId = finalLoaderInstaller?.getVersionId() ?: finalMcVersion
            }, "mmc")

            var dotMinecraft = "$rootPath.minecraft/"
            if (zip.getEntry(dotMinecraft) == null) {
                dotMinecraft = rootPath + "minecraft/"
            }

            if (zip.getEntry(dotMinecraft) != null) {
                ZipUtils.zipExtract(zip, dotMinecraft, instance.gameDirectory)
            } else {
                Log.w("MMCImporter", "No .minecraft or minecraft folder found in MMC instance")
            }

            instance.write()
            Instances.setSelectedInstance(instance)
        }
    }

    @Throws(IOException::class)
    private fun parseConfig(isStream: InputStream): Map<String, String> {
        val map = HashMap<String, String>()
        BufferedReader(InputStreamReader(isStream)).use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val eq = line!!.indexOf('=')
                if (eq > 0) {
                    map[line.substring(0, eq).trim()] = line.substring(eq + 1).trim()
                }
            }
        }
        return map
    }

    private class MMCPack {
        @JvmField
        var components: Array<Component>? = null

        class Component {
            @JvmField
            var uid: String? = null
            @JvmField
            var version: String? = null
        }
    }
}
