package com.example

import android.app.Application
import com.example.data.local.AppShareDatabase
import com.example.data.local.SettingsRepository
import com.example.data.network.CloudUploadClient
import com.example.data.network.LocalWifiServer
import com.example.data.repository.InstalledAppsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database = AppShareDatabase.getInstance(application)
    val linkDao = database.sharedLinkDao()
    val settingsRepository = SettingsRepository(application)
    val installedAppsRepository = InstalledAppsRepository(application)
    val cloudUploadClient = CloudUploadClient()
    val localWifiServer = LocalWifiServer { token ->
        appScope.launch {
            linkDao.incrementDownloadCountByToken(token)
        }
    }
}

class AppShareApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
