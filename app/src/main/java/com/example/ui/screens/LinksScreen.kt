package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.LinkFilter
import com.example.data.model.SharedLinkEntity
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.viewmodel.UiState
import com.example.util.FormatUtils

@Composable
fun LinksScreen(
    state: UiState,
    onFilterChange: (LinkFilter) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (SharedLinkEntity) -> Unit,
    onOpen: (String) -> Unit,
    onShowQr: (SharedLinkEntity) -> Unit,
    onVerifyAlive: (SharedLinkEntity) -> Unit,
    onReupload: (SharedLinkEntity) -> Unit,
    onDelete: (SharedLinkEntity) -> Unit,
    onClearExpired: () -> Unit,
    onStopWifiServer: () -> Unit,
    onGoToUpload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalExtendedColors.current
    var pendingDelete by remember { mutableStateOf<SharedLinkEntity?>(null) }

    val filteredLinks by remember(state.allLinks, state.linkFilter, state.nowMs) {
        derivedStateOf {
            state.allLinks.filter { link ->
                when (state.linkFilter) {
                    LinkFilter.ALL -> true
                    LinkFilter.ACTIVE -> !link.isExpired(state.nowMs)
                    LinkFilter.EXPIRING -> link.isExpiringSoon(state.nowMs)
                    LinkFilter.EXPIRED -> link.isExpired(state.nowMs)
                }
            }
        }
    }

    val activeCount = state.allLinks.count { !it.isExpired(state.nowMs) }
    val unlimitedCount = state.allLinks.count { it.isUnlimited && !it.isExpired(state.nowMs) }
    val expiredCount = state.allLinks.count { it.isExpired(state.nowMs) }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(target)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()) {
            // Active Wi-Fi server banner
            if (state.localServerStatus.isRunning) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.large,
                    color = extended.activeContainer,
                    border = BorderStroke(1.dp, extended.active.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = extended.active,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.wifi_server_running),
                                style = MaterialTheme.typography.titleSmall,
                                color = extended.active,
                            )
                            Text(
                                text = "http://${state.localServerStatus.hostIp}:${state.localServerStatus.port} • ${state.localServerStatus.activeFileCount} file(s)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(
                            onClick = onStopWifiServer,
                            modifier = Modifier.testTag("stop_wifi_server_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.stop_server),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            // Stats Strip
            if (state.allLinks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatMiniCard("Active", activeCount.toString(), extended.active, Modifier.weight(1f))
                    StatMiniCard("Unlimited", unlimitedCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    StatMiniCard("Expired", expiredCount.toString(), extended.expired, Modifier.weight(1f))
                }
            }

            // Filter Chips + Clear Expired
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.linkFilter == LinkFilter.ALL,
                    onClick = { onFilterChange(LinkFilter.ALL) },
                    label = { Text(stringResource(R.string.filter_all_apps)) },
                    modifier = Modifier.testTag("link_filter_all"),
                )
                FilterChip(
                    selected = state.linkFilter == LinkFilter.ACTIVE,
                    onClick = { onFilterChange(LinkFilter.ACTIVE) },
                    label = { Text(stringResource(R.string.filter_active)) },
                    modifier = Modifier.testTag("link_filter_active"),
                )
                FilterChip(
                    selected = state.linkFilter == LinkFilter.EXPIRING,
                    onClick = { onFilterChange(LinkFilter.EXPIRING) },
                    label = { Text(stringResource(R.string.filter_expiring)) },
                    modifier = Modifier.testTag("link_filter_expiring"),
                )
                FilterChip(
                    selected = state.linkFilter == LinkFilter.EXPIRED,
                    onClick = { onFilterChange(LinkFilter.EXPIRED) },
                    label = { Text(stringResource(R.string.filter_expired)) },
                    modifier = Modifier.testTag("link_filter_expired"),
                )
                if (expiredCount > 0) {
                    TextButton(
                        onClick = onClearExpired,
                        modifier = Modifier.testTag("clear_expired_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.clear_expired))
                    }
                }
            }

            if (filteredLinks.isEmpty()) {
                EmptyLinksState(onGoToUpload = onGoToUpload)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filteredLinks, key = { it.id }) { link ->
                        SharedLinkCard(
                            link = link,
                            nowMs = state.nowMs,
                            isChecking = state.checkingLinkId == link.id,
                            onCopy = { onCopy(link.downloadUrl) },
                            onShare = { onShare(link) },
                            onOpen = { onOpen(link.downloadUrl) },
                            onShowQr = { onShowQr(link) },
                            onVerify = { onVerifyAlive(link) },
                            onReupload = { onReupload(link) },
                            onDelete = { pendingDelete = link },
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SharedLinkCard(
    link: SharedLinkEntity,
    nowMs: Long,
    isChecking: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onShowQr: () -> Unit,
    onVerify: () -> Unit,
    onReupload: () -> Unit,
    onDelete: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    val expired = link.isExpired(nowMs)
    val expiringSoon = link.isExpiringSoon(nowMs)

    val (statusLabel, statusBg, statusFg) = when {
        expired -> Triple(stringResource(R.string.status_expired), extended.expiredContainer, extended.expired)
        link.isUnlimited -> Triple(stringResource(R.string.status_unlimited), extended.activeContainer, extended.active)
        expiringSoon -> Triple("Expiring Soon", extended.expiringContainer, extended.expiring)
        link.isLocalWifi -> Triple(stringResource(R.string.status_local), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
        else -> Triple(stringResource(R.string.status_active), extended.activeContainer, extended.active)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            link.isLocalWifi -> Icons.Outlined.Wifi
                            link.isUnlimited -> Icons.Rounded.AllInclusive
                            else -> Icons.Outlined.CloudDone
                        },
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = link.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${link.hostName} • ${FormatUtils.formatBytes(link.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                StatusPill(label = statusLabel, containerColor = statusBg, contentColor = statusFg)
            }

            Spacer(Modifier.height(10.dp))

            // URL Box
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = link.downloadUrl,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = if (expired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("link_copy_${link.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_link),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Live Countdown & Metadata row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (link.isUnlimited && !expired) {
                        "No expiration"
                    } else if (expired) {
                        "Expired"
                    } else {
                        "⏱ ${FormatUtils.formatCountdown(link.expiresAtMs, nowMs)}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = statusFg,
                )
                if (link.isLocalWifi && link.downloadCount > 0) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.downloads_count, link.downloadCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (link.lastCheckAlive != null) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (link.lastCheckAlive) extended.active else extended.expired),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = FormatUtils.formatDateTime(link.createdAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(6.dp))

            // Action Buttons Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (expired) {
                    OutlinedButton(
                        onClick = onReupload,
                        modifier = Modifier.height(48.dp).testTag("link_reupload_${link.id}"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_reupload))
                    }
                } else {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("link_share_${link.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.cd_share_link),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onShowQr,
                        modifier = Modifier.testTag("link_qr_${link.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCode2,
                            contentDescription = stringResource(R.string.cd_show_qr),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onOpen) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInBrowser,
                            contentDescription = stringResource(R.string.cd_open_browser),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onVerify,
                        enabled = !isChecking,
                        modifier = Modifier.testTag("link_verify_${link.id}"),
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = stringResource(R.string.cd_check_link),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("link_delete_${link.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_link),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLinksState(onGoToUpload: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_links)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = androidx.compose.ui.graphics.Color.White,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_links,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(220.dp).aspectRatio(4f / 3f).padding(8.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.empty_links_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_links_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onGoToUpload,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.height(50.dp).testTag("empty_upload_cta"),
        ) {
            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.go_to_upload))
        }
    }
}
