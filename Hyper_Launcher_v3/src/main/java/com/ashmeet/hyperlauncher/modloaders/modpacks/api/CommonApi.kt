package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import android.util.Log
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.Constants
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModItem
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchFilters
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchResult
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Future
import java.util.zip.ZipFile

class CommonApi(curseforgeApiKey: String) : ModpackApi {

    companion object {
        const val PACK_MODRINTH: Byte = 1
        const val PACK_CURSEFORGE: Byte = 2
        const val PACK_UNDEFINED: Byte = 0

        @JvmStatic
        fun checkModpack(outFile: File): Short {
            return try {
                ZipFile(outFile).use { zipFile ->
                    val modrinth = zipFile.getEntry("modrinth.index.json")
                    val curseforge = zipFile.getEntry("manifest.json")
                    if (modrinth != null) return PACK_MODRINTH.toShort()
                    if (curseforge != null) return PACK_CURSEFORGE.toShort()
                    PACK_UNDEFINED.toShort()
                }
            } catch (_: Exception) {
                -1
            }
        }
    }

    private val mCurseforgeApi: ModpackApi?
    private val mModrinthApi: ModpackApi = ModrinthApi()
    private val mModpackApis: Array<ModpackApi>

    init {
        if ("DUMMY" == curseforgeApiKey) {
            mCurseforgeApi = null
            mModpackApis = arrayOf(mModrinthApi)
        } else {
            val curse = CurseforgeApi(curseforgeApiKey)
            mCurseforgeApi = curse
            mModpackApis = arrayOf(mModrinthApi, curse)
        }
    }

    override fun searchMod(searchFilters: SearchFilters, previousPageResult: SearchResult?): SearchResult? {
        var commonApiSearchResult = previousPageResult as? CommonApiSearchResult
        val results: Array<SearchResult?> = commonApiSearchResult?.searchResults
            ?: arrayOfNulls(mModpackApis.size)

        var totalSize = 0
        val futures = arrayOfNulls<Future<*>>(mModpackApis.size)

        for (i in mModpackApis.indices) {
            val res = results[i]
            if (res != null && res.results?.isEmpty() == true) continue
            if (previousPageResult != null && res == null) continue
            futures[i] = HyperApplication.sExecutorService.submit(ApiDownloadTask(i, searchFilters, res))
        }

        if (Thread.interrupted()) {
            cancelAllFutures(futures)
            return null
        }
        var hasSuccessful = false

        for (i in mModpackApis.indices) {
            val future = futures[i] ?: continue
            try {
                val searchResult = future.get() as? SearchResult
                results[i] = searchResult
                if (searchResult != null) {
                    hasSuccessful = true
                } else {
                    continue
                }
                totalSize += searchResult.totalResultCount
            } catch (e: Exception) {
                cancelAllFutures(futures)
                e.printStackTrace()
                return null
            }
        }
        if (!hasSuccessful) return null

        val filteredResults = ArrayList<Array<ModItem>>(results.size)
        for (result in results) {
            val searchResults = result?.results ?: continue
            if (searchResults.isEmpty()) continue
            filteredResults.add(searchResults)
        }
        filteredResults.trimToSize()
        if (Thread.interrupted()) return null

        val concatenatedItems = buildFusedResponse(filteredResults)
        if (Thread.interrupted()) return null

        if (commonApiSearchResult == null) commonApiSearchResult = CommonApiSearchResult()
        commonApiSearchResult.searchResults = results
        commonApiSearchResult.totalResultCount = totalSize
        commonApiSearchResult.results = concatenatedItems
        return commonApiSearchResult
    }

    override fun getModDetails(item: ModItem): ModDetail? {
        Log.i("CommonApi", "Invoking getModDetails on item.apiSource=${item.apiSource} item.title=${item.title}")
        return getModpackApi(item.apiSource).getModDetails(item)
    }

    @Throws(IOException::class)
    override fun installModpack(modDetail: ModDetail, selectedVersion: Int): LoaderInstaller? {
        return getModpackApi(modDetail.apiSource).installModpack(modDetail, selectedVersion)
    }

    @Throws(IOException::class)
    override fun installLocalModpack(modpackName: String, modpackFile: File, icon: String?): LoaderInstaller? {
        return when (checkModpack(modpackFile)) {
            PACK_MODRINTH.toShort() -> mModrinthApi.installLocalModpack(modpackName, modpackFile, icon)
            PACK_CURSEFORGE.toShort() -> {
                val curse = mCurseforgeApi ?: return null
                curse.installLocalModpack(modpackName, modpackFile, icon)
            }
            PACK_UNDEFINED.toShort() -> {
                modpackFile.delete()
                null
            }
            else -> null
        }
    }

    private fun getModpackApi(apiSource: Int): ModpackApi {
        return when (apiSource) {
            Constants.SOURCE_MODRINTH -> mModrinthApi
            Constants.SOURCE_CURSEFORGE -> mCurseforgeApi ?: throw UnsupportedOperationException("CurseForge API not initialized")
            else -> throw UnsupportedOperationException("Unknown API source: $apiSource")
        }
    }

    private fun buildFusedResponse(modMatrix: List<Array<ModItem>>): Array<ModItem> {
        var totalSize = 0
        var maxLength = 0
        for (array in modMatrix) {
            totalSize += array.size
            if (array.size > maxLength) maxLength = array.size
        }

        val fusedItems = arrayOfNulls<ModItem>(totalSize)
        var mergedIndex = 0

        for (i in 0 until maxLength) {
            for (matrix in modMatrix) {
                if (i < matrix.size) {
                    fusedItems[mergedIndex] = matrix[i]
                    mergedIndex++
                }
            }
        }
        return fusedItems.filterNotNull().toTypedArray()
    }

    private fun cancelAllFutures(futures: Array<Future<*>?>) {
        for (future in futures) {
            future?.cancel(true)
        }
    }

    private inner class ApiDownloadTask(
        private val mModApi: Int,
        private val mSearchFilters: SearchFilters,
        private val mPreviousPageResult: SearchResult?
    ) : Callable<SearchResult?> {
        override fun call(): SearchResult? {
            return mModpackApis[mModApi].searchMod(mSearchFilters, mPreviousPageResult)
        }
    }

    class CommonApiSearchResult : SearchResult() {
        var searchResults: Array<SearchResult?> = emptyArray()
    }
}
