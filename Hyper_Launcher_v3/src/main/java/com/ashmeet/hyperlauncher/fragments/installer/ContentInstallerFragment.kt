package com.ashmeet.hyperlauncher.fragments.installer

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.components.dialog.DependencyDialog
import com.ashmeet.hyperlauncher.components.dialog.MissingDependency
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.instances.MMCInstanceImporter
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.CommonApi
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.CurseForgeService
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.CurseforgeApi
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.HorizonService
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.ModpackApi
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.ModrinthApi
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.ModrinthService
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModDetail
import com.ashmeet.hyperlauncher.modloaders.modpacks.models.ModItem
import com.ashmeet.hyperlauncher.screens.installer.ContentInstallerScreen
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.tracker.state.TrackerKeeper
import com.ashmeet.hyperlauncher.utils.DownloadUtils
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.ModMetadataReader
import com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils
import com.ashmeet.hyperlauncher.utils.installer.ContentInstallerType
import com.ashmeet.hyperlauncher.utils.installer.ContentSource
import com.ashmeet.hyperlauncher.utils.installer.ModrinthProject
import com.ashmeet.hyperlauncher.utils.installer.ModrinthVersion
import com.ashmeet.hyperlauncher.utils.installer.cleanMcVersion
import com.ashmeet.hyperlauncher.utils.installer.isLoaderCompatible
import com.ashmeet.hyperlauncher.utils.installer.isMcVersionCompatible
import com.ashmeet.hyperlauncher.utils.translation.Translator
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.ashmeet.hyperlauncher.R
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.time.Duration.Companion.milliseconds

class ContentInstallerFragment : Fragment() {
    private var mSelectedSource = ContentSource.MODRINTH

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @SuppressLint("LocalContextGetResourceValueCall")
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                PojavTheme {
                    val scope = rememberCoroutineScope()
                    val context = LocalContext.current

                    LaunchedEffect(Unit) {
                        CurseForgeService.init(context.getString(R.string.curseforge_api_key))
                    }

                    var projects by remember { mutableStateOf<List<ModrinthProject>>(emptyList()) }
                    var isSearching by remember { mutableStateOf(false) }
                    var isProjectLoading by remember { mutableStateOf(false) }
                    var viewingProject by remember { mutableStateOf<ModrinthProject?>(null) }

                    val initialType = remember {
                        arguments?.getString("type")?.let { typeStr ->
                            ContentInstallerType.entries.find { it.name == typeStr }
                        } ?: ContentInstallerType.MODS
                    }
                    val initialBypass = remember { arguments?.getBoolean("bypass", false) ?: false }

                    val instance = remember { Instances.loadSelectedInstance() }
                    val isHorizon = remember(instance) { HorizonUtils.isHorizonInstance(instance) }

                    var selectedType by remember { mutableStateOf(initialType) }
                    var selectedSource by remember {
                        mutableStateOf(
                            if (isHorizon) ContentSource.HORIZON else ContentSource.MODRINTH
                        )
                    }
                    LaunchedEffect(selectedSource) {
                        mSelectedSource = selectedSource
                    }
                    var projectVersions by remember {
                        mutableStateOf<List<ModrinthVersion>>(
                            emptyList()
                        )
                    }
                    var selectedProjectMCVersion by remember { mutableStateOf<String?>(null) }
                    var searchQuery by remember { mutableStateOf("") }

                    var missingDependencies by remember {
                        mutableStateOf<List<MissingDependency>>(
                            emptyList()
                        )
                    }
                    var pendingDownloadVersion by remember {
                        mutableStateOf<Pair<ModrinthVersion, ContentInstallerType>?>(
                            null
                        )
                    }
                    var isDependencyChecking by remember { mutableStateOf(false) }

                    val instanceVersion = remember(instance) {
                        instance?.let {
                            val id = it.versionId
                            if (id == "latest_release" || id == "latest_snapshot") return@let null

                            val v = try {
                                HyperUtils.getVersionInfo(id)
                            } catch (_: Exception) {
                                null
                            }
                            if (v?.inheritsFrom != null) return@let cleanMcVersion(v.inheritsFrom)

                            cleanMcVersion(id)
                        }
                    }

                    var selectedVersion by remember { mutableStateOf<String?>(null) }
                    var selectedLoader by remember { mutableStateOf<String?>(null) }

                    val instanceLoader = remember(instance) {
                        instance?.let {
                            val id = it.versionId
                            val v = try {
                                HyperUtils.getVersionInfo(id)
                            } catch (_: Exception) {
                                null
                            }
                            val searchStr = (id + (v?.inheritsFrom ?: "")).lowercase()

                            when {
                                searchStr.contains("neoforge") -> "neoforge"
                                searchStr.contains("fabric") -> "fabric"
                                searchStr.contains("forge") -> "forge"
                                searchStr.contains("quilt") -> "quilt"
                                searchStr.contains("optifine") -> "optifine"
                                else -> null
                            }
                        }
                    }

                    var refreshTrigger by remember { mutableIntStateOf(0) }

                    val translationTrigger by Translator.refreshTrigger
                    LaunchedEffect(translationTrigger) {
                        if (translationTrigger > 0) {
                            refreshTrigger++
                        }
                    }

                    LaunchedEffect(
                        selectedType,
                        selectedVersion,
                        selectedLoader,
                        searchQuery,
                        selectedSource,
                        refreshTrigger
                    ) {
                        if (searchQuery.isNotEmpty() && refreshTrigger == 0) {
                            delay(500.milliseconds)
                        }

                        isSearching = true
                        val results = when (selectedSource) {
                            ContentSource.MODRINTH -> ModrinthService.search(
                                searchQuery,
                                selectedType,
                                cleanMcVersion(selectedVersion ?: instanceVersion),
                                selectedLoader ?: instanceLoader
                            )
                            ContentSource.CURSEFORGE -> CurseForgeService.search(
                                searchQuery,
                                selectedType,
                                cleanMcVersion(selectedVersion ?: instanceVersion),
                                selectedLoader ?: instanceLoader
                            )
                            ContentSource.HORIZON -> HorizonService.search(
                                searchQuery,
                                selectedType,
                                selectedVersion?.let { cleanMcVersion(it) }
                            )
                        }
                        projects = results
                        isSearching = false
                    }

                    LaunchedEffect(viewingProject?.id) {
                        val projectId = viewingProject?.id ?: run {
                            projectVersions = emptyList()
                            selectedProjectMCVersion = null
                            isProjectLoading = false
                            return@LaunchedEffect
                        }

                        projectVersions = emptyList()
                        selectedProjectMCVersion = null
                        isProjectLoading = true

                        try {
                            val detailsDeferred = async(Dispatchers.IO) {
                                when (selectedSource) {
                                    ContentSource.MODRINTH -> ModrinthService.getProjectDetails(projectId)
                                    ContentSource.CURSEFORGE -> CurseForgeService.getProjectDetails(projectId)
                                    ContentSource.HORIZON -> HorizonService.getProjectDetails(projectId)
                                }
                            }

                            val versionsDeferred = async(Dispatchers.IO) {
                                when (selectedSource) {
                                    ContentSource.MODRINTH -> ModrinthService.getProjectVersions(projectId)
                                    ContentSource.CURSEFORGE -> CurseForgeService.getProjectVersions(projectId)
                                    ContentSource.HORIZON -> HorizonService.getProjectVersions(projectId)
                                }
                            }

                            val details = detailsDeferred.await()
                            val versions = versionsDeferred.await()

                            withContext(Dispatchers.Main) {
                                viewingProject = viewingProject?.copy(
                                    fullDescription = details?.fullDescription,
                                    gallery = details?.gallery ?: emptyList()
                                )
                                projectVersions = versions
                                isProjectLoading = false
                            }
                        } catch (_: Exception) {
                            withContext(Dispatchers.Main) {
                                isProjectLoading = false
                            }
                        }
                    }

                    val availableProjectMCVersions = remember(projectVersions) {
                        projectVersions.asSequence().flatMap { it.gameVersions }
                            .map { cleanMcVersion(it) }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .sortedDescending().toList()
                    }

                    ContentInstallerScreen(
                        onBack = { HyperUtils.removeCurrentFragment(requireActivity()) },
                        onSearch = { query, type, version, loader, source ->
                            if (selectedType != type || selectedSource != source) {
                                projects = emptyList()
                            }

                            if (selectedSource != source) {
                                val sourceVal = when (source) {
                                    ContentSource.CURSEFORGE -> 1
                                    ContentSource.HORIZON -> 2
                                    else -> 0
                                }
                                LauncherPreferences.prefs.edit {
                                    putInt("last_content_source", sourceVal)
                                }
                                LauncherPreferences.PREF_LAST_CONTENT_SOURCE = sourceVal
                            }

                            searchQuery = query
                            selectedType = type
                            selectedVersion = version
                            selectedLoader = loader
                            selectedSource = source
                        },
                        onProjectClick = { project ->
                            viewingProject = project
                        },
                        onVersionClick = { version ->
                            if (instance == null) {
                                Toast.makeText(
                                    requireContext(),
                                    "No instance selected",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@ContentInstallerScreen
                            }
                            scope.launch(Dispatchers.IO) {
                                val progressKey = "download_content"
                                if (selectedType == ContentInstallerType.MODPACKS) {

                                    try {
                                        val modpackApi =
                                            if (selectedSource == ContentSource.MODRINTH) {
                                                ModrinthApi()
                                            } else {
                                                CurseforgeApi(getString(R.string.curseforge_api_key))
                                            }

                                        val modItem = ModItem(
                                            if (selectedSource == ContentSource.MODRINTH) CommonApi.PACK_MODRINTH.toInt() else CommonApi.PACK_CURSEFORGE.toInt(),
                                            true,
                                            viewingProject?.id ?: version.id,
                                            viewingProject?.title ?: version.name,
                                            viewingProject?.description,
                                            viewingProject?.iconUrl
                                        )
                                        val modDetail = modpackApi.getModDetails(modItem) ?: ModDetail(
                                            modItem,
                                            arrayOf(version.name),
                                            arrayOf(version.gameVersions.firstOrNull() ?: ""),
                                            arrayOf(version.downloadUrl),
                                            null
                                        )
                                        val selectedVersionIndex =
                                            modDetail.versionUrls.indexOfFirst {
                                                it == version.downloadUrl || it.contains(version.id)
                                            }.let { if (it != -1) it else 0 }

                                        withContext(Dispatchers.Main) {
                                            modpackApi.handleModpackInstallation(
                                                requireContext(),
                                                modDetail,
                                                selectedVersionIndex
                                            )
                                        }
                                    } catch (e: Exception) {
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(
                                                requireContext(),
                                                "Modpack install failed: ${e.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else if (selectedType == ContentInstallerType.WORLDS) {
                                    installWorld(version, instance, progressKey)
                                } else if (selectedType == ContentInstallerType.MODS) {
                                    isDependencyChecking = true
                                    val missing = checkDependencies(
                                        version,
                                        instance,
                                        selectedSource
                                    )
                                    isDependencyChecking = false

                                    if (missing.isNotEmpty()) {
                                        missingDependencies = missing
                                        pendingDownloadVersion = version to selectedType
                                    } else {
                                        performDirectDownload(
                                            version,
                                            instance,
                                            selectedType,
                                            progressKey
                                        )
                                    }
                                } else {
                                    performDirectDownload(
                                        version,
                                        instance,
                                        selectedType,
                                        progressKey
                                    )
                                }
                            }
                        },
                        projects = projects,
                        isLoading = if (viewingProject != null) isProjectLoading else isSearching,
                        selectedVersion = selectedVersion,
                        selectedLoader = selectedLoader,
                        selectedSource = selectedSource,
                        instanceVersion = instanceVersion,
                        instanceLoader = instanceLoader,
                        viewingProject = viewingProject,
                        selectedType = selectedType,
                        projectVersions = projectVersions,
                        availableProjectMCVersions = availableProjectMCVersions,
                        selectedProjectMCVersion = selectedProjectMCVersion,
                        initialBypassWarning = initialBypass || isHorizon || selectedSource == ContentSource.HORIZON,
                        onProjectMCVersionClick = {
                            selectedProjectMCVersion = it.ifEmpty { null }
                        },
                        onBackToProjects = {
                            viewingProject = null
                            projectVersions = emptyList()
                            selectedProjectMCVersion = null
                        },
                        onRefresh = { refreshTrigger++ },
                        onImportContent = { type ->
                            mPendingImportType = type
                            importLauncher.launch("*/*")
                        }
                    )

                    if (missingDependencies.isNotEmpty()) {
                        DependencyDialog(
                            dependencies = missingDependencies,
                            onDismiss = {
                                scope.launch {
                                    pendingDownloadVersion?.let { [version, type] ->
                                        performDirectDownload(
                                            version,
                                            instance ?: return@launch,
                                            type,
                                            "download_content"
                                        )
                                    }
                                    missingDependencies = emptyList()
                                    pendingDownloadVersion = null
                                }
                            },
                            onConfirm = {
                                instance?.let { currentInstance ->
                                    val deps = missingDependencies
                                    val target = pendingDownloadVersion
                                    missingDependencies = emptyList()
                                    pendingDownloadVersion = null

                                    scope.launch(Dispatchers.IO) {
                                        downloadMissingDependencies(
                                            deps,
                                            currentInstance,
                                            selectedSource,
                                            instanceVersion,
                                            instanceLoader
                                        )
                                        target?.let { [version, type] ->
                                            performDirectDownload(
                                                version,
                                                currentInstance,
                                                type,
                                                "download_content"
                                            )
                                        }
                                    }
                                }
                            },
                            onCancel = {
                                missingDependencies = emptyList()
                                pendingDownloadVersion = null
                            }
                        )
                    }

                    if (isDependencyChecking) {
                        AlertDialog(
                            onDismissRequest = {},
                            confirmButton = {},
                            title = { Text(translatedText("Checking Dependencies...")) },
                            text = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LoadingIndicator()
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    }
                }
            }
        }
    }

    private suspend fun checkDependencies(
        version: ModrinthVersion,
        instance: Instance,
        source: ContentSource
    ): List<MissingDependency> {
        val requiredDeps = version.dependencies.filter { it.dependencyType == "required" }
        if (requiredDeps.isEmpty()) return emptyList()

        val isHorizon = HorizonUtils.isHorizonInstance(instance)
        val modsFolder = if (isHorizon) File(instance.gameDirectory, "horizon-mods") else File(instance.gameDirectory, "mods")
        if (!modsFolder.exists()) modsFolder.mkdirs()

        val installedMods = modsFolder.listFiles()?.mapNotNull { file ->
            ModMetadataReader.getMetadata(file)
        } ?: emptyList()

        val missing = mutableListOf<MissingDependency>()

        if (source == ContentSource.MODRINTH) {
            val projectIds = requiredDeps.mapNotNull { it.projectId }
            val projects = ModrinthService.getProjects(projectIds)

            requiredDeps.forEach { dep ->
                val project = projects.find { it.id == dep.projectId }
                val isInstalled = installedMods.any {
                    it.id == dep.projectId || it.name == project?.title
                }
                if (!isInstalled) {
                    missing.add(
                        MissingDependency(
                            dep.projectId ?: "",
                            project?.title ?: "Unknown Mod",
                            dep.dependencyType,
                            project?.iconUrl
                        )
                    )
                }
            }
        } else {
            val modIds = requiredDeps.mapNotNull { it.projectId?.toIntOrNull() }
            val mods = CurseForgeService.getMods(modIds)

            requiredDeps.forEach { dep ->
                val mod = mods.find { it.id == dep.projectId }
                val isInstalled = installedMods.any {
                    it.id == dep.projectId || it.name == mod?.title
                }
                if (!isInstalled) {
                    missing.add(
                        MissingDependency(
                            dep.projectId ?: "",
                            mod?.title ?: "Unknown Mod",
                            dep.dependencyType,
                            mod?.iconUrl
                        )
                    )
                }
            }
        }

        return missing
    }

    private suspend fun downloadMissingDependencies(
        missing: List<MissingDependency>,
        instance: Instance,
        source: ContentSource,
        mcVersion: String?,
        loader: String?
    ) {
        missing.forEach { dep ->
            try {
                val versions = if (source == ContentSource.MODRINTH) {
                    ModrinthService.getProjectVersions(dep.id)
                } else {
                    CurseForgeService.getProjectVersions(dep.id)
                }

                val bestVersion = versions.find { v ->
                    (mcVersion == null || v.gameVersions.any { isMcVersionCompatible(mcVersion, it) }) &&
                            isLoaderCompatible(loader, v.loaders)
                } ?: versions.firstOrNull()

                bestVersion?.let {
                    performDirectDownload(it, instance, ContentInstallerType.MODS, "download_content", source)
                }
            } catch (e: Exception) {
                Log.e("ContentInstaller", "Failed to download dependency ${dep.name}", e)
            }
        }
    }


    private suspend fun installWorld(version: ModrinthVersion, instance: Instance, progressKey: String) {
        try {
            val savesFolder = File(instance.gameDirectory, "saves")
            savesFolder.mkdirs()
            val fileName = version.downloadUrl.substringAfterLast("/")
            val tempZip = File(instance.gameDirectory, "temp_world.zip")

            TrackerKeeper.submitProgress(progressKey, 0, -1, "Downloading $fileName...")

            withContext(Dispatchers.IO) {
                val connection = DownloadUtils.openHttpConnection(version.downloadUrl)
                try {
                    val totalSize = connection.contentLength.toLong()

                    connection.inputStream.use { input ->
                        tempZip.outputStream().use { output ->
                            var bytesCopied = 0L
                            val buffer = ByteArray(8192)
                            var bytes = input.read(buffer)
                            var lastProgressUpdate = 0L
                            while (bytes >= 0) {
                                output.write(buffer, 0, bytes)
                                bytesCopied += bytes
                                if (totalSize > 0) {
                                    val currentTime = System.currentTimeMillis()
                                    if (currentTime - lastProgressUpdate > 100) {
                                        val progress = ((bytesCopied * 100) / totalSize).toInt()
                                        TrackerKeeper.submitProgress(
                                            progressKey,
                                            progress,
                                            -1,
                                            "Downloading $fileName..."
                                        )
                                        lastProgressUpdate = currentTime
                                    }
                                }
                                bytes = input.read(buffer)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }

                TrackerKeeper.submitProgress(progressKey, 100, -1, "Extracting world...")

                ZipFile(tempZip).use { zip ->
                    val entries = zip.entries()
                    var levelDatEntry: ZipEntry? = null
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.name.endsWith("level.dat")) {
                            levelDatEntry = entry
                            break
                        }
                    }

                    if (levelDatEntry == null) throw IOException("No level.dat found in zip")

                    val worldPath = levelDatEntry.name.substringBeforeLast("level.dat")
                    val worldFolderName = if (worldPath.isEmpty()) {
                        fileName.substringBeforeLast(".")
                    } else {
                        worldPath.removeSuffix("/").substringAfterLast("/")
                    }

                    val finalWorldDir = File(savesFolder, worldFolderName)
                    finalWorldDir.mkdirs()

                    val extractEntries = zip.entries()
                    while (extractEntries.hasMoreElements()) {
                        val entry = extractEntries.nextElement()
                        if (entry.name.startsWith(worldPath)) {
                            val relativePath = entry.name.substring(worldPath.length)
                            if (relativePath.isEmpty()) continue

                            val destFile = File(finalWorldDir, relativePath)
                            if (entry.isDirectory) {
                                destFile.mkdirs()
                            } else {
                                destFile.parentFile?.mkdirs()
                                zip.getInputStream(entry).use { input ->
                                    destFile.outputStream().use { output ->
                                        input.copyTo(output)
                                    }
                                }
                            }
                        }
                    }
                }
                tempZip.delete()
            }

            TrackerKeeper.submitProgress(progressKey, -1, -1)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    requireContext(),
                    "Installed World: ${version.name}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            TrackerKeeper.submitProgress(progressKey, -1, -1)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    requireContext(),
                    "Failed to install world: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private suspend fun performDirectDownload(version: ModrinthVersion, instance: Instance, type: ContentInstallerType, progressKey: String, source: ContentSource = mSelectedSource) {
        try {
            val isHorizon = HorizonUtils.isHorizonInstance(instance)
            val destFolder = when (type) {
                ContentInstallerType.MODS -> if (isHorizon) File(instance.gameDirectory, "horizon-mods") else File(instance.gameDirectory, "mods")
                ContentInstallerType.RESOURCEPACKS -> File(instance.gameDirectory, "resourcepacks")
                ContentInstallerType.SHADERS -> File(instance.gameDirectory, "shaderpacks")
                else -> File(instance.gameDirectory, "downloads")
            }
            destFolder.mkdirs()
            val fileName = version.downloadUrl.substringAfterLast("/")
            val destFile = File(destFolder, fileName)

            TrackerKeeper.submitProgress(progressKey, 0, -1, "Downloading $fileName...")

            withContext(Dispatchers.IO) {
                val connection = DownloadUtils.openHttpConnection(version.downloadUrl)
                try {
                    val totalSize = connection.contentLength.toLong()

                    connection.inputStream.use { input ->
                        destFile.outputStream().use { output ->
                            var bytesCopied = 0L
                            val buffer = ByteArray(8192)
                            var bytes = input.read(buffer)
                            var lastProgressUpdate = 0L
                            while (bytes >= 0) {
                                output.write(buffer, 0, bytes)
                                bytesCopied += bytes
                                if (totalSize > 0) {
                                    val currentTime = System.currentTimeMillis()
                                    if (currentTime - lastProgressUpdate > 100) {
                                        val progress = ((bytesCopied * 100) / totalSize).toInt()
                                        TrackerKeeper.submitProgress(
                                            progressKey,
                                            progress,
                                            -1,
                                            "Downloading $fileName..."
                                        )
                                        lastProgressUpdate = currentTime
                                    }
                                }
                                bytes = input.read(buffer)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            }

            if (type == ContentInstallerType.MODS && isHorizon) {
                enableHorizonMod(instance.gameDirectory, destFile, fileName)
            }

            TrackerKeeper.submitProgress(progressKey, -1, -1)
            withContext(Dispatchers.Main) {
                Toast.makeText(requireContext(), "Installed ${version.name}", Toast.LENGTH_SHORT)
                    .show()
            }
        } catch (e: Exception) {
            TrackerKeeper.submitProgress(progressKey, -1, -1)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    requireContext(),
                    "Failed to install: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private var mPendingImportType = ContentInstallerType.MODPACKS

    private val importLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        val context = requireContext()
        val contentResolver = context.contentResolver
        val type = mPendingImportType
        HyperApplication.sExecutorService.execute {
            performLocalInstall(uri, context, contentResolver, type)
        }
    }

    private fun performLocalInstall(uri: Uri, context: Context, contentResolver: ContentResolver, type: ContentInstallerType) {
        val fileName = HyperUtils.getFileName(context, uri) ?: return
        val outFile = File(HyperUtils.DIR_CACHE, "$fileName.cf")
        val progressKey = if (type == ContentInstallerType.MODPACKS) "install_modpack" else "install_content"
        TrackerKeeper.submitProgress(progressKey, 0, -1, "Caching content...")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return
        } catch (e: IOException) {
            HyperUtils.showErrorRemote("Error", e)
            TrackerKeeper.submitProgress(progressKey, -1, -1)
            return
        }

        try {
            if (type == ContentInstallerType.MODPACKS) {
                if (MMCInstanceImporter.isMMCInstance(outFile)) {
                    TrackerKeeper.submitProgress(progressKey, 50, -1, "Importing MMC Instance...")
                    MMCInstanceImporter.importInstance(fileName.substringBeforeLast("."), outFile)
                    HyperUtils.runOnUiThread {
                        Toast.makeText(context, "MMC Instance imported successfully", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val modpackApi: ModpackApi =
                        CommonApi(getString(R.string.curseforge_api_key))
                    modpackApi.installLocalModpack(fileName, outFile, null)
                }
            } else {
                val instance = Instances.loadSelectedInstance()
                if (instance == null) {
                    HyperUtils.runOnUiThread { Toast.makeText(context, "No instance selected", Toast.LENGTH_SHORT).show() }
                    return
                }

                val isHorizon = HorizonUtils.isHorizonInstance(instance)
                val destFolder = when (type) {
                    ContentInstallerType.MODS -> if (isHorizon) File(instance.gameDirectory, "horizon-mods") else File(instance.gameDirectory, "mods")
                    ContentInstallerType.RESOURCEPACKS -> File(instance.gameDirectory, "resourcepacks")
                    ContentInstallerType.SHADERS -> File(instance.gameDirectory, "shaderpacks")
                    ContentInstallerType.WORLDS -> File(instance.gameDirectory, "saves")
                }
                destFolder.mkdirs()

                if (type == ContentInstallerType.WORLDS) {
                    TrackerKeeper.submitProgress(progressKey, 50, -1, "Extracting world...")
                    extractWorldLocal(outFile, destFolder, fileName)
                    HyperUtils.runOnUiThread {
                        Toast.makeText(context, "World $fileName imported successfully", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val destFile = File(destFolder, fileName)
                    outFile.copyTo(destFile, overwrite = true)
                    if (type == ContentInstallerType.MODS && isHorizon) {
                        enableHorizonMod(instance.gameDirectory, destFile, fileName)
                    }
                    HyperUtils.runOnUiThread {
                        Toast.makeText(context, "Installed $fileName", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (e: Exception) {
            HyperUtils.showErrorRemote("Error", e)
        } finally {
            outFile.delete()
            TrackerKeeper.submitProgress(progressKey, -1, -1)
        }
    }

    private fun extractWorldLocal(zipFile: File, savesFolder: File, fileName: String) {
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries()
            var levelDatEntry: ZipEntry? = null
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name.endsWith("level.dat")) {
                    levelDatEntry = entry
                    break
                }
            }

            if (levelDatEntry == null) throw IOException("No level.dat found in zip")

            val worldPath = levelDatEntry.name.substringBeforeLast("level.dat")
            val worldFolderName = if (worldPath.isEmpty()) {
                fileName.substringBeforeLast(".")
            } else {
                worldPath.removeSuffix("/").substringAfterLast("/")
            }

            val finalWorldDir = File(savesFolder, worldFolderName)
            finalWorldDir.mkdirs()

            val extractEntries = zip.entries()
            while (extractEntries.hasMoreElements()) {
                val entry = extractEntries.nextElement()
                if (entry.name.startsWith(worldPath)) {
                    val relativePath = entry.name.substring(worldPath.length)
                    if (relativePath.isEmpty()) continue

                    val destFile = File(finalWorldDir, relativePath)
                    if (entry.isDirectory) {
                        destFile.mkdirs()
                    } else {
                        destFile.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input ->
                            destFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun enableHorizonMod(gameDir: File, modFile: File, fallbackFileName: String) {
        try {
            val modId = ModMetadataReader.getMetadata(modFile)?.id ?: fallbackFileName.substringBeforeLast(".")
            val horizonModsTxt = File(gameDir, "horizon-mods.txt")
            val line = "mod.$modId:true"
            val lines = if (horizonModsTxt.exists()) horizonModsTxt.readLines().toMutableList() else mutableListOf()
            val existingIndex = lines.indexOfFirst { it.startsWith("mod.$modId:") }
            if (existingIndex != -1) {
                lines[existingIndex] = line
            } else {
                lines.add(line)
            }
            horizonModsTxt.writeText(lines.joinToString("\n") + "\n")
        } catch (e: Exception) {
            Log.e("ContentInstaller", "Failed to enable mod in horizon-mods.txt", e)
        }
    }

    companion object {
        const val TAG = "ContentInstallerFragment"
    }
}