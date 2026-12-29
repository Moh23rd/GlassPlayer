package app.phonokeep.player.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The phone side of [BackupFlow]: [BackupStore] with Android file access. File and
 * backup work runs off the main thread; the restore itself runs on the main thread
 * because it applies the backup's language last, which asks Android to change the
 * app's locales.
 */
class BackupStoreGateway(
    context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : BackupPort {
    private val app: Context = context.applicationContext

    override fun suggestedFileName(): String = BackupStore.suggestedFileName()

    override suspend fun buildBackupText(passphrase: String): String =
        withContext(io) { BackupStore.buildBackupText(app, passphrase) }

    override suspend fun writeText(uri: String, text: String) =
        withContext(io) { BackupStore.writeText(app, Uri.parse(uri), text) }

    override suspend fun readText(uri: String): String =
        withContext(io) { BackupStore.readText(app, Uri.parse(uri)) }

    override suspend fun displayName(uri: String): String =
        withContext(io) { BackupStore.displayName(app, Uri.parse(uri)) }

    override suspend fun prepareImport(text: String, passphrase: String?): BackupAnalysis =
        withContext(io) { BackupStore.prepareImport(text, passphrase) }

    override suspend fun restore(analysis: BackupAnalysis, sourceName: String): RestoreHistoryEntry =
        withContext(Dispatchers.Main.immediate) { BackupStore.restore(app, analysis, sourceName) }

    override fun history(): List<RestoreHistoryEntry> = BackupStore.history(app)

    override fun clearHistory() = BackupStore.clearHistory(app)
}
