package app.phonokeep.player.ux

import app.phonokeep.player.data.Track
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Segment 15 media logic: audio file info labels and the quality chip.
 */

/** What the phone reports about one local audio file. Zero means "not reported". */
data class AudioFileInfo(
    val mime: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channels: Int = 0,
    val fileName: String = "",
    val sizeBytes: Long = 0L,
)

/** A short codec name for a MIME type. */
fun codecLabel(mime: String?): String {
    val type = mime?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        type.isEmpty() -> "Audio"
        type == "audio/mpeg" || type == "audio/mp3" -> "MP3"
        type == "audio/flac" -> "FLAC"
        type == "audio/opus" -> "Opus"
        type == "audio/vorbis" || type.contains("vorbis") -> "Vorbis"
        type == "audio/alac" -> "ALAC"
        type == "audio/raw" || type == "audio/pcm" -> "PCM"
        type == "audio/mp4a-latm" || type == "audio/aac" || type == "audio/aac-adts" -> "AAC"
        type.startsWith("audio/mp4") || type.startsWith("audio/x-m4a") || type.startsWith("audio/m4a") -> "AAC"
        type == "audio/x-ms-wma" || type == "audio/wma" -> "WMA"
        type == "audio/3gpp" || type == "audio/3gpp2" -> "AMR"
        type == "audio/amr" || type == "audio/amr-wb" -> "AMR"
        type.startsWith("audio/") -> type.removePrefix("audio/").uppercase(Locale.ROOT)
        else -> "Audio"
    }
}

/** A bit depth such as "16-bit", or empty when the phone did not report it. */
fun bitDepthLabel(bits: Int): String = if (bits > 0) "$bits-bit" else ""

/** A bitrate such as "320 kbps", or empty when unknown. */
fun bitrateLabel(kbps: Int): String = if (kbps > 0) "$kbps kbps" else ""

/** A sample rate such as "44.1 kHz" or "48 kHz", or empty when unknown. */
fun sampleRateLabel(hz: Int): String {
    if (hz <= 0) return ""
    val khz = hz / 1000.0
    val rounded = khz.roundToInt()
    return if (abs(khz - rounded) < 0.05) "$rounded kHz" else String.format(Locale.US, "%.1f kHz", khz)
}

/** A channel count as a word where possible, or empty when unknown. */
fun channelsLabel(count: Int): String = when (count) {
    0 -> ""
    1 -> "Mono"
    2 -> "Stereo"
    6 -> "5.1 surround"
    8 -> "7.1 surround"
    else -> "$count channels"
}

/** A file size such as "4.2 MB", or empty when unknown. */
fun fileSizeLabel(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / kb)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}

/**
 * The short text on the quality chip: codec plus bit depth (lossless) or
 * bitrate (lossy). Empty when the phone reports nothing useful.
 */
fun qualityLabel(info: AudioFileInfo?): String {
    if (info == null) return ""
    val codec = codecLabel(info.mime)
    val lossless = codec == "FLAC" || codec == "ALAC" || codec == "PCM"
    val detail = when {
        lossless && info.bitDepth > 0 -> bitDepthLabel(info.bitDepth)
        info.bitrateKbps > 0 -> bitrateLabel(info.bitrateKbps)
        !lossless && info.bitDepth > 0 -> bitDepthLabel(info.bitDepth)
        else -> ""
    }
    val parts = listOfNotNull(
        codec.takeIf { it != "Audio" },
        detail.takeIf { it.isNotEmpty() },
    )
    if (parts.isEmpty()) {
        return sampleRateLabel(info.sampleRateHz)
    }
    return parts.joinToString(" · ")
}

/** The full file path shown in the file info sheet. */
fun filePathLabel(track: Track, info: AudioFileInfo?): String {
    val folder = track.folder.trim().trim('/')
    val name = info?.fileName?.trim().orEmpty().ifEmpty {
        track.title.trim().ifEmpty { "Unknown file" }
    }
    return if (folder.isEmpty()) name else "$folder/$name"
}

/** Rows for the file info sheet: label to value. Every row has a value. */
fun fileInfoRows(track: Track, info: AudioFileInfo?): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    fun add(label: String, value: String) {
        if (value.isNotBlank()) rows += label to value
    }
    if (info != null) {
        add("Codec", codecLabel(info.mime).let { codec ->
            if (info.mime.isNotBlank() && codec != "Audio") "$codec (${info.mime})" else codec
        })
        add("Bitrate", bitrateLabel(info.bitrateKbps).ifEmpty { "Not reported" })
        add("Sample rate", sampleRateLabel(info.sampleRateHz).ifEmpty { "Not reported" })
        add("Bit depth", bitDepthLabel(info.bitDepth).ifEmpty { "Not reported" })
        add("Channels", channelsLabel(info.channels).ifEmpty { "Not reported" })
        add("File size", fileSizeLabel(info.sizeBytes.ifElseZero(track.sizeBytes)).ifEmpty { "Not reported" })
    } else {
        add("Codec", "Not reported")
        add("Bitrate", "Not reported")
        add("Sample rate", "Not reported")
        add("Bit depth", "Not reported")
        add("Channels", "Not reported")
        add("File size", fileSizeLabel(track.sizeBytes).ifEmpty { "Not reported" })
    }
    add("Path", filePathLabel(track, info))
    add("Title", track.title.trim())
    add("Artist", track.artist.trim())
    add("Album", track.album.trim())
    return rows
}

private fun Long.ifElseZero(other: Long): Long = if (this > 0L) this else other
