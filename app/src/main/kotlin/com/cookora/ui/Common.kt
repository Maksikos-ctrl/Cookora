package com.cookora.ui

import android.content.pm.PackageManager
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cookora.R
import com.cookora.domain.model.UnitSystem
import com.cookora.ui.theme.LocalPreferences
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

/** Keeps collecting for five seconds after the screen is gone, so that a rotation does not reload anything. */
fun <T> Flow<T>.stateWhileVisible(owner: ViewModel, initial: T): StateFlow<T> =
    stateIn(owner.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

@StringRes
fun Throwable.messageRes(): Int = when (this) {
    is CancellationException -> throw this
    is IOException -> R.string.error_network
    else -> R.string.error_generic
}

/** Shows [message] once, then tells the owner to forget it. */
@Composable
fun MessageEffect(@StringRes message: Int?, onShown: () -> Unit) {
    val snackbar = LocalSnackbar.current
    val text = message?.let { stringResource(it) }
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (text != null) {
            snackbar.showSnackbar(text)
            shown()
        }
    }
}

/** Returns an action that asks for [permission] when needed and then runs [onGranted]. */
@Composable
fun rememberWithPermission(permission: String, @StringRes deniedMessage: Int?, onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val denied = deniedMessage?.let { stringResource(it) }
    val granted by rememberUpdatedState(onGranted)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        when {
            allowed -> granted()
            denied != null -> scope.launch { snackbar.showSnackbar(denied) }
        }
    }
    return remember(permission, launcher) {
        {
            if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) granted()
            else launcher.launch(permission)
        }
    }
}

/** Ticks twice a second while [active]. */
@Composable
fun rememberNow(active: Boolean): Instant {
    val now by produceState(Instant.now(), active) {
        value = Instant.now()
        while (active) {
            delay(500)
            value = Instant.now()
        }
    }
    return now
}

@Composable
fun date(value: LocalDate, style: FormatStyle = FormatStyle.MEDIUM): String {
    val locale = currentLocale()
    return remember(value, style, locale) { DateTimeFormatter.ofLocalizedDate(style).withLocale(locale).format(value) }
}

@Composable
fun distance(meters: Int): String {
    val format = MeasureFormat.getInstance(currentLocale(), MeasureFormat.FormatWidth.SHORT)
    return when {
        LocalPreferences.current.units == UnitSystem.IMPERIAL ->
            format.format(Measure((meters / 160.934).roundToInt() / 10.0, MeasureUnit.MILE))
        meters < 1000 -> format.format(Measure(meters, MeasureUnit.METER))
        else -> format.format(Measure(meters / 100 / 10.0, MeasureUnit.KILOMETER))
    }
}
