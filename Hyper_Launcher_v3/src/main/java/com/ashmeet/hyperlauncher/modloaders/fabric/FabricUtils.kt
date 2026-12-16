package com.ashmeet.hyperlauncher.modloaders.fabric

import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class FabricUtils private constructor(
    private val mApiUrl: String,
    private val mCachePrefix: String,
    val name: String,
    val iconName: String
) {
    companion object {
        @JvmField
        val FABRIC_UTILS = FabricUtils("https://meta.fabricmc.net/v2", "fabric", "Fabric", "fabric")
        @JvmField
        val QUILT_UTILS = FabricUtils("https://meta.quiltmc.org/v3", "quilt", "Quilt", "quilt")
        @JvmField
        val LEGACY_FABRIC_UTILS = FabricUtils("https://meta.legacyfabric.net/v2", "legacy_fabric", "Legacy Fabric", "fabric")

        private const val LOADER_METADATA_URL = "%s/versions/loader"
        private const val GAME_METADATA_URL = "%s/versions/game"
        private const val JSON_DOWNLOAD_URL = "%s/versions/loader/%s/%s/profile/json"

        private fun deserializeLoaderVersions(input: String): Array<FabricVersion> {
            try {
                val jsonArray = JSONArray(input)
                val fabricVersions = arrayOfNulls<FabricVersion>(jsonArray.length())
                for (i in 0 until jsonArray.length()) {
                    var jsonObject = jsonArray.getJSONObject(i)
                    if (jsonObject.has("loader")) {
                        jsonObject = jsonObject.getJSONObject("loader")
                    }
                    val fabricVersion = FabricVersion()
                    fabricVersion.version = jsonObject.getString("version")
                    fabricVersion.stable = if (jsonObject.has("stable")) {
                        jsonObject.getBoolean("stable")
                    } else {
                        !fabricVersion.version.contains("beta")
                    }
                    fabricVersions[i] = fabricVersion
                }
                return fabricVersions.filterNotNull().toTypedArray()
            } catch (e: Exception) {
                e.printStackTrace()
                throw DownloadUtils.ParseException(e)
            }
        }

        private fun deserializeRawVersions(jsonArrayIn: String): Array<FabricVersion> {
            try {
                val jsonArray = JSONArray(jsonArrayIn)
                val fabricVersions = arrayOfNulls<FabricVersion>(jsonArray.length())
                for (i in 0 until jsonArray.length()) {
                    val jsonObject = jsonArray.getJSONObject(i)
                    val fabricVersion = FabricVersion()
                    fabricVersion.version = jsonObject.getString("version")
                    fabricVersion.stable = if (jsonObject.has("stable")) {
                        jsonObject.getBoolean("stable")
                    } else {
                        val ver = fabricVersion.version.lowercase()
                        !ver.contains("w") && !ver.contains("pre") && !ver.contains("rc") && !ver.contains("snapshot") && !ver.contains("beta") && !ver.contains("alpha")
                    }
                    fabricVersions[i] = fabricVersion
                }
                return fabricVersions.filterNotNull().toTypedArray()
            } catch (e: Exception) {
                e.printStackTrace()
                throw DownloadUtils.ParseException(e)
            }
        }
    }

    fun downloadGameVersions(): Array<FabricVersion>? {
        return try {
            DownloadUtils.downloadStringCached(
                String.format(GAME_METADATA_URL, mApiUrl),
                mCachePrefix + "_game_versions"
            ) { json -> deserializeRawVersions(json) }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun downloadLoaderVersions(): Array<FabricVersion>? {
        return try {
            DownloadUtils.downloadStringCached(
                String.format(LOADER_METADATA_URL, mApiUrl),
                mCachePrefix + "_loader_versions"
            ) { input ->
                try {
                    deserializeLoaderVersions(input)
                } catch (e: JSONException) {
                    throw DownloadUtils.ParseException(e)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun createJsonDownloadUrl(gameVersion: String, loaderVersion: String): String {
        val encodedGame = URLEncoder.encode(gameVersion, StandardCharsets.UTF_8.toString())
        val encodedLoader = URLEncoder.encode(loaderVersion, StandardCharsets.UTF_8.toString())
        return String.format(JSON_DOWNLOAD_URL, mApiUrl, encodedGame, encodedLoader)
    }

    fun install(gameVersion: String, loaderVersion: String): String? {
        val fabricJson = DownloadUtils.downloadString(createJsonDownloadUrl(gameVersion, loaderVersion))
        val versionId: String
        try {
            val fabricJsonObject = JSONObject(fabricJson)
            versionId = fabricJsonObject.getString("id")
        } catch (e: JSONException) {
            e.printStackTrace()
            return null
        }
        val versionJsonDir = File(HyperUtils.DIR_HOME_VERSION, versionId)
        val versionJsonFile = File(versionJsonDir, "$versionId.json")
        FileUtils.ensureDirectory(versionJsonDir)
        HyperUtils.write(versionJsonFile, fabricJson)
        return versionId
    }
}
