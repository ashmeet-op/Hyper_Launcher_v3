package com.ashmeet.hyperlauncher.modloaders.modpacks.api.modloader

import com.ashmeet.hyperlauncher.instances.InstanceInstaller
import com.ashmeet.hyperlauncher.modloaders.lwjgl3ify.Lwjgl3ifyUtils
import java.io.File
import java.io.IOException

class Lwjgl3ifyLoaderInstaller(private val lwjgl3ifyJarPath: File) : LoaderInstaller {

    override fun requiresGuiInstallation(): Boolean = false

    @Throws(IOException::class)
    override fun createInstaller(): InstanceInstaller {
        throw RuntimeException("Lwjgl3ifyLoaderInstaller only supports headless installation")
    }

    @Throws(IOException::class)
    override fun installHeadlessly(): String? {
        return Lwjgl3ifyUtils.installRelauncherVersionJson(lwjgl3ifyJarPath)
    }

    override fun getVersionId(): String? {
        return try {
            Lwjgl3ifyUtils.installRelauncherVersionJson(lwjgl3ifyJarPath)
        } catch (_: IOException) {
            null
        }
    }
}
