package com.cookora.ui.kitchen

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cookora.BuildConfig
import com.cookora.R
import com.cookora.data.LanguageProvider
import com.cookora.domain.model.GeoPoint
import com.cookora.domain.model.RouteInfo
import com.cookora.domain.model.Store
import com.cookora.domain.repository.ShoppingRepository
import com.cookora.domain.repository.StoreRepository
import com.cookora.ui.MessageEffect
import com.cookora.ui.components.DemoBanner
import com.cookora.ui.components.EmptyState
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.Pill
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.Skeleton
import com.cookora.ui.components.TopBar
import com.cookora.ui.currentLocale
import com.cookora.ui.distance
import com.cookora.ui.formatNumber
import com.cookora.ui.messageRes
import com.cookora.ui.money
import com.cookora.ui.rememberWithPermission
import com.cookora.ui.theme.LocalDarkTheme
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class StoresState(
    val needsLocation: Boolean = false,
    val loading: Boolean = false,
    val location: GeoPoint? = null,
    val stores: List<Store> = emptyList(),
    val byPrice: Boolean = false,
    /** Reference basket of what is still to buy. */
    val basketEur: Double = 0.0,
    val selected: Store? = null,
    val route: RouteInfo? = null,
    val error: Int? = null,
) {
    /** Stores without price data go last. They are never given an invented price. */
    val sorted: List<Store>
        get() = if (byPrice) stores.sortedBy { it.estimatedBasket(basketEur) ?: Double.MAX_VALUE } else stores.sortedBy { it.distanceMeters }
}

@HiltViewModel
class StoresViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: StoreRepository,
    private val shopping: ShoppingRepository,
    private val language: LanguageProvider,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StoresState())
    val state = mutableState.asStateFlow()

    init {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        // Example stores do not depend on where the user is, so Demo Mode does not ask.
        if (repository.isDemo || allowed) load() else mutableState.update { it.copy(needsLocation = true) }
    }

    fun load() {
        mutableState.update { it.copy(needsLocation = false, loading = true, error = null) }
        viewModelScope.launch {
            try {
                val basket = shopping.items.first().filter { !it.checked }.sumOf { it.estimatedPriceEur ?: 0.0 }
                val here = if (repository.isDemo) DEMO_LOCATION else locate()
                val stores = repository.nearby(here, language.languageTag())
                mutableState.update { it.copy(loading = false, location = here, stores = stores, basketEur = basket) }
            } catch (error: Exception) {
                val message = error.messageRes()
                mutableState.update { it.copy(loading = false, error = message) }
            }
        }
    }

    fun sortByPrice(on: Boolean) = mutableState.update { it.copy(byPrice = on) }

    fun select(store: Store) {
        val from = state.value.location ?: return
        mutableState.update { it.copy(selected = store, route = null) }
        viewModelScope.launch {
            try {
                val route = repository.route(from, store)
                mutableState.update { if (it.selected == store) it.copy(route = route) else it }
            } catch (error: Exception) {
                val message = error.messageRes()
                mutableState.update { it.copy(error = message) }
            }
        }
    }

    fun errorShown() = mutableState.update { it.copy(error = null) }

    @SuppressLint("MissingPermission")
    private suspend fun locate(): GeoPoint {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val location = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await() ?: client.lastLocation.await()
        return location?.let { GeoPoint(it.latitude, it.longitude) } ?: throw IOException("Location is unavailable")
    }

    private companion object {
        val DEMO_LOCATION = GeoPoint(48.1486, 17.1077)
    }
}

@Composable
fun StoresScreen(onBack: () -> Unit, viewModel: StoresViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val allow = rememberWithPermission(Manifest.permission.ACCESS_COARSE_LOCATION, R.string.location_needed, viewModel::load)
    MessageEffect(state.error, viewModel::errorShown)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.stores_title), onBack)
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.needsLocation) {
                item {
                    EmptyState(stringResource(R.string.location_needed)) { Mascot(MascotMood.EXPLAINING, Modifier.height(220.dp).fillMaxWidth()) }
                    PrimaryButton(stringResource(R.string.allow), allow, Modifier.fillMaxWidth())
                }
            }
            if (state.stores.any { it.isDemo }) item { DemoBanner(stringResource(R.string.demo_stores)) }
            val location = state.location
            when {
                state.loading -> items(3) { Skeleton(Modifier.fillMaxWidth().height(if (it == 0) 260.dp else 110.dp)) }
                location != null -> {
                    item("map") { StoreMap(location, state, viewModel::select) }
                    item("sort") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(stringResource(R.string.sort_distance), !state.byPrice, { viewModel.sortByPrice(false) })
                            Pill(stringResource(R.string.sort_price), state.byPrice, { viewModel.sortByPrice(true) })
                        }
                    }
                    items(state.sorted, key = { it.id }) { store ->
                        StoreRow(store, state, { viewModel.select(store) }, { context.openMaps(store) }, Modifier.animateItem())
                    }
                    item("note") { Text(stringResource(R.string.price_estimate_note), style = MaterialTheme.typography.bodySmall) }
                }
                !state.needsLocation -> item { SecondaryButton(stringResource(R.string.retry), viewModel::load, Modifier.fillMaxWidth()) }
            }
            item("search") {
                SecondaryButton(
                    stringResource(R.string.open_in_maps), { context.openMaps(null) },
                    Modifier.fillMaxWidth().navigationBarsPadding(), Icons.Rounded.Search,
                )
            }
        }
    }
}

private fun Context.openMaps(store: Store?) {
    val url = if (store == null || store.isDemo) {
        "https://www.google.com/maps/search/?api=1&query=supermarket"
    } else {
        "https://www.google.com/maps/dir/?api=1&destination=${store.latitude},${store.longitude}&destination_place_id=${store.id}"
    }
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        // Neither a map app nor a browser is installed.
    }
}

@Composable
private fun StoreRow(store: Store, state: StoresState, onSelect: () -> Unit, onOpen: () -> Unit, modifier: Modifier) {
    val selected = state.selected?.id == store.id
    GlassCard(modifier.fillMaxWidth(), onSelect) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(store.name, style = MaterialTheme.typography.titleMedium)
                val rating = store.rating?.let { "★ ${formatNumber(it, currentLocale())}" }
                Text(listOfNotNull(distance(store.distanceMeters), rating).joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                store.openNow?.let { open ->
                    Text(
                        listOfNotNull(stringResource(if (open) R.string.open_now else R.string.closed_now), store.hoursToday).joinToString("  ·  "),
                        color = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (state.basketEur > 0) {
                store.estimatedBasket(state.basketEur)?.let { Text("≈ ${money(it)}", style = MaterialTheme.typography.titleLarge) }
            }
        }
        if (selected) {
            if (store.address.isNotEmpty()) Text(store.address, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
            state.route?.let {
                Text(
                    "${distance(it.distanceMeters)}  ·  ${stringResource(R.string.minutes_short, (it.durationSeconds / 60).coerceAtLeast(1))}",
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall,
                )
            }
            PrimaryButton(
                stringResource(if (store.isDemo) R.string.open_in_maps else R.string.route), onOpen,
                Modifier.fillMaxWidth().padding(top = 12.dp), Icons.Rounded.Directions,
            )
        }
    }
}

@Composable
private fun StoreMap(location: GeoPoint, state: StoresState, onSelect: (Store) -> Unit) {
    Box(Modifier.fillMaxWidth().height(280.dp).clip(MaterialTheme.shapes.extraLarge)) {
        if (BuildConfig.HAS_MAPS_KEY) LiveMap(location, state, onSelect) else DrawnMap(location, state, onSelect)
    }
}

@Composable
private fun LiveMap(location: GeoPoint, state: StoresState, onSelect: (Store) -> Unit) {
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(location.toLatLng(), 14f) }
    LaunchedEffect(location) { camera.position = CameraPosition.fromLatLngZoom(location.toLatLng(), 14f) }
    val color = MaterialTheme.colorScheme.primary
    GoogleMap(Modifier.fillMaxSize(), cameraPositionState = camera) {
        state.stores.forEach { store ->
            val selected = state.selected?.id == store.id
            val price = store.estimatedBasket(state.basketEur)?.takeIf { it > 0 }?.let { money(it) }
            MarkerComposable(
                store.id, selected, price.orEmpty(),
                state = rememberUpdatedMarkerState(LatLng(store.latitude, store.longitude)),
                title = store.name,
                onClick = {
                    onSelect(store)
                    true
                },
            ) { PricePin(price ?: store.name, selected) }
        }
        state.route?.let { route -> Polyline(route.polyline.map { it.toLatLng() }, color = color, width = 14f) }
    }
}

private fun GeoPoint.toLatLng() = LatLng(latitude, longitude)

@Composable
private fun PricePin(text: String, selected: Boolean, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
    )
}

/** Stands in for Google Maps while there is no key: real relative positions on an invented street grid. */
@Composable
private fun DrawnMap(location: GeoPoint, state: StoresState, onSelect: (Store) -> Unit) {
    val dark = LocalDarkTheme.current
    val ground = if (dark) Color(0xFF1D2823) else Color(0xFFE6EBDD)
    val street = if (dark) Color(0xFF34433B) else Color.White
    val park = if (dark) Color(0xFF24503C) else Color(0xFFC4DDC2)
    val here = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxSize().background(ground)) {
        Canvas(Modifier.fillMaxSize()) {
            drawOval(park, Offset(size.width * 0.05f, size.height * 0.55f), size * 0.34f)
            drawOval(park, Offset(size.width * 0.7f, size.height * 0.05f), size * 0.24f)
            for (i in 0..5) {
                val y = size.height * (0.08f + i * 0.18f)
                drawLine(street, Offset(0f, y), Offset(size.width, y - size.height * 0.1f), if (i % 2 == 0) 16f else 8f, StrokeCap.Round)
                val x = size.width * (0.05f + i * 0.19f)
                drawLine(street, Offset(x, 0f), Offset(x + size.width * 0.07f, size.height), if (i % 2 == 0) 8f else 16f, StrokeCap.Round)
            }
            drawCircle(here.copy(alpha = 0.2f), 46f, center)
            drawCircle(Color.White, 20f, center)
            drawCircle(here, 14f, center)
        }
        val reach = state.stores.maxOfOrNull { maxOf(abs(it.latitude - location.latitude), abs(it.longitude - location.longitude)) }
            ?.coerceAtLeast(1e-6) ?: 1.0
        state.stores.forEach { store ->
            val x = ((store.longitude - location.longitude) / reach * 0.34).toFloat()
            val y = ((location.latitude - store.latitude) / reach * 0.34).toFloat()
            val price = store.estimatedBasket(state.basketEur)?.takeIf { it > 0 }?.let { money(it) }
            PricePin(
                price ?: store.name, state.selected?.id == store.id,
                Modifier.align(Alignment.Center).offset(maxWidth * x, maxHeight * y).clip(CircleShape)
                    .clickable(role = Role.Button) { onSelect(store) },
            )
        }
    }
}
