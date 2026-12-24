package com.cookora.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cookora.MainActivity
import com.cookora.R
import com.cookora.data.TimerAlarms
import com.cookora.data.repository.CookingRepositoryImpl
import com.cookora.domain.model.CookingTimer
import com.cookora.domain.repository.CookingRepository
import com.cookora.domain.repository.PantryRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Notifications {
    private const val TIMERS = "timers"
    private const val PANTRY = "pantry"
    private const val PANTRY_ID = 1

    fun createChannels(context: Context) {
        val strings = AppLanguage.localized(context)
        val timers = NotificationChannel(TIMERS, strings.getString(R.string.channel_timers), NotificationManager.IMPORTANCE_HIGH)
        timers.enableVibration(true)
        timers.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
        val pantry = NotificationChannel(PANTRY, strings.getString(R.string.channel_pantry), NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(timers, pantry))
    }

    fun timerDone(context: Context, id: Long, label: String) =
        show(context, TIMERS, id.hashCode(), AppLanguage.localized(context).getString(R.string.timer_done), label)

    fun expiring(context: Context, names: String) {
        val strings = AppLanguage.localized(context)
        show(context, PANTRY, PANTRY_ID, strings.getString(R.string.pantry_title), strings.getString(R.string.notify_expiring, names))
    }

    private fun show(context: Context, channel: String, id: Int, title: String, text: String) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.forest_deep))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(if (channel == TIMERS) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}

class AlarmManagerTimers @Inject constructor(@param:ApplicationContext private val context: Context) : TimerAlarms {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override fun schedule(timer: CookingTimer) {
        val at = timer.endsAt?.toEpochMilli() ?: return
        val intent = intent(timer.id, timer.label)
        // Without the exact-alarm permission the system may ring a few minutes late in deep sleep.
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    override fun cancel(timerId: Long) = alarms.cancel(intent(timerId, ""))

    private fun intent(id: Long, label: String) = PendingIntent.getBroadcast(
        context,
        id.hashCode(),
        Intent(context, TimerReceiver::class.java).putExtra(TimerReceiver.ID, id).putExtra(TimerReceiver.LABEL, label),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

@AndroidEntryPoint
class TimerReceiver : BroadcastReceiver() {
    @Inject lateinit var cooking: CookingRepository
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ID, 0)
        Notifications.timerDone(context, id, intent.getStringExtra(LABEL).orEmpty())
        val pending = goAsync()
        scope.launch {
            try {
                cooking.cancelTimer(id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ID = "id"
        const val LABEL = "label"
    }
}

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var cooking: CookingRepositoryImpl
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        scope.launch {
            try {
                cooking.rescheduleTimers()
            } finally {
                pending.finish()
            }
        }
    }
}

/** Once a day: reminds about products that expire within two days. */
@HiltWorker
class ExpiryWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted parameters: WorkerParameters,
    private val pantry: PantryRepository,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val soon = pantry.items.first().filter { (it.daysLeft(today) ?: Long.MAX_VALUE) in 0..2 }
        if (soon.isNotEmpty()) Notifications.expiring(context, soon.joinToString { it.name })
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ExpiryWorker>(Duration.ofDays(1))
                .setInitialDelay(Duration.ofHours(4))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("expiry", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
