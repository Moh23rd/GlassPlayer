package app.phonokeep.player.update

import android.os.Build
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import app.phonokeep.player.info.ChangelogVersion
import app.phonokeep.player.info.releaseFor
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
    private const val KEY_DISMISSED = "dismissed_version_code"
    private const val KEY_SEEN = "last_seen_version_code"
    private const val APK_DIR = "updates"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _phase = MutableStateFlow<UpdatePhase>(UpdatePhase.Idle)

    /** What the update sheet and the Settings row show right now. */
    val phase: StateFlow<UpdatePhase> = _phase.asStateFlow()

    private var checkJob: Job? = null
    private var workJob: Job? = null
    private var workToken = 0
    private var checkedAtMs = 0L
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
     * Quiet check when the app starts: at most once a day. When a newer version
     * is out and the user has not set that version aside, [onUpdate] runs on the
     * main thread so the app can open the update sheet. Errors stay silent.
     */
    fun checkOnLaunch(context: Context, onUpdate: (UpdateCheck.Available) -> Unit) {
        if (checkJob?.isActive == true || workJob?.isActive == true) return
        val app = context.applicationContext
        val p = prefs(app)
        val now = System.currentTimeMillis()
        if (!shouldCheckOnLaunch(now, p.getLong(KEY_LAST_CHECK, 0L))) return
        checkJob = scope.launch {
            val result = runCheck(app, manual = false)
            // A failed check (for example offline) does not count, so the next launch asks again.
            if (result !is UpdateCheck.Failed) p.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            if (result is UpdateCheck.Available) {
                val dismissed = p.getInt(KEY_DISMISSED, 0)
                if (shouldPromptUpdate(installedVersionCode(app), result.manifest.versionCode, dismissed)) onUpdate(result)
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
            System.currentTimeMillis() - checkedAtMs in 0 until 15_000L
        if (recent && !force) return
        _phase.value = UpdatePhase.Checking
        checkJob = scope.launch {
            val result = runCheck(app, manual = true)
            // A fresh check resets the downloaded file, so a changed release is fetched again.
            if (result !is UpdateCheck.Available) readyFile = null
        }
    }

    private suspend fun runCheck(app: Context, manual: Boolean): UpdateCheck {
        val result = UpdateClient.check(installedVersionCode(app), Build.SUPPORTED_ABIS.toList())
        checkedAtMs = System.currentTimeMillis()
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

    /** Remembers that the user set this version of the update aside, so the launch check does not open the sheet for it again. */
    fun dismiss(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_DISMISSED, versionCode).apply()
    }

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
                    _phase.value = UpdatePhase.Failed(versionName, refusal)
                    return@launch
                }
                _phase.value = UpdatePhase.Installing(versionName)
                if (!withContext(Dispatchers.IO) { UpdateInstaller.install(app, file, versionName) }) {
                    _phase.value = UpdatePhase.Failed(versionName, "Android did not accept the update. Try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (workToken == token) _phase.value = UpdatePhase.Failed(versionName, "The update could not be downloaded. Check your connection and try again.")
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
    internal fun onInstallResult(status: Int, message: String?) {
        val offer = available
        val versionName = offer?.manifest?.versionName.orEmpty()
        workJob = null
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> _phase.value = UpdatePhase.Installed(versionName)
            // The user closed Android's confirmation screen: keep the offer so they can try again.
            PackageInstaller.STATUS_FAILURE_ABORTED -> _phase.value = offer?.let { toPhase(it) } ?: UpdatePhase.Idle
            else -> _phase.value = UpdatePhase.Failed(versionName, UpdateInstaller.statusMessage(status, message))
        }
    }

    private fun toPhase(offer: UpdateCheck.Available): UpdatePhase.Available =
        UpdatePhase.Available(offer.manifest.versionName, offer.manifest.versionCode, offer.manifest.date, offer.notes)
}
