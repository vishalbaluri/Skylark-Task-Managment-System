package com.skylark.tasks.di

import com.skylark.tasks.BuildConfig
import com.skylark.tasks.core.data.di.SupabaseCredentials
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppCredentialsModule {
    @Provides
    @Singleton
    fun provideSupabaseCredentials(): SupabaseCredentials = SupabaseCredentials(
        url = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
    )
}
