package com.ashmeet.hyperlauncher.tasks

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.runtime.RuntimeUtils
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.Architecture.archAsString
import com.ashmeet.hyperlauncher.utils.Architecture.archAsStringAndroid
import com.ashmeet.hyperlauncher.utils.Architecture.getDeviceArchitecture
import com.ashmeet.hyperlauncher.utils.HyperUtils
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.io.FileUtils
import org.apache.commons.io.IOUtils
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

class AsyncAssetManager private constructor() {
    companion object {
        fun unpackRuntime(am: AssetManager) {
            var rt_version: String? = null
            val current_rt_version = RuntimeUtils.readInternalRuntimeVersion("Internal")
            try {
                rt_version = HyperUtils.read(am.open("components/jre/version"))
            } catch (e: IOException) {
                Log.e("JREAuto", "JRE was not included on this APK.", e)
            }
            val exactJREName = RuntimeUtils.getExactJreName(8)
            if (current_rt_version == null && exactJREName != null && exactJREName != "Internal") return
            if (rt_version == null) return
            if (rt_version == current_rt_version) return

            val finalRt_version = rt_version
            HyperApplication.sExecutorService.execute {
                try {
                    RuntimeUtils.installRuntimeNamedBinpack(
                        am.open("components/jre/universal.tar.xz"),
                        am.open("components/jre/bin-" + archAsString(HyperUtils.DEVICE_ARCHITECTURE) + ".tar.xz"),
                        "Internal", finalRt_version
                    )
                    RuntimeUtils.postPrepare("Internal")
                } catch (e: IOException) {
                    Log.e("JREAuto", "Internal JRE unpack failed", e)
                }
            }
        }

        fun unpackSingleFiles(ctx: Context) {
            TrackerLayout.setTracker(TrackerLayout.EXTRACT_SINGLE_FILES, 0)
            HyperApplication.sExecutorService.execute {
                try {
                    val dirGameNew = HyperUtils.DIR_GAME_NEW
                    if (dirGameNew != null) {
                        HyperUtils.copyAssetFile(ctx, "options.txt", dirGameNew, false)
                    }

                    val ctrlDefFile = HyperUtils.CTRLDEF_FILE
                    val ctrlMapPath = HyperUtils.CTRLMAP_PATH
                    if (ctrlDefFile != null && ctrlMapPath != null) {
                        ctx.assets.open("default.json").use { isStream ->
                            val assetSha1 = String(Hex.encodeHex(DigestUtils.sha1(isStream)))
                            val defaultCtrlFile = File(ctrlDefFile)
                            if (!defaultCtrlFile.exists()) {
                                HyperUtils.copyAssetFile(ctx, "default.json", ctrlMapPath, false)
                            } else if (!HyperUtils.compareSHA1(defaultCtrlFile, assetSha1)) {
                                HyperUtils.copyAssetFile(ctx, "default.json", ctrlMapPath, "new_default.json", false)
                            } else if (!File("$ctrlMapPath/new_default.json").exists()) {
                                HyperUtils.copyAssetFile(ctx, "default.json", ctrlMapPath, false)
                            }
                        }
                    }

                    if (dirGameNew != null) {
                        HyperUtils.copyAssetFile(ctx, "launcher_profiles.json", dirGameNew, false)
                    }
                    val dirData = HyperUtils.DIR_DATA
                    if (dirData != null) {
                        HyperUtils.copyAssetFile(ctx, "resolv.conf", dirData, false)
                    }
                } catch (_: IOException) {
                    Log.e("AsyncAssetManager", "Failed to unpack critical components !")
                }
                TrackerLayout.clearTracker(TrackerLayout.EXTRACT_SINGLE_FILES)
            }
        }

        fun unpackComponents(ctx: Context) {
            TrackerLayout.setTracker(TrackerLayout.EXTRACT_COMPONENTS, 0)
            HyperApplication.sExecutorService.execute {
                tryUnpackComponent(ctx, "caciocavallo", false)
                tryUnpackComponent(ctx, "caciocavallo17", false)

                try {
                    unpackLwjglNatives(ctx)
                } catch (e: IOException) {
                    Log.e("AsyncAssetManager", "Failed to unpack LWJGL natives !", e)
                }

                tryUnpackComponent(ctx, "lwjgl3/3.3.3", false)
                tryUnpackComponent(ctx, "lwjgl3/3.4.1", false)
                tryUnpackComponent(ctx, "security", true)
                tryUnpackComponent(ctx, "arc_dns_injector", true)
                tryUnpackComponent(ctx, "forge_installer", true)
                tryUnpackComponent(ctx, "authlib-injector", true)
                tryUnpackComponent(ctx, "noblocklist", true)
                tryUnpackComponent(ctx, "launcher", false)

                TrackerLayout.clearTracker(TrackerLayout.EXTRACT_COMPONENTS)
            }
        }

        private fun readInstalledComponentVersion(componentRoot: File): String? {
            val localVersionFile = File(componentRoot, "version")
            if (!localVersionFile.exists()) return null
            try {
                FileInputStream(localVersionFile).use { fileInputStream ->
                    return IOUtils.toString(fileInputStream, StandardCharsets.UTF_8)
                }
            } catch (_: IOException) {
            }
            return null
        }

        private fun readBuiltinComponentVersion(assetManager: AssetManager, componentName: String): String? {
            val componentVersionLocation = "components/$componentName/version"
            try {
                assetManager.open(componentVersionLocation).use { inputStream ->
                    return IOUtils.toString(inputStream, StandardCharsets.UTF_8)
                }
            } catch (_: IOException) {
            }
            return null
        }

        fun tryUnpackComponent(ctx: Context, component: String, privateDirectory: Boolean) {
            try {
                unpackComponent(ctx, component, privateDirectory)
            } catch (e: IOException) {
                Log.e("AssetUnpacker", "Failed to unpack component $component", e)
            }
        }

        @Throws(IOException::class)
        private fun unpackLwjglNatives(ctx: Context) {
            val am = ctx.assets
            val rootDir = HyperUtils.DIR_DATA ?: return
            val sArch = archAsStringAndroid(getDeviceArchitecture())

            val lwjglVersions = arrayOf("3.3.3", "3.4.1")
            for (lwjglVer in lwjglVersions) {
                val componentVersionLocation = "components/lwjgl3/$lwjglVer/version"
                try {
                    am.open(componentVersionLocation).use { isStream ->
                        val versionFile = File(HyperUtils.DIR_GAME_HOME + String.format("/lwjgl3/%s/version", lwjglVer))
                        val pathToLwjglNatives = String.format("lwjgl-%s-natives/", lwjglVer) + sArch

                        var shouldUpdate = true
                        if (versionFile.exists()) {
                            FileInputStream(versionFile).use { fis ->
                                val release1 = HyperUtils.read(isStream)
                                val release2 = HyperUtils.read(fis)
                                if (release1 == release2) shouldUpdate = false
                            }
                        }

                        if (shouldUpdate) {
                            Log.i("UnpackLwjgl", "$lwjglVer was installed manually, or does not exist, unpacking new...")
                            val fileList = am.list("components/$pathToLwjglNatives")
                            if (fileList != null) {
                                for (fileName in fileList) {
                                    HyperUtils.copyAssetFile(ctx, "components/$pathToLwjglNatives/$fileName", "$rootDir/$pathToLwjglNatives", true)
                                }
                            }
                        } else {
                            Log.i("UnpackLwjgl", "$lwjglVer is up-to-date with the launcher, continuing...")
                        }
                    }
                } catch (_: IOException) {
                    Log.w("UnpackLwjgl", "LWJGL version $lwjglVer not found in assets, skipping.")
                }
            }
        }

        @Throws(IOException::class)
        fun unpackComponent(ctx: Context, component: String, privateDirectory: Boolean) {
            val am = ctx.assets
            val rootDir = if (privateDirectory) HyperUtils.DIR_DATA else HyperUtils.DIR_GAME_HOME
            val componentTarget = File(rootDir, component)
            val installedVersion = readInstalledComponentVersion(componentTarget)
            val builtinVersion = readBuiltinComponentVersion(am, component)
            val componentSource = "components/$component"
            val fileList = am.list(componentSource)

            var needsUpdate = installedVersion == null || installedVersion != builtinVersion

            if (!needsUpdate && fileList != null) {
                for (fileName in fileList) {
                    if (fileName == "version") continue
                    val f = File(componentTarget, fileName)
                    if (!f.exists() || f.length() == 0L) {
                        needsUpdate = true
                        Log.w("AssetUnpacker", "Component file $fileName is missing or empty, forcing re-unpack")
                        break
                    }
                    try {
                        am.open("$componentSource/$fileName").use { isStream ->
                            val assetSize = isStream.available().toLong()
                            if (assetSize > 0 && f.length() != assetSize) {
                                needsUpdate = true
                                Log.w("AssetUnpacker", "Component file $fileName size mismatch (installed: ${f.length()}, asset: $assetSize), forcing re-unpack")
                                break
                            }
                        }
                    } catch (_: IOException) {
                    }
                }
            }

            if (!needsUpdate) {
                Log.i("AssetUnpacker", "Component $component is up-to-date, continuing...")
                return
            }
            Log.i("AssetUnpacker", "Updating $component")

            if (componentTarget.exists()) {
                FileUtils.deleteDirectory(componentTarget)
            }
            if (!componentTarget.mkdirs()) {
                throw IOException("Failed to create directory for $component")
            }

            if (fileList != null) {
                for (fileName in fileList) {
                    if (fileName == "version") continue
                    val sourcePath = "$componentSource/$fileName"
                    HyperUtils.copyAssetFile(ctx, sourcePath, componentTarget.absolutePath, true)
                }
            }

            if (builtinVersion != null) {
                HyperUtils.write(File(componentTarget, "version"), builtinVersion)
            }
        }

        @JvmStatic
        fun extractDefaultSettings(context: Context, gamedir: File) {
            try {
                val gameDirPath = gamedir.absolutePath
                HyperUtils.copyAssetFile(context, "options.txt", gameDirPath, false)
            } catch (e: IOException) {
                HyperUtils.showError(context, e)
            }
        }
    }
}
