package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppTab
import com.example.data.model.ThemeMode
import com.example.ui.components.AppShareTopBar
import com.example.ui.components.QrCodeDialog
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.ShareResultBottomSheet
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.LinksScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.AppShareTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.util.ShareUtils
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingIncomingUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIncomingUri = extractIncomingUri(intent)

        val container = (application as AppShareApplication).container

        setContent {
            val viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory(container))
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingIncomingUri) {
                pendingIncomingUri?.let { uri ->
                    pendingIncomingUri = null
                    viewModel.selectDocumentUri(uri)
                }
            }

            val darkTheme = when (state.settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            AppShareTheme(darkTheme = darkTheme) {
                AppShareRoot(
                    viewModel = viewModel,
                    isDarkTheme = darkTheme,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIncomingUri = extractIncomingUri(intent)
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
    }
}

@Composable
private fun AppShareRoot(
    viewModel: MainViewModel,
    isDarkTheme: Boolean,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.selectDocumentUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Handle system Back button from secondary tabs cleanly
    BackHandler(enabled = state.currentTab != AppTab.UPLOAD) {
        viewModel.selectTab(AppTab.UPLOAD)
    }

    val activeLinksCount = state.allLinks.count { !it.isExpired(state.nowMs) }

    val copyAndNotify: (String) -> Unit = { url ->
        ShareUtils.copyLink(context, url)
        viewModel.showMessage(context.getString(R.string.copied_to_clipboard))
    }

    val launchPicker: () -> Unit = {
        apkPickerLauncher.launch(
            arrayOf(
                "application/vnd.android.package-archive",
                "application/zip",
                "application/octet-stream",
                "*/*",
            )
        )
    }

    val navItems = listOf(
        Triple(AppTab.UPLOAD, R.string.nav_upload, Pair(Icons.Filled.CloudUpload, Icons.Outlined.CloudUpload)),
        Triple(AppTab.APPS, R.string.nav_apps, Pair(Icons.Filled.Apps, Icons.Outlined.Apps)),
        Triple(AppTab.LINKS, R.string.nav_links, Pair(Icons.Filled.Link, Icons.Outlined.Link)),
    )

    val topSubtitle = when (state.currentTab) {
        AppTab.UPLOAD -> stringResource(R.string.tagline)
        AppTab.APPS -> "${state.installedApps.size} installed apps"
        AppTab.LINKS -> if (activeLinksCount > 0) "$activeLinksCount active link(s)" else "History & live timers"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.navigationBars,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            navItems.forEach { (tab, labelRes, icons) ->
                                val selected = state.currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        if (tab == AppTab.LINKS && activeLinksCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge { Text(activeLinksCount.toString()) }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) icons.first else icons.second,
                                                    contentDescription = stringResource(labelRes),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) icons.first else icons.second,
                                                contentDescription = stringResource(labelRes),
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                        ) {
                            navItems.forEach { (tab, labelRes, icons) ->
                                val selected = state.currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        if (tab == AppTab.LINKS && activeLinksCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge { Text(activeLinksCount.toString()) }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) icons.first else icons.second,
                                                    contentDescription = stringResource(labelRes),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) icons.first else icons.second,
                                                contentDescription = stringResource(labelRes),
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding(),
                    ) {
                        AppShareTopBar(
                            title = stringResource(R.string.app_name),
                            subtitle = topSubtitle,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = { viewModel.toggleQuickTheme() },
                            onOpenSettings = { viewModel.setSettingsOpen(true) },
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            Crossfade(targetState = state.currentTab, label = "tab_crossfade") { tab ->
                                when (tab) {
                                    AppTab.UPLOAD -> UploadScreen(
                                        state = state,
                                        onPickApkFile = launchPicker,
                                        onNavigateTab = { viewModel.selectTab(it) },
                                        onSelectApp = { viewModel.selectInstalledApp(it, navigateToUpload = false) },
                                        onClearSelection = { viewModel.clearSelectedPackage() },
                                        onToggleBundleSplits = { viewModel.toggleBundleSplits(it) },
                                        onSelectShareMode = { viewModel.setShareMode(it) },
                                        onSelectExpiryHours = { viewModel.setCustomExpiryHours(it) },
                                        onToggleUnlimited = { viewModel.setUnlimitedExpiry(it) },
                                        onStartShare = { viewModel.startShareAction() },
                                        onCancelUpload = { viewModel.cancelUpload() },
                                        onDismissUploadError = { viewModel.dismissUploadError() },
                                        onCopyLink = copyAndNotify,
                                        onShareLink = { ShareUtils.shareLinkText(context, it) },
                                        onShowQr = { viewModel.showQrDialog(it) },
                                        loadIcon = { pkg -> viewModel.loadAppIcon(pkg) },
                                    )

                                    AppTab.APPS -> AppsScreen(
                                        state = state,
                                        onSearchChange = { viewModel.setAppSearchQuery(it) },
                                        onFilterChange = { viewModel.setAppFilter(it) },
                                        onSortChange = { viewModel.setAppSortOrder(it) },
                                        onRefresh = { viewModel.refreshInstalledApps() },
                                        onSelectAppToUpload = { viewModel.selectInstalledApp(it, navigateToUpload = true) },
                                        onDirectShareApk = { app ->
                                            coroutineScope.launch {
                                                val file = viewModel.prepareDirectApkFile(app)
                                                if (file != null) {
                                                    ShareUtils.shareLocalApkFile(context, file, app.appName)
                                                } else {
                                                    viewModel.showMessage("Could not prepare APK file.")
                                                }
                                            }
                                        },
                                        loadIcon = { pkg -> viewModel.loadAppIcon(pkg) },
                                    )

                                    AppTab.LINKS -> LinksScreen(
                                        state = state,
                                        onFilterChange = { viewModel.setLinkFilter(it) },
                                        onCopy = copyAndNotify,
                                        onShare = { ShareUtils.shareLinkText(context, it) },
                                        onOpen = { ShareUtils.openUrl(context, it) },
                                        onShowQr = { viewModel.showQrDialog(it) },
                                        onVerifyAlive = { viewModel.verifyLinkAlive(it) },
                                        onReupload = { viewModel.reuploadFromLink(it) },
                                        onDelete = { viewModel.deleteLink(it) },
                                        onClearExpired = { viewModel.clearExpiredLinks() },
                                        onStopWifiServer = { viewModel.stopLocalWifiServer() },
                                        onGoToUpload = { viewModel.selectTab(AppTab.UPLOAD) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Share Result Sheet after upload/server creation
    state.shareResultLink?.let { resultLink ->
        ShareResultBottomSheet(
            link = resultLink,
            onDismiss = { viewModel.dismissShareResult() },
            onCopy = copyAndNotify,
            onShowQr = { viewModel.showQrDialog(it) },
        )
    }

    // Scannable QR Code Dialog
    state.qrDialogLink?.let { qrLink ->
        QrCodeDialog(
            link = qrLink,
            onDismiss = { viewModel.showQrDialog(null) },
            onCopy = copyAndNotify,
        )
    }

    // Settings Bottom Sheet (Theme, Default Host, Default Expiry)
    if (state.isSettingsOpen) {
        SettingsBottomSheet(
            settings = state.settings,
            onDismiss = { viewModel.setSettingsOpen(false) },
            onSelectTheme = { viewModel.setThemeMode(it) },
            onSelectHost = { viewModel.setHostPreference(it) },
            onSetDefaultExpiry = { hrs, unlim -> viewModel.setDefaultExpiry(hrs, unlim) },
        )
    }
}
