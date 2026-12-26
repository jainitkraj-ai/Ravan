package com.example

import android.app.Application
import com.example.ai.AiRepository
import com.example.ai.LocalOfflineAiEngine
import com.example.data.RavanDatabase
import com.example.data.RavanPreferences
import com.example.data.RavanRepository
import com.example.voice.OnDeviceSpeechManager

class AppContainer(application: Application) {
    val database: RavanDatabase by lazy { RavanDatabase.getInstance(application) }
    val preferences: RavanPreferences by lazy { RavanPreferences(application) }
    val repository: RavanRepository by lazy {
        RavanRepository(database.ravanDao(), preferences)
    }
    // 100% private, zero-network local engine.
    val aiRepository: AiRepository by lazy { LocalOfflineAiEngine() }
    val speechManager: OnDeviceSpeechManager by lazy { OnDeviceSpeechManager(application) }
}

class RavanApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
