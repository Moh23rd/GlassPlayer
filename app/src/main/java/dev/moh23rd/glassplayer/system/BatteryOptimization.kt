package dev.moh23rd.glassplayer.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** True when Android will not put the app to sleep to save battery. */
fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    runCatching {
        val power = context.applicationContext.getSystemService(PowerManager::class.java)
        power?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)

/**
 * Opens the system prompt that asks to let Glass Player run without battery
 * optimisation. Falls back to the system battery optimisation list when the
 * direct prompt is not available.
 */
fun openBatteryOptimizationSettings(context: Context) {
    val appContext = context.applicationContext
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${appContext.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { appContext.startActivity(direct) }.isSuccess) return
    val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { appContext.startActivity(list) }
}
