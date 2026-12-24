package dev.moh23rd.glassplayer.artwork

import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * Switches the launcher icon between the default music note and the five
 * alternates, and exports the chosen icon as a PNG for sharing. Each icon is a
 * launcher alias in the manifest, so switching only enables one alias and
 * disables the others. Every icon also has a monochrome layer for themed icons.
 */
object AppIcons {
    /** The adaptive icon resource of [icon]. */
    fun iconResource(icon: AppIcon): Int = when (icon) {
        AppIcon.Default -> R.mipmap.ic_launcher
        AppIcon.Wave -> R.mipmap.ic_launcher_wave
        AppIcon.Disc -> R.mipmap.ic_launcher_disc
        AppIcon.Glass -> R.mipmap.ic_launcher_glass
        AppIcon.Spark -> R.mipmap.ic_launcher_spark
        AppIcon.Moon -> R.mipmap.ic_launcher_moon
    }

    /**
     * Makes sure the saved icon's launcher alias is the enabled one when the
     * app starts, for example after a fresh install or a data restore.
     */
    fun syncIfNeeded(context: Context) {
        val app = context.applicationContext
        val saved = AppSettings.appIconState
        val component = ComponentName(app.packageName, appIconAlias(saved))
        val state = runCatching { app.packageManager.getComponentEnabledSetting(component) }.getOrDefault(0)
        if (state != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            setAliases(app, saved)
        }
    }

    /** Saves [icon] as the chosen launcher icon and switches the manifest aliases. */
    fun apply(context: Context, icon: AppIcon) {
        val app = context.applicationContext
        AppSettings.setAppIcon(app, icon)
        setAliases(app, icon)
    }

    private fun setAliases(app: Context, icon: AppIcon) {
        val pm = app.packageManager
        val pkg = app.packageName
        for (entry in AppIcon.entries) {
            val state = if (entry == icon) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, appIconAlias(entry)),
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    /**
     * Draws [icon] to a square PNG and saves it in Pictures/GlassPlayer. Returns
     * the saved image's URI, or null when saving failed. Blocking; call off the
     * main thread.
     */
    fun exportPng(context: Context, icon: AppIcon, sizePx: Int = 512): Uri? {
        val drawable = runCatching { ContextCompat.getDrawable(context, iconResource(icon)) }.getOrNull() ?: return null
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        runCatching { drawable.draw(canvas) }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "glass-player-icon-${icon.name.lowercase()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GlassPlayer")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull()
        if (uri == null) {
            bitmap.recycle()
            return null
        }
        val saved = runCatching {
            resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) } ?: false
        }.getOrDefault(false)
        if (!saved) {
            runCatching { resolver.delete(uri, null, null) }
            bitmap.recycle()
            return null
        }
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        runCatching { resolver.update(uri, done, null, null) }
        bitmap.recycle()
        return uri
    }
}
