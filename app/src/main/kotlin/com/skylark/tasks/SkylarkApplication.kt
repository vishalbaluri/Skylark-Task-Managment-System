package com.skylark.tasks

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.everframe.Everframe
import dev.everframe.config.EverframeConfig
import javax.inject.Inject

@HiltAndroidApp
class SkylarkApplication : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.EVERFRAME_APP_ID.isNotBlank() && BuildConfig.EVERFRAME_SDK_KEY.isNotBlank()) {
            Everframe.start(
                this,
                EverframeConfig(
                    appId = BuildConfig.EVERFRAME_APP_ID,
                    sdkKey = BuildConfig.EVERFRAME_SDK_KEY,
                    release = BuildConfig.VERSION_NAME,
                ),
            )
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
