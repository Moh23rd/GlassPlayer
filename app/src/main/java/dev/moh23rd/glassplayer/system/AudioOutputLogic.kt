package dev.moh23rd.glassplayer.system

/**
 * The local audio routing rules behind the output picker: what kind each
 * audio output is, what it is called, and which output the app treats as the
 * active one.
 *
 * The type numbers come from `android.media.AudioDeviceInfo` and are copied
 * here so this file stays plain Kotlin and runs in JVM unit tests.
 */

/** Kind of a local audio output, for icons and plain names in the picker. */
enum class AudioOutputKind { PhoneSpeaker, Wired, Usb, Bluetooth, HearingAid, Other }

/** One connected audio output, as the picker sees it. */
data class OutputDevice(
    val id: Int,
    val type: Int,
    val name: String,
    val address: String,
    val kind: AudioOutputKind,
)

/** AudioDeviceInfo type numbers used for media output. */
object AudioOutputTypes {
    const val BUILTIN_EARPIECE = 1
    const val BUILTIN_SPEAKER = 2
    const val WIRED_HEADSET = 3
    const val WIRED_HEADPHONES = 4
    const val LINE_ANALOG = 5
    const val LINE_DIGITAL = 6
    const val BLUETOOTH_SCO = 7
    const val BLUETOOTH_A2DP = 8
    const val HDMI = 9
    const val HDMI_ARC = 10
    const val USB_DEVICE = 11
    const val USB_ACCESSORY = 12
    const val DOCK = 13
    const val AUX_LINE = 19
    const val USB_HEADSET = 22
    const val HEARING_AID = 23
    const val BLE_HEADSET = 26
    const val BLE_SPEAKER = 27
    const val HDMI_EARC = 29
    const val DOCK_ANALOG = 31
}

/** Device types the output picker lists. */
val MEDIA_OUTPUT_TYPES: Set<Int> = setOf(
    AudioOutputTypes.BUILTIN_SPEAKER,
    AudioOutputTypes.BUILTIN_EARPIECE,
    AudioOutputTypes.WIRED_HEADSET,
    AudioOutputTypes.WIRED_HEADPHONES,
    AudioOutputTypes.LINE_ANALOG,
    AudioOutputTypes.LINE_DIGITAL,
    AudioOutputTypes.AUX_LINE,
    AudioOutputTypes.USB_HEADSET,
    AudioOutputTypes.USB_DEVICE,
    AudioOutputTypes.USB_ACCESSORY,
    AudioOutputTypes.DOCK,
    AudioOutputTypes.DOCK_ANALOG,
    AudioOutputTypes.BLUETOOTH_A2DP,
    AudioOutputTypes.BLE_HEADSET,
    AudioOutputTypes.BLE_SPEAKER,
    AudioOutputTypes.HEARING_AID,
    AudioOutputTypes.HDMI,
    AudioOutputTypes.HDMI_ARC,
    AudioOutputTypes.HDMI_EARC,
)

/** True when an output of [type] can play music and belongs in the picker. */
fun isMediaOutputType(type: Int): Boolean = type in MEDIA_OUTPUT_TYPES

/** The picker kind of an output type. Unknown types count as [AudioOutputKind.Other]. */
fun audioOutputKind(type: Int): AudioOutputKind = when (type) {
    AudioOutputTypes.BUILTIN_SPEAKER, AudioOutputTypes.BUILTIN_EARPIECE -> AudioOutputKind.PhoneSpeaker
    AudioOutputTypes.WIRED_HEADSET, AudioOutputTypes.WIRED_HEADPHONES,
    AudioOutputTypes.LINE_ANALOG, AudioOutputTypes.AUX_LINE -> AudioOutputKind.Wired
    AudioOutputTypes.USB_HEADSET, AudioOutputTypes.USB_DEVICE, AudioOutputTypes.USB_ACCESSORY,
    AudioOutputTypes.DOCK, AudioOutputTypes.DOCK_ANALOG, AudioOutputTypes.LINE_DIGITAL -> AudioOutputKind.Usb
    AudioOutputTypes.BLUETOOTH_A2DP, AudioOutputTypes.BLUETOOTH_SCO,
    AudioOutputTypes.BLE_HEADSET, AudioOutputTypes.BLE_SPEAKER -> AudioOutputKind.Bluetooth
    AudioOutputTypes.HEARING_AID -> AudioOutputKind.HearingAid
    else -> AudioOutputKind.Other
}

/** Plain name of an output kind, used for icons, subtitles and fallback names. */
fun outputKindLabel(kind: AudioOutputKind): String = when (kind) {
    AudioOutputKind.PhoneSpeaker -> "This phone"
    AudioOutputKind.Wired -> "Wired headphones"
    AudioOutputKind.Usb -> "USB audio"
    AudioOutputKind.Bluetooth -> "Bluetooth"
    AudioOutputKind.HearingAid -> "Hearing aid"
    AudioOutputKind.Other -> "Audio device"
}

/** The name shown for an output: "This phone" for the phone speaker, else its product name. */
fun outputDisplayName(device: OutputDevice): String =
    if (device.kind == AudioOutputKind.PhoneSpeaker) {
        "This phone"
    } else {
        device.name.trim().ifEmpty { outputKindLabel(device.kind) }
    }

/** How strongly Android's own routing prefers an output kind. Higher wins. */
fun outputPriority(kind: AudioOutputKind): Int = when (kind) {
    AudioOutputKind.Bluetooth, AudioOutputKind.HearingAid -> 4
    AudioOutputKind.Usb -> 3
    AudioOutputKind.Wired -> 2
    AudioOutputKind.Other -> 1
    AudioOutputKind.PhoneSpeaker -> 0
}

/**
 * A key for the physical endpoint behind an output. Bluetooth devices can
 * show up once per profile (for example A2DP and LE audio) with the same
 * address, so those count as one output.
 */
fun outputEndpointKey(device: OutputDevice): String {
    val address = device.address.trim()
    return if (address.isNotEmpty()) {
        "${device.kind.name}:$address"
    } else {
        "${device.type}:${device.name.trim().lowercase()}"
    }
}

/** Drops duplicate outputs that lead to the same endpoint, keeping the first of each. */
fun distinctOutputs(devices: List<OutputDevice>): List<OutputDevice> =
    devices.distinctBy(::outputEndpointKey)

/** True when both outputs lead to the same endpoint. */
fun sameOutputEndpoint(a: OutputDevice, b: OutputDevice): Boolean =
    outputEndpointKey(a) == outputEndpointKey(b)

/**
 * The output the app treats as active: the user's preferred output when it is
 * still connected, else the phone's own route, else the connected kind Android
 * usually favours (Bluetooth, USB, wired, then the phone speaker).
 */
fun chooseActiveOutput(
    devices: List<OutputDevice>,
    preferredId: Int?,
    systemRoute: OutputDevice?,
): OutputDevice? {
    val outputs = distinctOutputs(devices)
    if (outputs.isEmpty()) return null
    if (preferredId != null) {
        outputs.firstOrNull { it.id == preferredId }?.let { return it }
    }
    if (systemRoute != null) {
        outputs.firstOrNull { sameOutputEndpoint(it, systemRoute) }?.let { return it }
    }
    return outputs.maxByOrNull { outputPriority(it.kind) }
}

/**
 * The preferred output id after the user picks [chosen], or null to follow the
 * phone's routing again. Picking the output the phone already routes to
 * clears the preference, so the app keeps following the phone (for example
 * when headphones connect later).
 */
fun preferredOutputAfterChoice(chosen: OutputDevice?, systemRoute: OutputDevice?): Int? = when {
    chosen == null -> null
    systemRoute != null && sameOutputEndpoint(chosen, systemRoute) -> null
    else -> chosen.id
}
