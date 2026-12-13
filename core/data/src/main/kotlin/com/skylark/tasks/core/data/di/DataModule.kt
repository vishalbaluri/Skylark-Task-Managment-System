package com.skylark.tasks.core.data.di

import android.content.Context
import androidx.room.Room
import com.skylark.tasks.core.data.local.PendingMutationDao
import com.skylark.tasks.core.data.local.SkylarkDatabase
import com.skylark.tasks.core.data.local.TaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import kotlinx.serialization.json.Json
import javax.inject.Singleton

data class SupabaseCredentials(
    val url: String,
    val anonKey: String,
)

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideSupabaseClient(creds: SupabaseCredentials): SupabaseClient =
        createSupabaseClient(
            supabaseUrl = creds.url,
            supabaseKey = creds.anonKey,
        ) {
            install(Auth)
            install(Postgrest)
            install(Realtime)
            install(Functions)
        }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SkylarkDatabase =
        Room.databaseBuilder(
            context,
            SkylarkDatabase::class.java,
            "skylark_tasks.db",
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideTaskDao(db: SkylarkDatabase): TaskDao = db.taskDao()

    @Provides
    fun providePendingMutationDao(db: SkylarkDatabase): PendingMutationDao = db.pendingMutationDao()
}
