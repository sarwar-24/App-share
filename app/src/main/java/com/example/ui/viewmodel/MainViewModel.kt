package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.UserSettings
import com.example.data.model.AppFilter
import com.example.data.model.AppSortOrder
import com.example.data.model.AppTab
import com.example.data.model.ExpirationConfig
import com.example.data.model.InstalledApp
import com.example.data.model.LinkFilter
import com.example.data.model.LocalServerStatus
import com.example.data.model.PackageSource
import com.example.data.model.SelectedPackage
import com.example.data.model.ShareMode
import com.example.data.model.SharedLinkEntity
import com.example.data.model.ThemeMode
import com.example.data.model.UploadHostPreference
import com.example.data.model.UploadProgressState
import com.example.util.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UiState(
    val currentTab: AppTab = AppTab.UPLOAD,
    val settings: UserSettings = UserSettings(),
    val selectedPackage: SelectedPackage? = null,
    val shareMode: ShareMode = ShareMode.CLOUD,
    val expiration: ExpirationConfig = ExpirationConfig(hours = 24, isUnlimited = false),
    val uploadProgress: UploadProgressState = UploadProgressState(),
    val installedApps: List<InstalledApp> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val appFilter: AppFilter = AppFilter.USER,
    val appSortOrder: AppSortOrder = AppSortOrder.NAME,
    val linkFilter: LinkFilter = LinkFilter.ALL,
    val allLinks: List<SharedLinkEntity> = emptyList(),
    val localServerStatus: LocalServerStatus = LocalServerStatus(),
    val nowMs: Long = System.currentTimeMillis(),
    val shareResultLink: SharedLinkEntity? = null,
    val qrDialogLink: SharedLinkEntity? = null,
    val isSettingsOpen: Boolean = false,
    val checkingLinkId: Long? = null,
    val isInspectingFile: Boolean = false,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val _localState = MutableStateFlow(UiState())
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private var uploadJob: Job? = null

    val uiState: StateFlow<UiState> = combine(
        _localState,
        container.settingsRepository.settingsFlow,
        container.linkDao.observeAllLinks(),
        container.localWifiServer.status,
    ) { local, settings, links, serverStatus ->
        local.copy(
            settings = settings,
            allLinks = links,
            localServerStatus = serverStatus,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UiState(),
    )

    init {
        viewModelScope.launch {
            val saved = container.settingsRepository.settingsFlow.first()
            _localState.update {
                it.copy(
                    settings = saved,
                    expiration = ExpirationConfig(
                        hours = saved.defaultExpiryHours,
                        isUnlimited = saved.defaultIsUnlimited,
                    ),
                )
            }
        }
        refreshInstalledApps()
        startClockTicker()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                _localState.update { it.copy(nowMs = System.currentTimeMillis()) }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _localState.update { it.copy(currentTab = tab) }
    }

    fun toggleQuickTheme() {
        val current = uiState.value.settings.themeMode
        val next = when (current) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.settingsRepository.setThemeMode(mode)
        }
    }

    fun setHostPreference(pref: UploadHostPreference) {
        viewModelScope.launch {
            container.settingsRepository.setHostPreference(pref)
        }
    }

    fun setDefaultExpiry(hours: Int, isUnlimited: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultExpiry(hours, isUnlimited)
        }
    }

    fun setSettingsOpen(open: Boolean) {
        _localState.update { it.copy(isSettingsOpen = open) }
    }

    fun setShareMode(mode: ShareMode) {
        _localState.update { it.copy(shareMode = mode) }
    }

    fun setCustomExpiryHours(hours: Int) {
        val clamped = hours.coerceIn(1, 24)
        _localState.update {
            it.copy(expiration = ExpirationConfig(hours = clamped, isUnlimited = false))
        }
    }

    fun setUnlimitedExpiry(unlimited: Boolean) {
        _localState.update { state ->
            state.copy(
                expiration = state.expiration.copy(
                    isUnlimited = unlimited,
                    hours = state.expiration.hours.coerceIn(1, 24),
                )
            )
        }
    }

    fun setAppSearchQuery(query: String) {
        _localState.update { it.copy(appSearchQuery = query) }
    }

    fun setAppFilter(filter: AppFilter) {
        _localState.update { it.copy(appFilter = filter) }
    }

    fun setAppSortOrder(sortOrder: AppSortOrder) {
        _localState.update { it.copy(appSortOrder = sortOrder) }
    }

    fun setLinkFilter(filter: LinkFilter) {
        _localState.update { it.copy(linkFilter = filter) }
    }

    fun dismissShareResult() {
        _localState.update { it.copy(shareResultLink = null) }
    }

    fun showQrDialog(link: SharedLinkEntity?) {
        _localState.update { it.copy(qrDialogLink = link) }
    }

    fun clearSelectedPackage() {
        _localState.update { it.copy(selectedPackage = null) }
    }

    fun toggleBundleSplits(bundle: Boolean) {
        _localState.update { state ->
            val current = state.selectedPackage ?: return@update state
            val src = current.source
            if (src is PackageSource.FromInstalledApp && src.app.hasSplits) {
                val app = src.app
                val newSize = if (bundle) app.totalBundleSizeBytes else app.sizeBytes
                val newExt = if (bundle) "zip" else "apk"
                val newName = FormatUtils.sanitizeFileName(
                    "${app.appName}_v${app.versionName}" + if (bundle) "_bundle" else "",
                    newExt,
                )
                state.copy(
                    selectedPackage = current.copy(
                        source = src.copy(bundleSplits = bundle),
                        bundleSplits = bundle,
                        sizeBytes = newSize,
                        fileName = newName,
                    )
                )
            } else {
                state
            }
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _localState.update { it.copy(isLoadingApps = true) }
            val apps = runCatching { container.installedAppsRepository.loadInstalledApps() }
                .getOrDefault(emptyList())
            _localState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    suspend fun loadAppIcon(packageName: String): Bitmap? =
        container.installedAppsRepository.loadAppIcon(packageName)

    fun selectInstalledApp(app: InstalledApp, navigateToUpload: Boolean = true) {
        val pkg = SelectedPackage(
            source = PackageSource.FromInstalledApp(app, bundleSplits = false),
            displayName = app.appName,
            packageName = app.packageName,
            versionName = app.versionName,
            fileName = FormatUtils.sanitizeFileName("${app.appName}_v${app.versionName}", "apk"),
            sizeBytes = app.sizeBytes,
            hasSplits = app.hasSplits,
            bundleSplits = false,
            isApk = true,
        )
        _localState.update {
            it.copy(
                selectedPackage = pkg,
                currentTab = if (navigateToUpload) AppTab.UPLOAD else it.currentTab,
                uploadProgress = UploadProgressState(),
            )
        }
    }

    fun selectDocumentUri(uri: Uri) {
        viewModelScope.launch {
            _localState.update { it.copy(isInspectingFile = true) }
            val inspected = container.installedAppsRepository.inspectDocumentUri(uri)
            if (inspected != null) {
                _localState.update {
                    it.copy(
                        selectedPackage = inspected,
                        currentTab = AppTab.UPLOAD,
                        isInspectingFile = false,
                        uploadProgress = UploadProgressState(),
                    )
                }
            } else {
                _localState.update { it.copy(isInspectingFile = false) }
                _events.tryEmit("Could not read selected file.")
            }
        }
    }

    fun startShareAction() {
        val state = uiState.value
        val pkg = state.selectedPackage ?: run {
            _events.tryEmit("Please select an app or APK file first.")
            return
        }
        if (state.uploadProgress.isActive) return

        uploadJob?.cancel()
        uploadJob = viewModelScope.launch {
            try {
                _localState.update {
                    it.copy(
                        uploadProgress = UploadProgressState(
                            isActive = true,
                            isPreparing = true,
                            appName = pkg.displayName,
                            targetHost = if (state.shareMode == ShareMode.CLOUD) "Preparing…" else "Local Wi-Fi",
                        )
                    )
                }

                val stagedFile: File = container.installedAppsRepository.prepareUploadFile(pkg)
                val now = System.currentTimeMillis()
                val expiry = state.expiration

                if (state.shareMode == ShareMode.LOCAL_WIFI) {
                    val serverRes = container.localWifiServer.registerFile(
                        appName = pkg.displayName,
                        versionName = pkg.versionName,
                        fileName = pkg.fileName,
                        file = stagedFile,
                        expiresAtMs = expiry.expiryTimestampFrom(now),
                    )
                    serverRes.onSuccess { (token, url) ->
                        val entity = SharedLinkEntity(
                            appName = pkg.displayName,
                            packageName = pkg.packageName,
                            versionName = pkg.versionName,
                            fileName = pkg.fileName,
                            sizeBytes = stagedFile.length(),
                            downloadUrl = url,
                            hostName = "Local Wi-Fi",
                            shareMode = ShareMode.LOCAL_WIFI.name,
                            isUnlimited = expiry.isUnlimited,
                            customHours = expiry.hours,
                            serverRetentionHours = null,
                            createdAtMs = now,
                            expiresAtMs = expiry.expiryTimestampFrom(now),
                            localToken = token,
                            localSourcePath = stagedFile.absolutePath,
                        )
                        val id = container.linkDao.insertLink(entity)
                        _localState.update {
                            it.copy(
                                uploadProgress = UploadProgressState(),
                                shareResultLink = entity.copy(id = id),
                            )
                        }
                    }.onFailure { err ->
                        stagedFile.delete()
                        _localState.update {
                            it.copy(
                                uploadProgress = UploadProgressState(
                                    errorMessage = err.message ?: "Connect to Wi-Fi or Hotspot first."
                                )
                            )
                        }
                    }
                    return@launch
                }

                // Cloud upload flow
                _localState.update {
                    it.copy(
                        uploadProgress = it.uploadProgress.copy(
                            isPreparing = false,
                            totalBytes = stagedFile.length(),
                            targetHost = when (state.settings.hostPreference) {
                                UploadHostPreference.GOFILE -> "Gofile.io"
                                UploadHostPreference.CATBOX -> if (expiry.isUnlimited) "Catbox.moe" else "Litterbox"
                                UploadHostPreference.AUTO -> if (expiry.isUnlimited) "Catbox.moe" else "Litterbox"
                            },
                        )
                    )
                }

                val uploadResult = container.cloudUploadClient.uploadFile(
                    file = stagedFile,
                    displayFileName = pkg.fileName,
                    expiry = expiry,
                    hostPreference = state.settings.hostPreference,
                    onProgress = { uploaded, total, speed, hostLabel ->
                        _localState.update { s ->
                            s.copy(
                                uploadProgress = s.uploadProgress.copy(
                                    isActive = true,
                                    isPreparing = false,
                                    targetHost = hostLabel,
                                    bytesUploaded = uploaded,
                                    totalBytes = total,
                                    speedBytesPerSec = speed,
                                )
                            )
                        }
                    },
                )

                // Clean up temporary staged cloud file
                withContext(Dispatchers.IO) { stagedFile.delete() }

                uploadResult.onSuccess { res ->
                    val completedAt = System.currentTimeMillis()
                    val entity = SharedLinkEntity(
                        appName = pkg.displayName,
                        packageName = pkg.packageName,
                        versionName = pkg.versionName,
                        fileName = pkg.fileName,
                        sizeBytes = stagedFile.length().takeIf { it > 0L } ?: pkg.sizeBytes,
                        downloadUrl = res.url,
                        hostName = res.hostName,
                        shareMode = ShareMode.CLOUD.name,
                        isUnlimited = expiry.isUnlimited,
                        customHours = expiry.hours,
                        serverRetentionHours = res.serverRetentionHours,
                        createdAtMs = completedAt,
                        expiresAtMs = expiry.expiryTimestampFrom(completedAt),
                    )
                    val id = container.linkDao.insertLink(entity)
                    _localState.update {
                        it.copy(
                            uploadProgress = UploadProgressState(),
                            shareResultLink = entity.copy(id = id),
                        )
                    }
                }.onFailure { err ->
                    _localState.update {
                        it.copy(
                            uploadProgress = UploadProgressState(
                                errorMessage = err.message ?: "Upload failed. Please try again."
                            )
                        )
                    }
                }
            } catch (_: CancellationException) {
                _localState.update { it.copy(uploadProgress = UploadProgressState()) }
            } catch (e: Exception) {
                _localState.update {
                    it.copy(
                        uploadProgress = UploadProgressState(
                            errorMessage = e.message ?: "Unexpected error during upload."
                        )
                    )
                }
            }
        }
    }

    fun cancelUpload() {
        container.cloudUploadClient.cancelActiveUpload()
        uploadJob?.cancel()
        uploadJob = null
        _localState.update { it.copy(uploadProgress = UploadProgressState()) }
        _events.tryEmit("Upload canceled.")
    }

    fun dismissUploadError() {
        _localState.update { it.copy(uploadProgress = UploadProgressState()) }
    }

    suspend fun prepareDirectApkFile(app: InstalledApp): File? =
        runCatching {
            val pkg = SelectedPackage(
                source = PackageSource.FromInstalledApp(app, bundleSplits = false),
                displayName = app.appName,
                packageName = app.packageName,
                versionName = app.versionName,
                fileName = FormatUtils.sanitizeFileName("${app.appName}_v${app.versionName}", "apk"),
                sizeBytes = app.sizeBytes,
                hasSplits = app.hasSplits,
            )
            container.installedAppsRepository.prepareUploadFile(pkg)
        }.getOrNull()

    fun stopLocalWifiServer() {
        container.localWifiServer.stop()
        viewModelScope.launch {
            container.linkDao.markAllLocalLinksStopped()
            _events.tryEmit("Local Wi-Fi share server stopped.")
        }
    }

    fun deleteLink(link: SharedLinkEntity) {
        viewModelScope.launch {
            link.localToken?.let { container.localWifiServer.removeToken(it) }
            container.linkDao.deleteLinkById(link.id)
            _events.tryEmit("Link removed.")
        }
    }

    fun clearExpiredLinks() {
        viewModelScope.launch {
            container.linkDao.deleteExpiredLinks(System.currentTimeMillis())
            _events.tryEmit("Expired links cleared.")
        }
    }

    fun verifyLinkAlive(link: SharedLinkEntity) {
        if (link.isLocalWifi) {
            val running = uiState.value.localServerStatus.isRunning && !link.isExpired(System.currentTimeMillis())
            viewModelScope.launch {
                container.linkDao.updateLinkAliveStatus(link.id, running)
                _events.tryEmit(if (running) "Local Wi-Fi link is active." else "Local Wi-Fi server is stopped or expired.")
            }
            return
        }

        viewModelScope.launch {
            _localState.update { it.copy(checkingLinkId = link.id) }
            val alive = container.cloudUploadClient.checkLinkAlive(link.downloadUrl)
            container.linkDao.updateLinkAliveStatus(link.id, alive)
            _localState.update { it.copy(checkingLinkId = null) }
            _events.tryEmit(if (alive) "Link is live and reachable!" else "Link appears unavailable or expired.")
        }
    }

    fun reuploadFromLink(link: SharedLinkEntity) {
        val matchingApp = uiState.value.installedApps.firstOrNull { it.packageName == link.packageName }
        if (matchingApp != null) {
            selectInstalledApp(matchingApp, navigateToUpload = true)
            _events.tryEmit("Loaded ${matchingApp.appName} for re-upload.")
        } else if (!link.localSourcePath.isNullOrBlank() && File(link.localSourcePath).exists()) {
            val file = File(link.localSourcePath)
            selectDocumentUri(Uri.fromFile(file))
        } else {
            selectTab(AppTab.UPLOAD)
            _events.tryEmit("Select the APK file to upload a fresh link.")
        }
    }

    fun showMessage(message: String) {
        _events.tryEmit(message)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
