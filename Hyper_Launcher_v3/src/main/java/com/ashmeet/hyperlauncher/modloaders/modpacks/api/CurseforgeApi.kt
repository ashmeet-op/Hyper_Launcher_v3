package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import android.util.Log
import com.ashmeet.hyperlauncher.downloader.AcquireableTaskMetadata
import com.ashmeet.hyperlauncher.downloader.Downloader
import com.ashmeet.hyperlauncher.mirrors.DownloadMirror
import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils
import com.ashmeet.hyperlauncher.modloaders.forge.ForgeUtils
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.FabricLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.ForgeLoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.Constants
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.CurseManifest
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModItem
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchFilters
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchResult
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.GsonJsonUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.ZipUtils
import com.google.gson.JsonObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern
import java.util.zip.ZipFile

class CurseforgeApi(apiKey: String) : ModpackApi {

    companion object {
        private val sMcVersionPattern = Pattern.compile("([0-9]+)\\.([0-9]+)\\.?([0-9]+)?")
        private const val ALGO_SHA_1 = 1

        private const val CURSEFORGE_MC_GAME_ID = 432
        private const val CURSEFORGE_MODPACK_CLASS_ID = 4471
        private const val CURSEFORGE_MOD_CLASS_ID = 6
        private const val CURSEFORGE_SORT_RELEVANCY = 1
        private const val CURSEFORGE_PAGINATION_SIZE = 50
        private const val CURSEFORGE_PAGINATION_END_REACHED = -1
        private const val CURSEFORGE_PAGINATION_ERROR = -2
    }

    private val mApiHandler: ApiHandler = ApiHandler("https://api.curseforge.com/v1", apiKey)

    override fun searchMod(searchFilters: SearchFilters, previousPageResult: SearchResult?): SearchResult? {
        var curseforgeSearchResult = previousPageResult as? CurseforgeSearchResult

        val params = HashMap<String, Any?>()
        params["gameId"] = CURSEFORGE_MC_GAME_ID
        params["classId"] = if (searchFilters.isModpack) CURSEFORGE_MODPACK_CLASS_ID else CURSEFORGE_MOD_CLASS_ID
        params["searchFilter"] = searchFilters.name
        params["sortField"] = CURSEFORGE_SORT_RELEVANCY
        params["sortOrder"] = "desc"
        if (!searchFilters.mcVersion.isNullOrEmpty()) {
            params["gameVersion"] = searchFilters.mcVersion
        }
        if (curseforgeSearchResult != null) {
            params["index"] = curseforgeSearchResult.previousOffset
        }

        val response = mApiHandler.get("mods/search", params, JsonObject::class.java) ?: return null
        val dataArray = response.getAsJsonArray("data") ?: return null
        val paginationInfo = response.getAsJsonObject("pagination")
        val modItemList = ArrayList<ModItem>(dataArray.size())

        for (i in 0 until dataArray.size()) {
            val dataElement = dataArray.get(i).asJsonObject
            val allowModDistribution = dataElement.get("allowModDistribution")

            if (allowModDistribution != null && !allowModDistribution.isJsonNull && !allowModDistribution.asBoolean) {
                Log.i("CurseforgeApi", "Skipping modpack ${dataElement.get("name").asString} because curseforge distribution is restricted")
                continue
            }
            val modItem = ModItem(
                Constants.SOURCE_CURSEFORGE,
                searchFilters.isModpack,
                dataElement.get("id").asString,
                dataElement.get("name").asString,
                dataElement.get("summary").asString,
                dataElement.getAsJsonObject("logo").get("thumbnailUrl").asString
            )
            modItemList.add(modItem)
        }

        if (curseforgeSearchResult == null) curseforgeSearchResult = CurseforgeSearchResult()
        curseforgeSearchResult.results = modItemList.toArray(arrayOfNulls<ModItem>(0))
        curseforgeSearchResult.totalResultCount = paginationInfo.get("totalCount").asInt
        curseforgeSearchResult.previousOffset += dataArray.size()
        return curseforgeSearchResult
    }

    override fun getModDetails(item: ModItem): ModDetail? {
        val allModDetails = ArrayList<JsonObject>()
        var index = 0
        while (index != CURSEFORGE_PAGINATION_END_REACHED && index != CURSEFORGE_PAGINATION_ERROR) {
            index = getPaginatedDetails(allModDetails, index, item.id)
        }
        if (index == CURSEFORGE_PAGINATION_ERROR) return null

        val length = allModDetails.size
        val versionNames = Array(length) { "" }
        val mcVersionNames = Array(length) { "" }
        val versionUrls = Array(length) { "" }
        val hashes = Array<String?>(length) { null }

        for (i in allModDetails.indices) {
            val modDetail = allModDetails[i]
            versionNames[i] = modDetail.get("displayName").asString

            val downloadUrl = modDetail.get("downloadUrl")
            versionUrls[i] = downloadUrl.asString

            val gameVersions = modDetail.getAsJsonArray("gameVersions")
            for (jsonElement in gameVersions) {
                val gameVersion = jsonElement.asString
                if (!sMcVersionPattern.matcher(gameVersion).matches()) continue
                mcVersionNames[i] = gameVersion
                break
            }
            hashes[i] = getSha1FromModData(modDetail)
        }
        return ModDetail(item, versionNames, mcVersionNames, versionUrls, hashes.filterNotNull().toTypedArray())
    }

    @Throws(IOException::class)
    override fun installModpack(modDetail: ModDetail, selectedVersion: Int): LoaderInstaller {
        return ModpackInstaller.downloadModpack(modDetail, selectedVersion) { zipFile, instanceDestination ->
            installCurseforgeZip(zipFile, instanceDestination)
        }
    }

    @Throws(IOException::class)
    override fun installLocalModpack(modpackName: String, modpackFile: File, icon: String?): LoaderInstaller {
        return icon?.let {
            ModpackInstaller.installModpack(modpackName, modpackName, modpackFile, it) { zipFile, instanceDestination ->
                installCurseforgeZip(zipFile, instanceDestination)
            }
        }!!
    }

    private fun getPaginatedDetails(objectList: ArrayList<JsonObject>, index: Int, modId: String): Int {
        val params = HashMap<String, Any?>()
        params["index"] = index
        params["pageSize"] = CURSEFORGE_PAGINATION_SIZE

        val response = mApiHandler.get("mods/$modId/files", params, JsonObject::class.java)
        val data =
            GsonJsonUtils.getJsonArraySafe(response, "data") ?: return CURSEFORGE_PAGINATION_ERROR

        for (i in 0 until data.size()) {
            val fileInfo = data.get(i).asJsonObject
            if (fileInfo.get("isServerPack").asBoolean) continue
            objectList.add(fileInfo)
        }
        if (data.size() < CURSEFORGE_PAGINATION_SIZE) {
            return CURSEFORGE_PAGINATION_END_REACHED
        }
        return index + data.size()
    }

    @Throws(IOException::class)
    private fun installCurseforgeZip(zipFile: File, instanceDestination: File): LoaderInstaller? {
        ZipFile(zipFile).use { modpackZipFile ->
            val curseManifest = HyperUtils.GLOBAL_GSON.fromJson(
                HyperUtils.read(ZipUtils.getEntryStream(modpackZipFile, "manifest.json")),
                CurseManifest::class.java
            )
            if (!verifyManifest(curseManifest)) {
                Log.i("CurseforgeApi", "manifest verification failed")
                return null
            }
            try {
                CurseDownloader().start(curseManifest, instanceDestination)
            } catch (e: InterruptedException) {
                throw IOException("Interrupted during CurseForge downloads", e)
            }
            var overridesDir = "overrides"
            if (!curseManifest.overrides.isNullOrEmpty()) overridesDir = curseManifest.overrides!!
            ZipUtils.zipExtract(modpackZipFile, overridesDir, instanceDestination)
            return curseManifest.minecraft?.let { createInfo(it) }
        }
    }

    private fun createInfo(minecraft: CurseManifest.CurseMinecraft): LoaderInstaller? {
        val modLoaders = minecraft.modLoaders ?: return null
        var primaryModLoader: CurseManifest.CurseModLoader? = null
        for (modLoader in modLoaders) {
            if (modLoader.primary) {
                primaryModLoader = modLoader
                break
            }
        }
        if (primaryModLoader == null && modLoaders.isNotEmpty()) primaryModLoader = modLoaders[0]
        val modLoaderId = primaryModLoader?.id ?: return null
        val dashIndex = modLoaderId.indexOf('-')
        if (dashIndex == -1) return null
        val modLoaderName = modLoaderId.substring(0, dashIndex)
        val modLoaderVersion = modLoaderId.substring(dashIndex + 1)
        val mcVersion = minecraft.version ?: return null

        return when (modLoaderName) {
            "forge" -> ForgeLoaderInstaller(ForgeUtils.FORGE_UTILS, mcVersion, modLoaderVersion)
            "fabric" -> FabricLoaderInstaller(FabricUtils.FABRIC_UTILS, mcVersion, modLoaderVersion)
            "neoforge" -> ForgeLoaderInstaller(
                ForgeUtils.NEOFORGE_UTILS,
                mcVersion,
                modLoaderVersion
            )
            else -> null
        }
    }

    @Throws(IOException::class)
    private fun getDownloadUrl(fileMetadata: JsonObject): String {
        if (fileMetadata.get("modId").isJsonNull || fileMetadata.get("id").isJsonNull) {
            throw IOException("Bad metadata schema!")
        }
        val projectID = fileMetadata.get("modId").asLong
        val fileID = fileMetadata.get("id").asLong

        val response = mApiHandler.get("mods/$projectID/files/$fileID/download-url", JsonObject::class.java)
        if (response != null && !response.get("data").isJsonNull) {
            return response.get("data").asString
        }

        return String.format(
            "https://edge.forgecdn.net/files/%s/%s/%s",
            fileID / 1000,
            fileID % 1000,
            fileMetadata.get("fileName").asString
        )
    }

    @Throws(IOException::class)
    private fun checkRequiredFileFields(fileMetadata: JsonObject?) {
        if (fileMetadata == null || fileMetadata.isJsonNull) throw IOException("File metadata is null!")
        val hasProjectId = fileMetadata.has("modId")
        val hasFileId = fileMetadata.has("id")
        val hasLength = fileMetadata.has("fileLength")
        if (!hasProjectId || !hasFileId || !hasLength) {
            val builder = StringBuilder("File metadata is missing the following fields:")
            if (!hasProjectId) builder.append(" modId")
            if (!hasFileId) builder.append(" id")
            if (!hasLength) builder.append(" fileLength")
            throw IOException(builder.toString())
        }
    }

    private fun getFile(projectID: Long, fileID: Long): JsonObject? {
        val response = mApiHandler.get("mods/$projectID/files/$fileID", JsonObject::class.java)
        return GsonJsonUtils.getJsonObjectSafe(response, "data")
    }

    private fun getSha1FromModData(objectVal: JsonObject): String? {
        val hashes = GsonJsonUtils.getJsonArraySafe(objectVal, "hashes") ?: return null
        for (jsonElement in hashes) {
            val jsonObject = GsonJsonUtils.getJsonObjectSafe(jsonElement)
            if (GsonJsonUtils.getIntSafe(jsonObject, "algo", -1) == ALGO_SHA_1) {
                return GsonJsonUtils.getStringSafe(jsonObject, "value")
            }
        }
        return null
    }

    private fun verifyManifest(manifest: CurseManifest?): Boolean {
        if (manifest == null) return false
        if ("minecraftModpack" != manifest.manifestType) return false
        if (manifest.manifestVersion != 1) return false
        if (manifest.minecraft?.version == null) return false
        val modLoaders = manifest.minecraft?.modLoaders ?: return false
        return modLoaders.isNotEmpty()
    }

    class CurseforgeSearchResult : SearchResult() {
        var previousOffset: Int = 0
    }

    inner class CurseDownloader : Downloader(TrackerLayout.INSTALL_MODPACK) {
        @Throws(IOException::class, InterruptedException::class)
        fun start(curseManifest: CurseManifest, instanceDestination: File) {
            val files = curseManifest.files ?: return
            val taskMetadatas = ArrayList<AcquireableTaskMetadata>(files.size)
            for (file in files) {
                taskMetadatas.add(CurseTaskMetadata(file, instanceDestination))
            }
            runDownloads(taskMetadatas)
        }
    }

    inner class CurseTaskMetadata(
        private val mFile: CurseManifest.CurseFile,
        private val mInstanceDestination: File
    ) : AcquireableTaskMetadata(DownloadMirror.DOWNLOAD_CLASS_METADATA) {

        @Throws(IOException::class)
        override fun acquireMetadata() {
            val fileMetadata = getFile(mFile.projectID, mFile.fileID)
            checkRequiredFileFields(fileMetadata)
            val urlStr = getDownloadUrl(fileMetadata!!)
            this.url = URI(urlStr).toURL()
            this.path = File(
                mInstanceDestination,
                "mods/" + URLDecoder.decode(FileUtils.getFileName(urlStr), "UTF-8")
            )
            FileUtils.ensureParentDirectorySilently(this.path)
            this.sha1Hash = getSha1FromModData(fileMetadata)
            this.size = fileMetadata.get("fileLength").asLong
        }
    }
}
