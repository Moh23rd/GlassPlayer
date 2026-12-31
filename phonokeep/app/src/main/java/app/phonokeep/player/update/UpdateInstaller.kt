package app.phonokeep.player.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.app.PendingIntent
import android.os.Build
import app.phonokeep.player.Brand
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import java.io.File
import java.security.MessageDigest

/**
 * Hands a verified update file to Android's package installer and checks that
 * the file is safe to install: the same app, signed with the same key as the
 * installed one.
 */
internal object UpdateInstaller {
    const val ACTION_INSTALL_STATUS = "app.phonokeep.player.update.action.INSTALL_STATUS"

    private const val REQUEST_CODE = 41
    private const val SESSION_NAME = "phonokeep-update"

    /**
     * Checks the APK at [apkFile] before the installer sees it. Returns a short
     * reason when the file must be refused, or null when it is safe to install.
     */
    fun verifyUpdate(context: Context, apkFile: File): String? {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: return "The update file is not a valid app, so it was refused."
        if (archive.packageName != context.packageName) {
            return "The update file is for a different app, so it was refused."
        }
        val archiveSigners = signerDigests(archive)
        val installed = runCatching { pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES) }.getOrNull()
        val ownSigners = installed?.let { signerDigests(it) }.orEmpty()
        if (archiveSigners.isEmpty() || archiveSigners != ownSigners) {
            return "The update file is not signed with the same key as this app, so it was refused."
        }
        return null
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signers = signing.apkContentsSigners ?: signing.signingCertificateHistory ?: return emptySet()
        return signers.map { cert ->
            MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Starts the install through Android's package installer. Returns false when no session could be opened. */
    fun install(context: Context, apkFile: File, versionName: String): Boolean {
        val app = context.applicationContext
        val installer = app.packageManager.packageInstaller
        return try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setSize(apkFile.length())
                // The update is a file this app downloaded from the internet and checked.
                // Android 13 added the package source; older versions do not need it.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
                }
                // Android 12 and newer, with UPDATE_PACKAGES_WITHOUT_USER_ACTION on Android 14
                // and newer, install a self-update with no confirmation screen. Where that does
                // not apply (Android 11, or an older target) Android sends
                // STATUS_PENDING_USER_ACTION, and the normal dialog opens.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite(SESSION_NAME, 0L, apkFile.length()).use { out ->
                    apkFile.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
                val statusIntent = Intent(app, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_STATUS)
                // The system fills in the status extras, so the intent must be mutable; it is explicit
                // to this receiver. Android 11 and older make it mutable by default (no flag exists).
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(
                    app,
                    REQUEST_CODE,
                    statusIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(pending.intentSender)
            }
            true
        } catch (e: Exception) {
            DiagnosticsLog.record(app, DiagnosticSource.UPDATE, "Install request failed for $versionName", e)
            false
        }
    }

    /** A short, plain message for a failed install status. */
    fun statusMessage(status: Int, message: String?): String = when (status) {
        PackageInstaller.STATUS_FAILURE_STORAGE -> "There is not enough free space for the update."
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "The update conflicts with the installed app. Try again later."
        PackageInstaller.STATUS_FAILURE_INVALID -> "The update file is not valid, so it was refused."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This update is not compatible with this phone."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android blocked the install. Allow ${Brand.NAME} to install apps in Settings, then try again."
        else -> "The update could not be installed. Try again."
    }
}

/** Receives the result of the update install from Android's package installer. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateInstaller.ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android asks the user to confirm the install in its own screen.
            val confirm = confirmIntent(intent)
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
            }
            return
        }
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        UpdateManager.onInstallResult(context.applicationContext, status, message)
    }

    /** The confirmation intent Android attaches on Android 11 and 12, where the typed getter does not exist. */
    private fun confirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            (intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent)
        }
}
