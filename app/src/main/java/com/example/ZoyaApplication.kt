package com.example

import android.app.Application
import com.example.data.ApiKeyStore
import com.example.data.PreferencesRepository
import com.example.data.ZoyaRepository
import com.example.data.db.AppDatabase
import com.example.device.DeviceActionExecutor
import com.example.network.GeminiClient
import com.example.network.NetworkMonitor
import com.example.update.UpdateManager

class ZoyaApplication : Application() {
    lateinit var apiKeyStore: ApiKeyStore
        private set
    lateinit var preferences: PreferencesRepository
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var repository: ZoyaRepository
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var geminiClient: GeminiClient
        private set
    lateinit var actionExecutor: DeviceActionExecutor
        private set
    lateinit var updateManager: UpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        apiKeyStore = ApiKeyStore(this)
        preferences = PreferencesRepository(this)
        database = AppDatabase.getInstance(this)
        repository = ZoyaRepository(database)
        networkMonitor = NetworkMonitor(this)
        networkMonitor.start()
        geminiClient = GeminiClient()
        actionExecutor = DeviceActionExecutor(this, repository)
        updateManager = UpdateManager(this)
    }
}
