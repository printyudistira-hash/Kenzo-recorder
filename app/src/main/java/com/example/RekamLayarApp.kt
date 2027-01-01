package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.RecordingsRepository
import com.example.data.local.SettingsRepository
import com.example.recorder.RecordingStateHolder

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val recordingsRepository: RecordingsRepository = RecordingsRepository(
        context = application,
        dao = database.recordingDao()
    )
    val sessionStateHolder: RecordingStateHolder = RecordingStateHolder()
}

class RekamLayarApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
