@file:OptIn(ExperimentalLayoutApi::class)

package dev.moh23rd.glassplayer.ui

import android.app.Activity
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.CoverChange
import dev.moh23rd.glassplayer.library.MAX_COVER_BYTES
import dev.moh23rd.glassplayer.library.MetadataField
import dev.moh23rd.glassplayer.library.MetadataSuggestion
import dev.moh23rd.glassplayer.library.MetadataWriter
import dev.moh23rd.glassplayer.library.metadataSuggestions
import dev.moh23rd.glassplayer.library.sniffImageMime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The metadata editor: a plain Material dialog that edits one song's title,
 * artist, album, lyrics and cover.
 *
 * - The fields start with the tags read from the file.
 * - Cleanup suggestions offer extra spaces removed and all-capitals text
 *   turned into title case, each with Apply and with Apply all.
 * - Cover: show the file's art, add or replace it with an image file (JPEG,
 *   PNG or WebP up to 10 MB), remove it, undo the change, and export the
 *   original cover to `Download/GlassPlayer`.
 * - Save writes through [MetadataWriter]: backup copy, write, read back and
 *   check, restore on failure. When Android wants the listener to allow the
 *   change, the system write request is shown and the save runs again after
 *   it is allowed.
 */
@Composable
fun MetadataEditorDialog(
    track: Track,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {},
) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    var loading by remember(track.id) { mutableStateOf(true) }
    var supported by remember(track.id) { mutableStateOf(true) }
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var lyrics by remember(track.id) { mutableStateOf("") }
    var originalCover by remember(track.id) { mutableStateOf(false) }
    var cover by remember(track.id) { mutableStateOf<CoverChange>(CoverChange.Keep) }
    var saving by remember(track.id) { mutableStateOf(false) }
    var saveTick by remember(track.id) { mutableIntStateOf(0) }

    LaunchedEffect(track.id) {
        loading = true
        val fields = MetadataWriter.read(context, track)
        if (fields == null) {
            supported = false
        } else {
            supported = true
            title = fields.title
            artist = fields.artist
            album = fields.album
            lyrics = fields.lyrics
            originalCover = fields.hasCover
        }
        cover = CoverChange.Keep
        loading = false
    }

    val suggestions = remember(title, artist, album) { metadataSuggestions(title, artist, album) }

    fun applySuggestion(suggestion: MetadataSuggestion) {
        when (suggestion.field) {
            MetadataField.Title -> title = suggestion.suggested
            MetadataField.Artist -> artist = suggestion.suggested
            MetadataField.Album -> album = suggestion.suggested
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            input.readNBytes(MAX_COVER_BYTES + 1)
                        }
                        if (bytes == null || bytes.size > MAX_COVER_BYTES) return@runCatching null
                        val mime = sniffImageMime(bytes) ?: return@runCatching null
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        CoverChange.Replace(
                            bytes = bytes,
                            mime = mime,
                            width = options.outWidth.coerceAtLeast(0),
                            height = options.outHeight.coerceAtLeast(0),
                        )
                    }.getOrNull()
                }
                if (picked == null) {
                    notify("Choose a JPEG, PNG or WebP image up to 10 MB")
                } else {
                    cover = picked
                }
            }
        }
    }

    val writeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            // Android allowed the change: try the save again.
            saveTick++
        } else {
            notify("Write permission was not given")
        }
    }

    LaunchedEffect(saveTick) {
        if (saveTick == 0) return@LaunchedEffect
        saving = true
        when (val result = MetadataWriter.save(context, track, title, artist, album, lyrics, cover)) {
            MetadataWriter.SaveResult.Saved -> {
                saving = false
                notify("Tags saved")
                onSaved()
                onDismiss()
            }
            MetadataWriter.SaveResult.NeedsPermission -> {
                saving = false
                val pending = runCatching {
                    MediaStore.createWriteRequest(context.contentResolver, listOf(Uri.parse(track.uri)))
                }.getOrNull()
                if (pending == null) {
                    notify("Could not ask Android to allow the change")
                } else {
                    runCatching {
                        writeLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    }.onFailure { notify("Could not ask Android to allow the change") }
                }
            }
            is MetadataWriter.SaveResult.Failed -> {
                saving = false
                notify(result.message)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit tags") },
        text = {
            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                !supported -> Text(
                    text = "Glass Player can edit the tags of MP3, FLAC and M4A files. " +
                        "The tags of this file type cannot be edited.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(track = track, modifier = Modifier.size(64.dp), corner = 16.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (val change = cover) {
                                    CoverChange.Keep -> if (originalCover) "Cover: from the file" else "Cover: none"
                                    CoverChange.Remove -> "Cover: will be removed"
                                    is CoverChange.Replace -> "Cover: new picture (${change.width} × ${change.height})"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { coverPicker.launch(arrayOf("image/*")) },
                                    enabled = !saving,
                                ) {
                                    Text(if (originalCover || cover is CoverChange.Replace) "Replace cover" else "Add cover")
                                }
                                if (originalCover && cover == CoverChange.Keep) {
                                    TextButton(onClick = { cover = CoverChange.Remove }, enabled = !saving) {
                                        Text("Remove cover")
                                    }
                                }
                                if (cover != CoverChange.Keep) {
                                    TextButton(onClick = { cover = CoverChange.Keep }, enabled = !saving) {
                                        Text("Undo")
                                    }
                                }
                            }
                        }
                    }
                    if (originalCover) {
                        OutlinedButton(
                            enabled = !saving,
                            onClick = {
                                scope.launch {
                                    val name = MetadataWriter.exportCover(context, track)
                                    if (name != null) {
                                        notify("Cover saved to Download/GlassPlayer/$name")
                                    } else {
                                        notify("The cover could not be exported")
                                    }
                                }
                            },
                        ) {
                            Text("Export original cover")
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text("Album") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lyrics,
                        onValueChange = { lyrics = it },
                        label = { Text("Lyrics") },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (suggestions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Cleanup suggestions",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        enabled = !saving,
                                        onClick = { suggestions.forEach(::applySuggestion) },
                                    ) {
                                        Text("Apply all")
                                    }
                                }
                                suggestions.forEach { suggestion ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${suggestion.label}: \"${suggestion.suggested}\"",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = suggestion.reason,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            enabled = !saving,
                                            onClick = { applySuggestion(suggestion) },
                                        ) {
                                            Text("Apply")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "Save keeps a backup copy of the original file in the app's files " +
                            "(metadata_backups), writes the tags, reads the file back to check them and " +
                            "restores the original if the check fails.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (!loading && supported) {
                TextButton(
                    enabled = !saving,
                    onClick = { saveTick++ },
                ) {
                    Text(if (saving) "Saving…" else "Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Close") }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
