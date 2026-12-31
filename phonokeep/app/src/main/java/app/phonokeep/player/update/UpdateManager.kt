package app.phonokeep.player.update

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.i18n.AppLanguage
import app.phonokeep.player.i18n.AppLocaleStore
import app.phonokeep.player.info.ChangelogVersion
import app.phonokeep.player.info.releaseFor
import app.phonokeep.player.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The in-app updater: checks GitHub Releases for a newer version, offers its
 * changelog, downloads and verifies the APK, and hands it to Android's package
 * installer. It also keeps the "last seen" version for the "What's new" sheet
 * that shows once after an update.
 *
 * The UI reads [phase] for the update sheet and the Settings row. Nothing here
 * runs at import time: the app calls the functions below from its own screens.
 */
object UpdateManager {
    private const val PREFS = "phonokeep_update"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_LAST_ATTEMPT = "last_attempt_ms"
    private const val KEY_DISMISSED = "dismissed_version_code"
    private const val KEY_SEEN = "last_seen_version_code"
    private const val KEY_SNOOZE_CODE = "snooze_version_code"
    private const val KEY_SNOOZE_UNTIL = "snooze_until_ms"
    private const val KEY_SNOOZE_NAME = "snooze_version_name"
    private const val APK_DIR = "updates"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _phase = MutableStateFlow<UpdatePhase>(UpdatePhase.Idle)

    /** What the update sheet and the Settings row show right now. */
    val phase: StateFlow<UpdatePhase> = _phase.asStateFlow()

    private var checkJob: Job? = null
    private var workJob: Job? = null
    private var workToken = 0
    private var checkedAtMs = 0L
    private var checkedLanguage = ""
    private var available: UpdateCheck.Available? = null
    private var readyFile: File? = null

    /** True when the latest check found an update that can be downloaded now. */
    val hasOffer: Boolean get() = available != null

    // --- Facts about the installed app -------------------------------------------------

    /** Version code of the installed app. */
    fun installedVersionCode(context: Context): Int = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
    }.getOrDefault(0)

    /** Version name of the installed app, for example "1.3". */
    fun installedVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /** One short line for the "Software update" row in Settings. */
    fun rowDetail(context: Context, phase: UpdatePhase): String = updateRowDetail(installedVersionName(context), phase)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The language the app shows now: the in-app choice, else the system language. */
    private fun languageTag(context: Context): String {
        val chosen = AppLocaleStore.current(context)
        if (chosen != AppLanguage.System) return chosen.tag
        val app = context.applicationContext
        val locales = app.resources.configuration.locales
        return if (locales.isEmpty) "" else locales[0].toLanguageTag()
    }

    // --- What's new after an update ------------------------------------------------------

    /**
     * Call once when the main screen starts. The first run remembers the
     * installed version without showing anything. After an update it returns
     * the notes of the installed version, so the app shows "What's new" once
     * and remembers that this version was seen.
     */
    fun whatsNewOnLaunch(context: Context): ChangelogVersion? {
        val app = context.applicationContext
        val p = prefs(app)
        val seen = p.getInt(KEY_SEEN, 0)
        val installed = installedVersionCode(app)
        if (seen == installed) return null
        p.edit().putInt(KEY_SEEN, installed).apply()
        if (!whatsNewAfterUpdate(seen, installed)) return null
        return releaseFor(installedVersionName(app))
    }

    // --- Checking for updates ------------------------------------------------------------

    /**
     * Quiet check when the app starts: it runs on every open, at most once a
     * minute, unless automatic checks are turned off in Settings. When a newer
     * version is out, the user has not set that version aside, and its 24-hour
     * reminder has passed, [onUpdate] runs on the main thread so the app can
     * show the update prompt. Errors stay silent.
     */
    fun checkOnLaunch(context: Context, onUpdate: (UpdateCheck.Available) -> Unit) {
        if (checkJob?.isActive == true || workJob?.isActive == true) return
        val app = context.applicationContext
        val p = prefs(app)
        if (!AppSettings.autoUpdateCheck(app)) return
        if (!shouldCheckOnLaunch(System.currentTimeMillis(), p.getLong(KEY_LAST_CHECK, 0L))) return
        runQuietCheck(app, p, onUpdate)
    }

    /**
     * Quiet check when the app comes back to the front: runs only when
     * automatic checks are on and the last check attempt (a failure counts
     * too) is a day old, so a release that came out while the app stayed open
     * is offered without a cold start. Uses the same prompt rules as
     * [checkOnLaunch]; errors stay silent.
     */
    fun checkOnForeground(context: Context, onUpdate: (UpdateCheck.Available) -> Unit) {
        if (checkJob?.isActive == true || workJob?.isActive == true) return
        val app = context.applicationContext
        val p = prefs(app)
        // Prefs from before the attempt time was saved only hold the last good check: count it as the attempt.
        val lastAttempt = p.getLong(KEY_LAST_ATTEMPT, 0L).takeIf { it > 0L } ?: p.getLong(KEY_LAST_CHECK, 0L)
        if (!shouldCheckOnForeground(System.currentTimeMillis(), lastAttempt, AppSettings.autoUpdateCheck(app))) return
        runQuietCheck(app, p, onUpdate)
    }

    /** Runs one quiet check, saves the attempt time (and the check time on success), and offers a due update. */
    private fun runQuietCheck(app: Context, p: SharedPreferences, onUpdate: (UpdateCheck.Available) -> Unit) {
        checkJob = scope.launch {
            val result = runCheck(app, manual = false)
            val finishedAt = System.currentTimeMillis()
            // Every finished attempt waits a day before a return to the front asks again, even a failed one,
            // so an offline phone does not call the server on each resume. A failed check still lets the next open retry.
            p.edit {
                putLong(KEY_LAST_ATTEMPT, finishedAt)
                if (result !is UpdateCheck.Failed) putLong(KEY_LAST_CHECK, finishedAt)
            }
            if (result is UpdateCheck.Available) {
                val due = shouldPromptUpdate(
                    installedVersionCode = installedVersionCode(app),
                    availableVersionCode = result.manifest.versionCode,
                    dismissedVersionCode = p.getInt(KEY_DISMISSED, 0),
                    snoozedVersionCode = p.getInt(KEY_SNOOZE_CODE, 0),
                    snoozeUntilMs = p.getLong(KEY_SNOOZE_UNTIL, 0L),
                    nowMs = System.currentTimeMillis(),
                )
                if (due) onUpdate(result)
            }
        }
    }

    /**
     * Called when the update sheet opens, and by its "Check again" action: asks
     * the server again unless an update is already downloading or installing.
     * Opening the sheet right after a check reuses that answer; [force] (the
     * "Check again" button) always asks the server.
     */
    fun refresh(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        when (_phase.value) {
            is UpdatePhase.Downloading, is UpdatePhase.Installing, is UpdatePhase.NeedsPermission, is UpdatePhase.Installed -> return
            else -> Unit
        }
        if (workJob?.isActive == true) return
        if (checkJob?.isActive == true) {
            _phase.value = UpdatePhase.Checking
            return
        }
        val recent = _phase.value !is UpdatePhase.Idle && _phase.value !is UpdatePhase.Checking &&
            checkedLanguage == languageTag(app) &&
            System.currentTimeMillis() - checkedAtMs in 0 until 15_000L
        if (recent && !force) return
        _phase.value = UpdatePhase.Checking
        checkJob = scope.launch {
            val result = runCheck(app, manual = true)
            val finishedAt = System.currentTimeMillis()
            // A manual check counts as a check: a cold open waits a minute and a return to the front waits a day.
            prefs(app).edit {
                putLong(KEY_LAST_ATTEMPT, finishedAt)
                if (result !is UpdateCheck.Failed) putLong(KEY_LAST_CHECK, finishedAt)
            }
            // A fresh check resets the downloaded file, so a changed release is fetched again.
            if (result !is UpdateCheck.Available) readyFile = null
        }
    }

    private suspend fun runCheck(app: Context, manual: Boolean): UpdateCheck {
        val language = languageTag(app)
        val result = UpdateClient.check(installedVersionCode(app), Build.SUPPORTED_ABIS.toList(), language)
        checkedAtMs = System.currentTimeMillis()
        checkedLanguage = language
        when (result) {
            is UpdateCheck.Available -> {
                available = result
                _phase.value = toPhase(result)
            }
            UpdateCheck.UpToDate, UpdateCheck.NoReleases -> {
                available = null
                _phase.value = UpdatePhase.UpToDate
            }
            is UpdateCheck.Failed -> {
                val offer = available
                _phase.value = if (manual || offer == null) {
                    UpdatePhase.Failed(offer?.manifest?.versionName.orEmpty(), result.reason)
                } else {
                    toPhase(offer)
                }
            }
        }
        return result
    }

    /**
     * Remembers that the user set this version of the update aside, so the launch
     * check does not open the sheet for it again. A planned 24-hour reminder for
     * it is cancelled, together with any reminder notification on screen.
     */
    fun dismiss(context: Context, versionCode: Int) {
        val app = context.applicationContext
        prefs(app).edit()
            .putInt(KEY_DISMISSED, versionCode)
            .remove(KEY_SNOOZE_CODE)
            .remove(KEY_SNOOZE_UNTIL)
            .remove(KEY_SNOOZE_NAME)
            .apply()
        UpdateReminder.cancel(app)
    }

    // --- Remind me in 24 hours -----------------------------------------------------------

    /**
     * Sets the update prompt aside for 24 hours and plans one reminder
     * notification for that moment. The prompt comes back at the next app open
     * after the reminder time, with or without the notification.
     */
    fun remindLater(context: Context, versionCode: Int, versionName: String) {
        val app = context.applicationContext
        val until = remindAt(System.currentTimeMillis())
        prefs(app).edit()
            .putInt(KEY_SNOOZE_CODE, versionCode)
            .putLong(KEY_SNOOZE_UNTIL, until)
            .putString(KEY_SNOOZE_NAME, versionName)
            .apply()
        UpdateReminder.schedule(app, until)
    }

    /**
     * Called when the app comes to the front: offers a known update again as
     * soon as its 24-hour reminder is due, for example when the app was still
     * open in the background and the reminder notification was tapped.
     */
    fun promptIfDue(context: Context, onUpdate: (UpdateCheck.Available) -> Unit) {
        val offer = available ?: return
        if (workJob?.isActive == true || checkJob?.isActive == true) return
        val app = context.applicationContext
        val p = prefs(app)
        val due = shouldPromptUpdate(
            installedVersionCode = installedVersionCode(app),
            availableVersionCode = offer.manifest.versionCode,
            dismissedVersionCode = p.getInt(KEY_DISMISSED, 0),
            snoozedVersionCode = p.getInt(KEY_SNOOZE_CODE, 0),
            snoozeUntilMs = p.getLong(KEY_SNOOZE_UNTIL, 0L),
            nowMs = System.currentTimeMillis(),
        )
        if (due) {
            // The app language may have changed since the check: show the notes in the current one.
            val localized = offer.copy(notes = notesForLanguage(offer.manifest, languageTag(app)))
            if (localized.notes != offer.notes) {
                available = localized
                _phase.value = toPhase(localized)
            }
            onUpdate(localized)
        }
    }

    /**
     * True when Android lets the app post notifications (needed for the reminder
     * and "update installed" notifications). Android 13 and newer ask for the
     * notification permission first; Android 12 and older let the app post
     * notifications unless the user turned them off in system settings.
     */
    fun canPostNotifications(context: Context): Boolean = runCatching {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(app).areNotificationsEnabled()
        }
    }.getOrDefault(false)

    /** Version name saved with the 24-hour reminder, or "" when there is none. */
    internal fun snoozedVersionName(context: Context): String = prefs(context).getString(KEY_SNOOZE_NAME, "").orEmpty()

    /** True when the 24-hour reminder is for a version that is not installed and its time has come. */
    internal fun reminderDueNow(context: Context, nowMs: Long): Boolean {
        val p = prefs(context)
        val code = p.getInt(KEY_SNOOZE_CODE, 0)
        val until = p.getLong(KEY_SNOOZE_UNTIL, 0L)
        return code > installedVersionCode(context) && until > 0L && nowMs >= until
    }

    /** Time of the pending 24-hour reminder, or 0 when there is none. */
    internal fun reminderAt(context: Context): Long = prefs(context).getLong(KEY_SNOOZE_UNTIL, 0L)

    // --- Download and install ------------------------------------------------------------

    /**
     * Starts the offered update: checks the install permission, downloads the
     * APK, verifies its SHA-256 and signer, then hands it to the package
     * installer. Progress and results are published through [phase].
     */
    fun update(context: Context) {
        val app = context.applicationContext
        val offer = available ?: return
        if (workJob?.isActive == true) return
        val versionName = offer.manifest.versionName
        if (!canInstall(app)) {
            _phase.value = UpdatePhase.NeedsPermission(versionName)
            return
        }
        val token = ++workToken
        workJob = scope.launch {
            try {
                val dir = File(app.cacheDir, APK_DIR)
                val file = File(dir, offer.apk.apk)
                val cached = if (readyFile == file && file.isFile) {
                    sameSha256(withContext(Dispatchers.IO) { sha256Hex(file) }, offer.apk.sha256)
                } else {
                    false
                }
                if (!cached) {
                    dir.listFiles()?.forEach { if (it != file) it.delete() }
                    dir.mkdirs()
                    file.delete()
                    _phase.value = UpdatePhase.Downloading(versionName, 0f)
                    UpdateClient.download(offer.apkUrl, file) { done, total ->
                        if (workToken == token) _phase.value = UpdatePhase.Downloading(versionName, downloadFraction(done, total))
                    }
                    if (workToken != token) return@launch
                    val digest = withContext(Dispatchers.IO) { sha256Hex(file) }
                    if (!sameSha256(digest, offer.apk.sha256)) {
                        file.delete()
                        DiagnosticsLog.record(app, DiagnosticSource.UPDATE, "Update $versionName was not installed: the downloaded file did not pass its safety check")
                        _phase.value = UpdatePhase.Failed(versionName, "The downloaded file did not pass its safety check. Try again.")
                        return@launch
                    }
                }
                readyFile = file
                val refusal = withContext(Dispatchers.IO) { UpdateInstaller.verifyUpdate(app, file) }
                if (workToken != token) return@launch
                if (refusal != null) {
                    readyFile = null
                    file.delete()
                    DiagnosticsLog.record(app, DiagnosticSource.UPDATE, "Update $versionName was not installed: $refusal")
                    _phase.value = UpdatePhase.Failed(versionName, refusal)
                    return@launch
                }
                _phase.value = UpdatePhase.Installing(versionName)
                if (!withContext(Dispatchers.IO) { UpdateInstaller.install(app, file, versionName) }) {
                    DiagnosticsLog.record(app, DiagnosticSource.UPDATE, "Update $versionName was not installed: Android did not accept it")
                    _phase.value = UpdatePhase.Failed(versionName, "Android did not accept the update. Try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (workToken == token) {
                    DiagnosticsLog.record(app, DiagnosticSource.UPDATE, "Update $versionName failed", e)
                    _phase.value = UpdatePhase.Failed(versionName, "The update could not be downloaded. Check your connection and try again.")
                }
            }
        }
    }

    /** Stops a running download and goes back to the offered update. */
    fun cancelDownload(context: Context) {
        workToken++
        workJob?.cancel()
        workJob = null
        readyFile = null
        val app = context.applicationContext
        runCatching { File(app.cacheDir, APK_DIR).listFiles()?.forEach { it.delete() } }
        _phase.value = available?.let { toPhase(it) } ?: UpdatePhase.Idle
    }

    /** Leaves the "Allow installs" step without updating. */
    fun backToOffer() {
        workToken++
        workJob?.cancel()
        workJob = null
        _phase.value = available?.let { toPhase(it) } ?: UpdatePhase.Idle
    }

    /** Opens the system screen where the user allows Phonokeep to install updates. */
    fun openInstallPermission(context: Context) {
        val app = context.applicationContext
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { app.startActivity(intent) }
    }

    /**
     * Called when the app comes back to the front: an update that waited for the
     * install permission carries on as soon as the permission is granted.
     */
    fun onResume(context: Context) {
        val app = context.applicationContext
        if (_phase.value is UpdatePhase.NeedsPermission && canInstall(app)) update(app)
    }

    private fun canInstall(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    /** Result of the install from Android's package installer. */
    internal fun onInstallResult(context: Context, status: Int, message: String?) {
        val offer = available
        val versionName = offer?.manifest?.versionName.orEmpty()
        workJob = null
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> _phase.value = UpdatePhase.Installed(versionName)
            // The user closed Android's confirmation screen: keep the offer so they can try again.
            PackageInstaller.STATUS_FAILURE_ABORTED -> _phase.value = offer?.let { toPhase(it) } ?: UpdatePhase.Idle
            else -> {
                val text = UpdateInstaller.statusMessage(status, message)
                val detail = message?.trim().orEmpty()
                val suffix = if (detail.isEmpty()) "" else " [$detail]"
                val name = versionName.ifBlank { "the offered update" }
                DiagnosticsLog.record(context, DiagnosticSource.UPDATE, "Install of $name failed (status $status): $text$suffix")
                _phase.value = UpdatePhase.Failed(versionName, text)
            }
        }
    }

    private fun toPhase(offer: UpdateCheck.Available): UpdatePhase.Available =
        UpdatePhase.Available(offer.manifest.versionName, offer.manifest.versionCode, offer.manifest.date, offer.notes)
}
