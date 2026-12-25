package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.info.APP_CHANGELOG
import app.nacre.player.info.APP_LICENCES
import app.nacre.player.info.ChangelogVersion
import app.nacre.player.info.DeviceCapabilitiesCollector
import app.nacre.player.info.ExperimentalStore
import app.nacre.player.info.LicenceKind
import app.nacre.player.info.PerfMetric
import app.nacre.player.info.PerformanceRecorder
import app.nacre.player.info.formatBugReport
import app.nacre.player.info.formatBytes
import app.nacre.player.info.formatSampleRate
import app.nacre.player.info.releaseFor
import app.nacre.player.library.LibraryCache
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.isSplitLayout
import app.nacre.player.ux.resolveNavLayout
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** The full-screen info panels that open from Settings → About. */
enum class InfoPanel { Licences, Changelog, Capabilities, Recorder, ReportBug }

/**
 * The full-screen info panels: open-source licences, changelog, device
 * capabilities, the performance recorder and the bug report. Each is plain
 * Material content with the same fixed glass top bar as Settings (back button
 * only); no glass on the scrolling content, no dialogs and no network.
 */
@Composable
fun InfoPanelScreen(panel: InfoPanel, onBack: () -> Unit) {
    val context = LocalContext.current
    when (panel) {
        InfoPanel.Licences -> PanelScaffold(title = stringResource(R.string.info_licences), onBack = onBack) {
            item { LicencesContent() }
        }

        InfoPanel.Changelog -> PanelScaffold(title = stringResource(R.string.info_changelog), onBack = onBack) {
            items(APP_CHANGELOG, key = { it.version }) { release ->
                ChangelogCard(release)
            }
        }

        InfoPanel.Capabilities -> PanelScaffold(title = stringResource(R.string.info_capabilities), onBack = onBack) {
            item { CapabilitiesContent(context) }
        }

        InfoPanel.Recorder -> PanelScaffold(
            title = stringResource(R.string.experimental_recorder_title),
            onBack = onBack,
        ) {
            item { RecorderContent() }
        }

        InfoPanel.ReportBug -> PanelScaffold(title = "Report a bug", onBack = onBack) {
            item { ReportBugContent() }
        }
    }
}

@Composable
private fun PanelScaffold(
    title: String,
    onBack: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    BackHandler(onBack = onBack)
    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
            }

            NacreTopBar(
                title = title,
                onBack = onBack,
                backDescription = stringResource(R.string.common_back),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp),
            )
        }
    }
}

/** The translated changelog bullet array for a release version. */
fun changelogArrayResource(version: String): Int =
    if (version == "1.0") R.array.changelog_1_0 else R.array.changelog_1_1

@Composable
private fun LicencesContent() {
    ContentCard(title = stringResource(R.string.info_licences)) {
        Text(
            text = stringResource(R.string.licences_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        APP_LICENCES.forEach { entry ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = entry.copyright,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        when (entry.licence) {
                            LicenceKind.Mit -> R.string.licences_mit
                            LicenceKind.Apache -> R.string.licences_apache
                            LicenceKind.Isc -> R.string.licences_isc
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.licences_full_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChangelogCard(release: ChangelogVersion) {
    val highlights = stringArrayResource(changelogArrayResource(release.version))
    ContentCard(
        title = stringResource(R.string.changelog_version_heading, release.version, release.date),
    ) {
        highlights.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CapabilitiesContent(context: Context) {
    val caps = remember { DeviceCapabilitiesCollector.collect(context) }
    val yes = stringResource(R.string.cap_yes)
    val no = stringResource(R.string.cap_no)
    ContentCard(title = stringResource(R.string.info_capabilities)) {
        Text(
            text = stringResource(R.string.capabilities_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CapRow(stringResource(R.string.cap_device), caps.device)
        CapRow(stringResource(R.string.cap_android), caps.android)
        val outputs = if (caps.audioOutputs.isEmpty()) {
            "—"
        } else {
            pluralStringResource(R.plurals.plural_audio_outputs, caps.audioOutputs.size, caps.audioOutputs.size) +
                ": " + caps.audioOutputs.joinToString(", ")
        }
        CapRow(stringResource(R.string.cap_audio_outputs), outputs)
        CapRow(stringResource(R.string.cap_output_sample_rate), formatSampleRate(caps.outputSampleRateHz))
        CapRow(
            stringResource(R.string.cap_frames_per_buffer),
            if (caps.framesPerBuffer > 0) caps.framesPerBuffer.toString() else "—",
        )
        CapRow(stringResource(R.string.cap_low_latency), if (caps.lowLatencySupported) yes else no)
        CapRow(stringResource(R.string.cap_haptics), if (caps.rhythmHapticsAvailable) yes else no)
        CapRow(stringResource(R.string.cap_equalizer), if (caps.equalizerAvailable) yes else no)
        CapRow(
            stringResource(R.string.cap_formats),
            if (caps.audioFormats.isEmpty()) "—" else caps.audioFormats.joinToString(", "),
        )
        CapRow(stringResource(R.string.cap_decoders), caps.audioDecoderCount.toString())
        CapRow(
            stringResource(R.string.cap_battery),
            stringResource(
                if (caps.batteryUnrestricted) {
                    R.string.cap_battery_unrestricted
                } else {
                    R.string.cap_battery_limited
                },
            ),
        )
        CapRow(
            stringResource(R.string.cap_memory),
            if (caps.totalMemoryBytes > 0L) formatBytes(caps.totalMemoryBytes) else "—",
        )
        CapRow(
            stringResource(R.string.cap_storage),
            if (caps.totalStorageBytes > 0L) {
                stringResource(
                    R.string.cap_storage_value,
                    formatBytes(caps.availableStorageBytes),
                    formatBytes(caps.totalStorageBytes),
                )
            } else {
                "—"
            },
        )
    }
}

@Composable
private fun CapRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RecorderContent() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick += 1
        }
    }
    val snapshot = remember(tick) { PerformanceRecorder.snapshot() }
    val active = ExperimentalStore.settings.performanceRecorder
    ContentCard(title = stringResource(R.string.experimental_recorder_title)) {
        Text(
            text = stringResource(if (active) R.string.recorder_active else R.string.recorder_inactive),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.recorder_timings),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (snapshot.timings.isEmpty()) {
            Text(
                text = stringResource(R.string.recorder_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            snapshot.timings.forEach { (key, stat) ->
                val metric = PerfMetric.entries.firstOrNull { it.key == key }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (metric != null) perfMetricLabel(metric) else key,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.plural_runs, stat.count, stat.count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.recorder_avg) + ": " +
                            PerformanceRecorder.formatMs(stat.avgMs) + " ms · " +
                            stringResource(R.string.recorder_max) + ": " +
                            PerformanceRecorder.formatMs(stat.maxMs) + " ms · " +
                            stringResource(R.string.recorder_last) + ": " +
                            PerformanceRecorder.formatMs(stat.lastMs) + " ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (snapshot.counters.isNotEmpty()) {
            Text(
                text = stringResource(R.string.recorder_counters),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            snapshot.counters.forEach { (key, value) ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = perfCounterLabel(key),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    PerformanceRecorder.reset()
                    copied = false
                    tick += 1
                },
            ) {
                Text(stringResource(R.string.recorder_reset))
            }
            OutlinedButton(
                onClick = {
                    val report = PerformanceRecorder.formatReport(PerformanceRecorder.snapshot())
                    val manager = context.getSystemService(ClipboardManager::class.java)
                    manager?.setPrimaryClip(ClipData.newPlainText("Nacre performance report", report))
                    copied = true
                },
            ) {
                Text(stringResource(R.string.recorder_copy))
            }
        }
        if (copied) {
            Text(
                text = stringResource(R.string.recorder_copied),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun perfCounterLabel(key: String): String = when (key) {
    app.nacre.player.info.PerfCounter.ArtworkLoaded -> stringResource(R.string.perf_artwork_load)
    app.nacre.player.info.PerfCounter.PaletteComputed -> stringResource(R.string.perf_palette_load)
    app.nacre.player.info.PerfCounter.LibraryLoads -> stringResource(R.string.perf_library_load)
    "palette_cache_hit" -> "Cover palette cache hits"
    else -> key
}

@Composable
private fun perfMetricLabel(metric: PerfMetric): String = stringResource(
    when (metric) {
        PerfMetric.AppStart -> R.string.perf_app_start
        PerfMetric.LibraryLoad -> R.string.perf_library_load
        PerfMetric.ArtworkLoad -> R.string.perf_artwork_load
        PerfMetric.PaletteLoad -> R.string.perf_palette_load
    },
)

/**
 * The Report a bug panel: a short description, optional steps and the local
 * device details that go into the report. Nothing leaves the phone unless the
 * user copies the report or shares it with another app. No network.
 */
@Composable
private fun ReportBugContent() {
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    var description by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val caps = remember { DeviceCapabilitiesCollector.collect(context) }
    val versionName = remember { OnboardingStore.versionName(context) }
    val versionCode = remember { OnboardingStore.versionCode(context) }
    val widthDp = with(density) { windowInfo.containerSize.width.toDp().value }
    val heightDp = with(density) { windowInfo.containerSize.height.toDp().value }
    val screen = if (widthDp > 0f && heightDp > 0f) {
        "${widthDp.roundToInt()} × ${heightDp.roundToInt()} dp"
    } else {
        "Unknown"
    }
    val fontScale = ((density.fontScale * 100).roundToInt() / 100f).toString()
    val layout = resolveNavLayout(UxSettingsStore.settings.navLayout, widthDp)
    val theme = if (ThemeSettings.dark) "Dark" else "Light"
    val songs = LibraryCache.tracks.size
    val details = listOf(
        "App" to "$versionName ($versionCode)",
        "Device" to caps.device.ifBlank { "Unknown" },
        "Android" to caps.android.ifBlank { "Unknown" },
        "Theme" to "$theme (${ThemeSettings.mode.label})",
        "Layout" to layout.label + if (isSplitLayout(widthDp)) ", split view" else "",
        "Screen" to "$screen, font scale $fontScale",
        "Library" to if (songs == 1) "1 song" else "$songs songs",
    )
    val report = formatBugReport(description = description, steps = steps, details = details)
    ContentCard(title = "Bug report") {
        Text(
            text = "Describe the problem and the steps that lead to it. The report is put together on your phone, and nothing is sent until you copy or share it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = description,
            onValueChange = {
                description = it
                status = ""
            },
            label = { Text("What happened?") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 6,
        )
        OutlinedTextField(
            value = steps,
            onValueChange = {
                steps = it
                status = ""
            },
            label = { Text("Steps to reproduce (optional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 5,
        )
        Text(
            text = "Included details",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        details.forEach { (name, value) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.6f),
                )
            }
        }
        Text(
            text = "The report holds your text and these details only. It has no song names, file paths or account data. Nacre has no internet access.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(
            onClick = {
                val manager = context.getSystemService(ClipboardManager::class.java)
                manager?.setPrimaryClip(ClipData.newPlainText("Nacre bug report", report))
                status = "Report copied to the clipboard."
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = description.isNotBlank(),
        ) {
            Text("Copy report")
        }
        OutlinedButton(
            onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Nacre bug report")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                val started = runCatching {
                    context.startActivity(Intent.createChooser(send, "Share bug report"))
                }.isSuccess
                status = if (started) "" else "No app on this phone can share the report."
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = description.isNotBlank(),
        ) {
            Text("Share report")
        }
        if (status.isNotEmpty()) {
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * The About card content in Settings → About: app name, version, tagline,
 * credits and licence note, plus buttons for What's New, the changelog, the
 * open-source licences, device capabilities and the setup wizard. Plain
 * Material; no glass.
 */
@Composable
fun AboutSection(
    onOpenWhatsNew: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenLicences: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val context = LocalContext.current
    val versionName = remember { OnboardingStore.versionName(context) }
    val versionCode = remember { OnboardingStore.versionCode(context) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.about_version, versionName, versionCode),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_built_by),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_licence),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AboutButton(stringResource(R.string.info_whats_new), onOpenWhatsNew)
            AboutButton(stringResource(R.string.info_changelog), onOpenChangelog)
            AboutButton(stringResource(R.string.info_licences), onOpenLicences)
            AboutButton(stringResource(R.string.info_capabilities), onOpenCapabilities)
            Text(
                text = stringResource(R.string.about_setup_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AboutButton(stringResource(R.string.about_open_setup), onOpenSetup)
        }
    }
}

@Composable
private fun AboutButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text)
    }
}

/**
 * The What's New dialog shown after an upgrade: the highlights of the
 * installed version, with Done to close and Full changelog. Plain Material
 * dialog; no glass.
 */
@Composable
fun WhatsNewDialog(
    versionName: String,
    onDismiss: () -> Unit,
    onOpenChangelog: () -> Unit,
) {
    val release = remember(versionName) { releaseFor(versionName) }
    val highlights = stringArrayResource(changelogArrayResource(release.version))
    NacreAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.whats_new_title, release.version)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.changelog_version_heading, release.version, release.date),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                highlights.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenChangelog) {
                Text(stringResource(R.string.whats_new_full))
            }
        },
    )
}
