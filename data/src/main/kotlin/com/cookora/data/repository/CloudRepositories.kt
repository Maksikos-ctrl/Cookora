package com.cookora.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.cookora.data.BuildConfig
import com.cookora.data.local.ContentSource
import com.cookora.data.local.CookoraDatabase
import com.cookora.data.remote.CookoraApi
import com.cookora.data.remote.KitchenSnapshot
import com.cookora.data.remote.NearbyRequestDto
import com.cookora.data.remote.PushDto
import com.cookora.data.remote.RouteRequestDto
import com.cookora.domain.model.Account
import com.cookora.domain.model.GeoPoint
import com.cookora.domain.model.RouteInfo
import com.cookora.domain.model.Store
import com.cookora.domain.repository.AuthRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.StoreRepository
import com.cookora.domain.repository.SyncRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import retrofit2.HttpException

/** Firebase sign-in, set up from build settings so that the app also builds without google-services.json. */
@Singleton
class FirebaseSession @Inject constructor(@ApplicationContext context: Context) {
    val auth: FirebaseAuth? = run {
        val configured = listOf(BuildConfig.FIREBASE_API_KEY, BuildConfig.FIREBASE_APP_ID, BuildConfig.FIREBASE_PROJECT_ID)
            .all { it.isNotBlank() }
        if (!configured) return@run null
        val options = FirebaseOptions.Builder()
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .build()
        FirebaseAuth.getInstance(FirebaseApp.initializeApp(context, options, "cookora"))
    }

    /** Guests get an anonymous account the first time they use an online feature. */
    suspend fun idToken(): String? {
        val auth = auth ?: return BuildConfig.DEV_TOKEN.takeIf { it.isNotBlank() }
        val user = auth.currentUser ?: auth.signInAnonymously().await().user
        return user?.getIdToken(false)?.await()?.token
    }
}

@Singleton
class AuthRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val firebase: FirebaseSession,
    backend: Backend,
    private val database: CookoraDatabase,
    private val preferences: PreferencesRepository,
) : AuthRepository {
    private val remote = backend.services
    private val state = MutableStateFlow(firebase.auth?.currentUser.toAccount())

    init {
        firebase.auth?.addAuthStateListener { state.value = it.currentUser.toAccount() }
    }

    override val isConfigured: Boolean = firebase.auth != null
    override val account: StateFlow<Account?> = state

    override suspend fun signIn(email: String, password: String): Unit = online {
        requireAuth().signInWithEmailAndPassword(email, password).await()
    }

    override suspend fun signUp(email: String, password: String): Unit = online {
        val auth = requireAuth()
        val guest = auth.currentUser?.takeIf { it.isAnonymous }
        if (guest != null) {
            guest.linkWithCredential(EmailAuthProvider.getCredential(email, password)).await()
            // Linking keeps the same user object, so the listener is not called.
            state.value = auth.currentUser.toAccount()
        } else {
            auth.createUserWithEmailAndPassword(email, password).await()
        }
    }

    override suspend fun signOut() {
        firebase.auth?.signOut()
    }

    override suspend fun idToken(): String? = firebase.idToken()

    override suspend fun deleteAccount() {
        val user = firebase.auth?.currentUser
        // Server data goes first: once the account is gone there is no token left to delete it with.
        if (user != null) remote?.api?.deleteAccount()?.let { if (!it.isSuccessful) throw HttpException(it) }
        online { user?.delete()?.await() }
        withContext(Dispatchers.IO) {
            database.clearAllTables()
            File(context.filesDir, PHOTO_DIRECTORY).deleteRecursively()
            context.cacheDir.deleteRecursively()
        }
        preferences.clear()
    }

    /** Hides Firebase's own exception type from the rest of the app. */
    private suspend fun online(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: FirebaseNetworkException) {
            throw IOException(error)
        }
    }

    private fun requireAuth() = checkNotNull(firebase.auth) { "Firebase is not configured" }

    private fun FirebaseUser?.toAccount() = this?.let { Account(it.uid, it.email, it.isAnonymous) }

    companion object {
        const val PHOTO_DIRECTORY = "photos"
    }
}

@Singleton
class SyncRepositoryImpl @Inject constructor(
    backend: Backend,
    private val auth: AuthRepository,
    private val database: CookoraDatabase,
) : SyncRepository {
    private val remote = backend.services
    override suspend fun sync(): Boolean {
        val api = remote?.api ?: return false
        if (auth.account.value?.isGuest != false) return false
        repeat(MAX_ATTEMPTS) {
            try {
                syncOnce(api)
                return true
            } catch (error: HttpException) {
                // Another device pushed in between: merge its changes and try again.
                if (error.code() != 409) throw error
            }
        }
        return false
    }

    private suspend fun syncOnce(api: CookoraApi) {
        val snapshot = api.pull()
        val oldestTombstone = System.currentTimeMillis() - TOMBSTONE_LIFETIME.toMillis()
        val merged = database.withTransaction {
            readLocal().mergedWith(snapshot.data, oldestTombstone).also { write(it) }
        }
        api.push(PushDto(snapshot.version, merged.forUpload()))
    }

    private suspend fun readLocal() = with(database.sync()) {
        KitchenSnapshot(pantry(), shopping(), favorites(), generated(), diary(), plan())
    }

    private suspend fun write(data: KitchenSnapshot) {
        database.kitchen().upsertPantry(data.pantry)
        database.kitchen().upsertShopping(data.shopping)
        database.recipes().upsertFavorites(data.favorites)
        database.recipes().upsertGenerated(data.generated)
        database.journey().upsertDiary(data.diary)
        database.journey().upsertPlan(data.plan)
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        val TOMBSTONE_LIFETIME: Duration = Duration.ofDays(90)
    }
}

@Singleton
class StoreRepositoryImpl @Inject constructor(backend: Backend) : StoreRepository {
    private val remote = backend.services
    override val isDemo: Boolean = remote == null

    override suspend fun nearby(location: GeoPoint, languageTag: String): List<Store> {
        val api = remote?.api ?: return demoStores(location)
        val language = languageTag.substringBefore('-').takeIf { it in ContentSource.LANGUAGES } ?: "en"
        val stores = try {
            api.nearbyStores(NearbyRequestDto(location.latitude, location.longitude, language))
        } catch (error: HttpException) {
            // The backend runs, but without a Google Maps key.
            if (error.code() == 503) return demoStores(location) else throw error
        }
        return stores.map {
            Store(
                it.id, it.name, it.address, it.latitude, it.longitude, it.distanceMeters, it.rating, it.openNow,
                it.hoursToday, it.priceLevel, isDemo = false,
            )
        }
    }

    override suspend fun route(from: GeoPoint, to: Store): RouteInfo? {
        if (remote == null || to.isDemo) return null
        val route = remote.api.route(RouteRequestDto(from.latitude, from.longitude, to.latitude, to.longitude))
        return RouteInfo(route.distanceMeters, route.durationSeconds, Polyline.decode(route.polyline))
    }

    private fun demoStores(at: GeoPoint) = listOf(
        demoStore("A", at, 0.0021, 0.0034, 4.3, true, 0.92),
        demoStore("B", at, -0.0042, 0.0015, 4.6, true, 1.08),
        demoStore("C", at, 0.0035, -0.0061, 4.1, false, 0.88),
        demoStore("D", at, -0.0018, -0.0040, null, null, null),
    ).sortedBy { it.distanceMeters }

    private fun demoStore(
        letter: String, at: GeoPoint, north: Double, east: Double, rating: Double?, open: Boolean?, price: Double?,
    ): Store {
        val meters = 111_320 * hypot(north, east * cos(Math.toRadians(at.latitude)))
        return Store(
            "demo-$letter", "Demo Market $letter", "", at.latitude + north, at.longitude + east, meters.toInt(),
            rating, open, null, price, isDemo = true,
        )
    }
}

/** Google's encoded polyline format. */
internal object Polyline {
    fun decode(encoded: String): List<GeoPoint> {
        var index = 0
        fun next(): Int {
            var shift = 0
            var result = 0
            do {
                val chunk = encoded[index++].code - 63
                result = result or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            return if (result and 1 == 1) (result shr 1).inv() else result shr 1
        }

        val points = mutableListOf<GeoPoint>()
        var latitude = 0
        var longitude = 0
        while (index < encoded.length) {
            latitude += next()
            longitude += next()
            points += GeoPoint(latitude / 1e5, longitude / 1e5)
        }
        return points
    }
}
