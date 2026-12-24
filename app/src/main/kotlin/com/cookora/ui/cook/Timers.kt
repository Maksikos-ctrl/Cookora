package com.cookora.ui.cook

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cookora.R
import com.cookora.domain.model.CookingTimer
import com.cookora.ui.clock
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.ProgressRing
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.rememberNow
import com.cookora.ui.rememberWithPermission
import com.cookora.ui.theme.Brand

/** Runs [action] and, where Android wants it, first asks to show the notification that ends the timer. */
@Composable
fun rememberTimerStarter(action: () -> Unit): () -> Unit {
    if (Build.VERSION.SDK_INT < 33) return action
    // The timer runs inside the app even when notifications are refused.
    val ask = rememberWithPermission(Manifest.permission.POST_NOTIFICATIONS, null) {}
    return {
        ask()
        action()
    }
}

@Composable
fun TimerList(timers: List<CookingTimer>, onToggle: (CookingTimer) -> Unit, onCancel: (CookingTimer) -> Unit, modifier: Modifier = Modifier) {
    if (timers.isEmpty()) return
    val now = rememberNow(timers.any { it.isRunning })
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        timers.forEach { timer ->
            val left = timer.secondsLeft(now)
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProgressRing(left / timer.durationSeconds.coerceAtLeast(1).toFloat(), Modifier.size(64.dp), Brand.Apricot, 6.dp) {
                        Text(clock(left), style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        if (left == 0) stringResource(R.string.timer_done) else timer.label, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    RoundIconButton(
                        if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (timer.isRunning) R.string.timer_pause else R.string.timer_resume),
                        { onToggle(timer) },
                    )
                    RoundIconButton(Icons.Rounded.Close, stringResource(R.string.cancel), { onCancel(timer) })
                }
            }
        }
    }
}
