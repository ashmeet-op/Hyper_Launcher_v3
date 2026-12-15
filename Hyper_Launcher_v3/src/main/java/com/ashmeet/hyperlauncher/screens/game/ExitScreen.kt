package com.ashmeet.hyperlauncher.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.components.HyperAlertDialog
import com.ashmeet.hyperlauncher.components.HyperOutlinedTextField
import com.ashmeet.hyperlauncher.components.text.MarkdownText
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.utils.GeminiCrashAnalyzer
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import kotlinx.coroutines.launch
import net.ashmeet.hyperlauncher.R


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExitScreen(
    logs: String,
    onShareClick: () -> Unit,
    onRestartClick: () -> Unit,
    onOpenCrashReport: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val ignoreNotch = isPreview || LauncherPreferences.PREF_IGNORE_NOTCH

    val crashReportPath = remember(logs) {
        val marker = "#@!@# Game crashed! Crash report saved to: #@!@# "
        val index = logs.indexOf(marker)
        if (index != -1) {
            logs.substring(index + marker.length).trim().substringBefore("\n")
        } else null
    }

    var isAnalyzing by remember { mutableStateOf(value = false) }
    var aiResult by remember { mutableStateOf<String?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var showApiKeyDialog by remember { mutableStateOf(value = false) }
    var viewingAiResult by remember { mutableStateOf(value = false) }

    val coroutineScope = rememberCoroutineScope()

    val runAiInspection = {
        isAnalyzing = true
        viewingAiResult = true
        aiError = null
        coroutineScope.launch {
            val result = GeminiCrashAnalyzer.analyze(context, logs)
            isAnalyzing = false
            result.fold(
                onSuccess = { answer ->
                    aiResult = answer
                    viewingAiResult = true
                },
                onFailure = { error ->
                    val msg = error.message ?: ""
                    if (msg == "API_KEY_INVALID" || msg == "API_KEY_MISSING" || (error is IllegalStateException && msg.contains("API_KEY"))) {
                        showApiKeyDialog = true
                    } else {
                        aiError = error.localizedMessage ?: "Unknown error occurred during AI analysis."
                    }
                }
            )
        }
    }

    val logsContent = @Composable { modifier: Modifier ->
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SecondaryTabRow(
                    selectedTabIndex = if (viewingAiResult) 1 else 0,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                    divider = {},
                    indicator = @Composable {
                        val selectedIndex = if (viewingAiResult) 1 else 0
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier
                                .tabIndicatorOffset(selectedIndex)
                                .padding(horizontal = 24.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            height = 4.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                    Tab(
                        selected = !viewingAiResult,
                        onClick = { viewingAiResult = false },
                        text = { Text(stringResource(R.string.exit_game_logs), fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = viewingAiResult,
                        onClick = {
                            if (aiResult == null && !isAnalyzing) {
                                runAiInspection()
                            } else if (aiResult != null) {
                                viewingAiResult = true
                            }
                        },
                        text = { Text(stringResource(R.string.exit_ai_analysis), fontWeight = FontWeight.Bold) }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp)
                ) {
                    if (isAnalyzing) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator()
                        }
                    } else if (viewingAiResult) {
                        if (aiResult != null) {
                            val aiScrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(aiScrollState)
                            ) {
                                AnimatedVisibility(
                                    visible = true,
                                    enter = fadeIn() + expandVertically()
                                ) {
                                    MarkdownText(
                                        markdown = aiResult ?: "",
                                        color = MaterialTheme.colorScheme.onBackground,
                                        baseFontSize = 13.sp,
                                        baseLineHeight = 18.sp
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Button(onClick = { runAiInspection() }, shape = CircleShape) {
                                    Text(stringResource(R.string.exit_run_ai_inspection))
                                }
                            }
                        }
                    } else {
                        val logScrollState = rememberScrollState()
                        Text(
                            text = logs,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(logScrollState),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }

    val actionButtons = @Composable { modifier: Modifier ->
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (crashReportPath != null) {
                Button(
                    onClick = { runAiInspection() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = translatedText(stringResource(R.string.exit_inspect_with_ai)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { onOpenCrashReport(crashReportPath) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Text(
                        text = translatedText(stringResource(R.string.exit_crash_report)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedButton(
                onClick = onShareClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape
            ) {
                Text(
                    text = translatedText(stringResource(R.string.main_share_logs)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onRestartClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = translatedText(stringResource(R.string.global_restart)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isPortrait = maxHeight > maxWidth
            val layoutModifier = if (ignoreNotch) {
                Modifier.fillMaxSize()
            } else if (isPortrait) {
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Vertical))
            } else {
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            }

            if (isPortrait) {
                Column(
                    modifier = layoutModifier
                        .padding(16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    logsContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    actionButtons(
                        Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = layoutModifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    logsContent(
                        Modifier
                            .weight(0.65f)
                            .fillMaxHeight()
                    )

                    Spacer(modifier = Modifier.width(20.dp))

                    actionButtons(
                        Modifier
                            .weight(0.35f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    if (showApiKeyDialog) {
        var apiKeyText by remember { mutableStateOf(LauncherPreferences.PREF_GEMINI_API_KEY ?: "") }
        HyperAlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            title = { Text(text = translatedText("Custom Gemini API Key Required")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = translatedText("The Gemini API key is missing or invalid. Please enter your Google Gemini API key below to enable AI crash inspection (it will also enable and save to Developer Options)."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HyperOutlinedTextField(
                        value = apiKeyText,
                        onValueChange = { apiKeyText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(translatedText("Gemini API Key")) },
                        singleLine = true
                    )
                }
            },
            confirmText = translatedText("Save & Analyze"),
            onConfirm = {
                val trimmed = apiKeyText.trim()
                LauncherPreferences.PREF_DEVELOPER_OPTIONS = true
                LauncherPreferences.PREF_GEMINI_API_KEY = trimmed
                LauncherPreferences.prefs.edit(commit = true) {
                    putBoolean("developer_options", true)
                    putString("geminiApiKey", trimmed)
                }
                LauncherPreferences.loadPreferences(context)
                showApiKeyDialog = false
                if (trimmed.isNotBlank()) {
                    runAiInspection()
                }
            },
            dismissText = translatedText(stringResource(android.R.string.cancel)),
            onDismiss = { showApiKeyDialog = false }
        )
    }

    if (aiError != null) {
        HyperAlertDialog(
            onDismissRequest = { aiError = null },
            title = { Text(text = translatedText(stringResource(R.string.exit_ai_inspection_failed))) },
            text = {
                Text(
                    text = aiError ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            },
            confirmText = "OK",
            onConfirm = { aiError = null }
        )
    }
}

@Preview(showBackground = true, device = "spec:width=800dp,height=400dp,dpi=420")
@Composable
fun ExitScreenPreview() {
    PojavTheme {
        ExitScreen(
            logs = "[10:57:55] [main/INFO]: Loading Minecraft...\n".repeat(20),
            onShareClick = {},
            onRestartClick = {}
        )
    }
}

@Preview(showBackground = true, device = "spec:width=400dp,height=800dp,dpi=420")
@Composable
fun ExitScreenPortraitPreview() {
    PojavTheme {
        ExitScreen(
            logs = "[10:57:55] [main/INFO]: Loading Minecraft...\n".repeat(20),
            onShareClick = {},
            onRestartClick = {}
        )
    }
}
