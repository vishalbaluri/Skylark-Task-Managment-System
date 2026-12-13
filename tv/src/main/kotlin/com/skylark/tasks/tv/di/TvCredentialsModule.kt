package com.skylark.tasks.tv.di

import com.skylark.tasks.core.data.di.SupabaseCredentials
import com.skylark.tasks.tv.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TvCredentialsModule {
    @Provides
    @Singleton
    fun provideSupabaseCredentials(): SupabaseCredentials = SupabaseCredentials(
        url = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
    )
}
