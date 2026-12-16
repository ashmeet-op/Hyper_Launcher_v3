package com.ashmeet.hyperlauncher.tasks

import android.content.res.AssetManager
import android.util.Log
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.downloader.Downloader
import com.ashmeet.hyperlauncher.downloader.TaskMetadata
import com.ashmeet.hyperlauncher.downloader.metadata.JAssets
import com.ashmeet.hyperlauncher.downloader.metadata.JVersionList
import com.ashmeet.hyperlauncher.mirrors.DownloadMirror
import com.ashmeet.hyperlauncher.mirrors.MirrorTamperedException
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.tracker.TrackerLayout
import com.ashmeet.hyperlauncher.utils.Architecture
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.FileUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.JSONUtils
import com.ashmeet.hyperlauncher.utils.JavaRuntimeUtil
import com.ashmeet.hyperlauncher.utils.MavenNameUtils
import com.ashmeet.hyperlauncher.value.ClientInfo
import com.ashmeet.hyperlauncher.value.DependentLibrary
import com.ashmeet.hyperlauncher.value.HyperRule
import com.ashmeet.hyperlauncher.value.LibraryArtifact
import com.ashmeet.hyperlauncher.value.NativeLibraryExtractable
import com.ashmeet.hyperlauncher.value.SubstitutionMap
import com.google.gson.JsonParseException
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.net.URL
import java.util.concurrent.Future

class HyperDownloader : Downloader(TrackerLayout.DOWNLOAD_GAME) {
    private val mNativeName: String = "android-" + Architecture.archAsString(Architecture.getDeviceArchitecture())
    private var mScheduledDownloadTasks: ArrayList<TaskMetadata>? = null
    private var mDeclaredNatives: ArrayList<NativeLibraryExtractable>? = null
    private var mAllLibraries: LinkedHashMap<String, DependentLibrary>? = null
    private var mClassPath: LinkedHashSet<File>? = null
    private var mSubstitutionMap: SubstitutionMap? = null
    private var mSourceJarFile: File? = null
    private var mTargetJarFile: File? = null

    fun start(
        assetManager: AssetManager?,
        version: JVersionList.Version?,
        realVersion: String,
        listener: HyperExtras.DoneListener
    ) {
        HyperApplication.sExecutorService.execute {
            try {
                downloadGame(assetManager, version, realVersion)
                listener.onDownloadDone(mClassPath?.toTypedArray() ?: emptyArray())
            } catch (e: JsonParseException) {
                listener.onDownloadFailed(e)
            } catch (e: RuntimeException) {
                throw e
            } catch (e: Exception) {
                listener.onDownloadFailed(e)
            }
            TrackerLayout.clearTracker(TrackerLayout.DOWNLOAD_GAME)
        }
    }

    @Throws(Exception::class)
    private fun downloadGame(assetManager: AssetManager?, verInfo: JVersionList.Version?, versionName: String) {
        TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, 0, R.string.newdl_starting)

        mTargetJarFile = createGameJarPath(versionName)
        mScheduledDownloadTasks = ArrayList()
        mDeclaredNatives = ArrayList()
        mAllLibraries = LinkedHashMap()

        val future = sSubstitutionMapFuture ?: throw RuntimeException("SubstitutionMap not prepared")
        mSubstitutionMap = future.get()

        downloadAndProcessMetadata(assetManager, verInfo, versionName)

        val libs = mAllLibraries ?: return
        val downloadLibCount = libs.size
        mClassPath = LinkedHashSet(downloadLibCount)
        growDownloadList(downloadLibCount)
        for (dependentLibrary in libs.values) {
            val name = dependentLibrary.name
            if (name != null && name.startsWith("net.java.dev.jna:jna:") && !dependentLibrary.replaced) {
                scheduleAarDownload(toVanillaName(name))
            }

            if (dependentLibrary.downloads != null) processLibraryWithDownloads(dependentLibrary)
            else processRawLibrary(dependentLibrary)
        }

        libs.clear()
        val targetJar = mTargetJarFile
        if (targetJar != null) mClassPath?.add(targetJar)

        val tasks = mScheduledDownloadTasks
        if (tasks != null) runDownloads(tasks)

        mScheduledDownloadTasks?.clear()
        mScheduledDownloadTasks = null

        ensureJarFileCopy()
        extractNatives(versionName)

        mDeclaredNatives?.clear()
        mDeclaredNatives = null
    }

    private fun ensureJarFileCopy() {
        val src = mSourceJarFile ?: return
        val target = mTargetJarFile ?: return
        if (src == target) return
        if (target.exists()) return
        FileUtils.ensureParentDirectory(target)
        Log.i("NewMCDownloader", "Copying ${src.name} to ${target.absolutePath}")
        org.apache.commons.io.FileUtils.copyFile(src, target, false)
    }

    @Throws(IOException::class)
    private fun extractNatives(versionName: String) {
        val natives = mDeclaredNatives ?: return
        if (natives.isEmpty()) return
        val totalCount = natives.size

        TrackerLayout.setTracker(
            TrackerLayout.DOWNLOAD_GAME, 0,
            R.string.newdl_extracting_native_libraries, 0, totalCount
        )

        val targetDirectory = File(HyperUtils.DIR_CACHE, "natives/$versionName")
        FileUtils.ensureDirectory(targetDirectory)
        val nativesExtractor = NativesExtractor(targetDirectory)
        var extractedCount = 0
        for (extractable in natives) {
            if (extractable.extractInfo == null) nativesExtractor.extractFromAar(extractable.path)
            else nativesExtractor.extractMoJson(extractable.path, extractable.extractInfo)
            extractedCount++
            TrackerLayout.setTracker(
                TrackerLayout.DOWNLOAD_GAME, extractedCount * 100 / totalCount,
                R.string.newdl_extracting_native_libraries, extractedCount, totalCount
            )
        }
    }

    @Throws(IOException::class, MirrorTamperedException::class)
    private fun downloadGameJson(verInfo: JVersionList.Version): File {
        val id = verInfo.id ?: throw IOException("Version id is null")
        val targetFile = createGameJsonPath(id)
        if (verInfo.sha1 == null && targetFile.canRead() && targetFile.isFile)
            return targetFile
        FileUtils.ensureParentDirectory(targetFile)
        try {
            val sha1Val = if (LauncherPreferences.PREF_VERIFY_MANIFEST) verInfo.sha1 else null
            val urlVal = verInfo.url ?: throw IOException("Version url is null")
            DownloadUtils.ensureSha1(targetFile, sha1Val) {
                TrackerLayout.setTracker(
                    TrackerLayout.DOWNLOAD_GAME, 0,
                    R.string.newdl_downloading_metadata, targetFile.name
                )
                DownloadMirror.downloadFileMirrored(DownloadMirror.DOWNLOAD_CLASS_METADATA, urlVal, targetFile)
                null
            }
        } catch (e: DownloadUtils.SHA1VerificationException) {
            if (DownloadMirror.isMirrored()) throw MirrorTamperedException()
            else throw e
        }
        return targetFile
    }

    @Throws(IOException::class)
    private fun downloadAssetsIndex(verInfo: JVersionList.Version): JAssets? {
        val assetIndex = verInfo.assetIndex
        val assetsName = verInfo.assets
        if (assetIndex == null || assetsName == null) return null
        val targetFile = File(HyperUtils.ASSETS_PATH, "indexes" + File.separator + assetsName + ".json")
        FileUtils.ensureParentDirectory(targetFile)
        val assetIndexUrl = assetIndex.url ?: throw IOException("Asset index url is null")
        DownloadUtils.ensureSha1(targetFile, assetIndex.sha1) {
            TrackerLayout.setTracker(
                TrackerLayout.DOWNLOAD_GAME, 0,
                R.string.newdl_downloading_metadata, targetFile.name
            )
            DownloadMirror.downloadFileMirrored(DownloadMirror.DOWNLOAD_CLASS_METADATA, assetIndexUrl, targetFile)
            null
        }
        return HyperUtils.GLOBAL_GSON.fromJson(HyperUtils.read(targetFile), JAssets::class.java)
    }

    private fun getClientInfo(verInfo: JVersionList.Version): ClientInfo? {
        val downloads = verInfo.downloads ?: return null
        return downloads["client"]
    }

    @Throws(Exception::class)
    private fun downloadAndProcessMetadata(assetManager: AssetManager?, verInfo: JVersionList.Version?, versionName: String) {
        var currentVerInfo = verInfo
        val versionJsonFile: File = if (currentVerInfo != null) downloadGameJson(currentVerInfo)
        else createGameJsonPath(versionName)
        if (versionJsonFile.canRead()) {
            currentVerInfo = JSONUtils.readFromFile(versionJsonFile, JVersionList.Version::class.java)
        } else {
            throw IOException("Unable to read Version JSON for version $versionName")
        }

        if (assetManager != null)
            JavaRuntimeUtil.installNewJreIfNeeded(assetManager, currentVerInfo)

        val inheritsFrom = currentVerInfo.inheritsFrom
        if (HyperUtils.isValidString(inheritsFrom)) {
            val inheritedVersion = HyperExtras.getListedVersion(inheritsFrom!!)
            downloadAndProcessMetadata(assetManager, inheritedVersion, inheritsFrom)
        }

        val assets = downloadAssetsIndex(currentVerInfo)
        if (assets != null) scheduleAssetDownloads(assets)

        val clientInfo = getClientInfo(currentVerInfo)
        if (clientInfo != null) scheduleGameJarDownload(clientInfo, versionName)

        val libs = currentVerInfo.libraries
        if (libs != null) scheduleLibraryDownloads(libs)

        val logging = currentVerInfo.logging
        if (logging != null) scheduleLoggingAssetDownloadIfNeeded(logging)
    }

    private fun growDownloadList(addedElementCount: Int) {
        mScheduledDownloadTasks?.ensureCapacity((mScheduledDownloadTasks?.size ?: 0) + addedElementCount)
    }

    @Throws(IOException::class)
    private fun scheduleDownload(
        targetFile: File, downloadClass: Int, url: String?, sha1: String?,
        size: Long
    ) {
        FileUtils.ensureParentDirectory(targetFile)
        var validSha1 = sha1
        if (!HyperUtils.isValidString(validSha1)) validSha1 = null
        var urlObject: URL? = null
        if (HyperUtils.isValidString(url)) urlObject = URL(url)
        val taskMetadata = TaskMetadata(targetFile, urlObject, size, validSha1, downloadClass)
        mScheduledDownloadTasks?.add(taskMetadata)
    }

    @Throws(IOException::class)
    private fun scheduleAarDownload(name: String) {
        val path = MavenNameUtils.mavenNameToAarPath(name)
        val downloadUrl = HyperUtils.MAVEN_CENTRAL + path
        val targetPath = File(HyperUtils.DIR_HOME_LIBRARY, path)
        mDeclaredNatives?.add(NativeLibraryExtractable(targetPath, null))
        scheduleDownload(targetPath, DownloadMirror.DOWNLOAD_CLASS_LIBRARIES, downloadUrl, null, -1)
    }

    @Throws(IOException::class)
    private fun submitBareLibrary(path: String, baseUrl: String) {
        val artifactPath = File(HyperUtils.DIR_HOME_LIBRARY, path)
        val cp = mClassPath
        if (cp != null && !cp.add(artifactPath)) {
            Log.w("Downloader", "Repeated classpath entry $path skipped")
            return
        }
        scheduleDownload(
            artifactPath,
            DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
            baseUrl + path, null, -1
        )
    }

    @Throws(IOException::class)
    private fun submitArtifact(artifact: LibraryArtifact, subPath: String): File {
        val artifactPath = File(HyperUtils.DIR_HOME_LIBRARY, subPath)
        val cp = mClassPath
        if (cp != null && !cp.add(artifactPath)) {
            Log.w("MoJsonDownloader", "Repeated classpath entry ${artifact.path} skipped")
            return artifactPath
        }
        val urlStr = artifact.url
        scheduleDownload(
            artifactPath,
            DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
            urlStr, artifact.sha1, artifact.size.toLong()
        )
        return artifactPath
    }

    @Throws(IOException::class)
    private fun processNatives(library: DependentLibrary) {
        val nativesMap = library.natives ?: throw IOException("library ${library.name} natives map is null")
        val libraryClassifier = nativesMap[mNativeName]
        if (libraryClassifier == null) {
            val canIgnore = canIgnoreNatives(library.name)
            if (!canIgnore) throw IOException("library ${library.name} does not include native $mNativeName")
            Log.i("Downloader", "Library ${library.name} doesn't have an $mNativeName natives-classifier (skipped)")
            return
        }

        val downloads = library.downloads ?: throw IOException("library ${library.name} downloads is null")
        val classifiers = downloads.classifiers ?: throw IOException("library ${library.name} classifiers is null")
        val artifact = classifiers[libraryClassifier] ?: throw IOException("library ${library.name} is missing required classifier $libraryClassifier")

        var subPath = artifact.path
        val libName = library.name ?: throw IOException("library name is null")
        if (subPath == null) subPath = MavenNameUtils.mavenNameToPath(libName, libraryClassifier)

        val artifactPath = submitArtifact(artifact, subPath)
        val extract = library.extract
        if (extract != null) {
            mDeclaredNatives?.add(NativeLibraryExtractable(artifactPath, extract))
        }
    }

    @Throws(IOException::class)
    private fun processLibraryWithDownloads(library: DependentLibrary) {
        val downloads = library.downloads ?: return
        if (downloads.artifact != null) {
            var subPath = downloads.artifact?.path
            val libName = library.name ?: ""
            if (subPath == null) subPath = MavenNameUtils.mavenNameToPath(libName)

            downloads.artifact?.let { submitArtifact(it, subPath) }
        }
        if (library.natives != null && downloads.classifiers != null) processNatives(library)
    }

    @Throws(IOException::class)
    private fun processRawLibrary(library: DependentLibrary) {
        val libName = library.name ?: return
        val path = MavenNameUtils.mavenNameToPath(libName)
        var baseUrl = library.url
        baseUrl = baseUrl?.replace("http://", "https://") ?: "https://libraries.minecraft.net/"
        submitBareLibrary(path, baseUrl)
    }

    private fun scheduleLibraryDownloads(dependentLibraries: Array<DependentLibrary>) {
        HyperUtils.preProcessLibraries(dependentLibraries)
        for (dependentLibrary in dependentLibraries) {
            val rules = dependentLibrary.rules
            if (rules != null) {
                val ruleSetAction = HyperRule.ruleSetCheck(rules)
                if (ruleSetAction.isEmpty() || ruleSetAction != "allow") continue
            }

            val substitution = mSubstitutionMap?.findSubstitution(dependentLibrary.name)
            var actualLib = dependentLibrary
            if (substitution != null) {
                if (substitution.skip) continue
                actualLib = substitution
            }

            val libName = actualLib.name ?: continue
            val libraryTrimmedName = MavenNameUtils.mavenBaseName(libName)

            mAllLibraries?.remove(libraryTrimmedName)
            mAllLibraries?.put(libraryTrimmedName, actualLib)
        }
    }

    @Throws(IOException::class)
    private fun scheduleAssetDownloads(assets: JAssets) {
        val assetObjects = assets.objects ?: return
        val assetNames = assetObjects.keys
        growDownloadList(assetNames.size)
        for (asset in assetNames) {
            val assetInfo = assetObjects[asset] ?: continue
            val hash = assetInfo.hash ?: continue
            val targetFile: File
            val hashedPath = hash.substring(0, 2) + File.separator + hash
            val basePath = if (assets.mapToResources) HyperUtils.OBSOLETE_RESOURCES_PATH else HyperUtils.ASSETS_PATH
            targetFile = if (assets.virtual || assets.mapToResources) {
                File(basePath, asset)
            } else {
                File(basePath, "objects" + File.separator + hashedPath)
            }
            scheduleDownload(
                targetFile,
                DownloadMirror.DOWNLOAD_CLASS_ASSETS,
                MC_RES + hashedPath,
                hash,
                assetInfo.size.toLong()
            )
        }
    }

    @Throws(IOException::class)
    private fun scheduleLoggingAssetDownloadIfNeeded(loggingConfig: JVersionList.LoggingConfig) {
        val client = loggingConfig.client ?: return
        val fileProps = client.file ?: return
        val id = fileProps.id ?: return
        val internalLoggingConfig = File(
            HyperUtils.DIR_DATA + File.separator + "security",
            id.replace("client", "log4j-rce-patch")
        )
        if (internalLoggingConfig.exists()) return
        val destination = File(HyperUtils.DIR_GAME_NEW, id)
        scheduleDownload(
            destination,
            DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
            fileProps.url,
            fileProps.sha1,
            fileProps.size
        )
    }

    @Throws(IOException::class)
    private fun scheduleGameJarDownload(clientInfo: ClientInfo, versionName: String) {
        val clientJar = createGameJarPath(versionName)
        growDownloadList(1)
        scheduleDownload(
            clientJar,
            DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
            clientInfo.url,
            clientInfo.sha1,
            clientInfo.size.toLong()
        )

        mSourceJarFile = clientJar
    }

    companion object {
        const val MC_RES: String = "https://resources.download.minecraft.net/"
        private var sSubstitutionMapFuture: Future<SubstitutionMap>? = null

        fun prepareSubstitutionMap(assetManager: AssetManager) {
            sSubstitutionMapFuture = HyperApplication.sExecutorService.submit<SubstitutionMap> {
                assetManager.open("substitutions.json").use { stream ->
                    JSONUtils.readFromStream(stream, SubstitutionMap::class.java)
                }
            }
        }

        fun createGameJsonPath(versionId: String): File {
            return File(HyperUtils.DIR_HOME_VERSION, versionId + File.separator + versionId + ".json")
        }

        fun createGameJarPath(versionId: String): File {
            return File(HyperUtils.DIR_HOME_VERSION, versionId + File.separator + versionId + ".jar")
        }

        private fun toVanillaName(name: String): String {
            val suffixIndex = name.indexOf("-mojang")
            if (suffixIndex == -1) return name
            val parts = name.split(":").toMutableList()
            if (parts.size >= 3) {
                val suffix = parts[2].indexOf("-mojang")
                if (suffix != -1) {
                    parts[2] = parts[2].substring(0, suffix)
                    val sb = StringBuilder()
                    for (i in parts.indices) {
                        if (i > 0) sb.append(':')
                        sb.append(parts[i])
                    }
                    return sb.toString()
                }
            }
            return name
        }

        private fun canIgnoreNatives(libName: String?): Boolean {
            return libName != null && libName.startsWith("com.mojang:text2speech")
        }

    }
}
