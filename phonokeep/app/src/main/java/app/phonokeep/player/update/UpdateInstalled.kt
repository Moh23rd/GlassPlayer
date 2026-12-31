package app.phonokeep.player.update

import android.annotation.SuppressLint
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
 * The "update installed" notification. Android tells the app when its package
 * was replaced, which is the moment a silent self-update (or any install over
 * the app) finishes. The app process is dead at that point, so this receiver
 * posts one notification that tells the user the new version is installed and
 * opens the app when tapped, where "What's new" shows the release notes.
 * Posting needs the notification permission; without it the app shows
 * "What's new" at the next open as before. Its title, text and channel name
 * follow the app language.
 */
internal object UpdateInstalled {
    private const val CHANNEL_ID = "update_installed"
    private const val NOTIFICATION_ID = 4108
    private const val REQUEST_CODE = 43

    /** Posts the "new version is installed" notification; does nothing without the notification permission. */
    @SuppressLint("MissingPermission") // Checked by UpdateManager.canPostNotifications just below.
    fun postNotification(context: Context) {
        val app = context.applicationContext
        if (!UpdateManager.canPostNotifications(app)) return
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // The chosen app language applies to the text on Android 12 and older too.
        val text = AppLocaleStore.localizedContext(app)
        val channel = NotificationChannel(CHANNEL_ID, text.getString(R.string.ui_0470), NotificationManager.IMPORTANCE_DEFAULT)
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
        // "{app} 1.3 is installed"; without a version name it still reads "{app} is installed".
        val title = Brand.fill(text.getString(R.string.ui_t_update_complete, installedVersionName(app))).replace(Regex(" {2,}"), " ")
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.getString(R.string.ui_0469))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, notification) }
    }

    /** Version name of the installed app, for example "1.4". */
    private fun installedVersionName(app: Context): String = runCatching {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        info.versionName.orEmpty()
    }.getOrDefault("")
}

/** System receiver for "the app was replaced": posts the "update installed" notification. */
class UpdateInstalledReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        UpdateInstalled.postNotification(context)
    }
}
