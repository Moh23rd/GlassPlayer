package app.phonokeep.player.ui

import android.app.Activity
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.CoverChange
import app.phonokeep.player.library.MetadataWriter
import app.phonokeep.player.library.MetadataWriter.SaveResult
import app.phonokeep.player.library.TagFields
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ux.FileInfoStore
import app.phonokeep.player.ux.fileInfoRows
import kotlinx.coroutines.launch

/**
 * Song info: what the phone knows about the audio file, read once with
 * [app.phonokeep.player.ux.inspectAudioFile] and shown as label/value rows from
 * [fileInfoRows]. The sheet stays open and fills in when the read finishes.
 */
@Composable
fun SongInfoSheet(controller: CodaController, track: Track) {
    val context = controller.context
    val colors = CodaTheme.colors
    LaunchedEffect(track.id) { FileInfoStore.ensure(context, track) }
    val version = FileInfoStore.version
    val info = remember(track.id, version) { FileInfoStore.info(track) }
    val rows = remember(track.id, version, track) { fileInfoRows(track, info) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        SheetTitle("Song info")
        SheetNote(track.title)
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp)) {
            rows.forEach { (label, value) ->
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    CodaText(label, style = CodaType.Caption, color = colors.textSecondary)
                    CodaText(value, style = CodaType.Body)
                }
            }
        }
    }
}

/**
 * Tag editor: reads the file's title, artist, album and lyrics with
 * [MetadataWriter.read], lets the listener change them and writes them back
 * with [MetadataWriter.save]. When Android asks for permission to change
 * another app's audio file, the system write request is shown and the save
 * runs again after the listener allows it. The cover picture is kept as it is.
 */
@Composable
fun TagEditorSheet(controller: CodaController, track: Track) {
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    var loading by remember(track.id) { mutableStateOf(true) }
    var fields by remember(track.id) { mutableStateOf<TagFields?>(null) }
    var title by remember(track.id) { mutableStateOf("") }
    var artist by remember(track.id) { mutableStateOf("") }
    var album by remember(track.id) { mutableStateOf("") }
    var lyrics by remember(track.id) { mutableStateOf("") }
    var busy by remember(track.id) { mutableStateOf(false) }
    var message by remember(track.id) { mutableStateOf<String?>(null) }
    var messageIsError by remember(track.id) { mutableStateOf(false) }
    var retry by remember(track.id) { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        val read = MetadataWriter.read(context, track)
        fields = read
        if (read != null) {
            title = read.title
            artist = read.artist
            album = read.album
            lyrics = read.lyrics
        }
        loading = false
    }

    // The system write request result: allowed means the save runs again, any
    // other result keeps the file as it is.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            retry = true
        } else {
            message = "The tags were not changed."
            messageIsError = true
        }
    }

    val saveTags: () -> Unit = {
        if (!busy && fields != null) {
            busy = true
            message = null
            messageIsError = false
            scope.launch {
                val result = try {
                    MetadataWriter.save(context, track, title.trim(), artist.trim(), album.trim(), lyrics, CoverChange.Keep)
                } catch (e: Exception) {
                    MetadataWriter.recordSaveFailure(context, track, error = e)
                    SaveResult.Failed("save failed")
                }
                when (result) {
                    SaveResult.Saved -> {
                        message = "Tags saved."
                        messageIsError = false
                        controller.requestLibrary()
                    }

                    SaveResult.NeedsPermission -> {
                        val asked = runCatching {
                            val request = MediaStore.createWriteRequest(context.contentResolver, listOf(Uri.parse(track.uri)))
                            permissionLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        }.isSuccess
                        if (!asked) {
                            message = "The tags could not be saved."
                            messageIsError = true
                        }
                    }

                    is SaveResult.Failed -> {
                        message = "The tags could not be saved."
                        messageIsError = true
                    }
                }
                busy = false
            }
        }
    }

    LaunchedEffect(retry) {
        if (retry) {
            retry = false
            saveTags()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 10.dp),
    ) {
        SheetTitle("Edit tags")
        when {
            loading -> SheetNote("Reading the tags…")
            fields == null -> SheetNote("The tags of this file cannot be edited.")
            else -> {
                CodaInput(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Title",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                )
                CodaInput(
                    value = artist,
                    onValueChange = { artist = it },
                    placeholder = "Artist",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                )
                CodaInput(
                    value = album,
                    onValueChange = { album = it },
                    placeholder = "Album",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                )
                CodaInput(
                    value = lyrics,
                    onValueChange = { lyrics = it },
                    placeholder = "Lyrics",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                )
                Box(Modifier.height(8.dp))
                val note = message
                if (note != null) {
                    CodaText(
                        note,
                        style = CodaType.Secondary,
                        color = if (messageIsError) colors.accent else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                    )
                }
                PlayPill(
                    text = if (busy) "Saving…" else "Save",
                    onClick = { saveTags() },
                    icon = null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                )
            }
        }
    }
}
