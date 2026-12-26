package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppTab
import com.example.data.model.InstalledApp
import com.example.data.model.ShareMode
import com.example.data.model.SharedLinkEntity
import com.example.ui.components.AppIconBadge
import com.example.ui.components.ExpirationSelectorCard
import com.example.ui.components.StatusPill
import com.example.ui.components.UploadProgressCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.viewmodel.UiState
import com.example.util.FormatUtils

@Composable
fun UploadScreen(
    state: UiState,
    onPickApkFile: () -> Unit,
    onNavigateTab: (AppTab) -> Unit,
    onSelectApp: (InstalledApp) -> Unit,
    onClearSelection: () -> Unit,
    onToggleBundleSplits: (Boolean) -> Unit,
    onSelectShareMode: (ShareMode) -> Unit,
    onSelectExpiryHours: (Int) -> Unit,
    onToggleUnlimited: (Boolean) -> Unit,
    onStartShare: () -> Unit,
    onCancelUpload: () -> Unit,
    onDismissUploadError: () -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (SharedLinkEntity) -> Unit,
    onShowQr: (SharedLinkEntity) -> Unit,
    loadIcon: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val extended = LocalExtendedColors.current
    val activeLinks = state.allLinks.filter { !it.isExpired(state.nowMs) }.take(3)
    val quickApps = state.installedApps.filter { !it.isSystemApp }.take(8)
        .ifEmpty { state.installedApps.take(8) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Banner Card
            item(key = "hero") {
                HeroBannerCard(
                    activeCount = state.allLinks.count { !it.isExpired(state.nowMs) },
                    installedCount = state.installedApps.size,
                )
            }

            // Dual Action Picker Row
            item(key = "pickers") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SourcePickerTile(
                        title = stringResource(R.string.pick_apk_title),
                        subtitle = stringResource(R.string.pick_apk_subtitle),
                        icon = Icons.Outlined.FolderOpen,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        onClick = onPickApkFile,
                        isLoading = state.isInspectingFile,
                        testTag = "pick_apk_button",
                        modifier = Modifier.weight(1f),
                    )
                    SourcePickerTile(
                        title = stringResource(R.string.browse_apps_title),
                        subtitle = stringResource(R.string.browse_apps_subtitle),
                        icon = Icons.Outlined.Android,
                        accentColor = extended.active,
                        containerColor = extended.activeContainer.copy(alpha = 0.55f),
                        onClick = { onNavigateTab(AppTab.APPS) },
                        isLoading = false,
                        testTag = "browse_apps_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Selected Package Card
            item(key = "selected_pkg") {
                val pkg = state.selectedPackage
                AnimatedVisibility(visible = pkg != null) {
                    if (pkg != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIconBadge(
                                        packageName = pkg.packageName,
                                        loadIcon = loadIcon,
                                        size = 48.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = pkg.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (pkg.hasSplits) {
                                                Spacer(Modifier.width(6.dp))
                                                StatusPill(
                                                    label = stringResource(R.string.split_apk_badge),
                                                    containerColor = extended.expiringContainer,
                                                    contentColor = extended.expiring,
                                                )
                                            }
                                        }
                                        val meta = buildString {
                                            if (pkg.versionName.isNotBlank()) append("v${pkg.versionName} • ")
                                            append(FormatUtils.formatBytes(pkg.sizeBytes))
                                            append(" • ")
                                            append(pkg.fileName)
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = onClearSelection,
                                        modifier = Modifier.testTag("clear_selected_package"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                if (pkg.hasSplits) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.bundle_splits),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Switch(
                                                checked = pkg.bundleSplits,
                                                onCheckedChange = onToggleBundleSplits,
                                                modifier = Modifier.testTag("bundle_splits_switch"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Share Mode Toggle Card (Cloud vs Local Wi-Fi)
            item(key = "share_mode") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.delivery_mode_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val options = listOf(
                                ShareMode.CLOUD to Pair(R.string.mode_cloud, Icons.Outlined.CloudUpload),
                                ShareMode.LOCAL_WIFI to Pair(R.string.mode_wifi, Icons.Outlined.Wifi),
                            )
                            options.forEachIndexed { idx, (mode, pair) ->
                                SegmentedButton(
                                    selected = state.shareMode == mode,
                                    onClick = { onSelectShareMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                                    icon = {
                                        SegmentedButtonDefaults.Icon(active = state.shareMode == mode) {
                                            Icon(
                                                imageVector = pair.second,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("share_mode_${mode.name.lowercase()}"),
                                ) {
                                    Text(stringResource(pair.first), maxLines = 1)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (state.shareMode == ShareMode.CLOUD) {
                                stringResource(R.string.mode_cloud_desc) + " • Host: ${state.settings.hostPreference.label}"
                            } else {
                                stringResource(R.string.mode_wifi_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Custom Link Expiration Card (1h-24h & Unlimited)
            item(key = "expiration") {
                ExpirationSelectorCard(
                    expiration = state.expiration,
                    isLocalWifi = state.shareMode == ShareMode.LOCAL_WIFI,
                    onSelectHours = onSelectExpiryHours,
                    onToggleUnlimited = onToggleUnlimited,
                )
            }

            // Live Upload Progress / Error Card
            item(key = "progress") {
                UploadProgressCard(
                    progress = state.uploadProgress,
                    onCancel = onCancelUpload,
                    onDismissError = onDismissUploadError,
                )
            }

            // Primary Generate Share Link CTA
            item(key = "cta") {
                val hasSelection = state.selectedPackage != null
                Button(
                    onClick = if (hasSelection) onStartShare else onPickApkFile,
                    enabled = !state.uploadProgress.isActive,
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.shareMode == ShareMode.LOCAL_WIFI) {
                            extended.active
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("generate_link_button"),
                ) {
                    Icon(
                        imageVector = when {
                            !hasSelection -> Icons.Rounded.UploadFile
                            state.shareMode == ShareMode.LOCAL_WIFI -> Icons.Outlined.Wifi
                            else -> Icons.Rounded.Bolt
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            !hasSelection -> stringResource(R.string.pick_apk_title)
                            state.shareMode == ShareMode.LOCAL_WIFI -> stringResource(R.string.start_wifi_share)
                            else -> "${stringResource(R.string.upload_and_generate)} (${state.expiration.shortLabel})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                }
            }

            // Quick Share Installed Apps Carousel
            if (quickApps.isNotEmpty()) {
                item(key = "quick_apps_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.recent_apps_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { onNavigateTab(AppTab.APPS) },
                            modifier = Modifier.testTag("see_all_apps_button"),
                        ) {
                            Text(stringResource(R.string.see_all))
                        }
                    }
                }
                item(key = "quick_apps_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        quickApps.forEach { app ->
                            QuickAppChipCard(
                                app = app,
                                isSelected = state.selectedPackage?.packageName == app.packageName,
                                onClick = { onSelectApp(app) },
                                loadIcon = loadIcon,
                            )
                        }
                    }
                }
            }

            // Recent Active Links Preview
            if (activeLinks.isNotEmpty()) {
                item(key = "recent_links_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.recent_links_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { onNavigateTab(AppTab.LINKS) },
                            modifier = Modifier.testTag("see_all_links_button"),
                        ) {
                            Text(stringResource(R.string.see_all))
                        }
                    }
                }
                items(activeLinks, key = { "recent_${it.id}" }) { link ->
                    CompactActiveLinkRow(
                        link = link,
                        nowMs = state.nowMs,
                        onCopy = { onCopyLink(link.downloadUrl) },
                        onShare = { onShareLink(link) },
                        onShowQr = { onShowQr(link) },
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HeroBannerCard(
    activeCount: Int,
    installedCount: Int,
) {
    val extended = LocalExtendedColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_upload_banner)
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = extended.heroStart),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 7.2f),
        ) {
            AsyncImage(
                model = R.drawable.img_upload_banner,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEC09152E),
                                Color(0xB80E2754),
                                Color(0x400E7490),
                            )
                        )
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x332DD4BF),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF5EEAD4),
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "1h–24h • Unlimited",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFF99F6E4),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "$installedCount apps ready • $activeCount active links",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE2E8F0),
                )
            }
        }
    }
}

@Composable
private fun SourcePickerTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
    isLoading: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(126.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = !isLoading, onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = accentColor,
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickAppChipCard(
    app: InstalledApp,
    isSelected: Boolean,
    onClick: () -> Unit,
    loadIcon: suspend (String) -> Bitmap?,
) {
    Surface(
        modifier = Modifier
            .width(104.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("quick_app_${app.packageName}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIconBadge(packageName = app.packageName, loadIcon = loadIcon, size = 44.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = app.appName,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = FormatUtils.formatBytes(app.sizeBytes),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactActiveLinkRow(
    link: SharedLinkEntity,
    nowMs: Long,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onShowQr: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(extended.activeContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (link.isLocalWifi) Icons.Outlined.Wifi else Icons.Outlined.Link,
                    contentDescription = null,
                    tint = extended.active,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (link.isUnlimited) "Unlimited" else FormatUtils.formatCountdown(link.expiresAtMs, nowMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = extended.active,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_link),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onShowQr) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = stringResource(R.string.cd_show_qr),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.cd_share_link),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
