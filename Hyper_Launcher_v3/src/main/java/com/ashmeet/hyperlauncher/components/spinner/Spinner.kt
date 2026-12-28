package com.ashmeet.hyperlauncher.components.spinner

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuGroupShapes
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.edit
import com.ashmeet.hyperlauncher.activity.HyperApplication
import com.ashmeet.hyperlauncher.authenticator.AuthType
import com.ashmeet.hyperlauncher.authenticator.accounts.Account
import com.ashmeet.hyperlauncher.authenticator.accounts.Accounts
import com.ashmeet.hyperlauncher.authenticator.impl.MicrosoftBackgroundLogin
import com.ashmeet.hyperlauncher.authenticator.listener.LoginListener
import com.ashmeet.hyperlauncher.components.HyperAlertDialog
import com.ashmeet.hyperlauncher.extra.ExtraConstants
import com.ashmeet.hyperlauncher.extra.ExtraCore
import com.ashmeet.hyperlauncher.extra.ExtraListener
import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences
import com.ashmeet.hyperlauncher.theme.PojavTheme
import com.ashmeet.hyperlauncher.utils.HyperUtils
import com.ashmeet.hyperlauncher.utils.SkinUtils
import com.ashmeet.hyperlauncher.utils.translation.translatedText
import net.ashmeet.hyperlauncher.R
import java.io.IOException

@Composable
fun AccountSpinnerCompose(
    modifier: Modifier = Modifier,
    hideDivider: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var selectedIndex by remember { mutableIntStateOf(-1) }
    var expanded by remember { mutableStateOf(value = false) }
    var showDeleteConfirm by remember { mutableStateOf(value = false) }
    var accountToDelete by remember { mutableStateOf<Account?>(null) }

    val loginListener = remember {
        object : LoginListener {
            override fun onLoginDone(account: Account?) {
                if (account != null) {
                    Accounts.setCurrent(account)
                    ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true)
                }
            }

            override fun onLoginError(errorMessage: Throwable) {
            }

            override fun onLoginProgress(step: Int) {
            }

            override fun setMaxLoginProgress(max: Int) {
            }
        }
    }

    val autoRefreshAccounts: (List<Account>) -> Unit = { accountsList ->
        HyperApplication.sExecutorService.execute {
            val prefs = LauncherPreferences.prefs
            val currentTime = System.currentTimeMillis()
            val oneDayMs = 24 * 60 * 60 * 1000L
            var refreshedAny = false

            for (account in accountsList) {
                if (account.authType == AuthType.MICROSOFT) {
                    val key = "last_auto_refresh_${account.profileId}"
                    val lastRefresh = prefs.getLong(key, 0L)
                    if ((lastRefresh == 0L) || (currentTime - lastRefresh > oneDayMs)) {
                        try {
                            val refreshed = MicrosoftBackgroundLogin.performRefresh(account)
                            refreshed?.save()
                            prefs.edit { putLong(key, currentTime) }
                            refreshedAny = true
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
            if (refreshedAny) {
                try {
                    val loadedAccounts = Accounts.load()
                    HyperUtils.runOnUiThread {
                        accounts = loadedAccounts.accounts
                        selectedIndex = loadedAccounts.selectionIndex
                        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    val reloadAccounts: (Boolean) -> Unit = { notifyOthers ->
        HyperApplication.sExecutorService.execute {
            try {
                val loadedAccounts = Accounts.load()
                HyperUtils.runOnUiThread {
                    accounts = loadedAccounts.accounts
                    selectedIndex = loadedAccounts.selectionIndex

                    if (notifyOthers) {
                        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true)
                    }
                }
                autoRefreshAccounts(loadedAccounts.accounts)
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

    LaunchedEffect(Unit) {
        reloadAccounts(true)
    }

    DisposableEffect(Unit) {
        val refreshListener = ExtraListener<Any> { _, _ ->
            reloadAccounts(false)
            false
        }

        val microsoftLoginListener = ExtraListener<String> { _, value ->
            val backgroundLogin = AuthType.MICROSOFT.createAuth()
            backgroundLogin.createAccount(loginListener, value)
            false
        }

        val elyByLoginListener = ExtraListener<String> { _, value ->
            val backgroundLogin = AuthType.ELY_BY.createAuth()
            backgroundLogin.createAccount(loginListener, value)
            false
        }

        val mojangLoginListener = ExtraListener<Array<String>> { _, value ->
            try {
                val account = Accounts.create { acc: Account -> acc.username = value[0] }
                Accounts.setCurrent(account)
                loginListener.onLoginDone(account)
            } catch (e: IOException) {
                loginListener.onLoginError(e)
            }
            false
        }

        ExtraCore.addExtraListener(ExtraConstants.REFRESH_ACCOUNT_SPINNER, refreshListener)
        ExtraCore.addExtraListener(ExtraConstants.MICROSOFT_LOGIN_TODO, microsoftLoginListener)
        ExtraCore.addExtraListener(ExtraConstants.ELYBY_LOGIN_TODO, elyByLoginListener)
        ExtraCore.addExtraListener(ExtraConstants.MOJANG_LOGIN_TODO, mojangLoginListener)

        onDispose {
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, refreshListener)
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.MICROSOFT_LOGIN_TODO, microsoftLoginListener)
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.ELYBY_LOGIN_TODO, elyByLoginListener)
            ExtraCore.removeExtraListenerFromValue(ExtraConstants.MOJANG_LOGIN_TODO, mojangLoginListener)
        }
    }

    val selectedAccount = if (selectedIndex >= 0 && selectedIndex < accounts.size) accounts[selectedIndex] else null

    AccountSpinnerUI(
        selectedAccount = selectedAccount,
        accounts = accounts,
        expanded = expanded,
        onExpandedChange = { expanded = it },
        onAddAccountClick = {
            expanded = false
            ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true)
        },
        onAccountSelected = { account ->
            expanded = false
            Accounts.setCurrent(account)
            reloadAccounts(true)
        },
        onAccountRefresh = { account ->
            expanded = false
            HyperApplication.sExecutorService.execute {
                try {
                    val refreshed = MicrosoftBackgroundLogin.performRefresh(account)
                    refreshed?.save()
                    reloadAccounts(true)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        },
        onAccountDelete = { account ->
            expanded = false
            accountToDelete = account
            showDeleteConfirm = true
        },
        hideDivider = hideDivider,
        containerColor = containerColor,
        modifier = modifier
    )

    if (showDeleteConfirm && accountToDelete != null) {
        HyperAlertDialog(
            onDismissRequest = {
                showDeleteConfirm = false
                accountToDelete = null
            },
            title = { Text(translatedText(stringResource(R.string.global_delete))) },
            text = { Text(translatedText(stringResource(R.string.warning_remove_account))) },
            confirmText = stringResource(R.string.global_delete),
            onConfirm = {
                accountToDelete?.let { Accounts.delete(it) }
                reloadAccounts(true)
                showDeleteConfirm = false
                accountToDelete = null
            },
            dismissText = stringResource(android.R.string.cancel),
            onDismiss = {
                showDeleteConfirm = false
                accountToDelete = null
            },
            isDestructive = true
        )
    }
}


@Composable
fun AccountSpinnerUI(
    selectedAccount: Account?,
    accounts: List<Account>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAddAccountClick: () -> Unit,
    onAccountSelected: (Account) -> Unit,
    onAccountRefresh: (Account) -> Unit,
    onAccountDelete: (Account) -> Unit,
    modifier: Modifier = Modifier,
    hideDivider: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    val isMatte = LauncherPreferences.PREF_LIQUID_GLASS_ELEMENTS_ENABLED

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onExpandedChange(true) },
            color = if (isMatte) containerColor.copy(alpha = 0.4f) else containerColor,
            shape = RoundedCornerShape(0.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (isMatte) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()

                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedAccount != null) {
                        AccountItemContent(
                            account = selectedAccount,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = translatedText(stringResource(R.string.main_add_account)),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp
                        )
                    }
                }

                if (!hideDivider) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }


        Box(
            modifier = Modifier
                .padding(start = 16.dp)
                .align(Alignment.BottomStart)
                .offset(y = 8.dp)
                .width(200.dp)
                .height(1.dp)
        ) {
            DropdownMenuPopup(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
                    MenuAnchorPosition.Below
                ),
                properties = PopupProperties(focusable = true, clippingEnabled = false),
                modifier = Modifier.width(300.dp)
            ) {
                Column {
                    val groupInteractionSource = remember { MutableInteractionSource() }
                    if (accounts.isNotEmpty()) {
                        val stableAccountShapes = remember {
                            MenuGroupShapes(RoundedCornerShape(12.dp), RoundedCornerShape(12.dp))
                        }

                        DropdownMenuGroup(
                            shapes = stableAccountShapes,
                            interactionSource = groupInteractionSource,
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp,
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .width(300.dp)
                                .heightIn(max = 400.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            accounts.fastForEachIndexed { index, account ->
                                val isSelected = account == selectedAccount
                                SelectableDropdownMenuItem(
                                    selected = isSelected,
                                    onClick = { onAccountSelected(account) },
                                    interactionSource = remember { MutableInteractionSource() },
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            AccountItemContent(
                                                account = account,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (account.authType == AuthType.MICROSOFT) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(32.dp)
                                                            .pointerInput(account) {
                                                                detectTapGestures {
                                                                    onAccountRefresh(account)
                                                                }
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Refresh,
                                                            contentDescription = translatedText("Refresh"),
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .pointerInput(account) {
                                                            detectTapGestures {
                                                                onAccountDelete(account)
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = translatedText("Delete"),
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    shapes = MenuDefaults.itemShape(index, accounts.size),
                                    colors = MenuDefaults.selectableItemColors(
                                        containerColor = Color.Transparent,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
                    }

                    val addAccountShapes = MenuDefaults.groupShape(0, 1)
                    val stableAddShapes = remember(addAccountShapes) {
                        addAccountShapes.copy(inactiveShape = addAccountShapes.shape)
                    }

                    DropdownMenuGroup(
                        shapes = stableAddShapes,
                        interactionSource = groupInteractionSource,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.width(300.dp)
                    ) {
                        SelectableDropdownMenuItem(
                            selected = false,
                            onClick = onAddAccountClick,
                            interactionSource = remember { MutableInteractionSource() },

                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Text(
                                        text = translatedText(stringResource(R.string.main_add_account)),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyLarge

                                    )
                                }
                            },
                            shapes = MenuDefaults.itemShape(0, 1),
                            colors = MenuDefaults.selectableItemColors(
                                containerColor = Color.Transparent,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccountItemContent(
    account: Account,
    modifier: Modifier = Modifier
) {
    val skinHead by SkinUtils.rememberSkinHead(account)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(32.dp),Alignment.Center) {
            if (skinHead != null) {
                Image(
                    bitmap = skinHead!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.FillBounds
                )
            } else {
                LoadingIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                )
            }

            if (account.authType != AuthType.LOCAL && account.authType.iconResource != 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .padding(2.dp)
                ) {
                    Icon(
                        painter = painterResource(id = account.authType.iconResource),
                        contentDescription = null,
                        modifier = Modifier.size(10.dp),
                        tint = Color.Unspecified
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column {
            Text(
                text = account.username,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Preview
@Composable
fun AccountSpinnerPreview() {
    PojavTheme {
        val account1 = remember {
            Account::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance().apply {
                username = "Steve"
                authType = AuthType.LOCAL
            }
        }
        val account2 = remember {
            Account::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance().apply {
                username = "MicrosoftUser"
                authType = AuthType.MICROSOFT
            }
        }

        var expanded by remember { mutableStateOf(false) }

        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Text("Selected:", color = MaterialTheme.colorScheme.onSurface)
            Box(modifier = Modifier.height(64.dp).fillMaxWidth()) {
                AccountSpinnerUI(
                    selectedAccount = account1,
                    accounts = listOf(account1, account2),
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    onAddAccountClick = {},
                    onAccountSelected = {},
                    onAccountRefresh = {},
                    onAccountDelete = {}
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text("Authenticating:", color = MaterialTheme.colorScheme.onSurface)
            Box(modifier = Modifier.height(64.dp).fillMaxWidth()) {
                AccountSpinnerUI(
                    selectedAccount = account2,
                    accounts = listOf(account1, account2),
                    expanded = false,
                    onExpandedChange = {},
                    onAddAccountClick = {},
                    onAccountSelected = {},
                    onAccountRefresh = {},
                    onAccountDelete = {}
                )
            }
        }
    }
}
