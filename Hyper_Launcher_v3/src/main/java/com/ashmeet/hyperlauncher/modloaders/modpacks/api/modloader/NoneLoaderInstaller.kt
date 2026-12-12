package com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader

import com.ashmeet.hyperlauncher.instances.InstanceInstaller

class NoneLoaderInstaller(private val mcVersion: String) : LoaderInstaller {

    override fun requiresGuiInstallation(): Boolean = false

    override fun createInstaller(): InstanceInstaller? = null

    override fun installHeadlessly(): String = mcVersion

    override fun getVersionId(): String = mcVersion
}
