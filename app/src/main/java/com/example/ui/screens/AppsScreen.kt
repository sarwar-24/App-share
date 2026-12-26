package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppFilter
import com.example.data.model.AppSortOrder
import com.example.data.model.InstalledApp
import com.example.ui.components.AppIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.viewmodel.UiState
import com.example.util.FormatUtils

@Composable
fun AppsScreen(
    state: UiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
    onSortChange: (AppSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onSelectAppToUpload: (InstalledApp) -> Unit,
    onDirectShareApk: (InstalledApp) -> Unit,
    loadIcon: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val filteredApps by remember(
        state.installedApps,
        state.appSearchQuery,
        state.appFilter,
        state.appSortOrder,
    ) {
        derivedStateOf {
            val q = state.appSearchQuery.trim().lowercase()
            state.installedApps
                .asSequence()
                .filter { app ->
                    when (state.appFilter) {
                        AppFilter.USER -> !app.isSystemApp
                        AppFilter.SYSTEM -> app.isSystemApp
                        AppFilter.ALL -> true
                    }
                }
                .filter { app ->
                    q.isEmpty() ||
                        app.appName.lowercase().contains(q) ||
                        app.packageName.lowercase().contains(q)
                }
                .let { seq ->
                    when (state.appSortOrder) {
                        AppSortOrder.NAME -> seq.sortedBy { it.appName.lowercase() }
                        AppSortOrder.SIZE -> seq.sortedByDescending { it.sizeBytes }
                        AppSortOrder.UPDATED -> seq.sortedByDescending { it.lastUpdateTime }
                    }
                }
                .toList()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()) {
            // Search bar + refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.appSearchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.apps_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.appSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f).testTag("apps_search_input"),
                )
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_apps_button"),
                ) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Filter & Sort Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.appFilter == AppFilter.USER,
                    onClick = { onFilterChange(AppFilter.USER) },
                    label = { Text(stringResource(R.string.filter_user_apps)) },
                    modifier = Modifier.testTag("filter_user_apps"),
                )
                FilterChip(
                    selected = state.appFilter == AppFilter.SYSTEM,
                    onClick = { onFilterChange(AppFilter.SYSTEM) },
                    label = { Text(stringResource(R.string.filter_system_apps)) },
                    modifier = Modifier.testTag("filter_system_apps"),
                )
                FilterChip(
                    selected = state.appFilter == AppFilter.ALL,
                    onClick = { onFilterChange(AppFilter.ALL) },
                    label = { Text(stringResource(R.string.filter_all_apps)) },
                    modifier = Modifier.testTag("filter_all_apps"),
                )

                Text(
                    text = "•",
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )

                AppSortOrder.entries.forEach { order ->
                    val labelRes = when (order) {
                        AppSortOrder.NAME -> R.string.sort_name
                        AppSortOrder.SIZE -> R.string.sort_size
                        AppSortOrder.UPDATED -> R.string.sort_recent
                    }
                    FilterChip(
                        selected = state.appSortOrder == order,
                        onClick = { onSortChange(order) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            Text(
                text = "${filteredApps.size} apps available",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )

            when {
                state.isLoadingApps -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.loading_apps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                filteredApps.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.Android,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline,
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.no_apps_found),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            InstalledAppCard(
                                app = app,
                                onUpload = { onSelectAppToUpload(app) },
                                onDirectShare = { onDirectShareApk(app) },
                                loadIcon = loadIcon,
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppCard(
    app: InstalledApp,
    onUpload: () -> Unit,
    onDirectShare: () -> Unit,
    loadIcon: suspend (String) -> Bitmap?,
) {
    val extended = LocalExtendedColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconBadge(packageName = app.packageName, loadIcon = loadIcon, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.hasSplits) {
                        Spacer(Modifier.width(6.dp))
                        StatusPill(
                            label = "Split",
                            containerColor = extended.expiringContainer,
                            contentColor = extended.expiring,
                        )
                    }
                }
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "v${app.versionName} • ${FormatUtils.formatBytes(app.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDirectShare,
                modifier = Modifier.testTag("direct_share_${app.packageName}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.export_apk_direct),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            FilledTonalButton(
                onClick = onUpload,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.height(48.dp).testTag("upload_app_${app.packageName}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Link",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}
