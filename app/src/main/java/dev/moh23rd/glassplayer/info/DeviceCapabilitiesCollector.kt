package dev.moh23rd.glassplayer.info

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaCodecList
import android.os.Build
import android.os.StatFs
import dev.moh23rd.glassplayer.playback.EqualizerSession
import dev.moh23rd.glassplayer.system.AudioOutputKind
import dev.moh23rd.glassplayer.system.RhythmHapticsSession
import dev.moh23rd.glassplayer.system.audioOutputKind
import dev.moh23rd.glassplayer.system.isIgnoringBatteryOptimizations
import dev.moh23rd.glassplayer.system.isMediaOutputType
import dev.moh23rd.glassplayer.system.outputKindLabel

/**
 * Reads the local device capabilities for the Device capabilities panel:
 * Android version, connected audio outputs, output sample rate and buffer,
 * audio decoders, equaliser and haptics support, battery optimisation, memory
 * and storage. Everything comes from the phone; no network is used.
 */
object DeviceCapabilitiesCollector {
    fun collect(context: Context): DeviceCapabilities {
        val app = context.applicationContext
        val audio = app.getSystemService(AudioManager::class.java)

        val outputs = runCatching {
            audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.filter { isMediaOutputType(it.type) }
                ?.map { info ->
                    val kind = audioOutputKind(info.type)
                    if (kind == AudioOutputKind.PhoneSpeaker) {
                        "This phone"
                    } else {
                        info.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: outputKindLabel(kind)
                    }
                }
                ?.distinct()
                ?: emptyList()
        }.getOrDefault(emptyList())

        val decoderMimes = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { info -> !info.isEncoder }
                .flatMap { info -> info.supportedTypes.toList() }
                .filter { it.startsWith("audio/") }
                .toSet()
        }.getOrDefault(emptySet())
        val decoderCount = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .count { info -> !info.isEncoder && info.supportedTypes.any { it.startsWith("audio/") } }
        }.getOrDefault(0)

        val totalMemory = runCatching {
            val manager = app.getSystemService(ActivityManager::class.java)
            val info = ActivityManager.MemoryInfo()
            manager?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)

        val storage = runCatching {
            val stat = StatFs(app.filesDir.path)
            stat.availableBytes to stat.totalBytes
        }.getOrDefault(0L to 0L)

        val device = listOf(Build.MANUFACTURER.trim(), Build.MODEL.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { "Android device" }

        val features = app.packageManager
        return DeviceCapabilities(
            device = device,
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            audioOutputs = outputs,
            outputSampleRateHz = audio?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0,
            framesPerBuffer = audio?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0,
            lowLatencySupported = features.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY),
            proAudioSupported = features.hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO),
            rhythmHapticsAvailable = RhythmHapticsSession.state.value.available,
            equalizerAvailable = EqualizerSession.state.value.available,
            audioFormats = commonAudioFormats(decoderMimes),
            audioDecoderCount = decoderCount,
            batteryUnrestricted = isIgnoringBatteryOptimizations(app),
            totalMemoryBytes = totalMemory,
            availableStorageBytes = storage.first,
            totalStorageBytes = storage.second,
        )
    }
}
