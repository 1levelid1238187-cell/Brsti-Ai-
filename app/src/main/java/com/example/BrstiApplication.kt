package com.example

import android.app.Application
import com.example.ai.AppCheckTokenHelper
import com.example.ai.GeminiChatEngine
import com.example.ai.GeminiLiveManager
import com.example.ai.GeminiVisionAnalyzer
import com.example.data.cloud.AdminCloudRepository
import com.example.data.local.BrstiDatabase
import com.example.data.local.MemoryAndReminderRepository
import com.example.data.local.SettingsRepository
import com.example.data.network.OnlineToolsClient
import com.example.device.DeviceActionExecutor
import kotlinx.coroutines.flow.MutableStateFlow

class AppContainer(application: Application) {
    val database by lazy { BrstiDatabase.getInstance(application) }
    val memoryRepository by lazy { MemoryAndReminderRepository(database) }
    val settingsRepository by lazy { SettingsRepository(application) }
    val userSecurityStore by lazy { com.example.data.local.UserSecurityStore(application) }
    val subscriptionCloudClient by lazy { com.example.data.cloud.SubscriptionCloudClient(userSecurityStore) }
    val adminCloudRepository by lazy { AdminCloudRepository(application) }
    val onlineToolsClient by lazy { OnlineToolsClient() }
    val deviceActionExecutor by lazy {
        DeviceActionExecutor(
            context = application,
            repository = memoryRepository,
            settingsRepository = settingsRepository,
            onlineToolsClient = onlineToolsClient
        )
    }
    val geminiLiveManager by lazy {
        GeminiLiveManager(
            context = application,
            deviceActionExecutor = deviceActionExecutor,
            securityStore = userSecurityStore
        )
    }
    val geminiChatEngine by lazy {
        GeminiChatEngine(
            context = application,
            deviceActionExecutor = deviceActionExecutor,
            securityStore = userSecurityStore
        )
    }
    val geminiVisionAnalyzer by lazy { GeminiVisionAnalyzer() }

    val isMicActive = MutableStateFlow(false)
    val isWakeStandbyActive = MutableStateFlow(false)
    val isScreenSharing = MutableStateFlow(false)
    val standbyEnergyLevel = MutableStateFlow(0f)
    val voiceVerificationNotice = MutableStateFlow<String?>(null)
    val latestQuickText = MutableStateFlow("")
    val isAppCheckVerified = MutableStateFlow(AppCheckTokenHelper.isAppCheckReadyForVoice(application))
}

class BrstiApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
