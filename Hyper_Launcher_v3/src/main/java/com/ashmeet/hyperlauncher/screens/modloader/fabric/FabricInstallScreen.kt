package com.ashmeet.hyperlauncher.screens.modloader.fabric

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ashmeet.hyperlauncher.components.menu.HyperDropdownTextField
import com.ashmeet.hyperlauncher.components.switch.DefaultSwitch
import com.ashmeet.hyperlauncher.modloaders.fabric.FabricVersion
import com.ashmeet.hyperlauncher.modloaders.modpacks.api.ModrinthService
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.utils.installer.ModrinthVersion
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import net.ashmeet.hyperlauncher.R

@Composable
fun FabriclikeInstallScreen(
    loaderName: String,
    isLoading: Boolean,
    isInstalling: Boolean,
    gameVersions: List<FabricVersion>,
    loaderVersions: List<FabricVersion>,
    onInstall: (gameVersion: String, loaderVersion: String, isHyperClientEnabled: Boolean, hyperClientVersionId: String?) -> Unit
) {
    var selectedGameVersion by remember { mutableStateOf<FabricVersion?>(null) }
    var selectedLoaderVersion by remember { mutableStateOf<FabricVersion?>(null) }
    var onlyStable by remember { mutableStateOf(true) }
    var isHyperClientEnabled by remember { mutableStateOf(false) }

    var hyperClientVersions by remember { mutableStateOf<List<ModrinthVersion>>(emptyList()) }
    var selectedHyperClientVersion by remember { mutableStateOf<ModrinthVersion?>(null) }
    var isHyperClientLoading by remember { mutableStateOf(false) }

    LaunchedEffect(selectedGameVersion) {
        val gv = selectedGameVersion?.version ?: return@LaunchedEffect
        isHyperClientLoading = true
        try {
            val allVersions = ModrinthService.getProjectVersions("hyperclient")
            val compatible = allVersions.filter { it.gameVersions.contains(gv) && it.loaders.any { l -> l.equals("fabric", ignoreCase = true) } }
            hyperClientVersions = compatible
            selectedHyperClientVersion = compatible.firstOrNull()
        } catch (_: Exception) {
            hyperClientVersions = emptyList()
            selectedHyperClientVersion = null
        } finally {
            isHyperClientLoading = false
        }
    }

    val filteredGameVersions = remember(gameVersions, onlyStable) {
        val filtered = if (onlyStable) gameVersions.filter { it.stable } else gameVersions
        if (filtered.isEmpty() && gameVersions.isNotEmpty()) gameVersions else filtered
    }

    val filteredLoaderVersions = remember(loaderVersions, onlyStable) {
        val filtered = if (onlyStable) loaderVersions.filter { it.stable } else loaderVersions
        if (filtered.isEmpty() && loaderVersions.isNotEmpty()) loaderVersions else filtered
    }

    LaunchedEffect(filteredGameVersions) {
        if (selectedGameVersion == null && filteredGameVersions.isNotEmpty()) {
            selectedGameVersion = filteredGameVersions.first()
        }
    }

    LaunchedEffect(filteredLoaderVersions) {
        if (selectedLoaderVersion == null && filteredLoaderVersions.isNotEmpty()) {
            selectedLoaderVersion = filteredLoaderVersions.first()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (LauncherPreferences.PREF_LAUNCHER_BACKGROUND_PATH != null) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            val configuration = LocalConfiguration.current
            val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

            val contentModifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp)

            val section1: @Composable () -> Unit = {
                Column(
                    modifier = if (isPortrait) Modifier.fillMaxWidth() else Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    HyperDropdownTextField(
                        label = translatedText(stringResource(R.string.fabric_dl_game_version)),
                        items = filteredGameVersions,
                        selectedItem = selectedGameVersion,
                        itemLabel = { it.version },
                        onItemSelected = { selectedGameVersion = it }
                    )

                    HyperDropdownTextField(
                        label = translatedText(stringResource(R.string.fabric_dl_loader_version, loaderName)),
                        items = filteredLoaderVersions,
                        selectedItem = selectedLoaderVersion,
                        itemLabel = { it.version },
                        onItemSelected = { selectedLoaderVersion = it }
                    )

                    if (loaderName.lowercase() == "fabric" && isHyperClientEnabled && hyperClientVersions.isNotEmpty()) {
                        HyperDropdownTextField(
                            label = "Hyper Client Version",
                            items = hyperClientVersions,
                            selectedItem = selectedHyperClientVersion,
                            itemLabel = { it.name },
                            onItemSelected = { selectedHyperClientVersion = it }
                        )
                    }
                }
            }

            val section2: @Composable () -> Unit = {
                Column(
                    modifier = if (isPortrait) Modifier.fillMaxWidth() else Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onlyStable = !onlyStable }
                            .padding(8.dp)
                    ) {
                        Text(
                            text = translatedText(stringResource(R.string.fabric_dl_only_stable)),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        DefaultSwitch(
                            checked = onlyStable,
                            onCheckedChange = { onlyStable = it }
                        )
                    }

                    if (loaderName.lowercase() == "fabric") {
                        val isAvailable = hyperClientVersions.isNotEmpty() || isHyperClientLoading
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = isAvailable) { isHyperClientEnabled = !isHyperClientEnabled }
                                .padding(8.dp)
                                .alpha(if (isAvailable) 1f else 0.5f)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = translatedText("Hyper Client"),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    if (!isAvailable && !isHyperClientLoading) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (!isAvailable && !isHyperClientLoading)
                                        "Not available for ${selectedGameVersion?.version ?: "this version"}"
                                    else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!isAvailable && !isHyperClientLoading) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isHyperClientLoading) {
                                LoadingIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                DefaultSwitch(
                                    checked = isHyperClientEnabled && isAvailable,
                                    enabled = isAvailable,
                                    onCheckedChange = { isHyperClientEnabled = it }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val gv = selectedGameVersion?.version
                            val lv = selectedLoaderVersion?.version
                            if (gv != null && lv != null) {
                                onInstall(gv, lv, isHyperClientEnabled, selectedHyperClientVersion?.id)
                            }
                        },
                        enabled = !isLoading && !isInstalling && selectedGameVersion != null && selectedLoaderVersion != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        if (isInstalling) {
                            LoadingIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(translatedText(stringResource(R.string.global_save)))
                        }
                    }
                }
            }

            if (isPortrait) {
                Column(
                    modifier = contentModifier,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    section1()
                    section2()
                }
            } else {
                Row(
                    modifier = contentModifier,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    section1()
                    section2()
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                )
            }
        }
    }
}
