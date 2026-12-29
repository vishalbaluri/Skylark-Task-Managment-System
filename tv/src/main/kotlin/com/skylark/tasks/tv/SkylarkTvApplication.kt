package com.skylark.tasks.tv

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.everframe.Everframe
import dev.everframe.config.EverframeConfig

@HiltAndroidApp
class SkylarkTvApplication : Application() {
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
}
