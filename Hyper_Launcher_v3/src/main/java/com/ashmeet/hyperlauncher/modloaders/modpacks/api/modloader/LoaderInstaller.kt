package com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader

import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import java.io.IOException

interface LoaderInstaller {
    fun requiresGuiInstallation(): Boolean

    @Throws(IOException::class)
    fun createInstaller(): InstanceInstaller?

    @Throws(IOException::class)
    fun installHeadlessly(): String?

    fun getVersionId(): String?
}
