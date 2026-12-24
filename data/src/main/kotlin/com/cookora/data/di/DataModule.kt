package com.cookora.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.cookora.data.BuildConfig
import com.cookora.data.local.CookoraDatabase
import com.cookora.data.local.DataStorePreferences
import com.cookora.data.remote.ChefStream
import com.cookora.data.remote.CookoraApi
import com.cookora.data.remote.ProductApi
import com.cookora.data.repository.AuthRepositoryImpl
import com.cookora.data.repository.Backend
import com.cookora.data.repository.ChefRepositoryImpl
import com.cookora.data.repository.CookingRepositoryImpl
import com.cookora.data.repository.FirebaseSession
import com.cookora.data.repository.JourneyRepositoryImpl
import com.cookora.data.repository.PantryRepositoryImpl
import com.cookora.data.repository.RecipeRepositoryImpl
import com.cookora.data.repository.RemoteServices
import com.cookora.data.repository.ShoppingRepositoryImpl
import com.cookora.data.repository.StoreRepositoryImpl
import com.cookora.data.repository.SyncRepositoryImpl
import com.cookora.domain.repository.AuthRepository
import com.cookora.domain.repository.ChefRepository
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PantryRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.domain.repository.ShoppingRepository
import com.cookora.domain.repository.StoreRepository
import com.cookora.domain.repository.SyncRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): CookoraDatabase =
        Room.databaseBuilder(context, CookoraDatabase::class.java, "cookora.db").build()

    @Provides fun kitchenDao(db: CookoraDatabase) = db.kitchen()
    @Provides fun recipeDao(db: CookoraDatabase) = db.recipes()
    @Provides fun cookingDao(db: CookoraDatabase) = db.cooking()
    @Provides fun journeyDao(db: CookoraDatabase) = db.journey()
    @Provides fun chatDao(db: CookoraDatabase) = db.chat()

    @Provides @Singleton
    fun backend(session: FirebaseSession, json: Json): Backend {
        if (BuildConfig.API_URL.isBlank()) return Backend(null)
        val baseUrl = BuildConfig.API_URL.trimEnd('/').plus("/").toHttpUrl()
        val client = OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(15))
            // The AI may think for a while before the first byte.
            .readTimeout(Duration.ofMinutes(3))
            .addInterceptor(authInterceptor(session))
            .build()
        val api = Retrofit.Builder().baseUrl(baseUrl).client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create<CookoraApi>()
        return Backend(RemoteServices(api, ChefStream(client, baseUrl, json)))
    }

    /** Interceptors already run on OkHttp's own threads, so blocking for the token is fine here. */
    private fun authInterceptor(session: FirebaseSession) = Interceptor { chain ->
        val token = runBlocking { runCatching { session.idToken() }.getOrNull() }
        val request = chain.request().newBuilder().apply { token?.let { header("Authorization", "Bearer $it") } }.build()
        chain.proceed(request)
    }

    @Provides @Singleton
    fun productApi(json: Json): ProductApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "Cookora-Android/1.0").build())
        }.build()
        return Retrofit.Builder().baseUrl("https://world.openfoodfacts.org/").client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create()
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface RepositoryModule {
    @Binds fun preferences(impl: DataStorePreferences): PreferencesRepository
    @Binds fun recipes(impl: RecipeRepositoryImpl): RecipeRepository
    @Binds fun pantry(impl: PantryRepositoryImpl): PantryRepository
    @Binds fun shopping(impl: ShoppingRepositoryImpl): ShoppingRepository
    @Binds fun cooking(impl: CookingRepositoryImpl): CookingRepository
    @Binds fun journey(impl: JourneyRepositoryImpl): JourneyRepository
    @Binds fun chef(impl: ChefRepositoryImpl): ChefRepository
    @Binds fun stores(impl: StoreRepositoryImpl): StoreRepository
    @Binds fun auth(impl: AuthRepositoryImpl): AuthRepository
    @Binds fun sync(impl: SyncRepositoryImpl): SyncRepository
}
