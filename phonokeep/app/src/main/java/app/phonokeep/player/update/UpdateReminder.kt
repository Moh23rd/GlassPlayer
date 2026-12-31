package app.phonokeep.player.update

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.phonokeep.player.Brand
import app.phonokeep.player.R
import app.phonokeep.player.i18n.AppLocaleStore

/**
 * The "Remind me in 24 hours" reminder: an inexact alarm at the chosen time
 * posts one notification. A tap opens the app, where the launch check offers
 * the update again. setAndAllowWhileIdle needs no special alarm permission and
 * fires even when the phone is in Doze. The notification needs the notification
 * permission; without it the reminder still works at the next app open. Its
 * title, text and channel name follow the app language.
 */
internal object UpdateReminder {
    const val ACTION_REMIND = "app.phonokeep.player.update.action.REMIND"
    private const val CHANNEL_ID = "update_reminders"
    private const val NOTIFICATION_ID = 4107
    private const val REQUEST_CODE = 42

    /** Plans the reminder alarm for [triggerAtMs]. */
    fun schedule(context: Context, triggerAtMs: Long) {
        val app = context.applicationContext
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, alarmIntent(app)) }
    }

    /** Stops the planned reminder and removes any reminder notification on screen. */
    fun cancel(context: Context) {
        val app = context.applicationContext
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        runCatching { alarm?.cancel(alarmIntent(app)) }
        runCatching { NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID) }
    }

    /** Called by the alarm: posts the reminder when it is due, else plans it again. */
    fun onAlarm(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        if (UpdateManager.reminderDueNow(app, now)) {
            postNotification(app)
            return
        }
        val at = UpdateManager.reminderAt(app)
        if (at > now) schedule(app, at)
    }

    @SuppressLint("MissingPermission") // Checked by UpdateManager.canPostNotifications just below.
    private fun postNotification(app: Context) {
        if (!UpdateManager.canPostNotifications(app)) return
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // The chosen app language applies to the text on Android 12 and older too.
        val text = AppLocaleStore.localizedContext(app)
        val channel = NotificationChannel(CHANNEL_ID, text.getString(R.string.ui_0463), NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return
        val tap = PendingIntent.getActivity(
            app,
            REQUEST_CODE,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val versionName = UpdateManager.snoozedVersionName(app)
        // "{app} 1.1 is ready"; without a saved version name it still reads "{app} is ready".
        val title = Brand.fill(text.getString(R.string.ui_t_update_ready, versionName)).replace(Regex(" {2,}"), " ")
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.getString(R.string.ui_0462))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, notification) }
    }

    private fun alarmIntent(app: Context): PendingIntent {
        val intent = Intent(app, UpdateReminderReceiver::class.java).setAction(ACTION_REMIND)
        return PendingIntent.getBroadcast(app, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** Alarm receiver for the 24-hour update reminder: posts the reminder notification. */
class UpdateReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateReminder.ACTION_REMIND) return
        UpdateReminder.onAlarm(context)
    }
}
