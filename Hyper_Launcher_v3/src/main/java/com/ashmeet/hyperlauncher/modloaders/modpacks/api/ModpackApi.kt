package com.ashmeet.hyperlauncher.modloaders.modpacks.api

import android.content.Context
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader.LoaderInstaller
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModItem
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchFilters
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.SearchResult
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.HyperUtils
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException

interface ModpackApi {
    fun searchMod(searchFilters: SearchFilters, previousPageResult: SearchResult?): SearchResult?

    fun getModDetails(item: ModItem): ModDetail?

    fun handleModpackInstallation(context: Context, modDetail: ModDetail?, selectedVersion: Int) {
        TrackerLayout.setTracker(TrackerLayout.INSTALL_MODPACK, 0, R.string.global_waiting)
        HyperApplication.sExecutorService.execute {
            try {
                modDetail?.let { installModpack(it, selectedVersion) }
            } catch (e: IOException) {
                HyperUtils.showErrorRemote(context, R.string.modpack_install_download_failed, e)
            }
        }
    }

    @Throws(IOException::class)
    fun installLocalModpack(modpackName: String, modpackFile: File, icon: String?): LoaderInstaller?

    @Throws(IOException::class)
    fun installModpack(modDetail: ModDetail, selectedVersion: Int): LoaderInstaller?
}
