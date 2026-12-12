package com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader

import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.modloaders.forge.ForgeUtils
import java.io.IOException

class ForgeLoaderInstaller(
    private val utils: ForgeUtils,
    private val mcVersion: String,
    private val loaderVersion: String
) : LoaderInstaller {

    override fun requiresGuiInstallation(): Boolean = true

    @Throws(IOException::class)
    override fun createInstaller(): InstanceInstaller? {
        return utils.createInstaller(mcVersion, loaderVersion)
    }

    @Throws(IOException::class)
    override fun installHeadlessly(): String? = null

    override fun getVersionId(): String? {
        if (utils == ForgeUtils.FORGE_UTILS) {
            return "$mcVersion-forge-$loaderVersion"
        }
        if (utils == ForgeUtils.NEOFORGE_UTILS) {
            return "neoforge-$loaderVersion"
        }
        return null
    }
}
