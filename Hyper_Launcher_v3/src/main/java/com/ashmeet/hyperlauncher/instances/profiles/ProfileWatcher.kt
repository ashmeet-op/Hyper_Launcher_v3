package com.ashmeet.hyperlauncher.instances.profiles

import android.content.res.AssetManager
import com.ashmeet.hyperlauncher.utils.HyperUtils
import java.io.File
import java.io.FileReader
import java.io.IOException

object ProfileWatcher {
    private val sLauncherProfiles = File(HyperUtils.DIR_GAME_NEW, "launcher_profiles.json")

    @Throws(IOException::class)
    @JvmStatic
    fun consumePendingVersion(assetManager: AssetManager): String? {
        val store: Profiles = FileReader(sLauncherProfiles).use { fileReader ->
            HyperUtils.GLOBAL_GSON.fromJson(fileReader, Profiles::class.java)
        }
        val profiles = store.profiles ?: return null
        var versionId: String? = null
        for ((key, value) in profiles) {
            if ("(Default)" == key) continue
            versionId = value.lastVersionId
            if (versionId != null) break
        }
        installDefaultProfiles(assetManager)
        return versionId
    }

    @Throws(IOException::class)
    @JvmStatic
    fun installDefaultProfiles(assetManager: AssetManager) {
        HyperUtils.copyAssetFile(assetManager, "launcher_profiles.json", sLauncherProfiles, true)
    }
}
