package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import com.ashmeet.hyperlauncher.downloader.Downloader
import com.ashmeet.hyperlauncher.downloader.TaskMetadata
import com.ashmeet.hyperlauncher.mirrors.DownloadMirror
import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils
import com.ashmeet.hyperlauncher.modloaders.forge.ForgeUtils
import com.ashmeet.hyperlauncher.modloaders.lwjgl3ify.Lwjgl3ifyUtils
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.FabricLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.ForgeLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.Lwjgl3ifyLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.NoneLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.Constants
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModItem
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModrinthIndex
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchFilters
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchResult
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.ZipUtils
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.zip.ZipFile

class ModrinthApi : ModpackApi {
    private val mApiHandler: ApiHandler = ApiHandler("https://api.modrinth.com/v2")

    override fun searchMod(searchFilters: SearchFilters, previousPageResult: SearchResult?): SearchResult? {
        var modrinthSearchResult = previousPageResult as? ModrinthSearchResult

        if (modrinthSearchResult != null && modrinthSearchResult.previousOffset >= modrinthSearchResult.totalResultCount) {
            return ModrinthSearchResult().apply {
                results = emptyArray()
                totalResultCount = modrinthSearchResult.totalResultCount
                previousOffset = modrinthSearchResult.previousOffset
            }
        }

        val params = HashMap<String, Any?>()
        val facetString = StringBuilder().apply {
            append("[")
            append(String.format("[\"project_type:%s\"]", if (searchFilters.isModpack) "modpack" else "mod"))
            if (!searchFilters.mcVersion.isNullOrEmpty()) {
                append(String.format(",[\"versions:%s\"]", searchFilters.mcVersion))
            }
            append("]")
        }
        params["facets"] = facetString.toString()
        params["query"] = searchFilters.name
        params["limit"] = 50
        params["index"] = "relevance"
        if (modrinthSearchResult != null) {
            params["offset"] = modrinthSearchResult.previousOffset
        }

        val response = mApiHandler.get("search", params, JsonObject::class.java) ?: return null
        val responseHits = response.getAsJsonArray("hits") ?: return null

        val items = arrayOfNulls<ModItem>(responseHits.size())
        for (i in 0 until responseHits.size()) {
            val hit = responseHits.get(i).asJsonObject
            items[i] = ModItem(
                Constants.SOURCE_MODRINTH,
                hit.get("project_type").asString == "modpack",
                hit.get("project_id").asString,
                hit.get("title").asString,
                hit.get("description").asString,
                hit.get("icon_url").asString
            )
        }
        if (modrinthSearchResult == null) modrinthSearchResult = ModrinthSearchResult()
        modrinthSearchResult.previousOffset += responseHits.size()
        modrinthSearchResult.results = items.filterNotNull().toTypedArray()
        modrinthSearchResult.totalResultCount = response.get("total_hits").asInt
        return modrinthSearchResult
    }

    override fun getModDetails(item: ModItem): ModDetail? {
        val response = mApiHandler.get("project/${item.id}/version", JsonArray::class.java) ?: return null
        val names = Array(response.size()) { "" }
        val mcNames = Array(response.size()) { "" }
        val urls = Array(response.size()) { "" }
        val hashes = Array<String?>(response.size()) { null }

        for (i in 0 until response.size()) {
            val version = response.get(i).asJsonObject
            names[i] = version.get("name").asString
            mcNames[i] = version.get("game_versions").asJsonArray.get(0).asString
            urls[i] = version.get("files").asJsonArray.get(0).asJsonObject.get("url").asString

            val hashesMap = version.getAsJsonArray("files").get(0).asJsonObject.get("hashes")?.asJsonObject
            if (hashesMap?.get("sha1") == null) {
                hashes[i] = null
                continue
            }
            hashes[i] = hashesMap.get("sha1").asString
        }

        return ModDetail(item, names, mcNames, urls, hashes.filterNotNull().toTypedArray())
    }

    @Throws(IOException::class)
    override fun installModpack(modDetail: ModDetail, selectedVersion: Int): LoaderInstaller {
        return ModpackInstaller.downloadModpack(modDetail, selectedVersion) { mrpackFile, instanceDestination ->
            installMrpack(mrpackFile, instanceDestination)
        }
    }

    @Throws(IOException::class)
    override fun installLocalModpack(modpackName: String, modpackFile: File, icon: String?): LoaderInstaller {
        return icon?.let {
            ModpackInstaller.installModpack(modpackName, modpackName, modpackFile, it) { mrpackFile, instanceDestination ->
                installMrpack(mrpackFile, instanceDestination)
            }
        }!!
    }

    @Throws(IOException::class)
    private fun installMrpack(mrpackFile: File, instanceDestination: File): LoaderInstaller? {
        ZipFile(mrpackFile).use { modpackZipFile ->
            val modrinthIndex = HyperUtils.GLOBAL_GSON.fromJson(
                HyperUtils.read(ZipUtils.getEntryStream(modpackZipFile, "modrinth.index.json")),
                ModrinthIndex::class.java
            )
            try {
                modrinthIndex.files?.let { ModrinthDownloader().startDownloads(it, instanceDestination) }
            } catch (e: InterruptedException) {
                throw IOException("Interrupted during Modrinth downloads", e)
            }
            TrackerLayout.setTracker(TrackerLayout.INSTALL_MODPACK, 0, R.string.modpack_download_applying_overrides, 1, 2)
            ZipUtils.zipExtract(modpackZipFile, "overrides/", instanceDestination)
            TrackerLayout.setTracker(TrackerLayout.INSTALL_MODPACK, 50, R.string.modpack_download_applying_overrides, 2, 2)
            ZipUtils.zipExtract(modpackZipFile, "client-overrides/", instanceDestination)
            return createInfo(modrinthIndex, instanceDestination)
        }
    }

    companion object {
        @Throws(IOException::class)
        private fun createInfo(modrinthIndex: ModrinthIndex?, installDestination: File): LoaderInstaller? {
            if (modrinthIndex == null) return null
            val dependencies = modrinthIndex.dependencies ?: return null
            val mcVersion = dependencies["minecraft"] ?: return null

            val forgeVer = dependencies["forge"]
            if (forgeVer != null) {
                return ForgeLoaderInstaller(ForgeUtils.FORGE_UTILS, mcVersion, forgeVer)
            }
            val fabricVer = dependencies["fabric-loader"]
            if (fabricVer != null) {
                return FabricLoaderInstaller(FabricUtils.FABRIC_UTILS, mcVersion, fabricVer)
            }
            val quiltVer = dependencies["quilt-loader"]
            if (quiltVer != null) {
                return FabricLoaderInstaller(FabricUtils.QUILT_UTILS, mcVersion, quiltVer)
            }
            val neoforgeVer = dependencies["neoforge"]
            if (neoforgeVer != null) {
                return ForgeLoaderInstaller(ForgeUtils.NEOFORGE_UTILS, mcVersion, neoforgeVer)
            }
            if (dependencies.size == 1) {
                val lwjgl3ifyJar = Lwjgl3ifyUtils.detectLwjgl3ifyJar(installDestination)
                return if (lwjgl3ifyJar != null) {
                    Lwjgl3ifyLoaderInstaller(lwjgl3ifyJar)
                } else {
                    NoneLoaderInstaller(mcVersion)
                }
            }
            return null
        }
    }

    class ModrinthSearchResult : SearchResult() {
        var previousOffset: Int = 0
    }

    internal class ModrinthDownloader : Downloader(TrackerLayout.INSTALL_MODPACK) {
        @Throws(IOException::class, InterruptedException::class)
        fun startDownloads(indexFiles: Array<ModrinthIndex.ModrinthIndexFile>, instanceDestination: File) {
            val absoluteInstancePath = instanceDestination.absolutePath
            val taskMetadatas = ArrayList<TaskMetadata>(indexFiles.size)
            for (file in indexFiles) {
                val filePath = file.path ?: continue
                val targetPath = File(instanceDestination, filePath)
                if (!targetPath.absolutePath.startsWith(absoluteInstancePath)) {
                    throw IOException("Bad path!")
                }
                FileUtils.ensureParentDirectory(targetPath)
                val downloads = file.downloads ?: continue
                if (downloads.isEmpty()) continue
                val sha1 = file.hashes?.sha1 ?: ""
                taskMetadatas.add(
                    TaskMetadata(
                        targetPath,
                        URI(downloads[0]).toURL(),
                        file.fileSize.toLong(),
                        sha1,
                        DownloadMirror.DOWNLOAD_CLASS_NONE
                    )
                )
            }
            runDownloads(taskMetadatas)
        }
    }
}
