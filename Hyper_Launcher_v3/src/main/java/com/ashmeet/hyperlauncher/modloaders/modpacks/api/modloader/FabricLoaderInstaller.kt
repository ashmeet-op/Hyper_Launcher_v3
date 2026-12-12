package com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader

import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.modloaders.fabric.FabricUtils
import java.io.IOException

class FabricLoaderInstaller(
    private val utils: FabricUtils,
    private val mcVersion: String,
    private val loaderVersion: String
) : LoaderInstaller {

    override fun requiresGuiInstallation(): Boolean = false

    @Throws(IOException::class)
    override fun createInstaller(): InstanceInstaller? = null

    @Throws(IOException::class)
    override fun installHeadlessly(): String? {
        return utils.install(mcVersion, loaderVersion)
    }

    override fun getVersionId(): String? {
        if (utils == FabricUtils.FABRIC_UTILS) {
            return "fabric-loader-$loaderVersion-$mcVersion"
        }
        if (utils == FabricUtils.QUILT_UTILS) {
            return "quilt-loader-$loaderVersion-$mcVersion"
        }
        if (utils == FabricUtils.LEGACY_FABRIC_UTILS) {
            return "legacy-fabric-loader-$loaderVersion-$mcVersion"
        }
        return null
    }
}
