package com.ashmeet.hyperlauncher.modloaders.forge

import android.util.Log
import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.modloaders.common.ComparableVersionString
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import org.xml.sax.InputSource
import java.io.File
import java.io.IOException
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

abstract class ForgeUtils protected constructor(
    val name: String,
    private val mCachePrefix: String,
    val iconName: String,
    private val mVersionResolver: String,
    private val mMetadataUrl: String,
    private val mInstallerUrl: String,
    val isVersionOrderInversed: Boolean
) {
    companion object {
        @JvmField
        val FORGE_UTILS: ForgeUtils = ForgeImpl()
        @JvmField
        val NEOFORGE_UTILS: ForgeUtils = NeoforgeImpl()

        private fun getMcVersionForNeoVersion(neoVersion: String): String {
            return try {
                val firstIndex = neoVersion.indexOf('.')
                val secondIndex = neoVersion.indexOf('.', firstIndex + 1)
                if (firstIndex == -1 || secondIndex == -1) {
                    Log.e("NeoforgeUtils", "Failed to parse neoforge version: $neoVersion; not enough '.' found")
                }
                "1." + neoVersion.substring(0, secondIndex)
            } catch (e: StringIndexOutOfBoundsException) {
                Log.e("NeoforgeUtils", "Failed to parse neoforge version: $neoVersion", e)
                neoVersion
            }
        }
    }

    open fun downloadVersions(): List<String> {
        val saxParser = try {
            val parserFactory = SAXParserFactory.newInstance()
            parserFactory.newSAXParser()
        } catch (e: Exception) {
            e.printStackTrace()
            return emptyList()
        }
        return try {
            DownloadUtils.downloadStringCached(
                mMetadataUrl,
                mCachePrefix + "_versions"
            ) { input ->
                try {
                    val handler = ForgeVersion()
                    saxParser.parse(InputSource(StringReader(input)), handler)
                    handler.versions ?: emptyList()
                } catch (e: Exception) {
                    throw DownloadUtils.ParseException(e)
                }
            }
        } catch (e: DownloadUtils.ParseException) {
            e.printStackTrace()
            emptyList()
        }
    }

    fun getInstallerUrl(version: String): String {
        return String.format(mInstallerUrl, version)
    }

    @Throws(IOException::class)
    fun createInstaller(gameVersion: String, modLoaderVersion: String): InstanceInstaller? {
        val versions = downloadVersions()
        if (versions.isEmpty()) return null
        val versionStart = String.format(mVersionResolver, gameVersion, modLoaderVersion)
        for (versionName in versions) {
            if (!versionName.startsWith(versionStart)) continue
            return createInstaller(versionName)
        }
        return null
    }

    @Throws(IOException::class)
    fun createInstaller(fullVersion: String): InstanceInstaller {
        val downloadUrl = getInstallerUrl(fullVersion)
        var hash: String? = null
        try {
            hash = DownloadUtils.downloadString("$downloadUrl.sha1")
        } catch (_: IOException) {
            Log.w("ForgeUtils", "Failed to download SHA1 for $downloadUrl, proceeding without SHA1 check")
        }
        val installerLocation = File(HyperUtils.DIR_CACHE, "$mCachePrefix-installer-$fullVersion.jar")
        val instanceInstaller = InstanceInstaller()
        instanceInstaller.commandLineArgs = listOf(
            "-Duser.language=en",
            "-Duser.country=US",
            "-javaagent:" + HyperUtils.DIR_DATA + "/forge_installer/forge_installer.jar"
        )
        instanceInstaller.installerJar = installerLocation.absolutePath
        instanceInstaller.installerSha1 = hash
        instanceInstaller.installerDownloadUrl = downloadUrl
        return instanceInstaller
    }

    abstract fun processVersionString(version: String?): String?
    abstract fun shouldSkipVersion(version: String?): Boolean

    private class ForgeImpl : ForgeUtils(
        "Forge",
        "forge",
        "forge",
        $$"%1$s-%2$s",
        "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml",
        $$"https://maven.minecraftforge.net/net/minecraftforge/forge/%%1$s/forge-%%1$s-installer.jar",
        false
    ) {
        override fun processVersionString(version: String?): String? {
            if (version == null) return null
            val dashIndex = version.indexOf("-")
            return if (dashIndex != -1) version.substring(0, dashIndex) else version
        }

        override fun shouldSkipVersion(version: String?): Boolean {
            return false
        }
    }

    private class NeoforgeImpl : ForgeUtils(
        "NeoForge",
        "neoforge",
        "neoforge",
        $$"%2$s",
        "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml",
        $$"https://maven.neoforged.net/releases/net/neoforged/neoforge/%%1$s/neoforge-%%1$s-installer.jar",
        true
    ) {
        override fun processVersionString(version: String?): String? {
            return if (version != null) ComparableVersionString.parse(getMcVersionForNeoVersion(version)).getProper() else null
        }

        override fun shouldSkipVersion(version: String?): Boolean {
            return version?.startsWith("0") == true
        }
    }
}
