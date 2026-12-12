package com.example

import android.app.Application
import com.example.data.download.DownloadRepository
import com.example.data.local.MediaVaultDatabase
import com.example.data.prefs.PreferencesRepository
import com.example.player.AudioPlaybackController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MediaVaultApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    val appContext: android.content.Context = application

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(6, 3, TimeUnit.MINUTES))
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val database: MediaVaultDatabase by lazy {
        MediaVaultDatabase.getInstance(application)
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(application)
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(
            context = application,
            downloadDao = database.downloadDao(),
            preferencesRepository = preferencesRepository,
            okHttpClient = okHttpClient
        )
    }

    val audioPlaybackController: AudioPlaybackController by lazy {
        AudioPlaybackController(application)
    }
}
