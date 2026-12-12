package com.ashmeet.hyperlauncher.utils.helper

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ashmeet.hyperbackend.customcontrols.ControlLayout
import com.ashmeet.hyperbackend.game.GameView
import com.ashmeet.hyperlauncher.components.HyperAlertDialog
import com.ashmeet.hyperlauncher.components.layout.background.LauncherBackground
import com.ashmeet.hyperlauncher.components.rail.SideNavigationRail
import com.ashmeet.hyperlauncher.screens.controls.ControlsEditorScreen
import com.ashmeet.hyperlauncher.screens.controls.GameControlsScreen
import com.ashmeet.hyperlauncher.screens.game.GameBasemainScreen
import com.ashmeet.hyperlauncher.screens.game.LoggerView
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.KeycodeUtils
import com.ashmeet.hyperlauncher.utils.SideDialogUtils
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import kotlinx.coroutines.launch
import net.ashmeet.hyperlauncher.R

object GameComposeHelper {

    @JvmStatic
    @JvmOverloads
    fun setBaseMainContent(
        composeView: ComposeView,
        isInEditor: Boolean,
        controlLayout: ControlLayout? = null,
        loggerView: LoggerView,
        gameView: GameView?,
        hostViews: Boolean,
        onDrawerStateChanged: ((Boolean) -> Unit)?,
        onDrawerControllerCreated: (LauncherComposeHelper.DrawerController) -> Unit,
        onAction: (Int) -> Unit
    ) {
        LauncherComposeHelper.ensureViewTreeOwners(composeView)
        composeView.setContent {
            PojavTheme {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                var showForceCloseDialog by remember { mutableStateOf(false) }
                var showCustomKeyDialog by remember { mutableStateOf(false) }
                var activeAction by remember { mutableStateOf<Int?>(null) }

                LaunchedEffect(drawerState.currentValue, drawerState.targetValue) {
                    val isVisible = drawerState.currentValue != DrawerValue.Closed || drawerState.targetValue != DrawerValue.Closed
                    onDrawerStateChanged?.invoke(isVisible)
                }

                onDrawerControllerCreated(object : LauncherComposeHelper.DrawerController {
                    override fun open() { scope.launch { drawerState.open() } }
                    override fun close() { scope.launch { drawerState.close() } }
                    override fun toggle() {
                        scope.launch {
                            if (drawerState.isOpen) drawerState.close()
                            else drawerState.open()
                        }
                    }
                    override fun isOpen(): Boolean = drawerState.isOpen
                })

                val mainUIContent = @Composable {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    SideNavigationRail(
                                        isEditor = isInEditor,
                                        onAction = { action ->
                                            if (!isInEditor) {
                                                when (action) {
                                                    0 -> showForceCloseDialog = true
                                                    2 -> showCustomKeyDialog = true
                                                    else -> onAction(action)
                                                }
                                            } else {
                                                when (action) {
                                                    3, 4, 5 -> activeAction = action
                                                    else -> onAction(action)
                                                }
                                            }
                                            scope.launch { drawerState.close() }
                                        },
                                        isExport = isInEditor
                                    )
                                }
                            },
                            gesturesEnabled = false
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Box(modifier = Modifier.fillMaxSize()) {

                                    if (hostViews) {
                                        controlLayout?.let { layout ->
                                            AndroidView(
                                                factory = {
                                                    layout.apply {
                                                        val parent = parent as? ViewGroup
                                                        parent?.removeView(this)
                                                    }
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        AndroidView(
                                            factory = {
                                                loggerView.apply {
                                                    val parent = parent as? ViewGroup
                                                    parent?.removeView(this)
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    if (isInEditor) {
                                        controlLayout?.let { layout ->
                                            ControlsEditorScreen(
                                                controlLayout = layout,
                                                drawerState = drawerState,
                                                hostViews = false,
                                                activeAction = activeAction,
                                                onActionConsumed = { activeAction = null }
                                            )
                                        }
                                    } else {
                                        controlLayout?.let {
                                            GameControlsScreen(
                                                drawerState = drawerState,
                                                controlLayout = it,
                                                loggerView = loggerView,
                                                gameView = gameView,
                                                hostViews = false
                                            )
                                        }
                                    }

                                    if (showForceCloseDialog) {
                                        HyperAlertDialog(
                                            onDismissRequest = { showForceCloseDialog = false },
                                            title = { Text(translatedText(stringResource(R.string.global_error))) },
                                            text = { Text(translatedText(stringResource(R.string.mcn_exit_confirm))) },
                                            confirmText = stringResource(android.R.string.ok),
                                            onConfirm = {
                                                showForceCloseDialog = false
                                                try {
                                                    HyperUtils.restartLauncherActivity(composeView.context)
                                                    HyperUtils.fullyExit()
                                                } catch (_: Throwable) {
                                                    // ignore
                                                }
                                            },
                                            dismissText = stringResource(android.R.string.cancel),
                                            onDismiss = { showForceCloseDialog = false },
                                            isDestructive = true
                                        )
                                    }

                                    if (showCustomKeyDialog) {
                                        val keyNames = remember { KeycodeUtils.generateKeyName() }
                                        HyperAlertDialog(
                                            onDismissRequest = { showCustomKeyDialog = false },
                                            title = { Text(translatedText(stringResource(R.string.control_customkey))) },
                                            text = {
                                                val scrollState = rememberScrollState()
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(350.dp)
                                                        .verticalScroll(scrollState),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    keyNames.forEachIndexed { index, name ->
                                                        Surface(
                                                            onClick = {
                                                                KeycodeUtils.execKeyIndex(index)
                                                                showCustomKeyDialog = false
                                                            },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = MaterialTheme.colorScheme.surfaceContainer
                                                        ) {
                                                            Text(
                                                                text = name,
                                                                modifier = Modifier.padding(16.dp),
                                                                style = MaterialTheme.typography.bodyLarge
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            dismissText = stringResource(android.R.string.cancel),
                                            onDismiss = { showCustomKeyDialog = false }
                                        )
                                    }

                                    if (drawerState.targetValue != DrawerValue.Closed) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.01f))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    scope.launch { drawerState.close() }
                                                }
                                        )
                                    }

                                    SideDialogUtils.activeDialog?.Content()
                                }
                            }
                        }
                    }
                }

                GameBasemainScreen(
                    drawerState = drawerState,
                    showLoading = hostViews
                ) {
                    mainUIContent()
                }
            }
        }
    }

    @JvmStatic
    fun setControlsEditorContent(
        composeView: ComposeView,
        controlLayout: ControlLayout,
        onAction: (Int) -> Unit
    ) {
        LauncherComposeHelper.ensureViewTreeOwners(composeView)
        composeView.setContent {
            PojavTheme {
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                var activeAction by remember { mutableStateOf<Int?>(null) }

                val editorContent = @Composable {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    SideNavigationRail(
                                        isEditor = true,
                                        onAction = { action ->
                                            when (action) {
                                                3, 4, 5 -> activeAction = action
                                                else -> onAction(action)
                                            }
                                            scope.launch { drawerState.close() }
                                        },
                                        isExport = true
                                    )
                                }
                            },
                            gesturesEnabled = false
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    LauncherBackground()
                                    AndroidView(
                                        factory = {
                                            controlLayout.apply {
                                                val parent = parent as? ViewGroup
                                                parent?.removeView(this)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    ControlsEditorScreen(
                                        controlLayout = controlLayout,
                                        drawerState = drawerState,
                                        hostViews = false,
                                        activeAction = activeAction,
                                        onActionConsumed = { activeAction = null }
                                    )

                                    if (drawerState.targetValue != DrawerValue.Closed) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.01f))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    scope.launch { drawerState.close() }
                                                }
                                        )
                                    }

                                    SideDialogUtils.activeDialog?.Content()
                                }
                            }
                        }
                    }
                }

                GameBasemainScreen(
                    drawerState = drawerState,
                    showLoading = false
                ) {
                    editorContent()
                }
            }
        }
    }
}
