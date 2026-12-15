package com.poupoutch.cnsnn.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.poupoutch.cnsnn.MainActivity
import com.poupoutch.cnsnn.R
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.GoldWord
import com.poupoutch.cnsnn.data.LocalStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Daily Mot du jour reminder, computed on the phone (no server). One alarm at a time: the next
 * morning reminder at the chosen time, or tonight's 20:00 warning when a streak is at stake.
 * Each alarm schedules the following one; a reboot or app update reschedules.
 */
object Reminders {
    private const val CHANNEL = "daily"
    /**
     * 1.7.1 (Yasin 14 Dec, "notification discrète"): before Android 13 notifications need no permission, so a player
     * who never turned the reminder on still gets it, quietly (no sound, no banner, only in the shade), like the
     * iPhone's provisional notifications. From Android 13 there is no quiet equivalent: nothing without a yes.
     */
    private const val QUIET_CHANNEL = "daily_quiet"
    private fun quiet(store: LocalStore) = !store.remindersEnabled && Build.VERSION.SDK_INT < 33
    /** 12:00, the time offered after the first found daily word. */
    const val DEFAULT_MINUTES = 12 * 60

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL, "Mot du jour", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Le rappel quotidien du mot du jour et de votre série."
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        if (Build.VERSION.SDK_INT < 33) {
            val quiet = NotificationChannel(QUIET_CHANNEL, "Mot du jour (discret)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Le rappel du mot du jour, sans son, tant que vous ne l’avez pas activé dans Profil."
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(quiet)
        }
    }

    private data class Next(val at: ZonedDateTime, val evening: Boolean)

    private fun next(store: LocalStore, now: ZonedDateTime): Next? {
        if (!store.remindersEnabled && !quiet(store)) return null
        val glance = store.glance
        val played = glance?.playedToday(now.toInstant()) ?: false
        val streak = glance?.currentStreak(now.toInstant()) ?: 0
        val minutes = store.reminderMinutes
        val morning = { day: LocalDate -> ZonedDateTime.of(day, LocalTime.of(minutes / 60, minutes % 60), now.zone) }
        val today = now.toLocalDate()
        val candidates = buildList {
            if (!played) add(Next(morning(today), false))
            val gold = glance?.let { GoldWord.eveningText(it.gold(today.toString())) }
            if (!played && (streak > 0 || gold != null)) add(Next(ZonedDateTime.of(today, LocalTime.of(20, 0), now.zone), true))
            add(Next(morning(today.plusDays(1)), false))
        }
        return candidates.filter { it.at.isAfter(now) }.minByOrNull { it.at }
    }

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(context, 0, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(pending)
        val next = next(LocalStore(context), ZonedDateTime.now(ZoneId.systemDefault())) ?: return
        // Inexact but battery friendly: a few minutes late at most, no special permission needed.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at.toInstant().toEpochMilli(), pending)
    }

    internal fun fire(context: Context) {
        val store = LocalStore(context)
        val now = Instant.now()
        val glance = store.glance
        val quiet = quiet(store)
        if ((store.remindersEnabled || quiet) && glance?.playedToday(now) != true) {
            val streak = glance?.currentStreak(now) ?: 0
            val evening = ZonedDateTime.now().hour >= 20
            // The Mot d'or week first (no word, no letter, no hint: only the week), else the streak.
            val gold = glance?.gold(DailySchedule.key(now))
            val goldEvening = gold?.let { GoldWord.eveningText(it) }
            val goldNoon = gold?.let { GoldWord.noonText(it) }
            val title = if (evening) goldEvening?.first ?: "Votre série est en jeu" else "N’oubliez pas le mot du jour"
            val body = when {
                evening && goldEvening != null -> goldEvening.second
                evening -> "$streak jour${if (streak > 1) "s" else ""} d’affilée : le mot du jour s’arrête à minuit."
                goldNoon != null -> goldNoon
                streak > 0 -> "Gardez votre série de $streak jour${if (streak > 1) "s" else ""} : trouvez le mot avant ce soir."
                else -> "Nouveau mot, nouveau classement. Serez-vous le numéro 1 aujourd’hui ?"
            }
            // 1.7.1: tapped, it opens today's Mot du jour itself (MainActivity.OPEN_DAILY), not just the app.
            val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.OPEN_DAILY, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = NotificationCompat.Builder(context, if (quiet) QUIET_CHANNEL else CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open).setAutoCancel(true)
                .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT).setSilent(quiet).build()
            val allowed = android.os.Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(context,
                android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (allowed) runCatching { NotificationManagerCompat.from(context).notify(1, notification) }
        }
        schedule(context)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.fire(context)
}

/** Alarms do not survive a reboot or an update of the app: set the next one again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.schedule(context)
        TournamentAlarms.schedule(context)
        com.poupoutch.cnsnn.widget.DailyWidget.refresh(context)
    }
}
