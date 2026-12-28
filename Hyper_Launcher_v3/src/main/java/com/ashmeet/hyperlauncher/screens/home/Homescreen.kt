package com.ashmeet.hyperlauncher.screens.home

import android.annotation.SuppressLint
import android.content.SharedPreferences
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.components.button.MineButton
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.extra.ExtraListener
import com.ashmeet.hyperlauncher.instances.DisplayInstance
import com.ashmeet.hyperlauncher.instances.Instance
import com.ashmeet.hyperlauncher.instances.InstanceIconProvider
import com.ashmeet.hyperlauncher.instances.Instances
import com.ashmeet.hyperlauncher.screens.settings.layouts.CardPosition
import com.ashmeet.hyperlauncher.screens.settings.layouts.SettingsCard
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.screens.settings.preferences.SettingsActionItem
import com.ashmeet.hyperlauncher.servers.ServerData
import com.ashmeet.hyperlauncher.servers.ServerListManager
import com.ashmeet.hyperlauncher.servers.ServerUtils
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.utils.DateUtils
import com.ashmeet.hyperlauncher.utils.SkinUtils
import com.ashmeet.hyperlauncher.utils.drawable.rememberDrawablePainter
import com.ashmeet.hyperlauncher.utils.horizon.HorizonUtils
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.ashmeet.hyperlauncher.R
import kotlin.time.Duration.Companion.milliseconds

@SuppressLint("LocalContextResourcesRead")
@Composable
fun MainMenuFragmentCompose(
    onAboutClick: () -> Unit,
    onSocialMediaClick: () -> Unit,
    onCustomControlsClick: () -> Unit,
    onInstallJarClick: () -> Unit,
    onShareLogsClick: () -> Unit,
    onOpenFilesClick: () -> Unit,
    onEditProfileClick: (DisplayInstance?) -> Unit,
    onPlayClick: () -> Unit,
    onVersionSpinnerClick: () -> Unit,
    onAccountManagerClick: () -> Unit,
    onContentInstallerClick: () -> Unit = {},
    onInstanceDirectoryClick: () -> Unit = {},
    onRecordingsGalleryClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    var launcherBgPath by remember { mutableStateOf(LauncherPreferences.PREF_LAUNCHER_BACKGROUND_PATH) }
    val hasBackground = launcherBgPath != null
    val backgroundTransparency = if (hasBackground) 0.5f else 1f
    var hideActionButtons by remember { mutableStateOf(LauncherPreferences.PREF_HIDE_SIDEBAR) }

    var selectedInstance by remember {
        mutableStateOf(
            if (isPreview) null
            else try { Instances.loadSelectedInstance() } catch (_: Exception) { null }
        )
    }

    if (!isPreview) {
        DisposableEffect(Unit) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "hide_sidebar") {
                    hideActionButtons = LauncherPreferences.prefs.getBoolean("hide_sidebar", false)
                }
                if (key == "launcher_background_path") {
                    launcherBgPath = LauncherPreferences.prefs.getString("launcher_background_path", null)
                }
                if (key == LauncherPreferences.PREF_KEY_CURRENT_INSTANCE) {
                    selectedInstance = try { Instances.loadSelectedInstance() } catch (_: Exception) { null }
                }
            }
            LauncherPreferences.prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {
                LauncherPreferences.prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
    }

    SideEffect {
        if (!isPreview) {
            val instance = try { Instances.loadSelectedInstance() } catch (_: Exception) { null }
            if (selectedInstance != instance) {
                selectedInstance = instance
            }
        }
    }

    var currentAccount by remember {
        mutableStateOf(if (isPreview) null else Accounts.getCurrent())
    }

    DisposableEffect(Unit) {
        if (isPreview) return@DisposableEffect onDispose {}

        val accountListener = ExtraListener<Any> { _, _ ->
            currentAccount = Accounts.getCurrent()
            false
        }

        ExtraCore.addExtraListener(ExtraConstants.REFRESH_ACCOUNT_SPINNER, accountListener)

        onDispose {
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, accountListener)
        }
    }

    val skinHead by SkinUtils.rememberSkinHead2D(currentAccount)

    val instanceIcon = remember(selectedInstance) {
        if (!isPreview && selectedInstance != null) {
            InstanceIconProvider.fetchIcon(context.resources, selectedInstance!!)
        } else {
            null
        }
    }

    val headInteractionSource = remember { MutableInteractionSource() }
    val isHeadPressed by headInteractionSource.collectIsPressedAsState()
    val headScale by animateFloatAsState(
        targetValue = if (isHeadPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "headScale"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (hasBackground) Color.Transparent else MaterialTheme.colorScheme.surface.copy(alpha = 0.1f),
        contentColor = MaterialTheme.colorScheme.onBackground,
        tonalElevation = 3.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isPortrait = maxHeight > maxWidth
            val isNewYear = remember { DateUtils.isNewYearPeriod() }

            if (isNewYear) {
                NewYearEffectOverlay(modifier = Modifier.fillMaxSize())
            }

            if (isPortrait) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ServerListingContent(
                            selectedInstance = selectedInstance,
                            hasBackground = hasBackground,
                            backgroundTransparency = backgroundTransparency,
                            onPlayClick = onPlayClick
                        )

                        ActionCardsContent(
                            hideActionButtons = hideActionButtons,
                            isPortrait = isPortrait,
                            onAboutClick = onAboutClick,
                            onSocialMediaClick = onSocialMediaClick,
                            onCustomControlsClick = onCustomControlsClick,
                            onContentInstallerClick = onContentInstallerClick,
                            onInstanceDirectoryClick = onInstanceDirectoryClick,
                            onRecordingsGalleryClick = onRecordingsGalleryClick,
                            onInstallJarClick = onInstallJarClick,
                            onShareLogsClick = onShareLogsClick,
                            onOpenFilesClick = onOpenFilesClick
                        )
                    }
                    SidebarCardContent(
                        modifier = Modifier.fillMaxWidth(),
                        hasBackground = hasBackground,
                        backgroundTransparency = backgroundTransparency,
                        headScale = headScale,
                        headInteractionSource = headInteractionSource,
                        currentAccount = currentAccount,
                        skinHead = skinHead,
                        instanceIcon = instanceIcon,
                        selectedInstance = selectedInstance,
                        onAccountManagerClick = onAccountManagerClick,
                        onVersionSpinnerClick = onVersionSpinnerClick,
                        onEditProfileClick = onEditProfileClick,
                        onPlayClick = onPlayClick,
                        showHead = false
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val rightSidebarWidth = 260.dp
                        if (!hideActionButtons) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                                    .padding(end = 8.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ServerListingContent(
                                    selectedInstance = selectedInstance,
                                    hasBackground = hasBackground,
                                    backgroundTransparency = backgroundTransparency,
                                    onPlayClick = onPlayClick
                                )

                                ActionCardsContent(
                                    hideActionButtons = hideActionButtons,
                                    isPortrait = isPortrait,
                                    onAboutClick = onAboutClick,
                                    onSocialMediaClick = onSocialMediaClick,
                                    onCustomControlsClick = onCustomControlsClick,
                                    onContentInstallerClick = onContentInstallerClick,
                                    onInstanceDirectoryClick = onInstanceDirectoryClick,
                                    onRecordingsGalleryClick = onRecordingsGalleryClick,
                                    onInstallJarClick = onInstallJarClick,
                                    onShareLogsClick = onShareLogsClick,
                                    onOpenFilesClick = onOpenFilesClick
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        SidebarCardContent(
                            modifier = Modifier
                                .width(rightSidebarWidth)
                                .fillMaxHeight(),
                            hasBackground = hasBackground,
                            backgroundTransparency = backgroundTransparency,
                            headScale = headScale,
                            headInteractionSource = headInteractionSource,
                            currentAccount = currentAccount,
                            skinHead = skinHead,
                            instanceIcon = instanceIcon,
                            selectedInstance = selectedInstance,
                            onAccountManagerClick = onAccountManagerClick,
                            onVersionSpinnerClick = onVersionSpinnerClick,
                            onEditProfileClick = onEditProfileClick,
                            onPlayClick = onPlayClick
                        )
                    }
                }
            }
        }
    }
}

private suspend fun fetchPartneredServerData(): List<ServerData> =
    ServerUtils.fetchPartneredServers()
        .filter { it.homescreen }
        .map { p ->
            ServerData(
                name = p.name,
                address = p.address,
                iconUrl = p.iconUrl,
                isOnline = p.isOnline,
                pingMs = p.pingMs
            )
        }
@Composable
private fun ServerListingContent(
    selectedInstance: DisplayInstance?,
    hasBackground: Boolean,
    backgroundTransparency: Float,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val instanceKey = "${selectedInstance?.name}|${selectedInstance?.versionId}"
    var servers by remember(instanceKey) { mutableStateOf(emptyList<ServerData>()) }
    var isLoading by remember(instanceKey) { mutableStateOf(true) }

    LaunchedEffect(instanceKey) {
        if (isPreview) {
            isLoading = false
            return@LaunchedEffect
        }
        val initialList = withContext(Dispatchers.IO) {
            fetchPartneredServerData()
        }
        servers = initialList
        isLoading = false

        initialList.forEachIndexed { index, server ->
            val pinged = withContext(Dispatchers.IO) {
                ServerListManager.pingServer(server.address)
            }
            servers = servers.toMutableList().also { list ->
                list[index] = list[index].copy(
                    isOnline = pinged.isOnline,
                    pingMs = pinged.pingMs
                )
            }
        }
    }

    if (servers.isEmpty()) {
        if (isLoading) {
            ServerListingSkeleton(hasBackground, backgroundTransparency, modifier)
        }
        return
    }

    ServerRowContainer(hasBackground, backgroundTransparency, modifier) {
        servers.forEach { server ->
            DiscordServerIconItem(
                server = server,
                onClick = {
                    val isHorizon = HorizonUtils.isHorizonInstance(
                        selectedInstance?.versionId,
                        (selectedInstance as? Instance)?.selectedRuntime
                    )
                    if (isHorizon) {
                        val instanceName = selectedInstance?.name
                            ?: selectedInstance?.versionId ?: "Horizon Instance"
                        HorizonUtils.launchHorizonQuickPlayServer(context, instanceName, server.address)
                    } else {
                        ExtraCore.setValue(ExtraConstants.QUICK_PLAY_SERVER, server.address)
                        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true)
                        onPlayClick()
                    }
                }
            )
        }
    }
}

@Composable
private fun ServerRowContainer(
    hasBackground: Boolean,
    backgroundTransparency: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (hasBackground) MaterialTheme.colorScheme.surface.copy(alpha = backgroundTransparency)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = translatedText("Join Here"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                content()
            }
        }
    }
}

@Composable
private fun ServerListingSkeleton(
    hasBackground: Boolean,
    backgroundTransparency: Float,
    modifier: Modifier = Modifier
) {
    ServerRowContainer(hasBackground, backgroundTransparency, modifier) {
        repeat(7) {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .size(54.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                )
            }
        }
    }
}
@Composable
private fun DiscordServerIconItem(
    server: ServerData,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val decodedIcon = remember(server.iconBase64) {
        ServerListManager.decodeBase64Icon(server.iconBase64)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 1.15f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "serverIconScale"
    )

    val translateY = remember { Animatable(0f) }
    LaunchedEffect(server.address) {
        kotlinx.coroutines.delay(kotlin.random.Random.nextLong(2000, 7000).milliseconds)
        while (true) {
            repeat(2) {
                translateY.animateTo(
                    targetValue = -12f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioHighBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
                translateY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            kotlinx.coroutines.delay(kotlin.random.Random.nextLong(8000, 22000).milliseconds)
        }
    }

    Box(
        modifier = Modifier
            .padding(top = 14.dp)
            .size(54.dp)
            .graphicsLayer(
                translationY = translateY.value,
                scaleX = scale,
                scaleY = scale,
                clip = false
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .align(Alignment.TopStart)
                .clip(RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!server.iconUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(server.iconUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = server.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator(modifier = Modifier.size(20.dp))
                        }
                    },
                    error = {
                        Icon(
                            imageVector = Icons.Default.Dns,
                            contentDescription = server.name,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                )
            } else if (decodedIcon != null) {
                Image(
                    bitmap = decodedIcon.asImageBitmap(),
                    contentDescription = server.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Dns,
                    contentDescription = server.name,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(16.dp)
                .align(Alignment.BottomStart)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            when (server.isOnline) {
                true -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFF4CAF50))
                    )
                }
                false -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                    )
                }
                null -> {
                    LoadingIndicator(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun AddServerDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, address: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(translatedText("Add Minecraft Server")) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(translatedText("Server Name")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(translatedText("Server Address / IP")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (name.isNotBlank() && address.isNotBlank()) {
                                keyboardController?.hide()
                                onAdd(name.trim(), address.trim())
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && address.isNotBlank()) {
                        keyboardController?.hide()
                        onAdd(name.trim(), address.trim())
                    }
                },
                enabled = name.isNotBlank() && address.isNotBlank()
            ) {
                Text(translatedText("Add"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(translatedText("Cancel"))
            }
        }
    )
}

@Composable
private fun ActionCardsContent(
    hideActionButtons: Boolean,
    isPortrait: Boolean,
    onAboutClick: () -> Unit,
    onSocialMediaClick: () -> Unit,
    onCustomControlsClick: () -> Unit,
    onContentInstallerClick: () -> Unit,
    onInstanceDirectoryClick: () -> Unit,
    onRecordingsGalleryClick: () -> Unit,
    onInstallJarClick: () -> Unit,
    onShareLogsClick: () -> Unit,
    onOpenFilesClick: () -> Unit
) {
    if (!hideActionButtons) {
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(R.string.home_about)),
                icon = Icons.Rounded.Info,
                position = CardPosition.TOP,
                onClick = onAboutClick
            )
            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(id = R.string.mcl_button_social_media)),
                icon = Icons.Rounded.Share,
                position = CardPosition.MIDDLE,
                onClick = onSocialMediaClick
            )

            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(id = R.string.mcl_option_customcontrol)),
                icon = Icons.Rounded.Build,
                position = CardPosition.MIDDLE,
                onClick = onCustomControlsClick
            )

            if (isPortrait) {
                ActionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    title = translatedText(stringResource(R.string.home_content_installer)),
                    icon = Icons.Rounded.Download,
                    position = CardPosition.MIDDLE,
                    onClick = onContentInstallerClick
                )
                ActionCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    title = translatedText(stringResource(R.string.home_instance_directory)),
                    icon = Icons.Rounded.Folder,
                    position = CardPosition.MIDDLE,
                    onClick = onInstanceDirectoryClick
                )
            }

            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(R.string.home_recordings_gallery)),
                icon = Icons.Rounded.Videocam,
                position = CardPosition.MIDDLE,
                onClick = onRecordingsGalleryClick
            )

            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(id = R.string.main_install_jar_file)),
                icon = Icons.Rounded.Add,
                position = CardPosition.MIDDLE,
                onClick = onInstallJarClick
            )
            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(id = R.string.main_share_logs)),
                icon = Icons.AutoMirrored.Rounded.Send,
                position = CardPosition.MIDDLE,
                onClick = onShareLogsClick
            )
            ActionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                title = translatedText(stringResource(id = R.string.mcl_button_open_directory)),
                icon = Icons.Rounded.Search,
                position = CardPosition.BOTTOM,
                onClick = onOpenFilesClick
            )
        }
    }
}

@Composable
private fun SidebarCardContent(
    modifier: Modifier = Modifier,
    hasBackground: Boolean,
    backgroundTransparency: Float,
    headScale: Float,
    headInteractionSource: MutableInteractionSource,
    currentAccount: Account?,
    skinHead: android.graphics.Bitmap?,
    instanceIcon: android.graphics.drawable.Drawable?,
    selectedInstance: DisplayInstance?,
    onAccountManagerClick: () -> Unit,
    onVersionSpinnerClick: () -> Unit,
    onEditProfileClick: (DisplayInstance?) -> Unit,
    onPlayClick: () -> Unit,
    showHead: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = if (hasBackground) MaterialTheme.colorScheme.surface.copy(alpha = backgroundTransparency)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = (if (showHead) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            if (showHead) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .scale(headScale)
                            .clickable(
                                interactionSource = headInteractionSource,
                                indication = null,
                                onClick = onAccountManagerClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentAccount != null) {
                            if (skinHead != null) {
                                Image(
                                    bitmap = skinHead.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.None
                                )
                            } else {
                                LoadingIndicator(
                                    modifier = Modifier.size(42.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = translatedText(stringResource(R.string.home_add_account)),
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Row(
                    modifier = Modifier
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onVersionSpinnerClick)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (instanceIcon != null) {
                                Image(
                                    painter = rememberDrawablePainter(instanceIcon),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val name = selectedInstance?.name
                            val instanceDisplayName = if (selectedInstance == null) {
                                translatedText(stringResource(id = R.string.no_instance))
                            } else if (name.isNullOrBlank()) {
                                translatedText(stringResource(R.string.home_unnamed))
                            } else {
                                name
                            }

                            Text(
                                text = instanceDisplayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = selectedInstance?.versionId ?: translatedText(stringResource(id = R.string.version_select_hint)),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { onEditProfileClick(selectedInstance) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = translatedText(stringResource(R.string.home_edit_profile)),
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MineButton(
                    text = translatedText(stringResource(R.string.home_launch)),
                    onClick = onPlayClick,
                    modifier = Modifier
                        .weight(1f),
                    height = 56.dp
                )
            }
        }
    }
}

@Composable
fun ActionCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    position: CardPosition = CardPosition.SINGLE,
    onClick: () -> Unit
) {
    SettingsCard(
        modifier = modifier,
        position = position,
        useSurface = true
    ) {
        SettingsActionItem(
            title = title,
            icon = icon,
            onClick = onClick
        )
    }
}

@Preview(
    showBackground = true,
    device = "spec:width=800dp,height=400dp,dpi=420",
)
@Composable
fun MainMenuRevampPreview() {
    PojavTheme {
        MainMenuFragmentCompose(
            onAboutClick = {},
            onSocialMediaClick = {},
            onCustomControlsClick = {},
            onInstallJarClick = {},
            onShareLogsClick = {},
            onOpenFilesClick = {},
            onEditProfileClick = {},
            onPlayClick = {},
            onVersionSpinnerClick = {},
            onAccountManagerClick = {},
        )
    }
}


private val NewYearColors = listOf(
    Color(0xFFFFD700), Color(0xFFFF69B4), Color(0xFF00FFFF),
    Color(0xFFFF4500), Color(0xFFB388FF), Color(0xFFFFEE58)
)

private class NewYearParticle {
    val x = kotlin.random.Random.nextFloat()
    val y = kotlin.random.Random.nextFloat()
    val speed = 0.05f + kotlin.random.Random.nextFloat() * 0.1f
    val size = 3f + kotlin.random.Random.nextFloat() * 4f
    val phase = kotlin.random.Random.nextFloat() * 6.28f
    val spin = 1.5f + kotlin.random.Random.nextFloat() * 3f
    val color = NewYearColors.random()
    val isStar = kotlin.random.Random.nextInt(4) == 0
}

@Composable
private fun NewYearEffectOverlay(modifier: Modifier = Modifier) {
    val particles = remember { List(55) { NewYearParticle() } }
    val star = remember {
        Path().apply {
            moveTo(0f, -1f)
            quadraticTo(0f, 0f, 1f, 0f)
            quadraticTo(0f, 0f, 0f, 1f)
            quadraticTo(0f, 0f, -1f, 0f)
            quadraticTo(0f, 0f, 0f, -1f)
            close()
        }
    }
    var time by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time = it - start }
        }
    }

    Canvas(modifier = modifier) {
        val t = time / 1_000_000_000f
        repeat(3) { slot ->
            val local = t + slot * 1.1f
            val cycle = (local / 3.2f).toInt()
            val age = local - cycle * 3.2f
            val random = kotlin.random.Random(cycle * 31 + slot)
            val cx = size.width * (0.1f + random.nextFloat() * 0.8f)
            val cy = size.height * (0.12f + random.nextFloat() * 0.35f)
            val color = NewYearColors[random.nextInt(NewYearColors.size)]

            if (age < 0.8f) {
                val p = age / 0.8f
                val y = size.height + (cy - size.height) * (1f - (1f - p) * (1f - p))
                drawLine(
                    color = color.copy(alpha = 0.8f),
                    start = Offset(cx, y),
                    end = Offset(cx, y + 24.dp.toPx() * (1f - p)),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else if (age < 2.4f) {
                // Burst
                val p = (age - 0.8f) / 1.6f
                val spread = 1f - (1f - p) * (1f - p) * (1f - p)
                val gravity = 40.dp.toPx() * p * p
                repeat(28) { i ->
                    val angle = i * (2f * Math.PI.toFloat() / 28f)
                    val reach = (if (i % 2 == 0) 90.dp else 60.dp).toPx()
                    val dx = kotlin.math.cos(angle) * reach
                    val dy = kotlin.math.sin(angle) * reach
                    drawLine(
                        color = color.copy(alpha = 1f - p),
                        start = Offset(cx + dx * spread * 0.8f, cy + dy * spread * 0.8f + gravity),
                        end = Offset(cx + dx * spread, cy + dy * spread + gravity),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        particles.forEach { p ->
            val y = ((p.y + t * p.speed) % 1.1f) - 0.05f
            val x = p.x + kotlin.math.sin(t * 1.4f + p.phase) * 0.025f
            val wave = kotlin.math.sin(t * p.spin + p.phase)
            val s = p.size.dp.toPx()

            withTransform({
                translate(x * size.width, y * size.height)
                if (p.isStar) {
                    val pulse = s * (0.7f + 0.5f * kotlin.math.abs(wave))
                    scale(pulse, pulse, Offset.Zero)
                } else {
                    rotate(t * p.spin * 40f, Offset.Zero)
                    scale(1f, wave, Offset.Zero) // paper flip
                }
            }) {
                if (p.isStar) {
                    drawPath(star, p.color.copy(alpha = 0.4f + 0.6f * kotlin.math.abs(wave)))
                } else {
                    drawRoundRect(
                        color = p.color.copy(alpha = 0.85f),
                        topLeft = Offset(-s / 2f, -s / 4f),
                        size = Size(s, s / 2f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }
        }
    }
}
