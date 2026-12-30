package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.Brand
import app.phonokeep.player.R
import app.phonokeep.player.info.releaseFor
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import app.phonokeep.player.update.UpdateManager
import app.phonokeep.player.update.UpdatePhase
import app.phonokeep.player.update.percentLabel

/**
 * The "Software update" sheet: checks for a new version, shows what the new
 * version brings before anything is downloaded, then shows the download
 * progress, the install step and its result. Plain theme colours only, with
 * the same flat rows and headings as the other sheets.
 *
 * With [fromLaunch] the sheet is the update prompt that shows when the app
 * opens and a new version is out: it reuses the launch check's answer, and its
 * quiet action is "Remind me in 24 hours" instead of "Not now".
 */
@Composable
fun SoftwareUpdateSheet(controller: CodaController, fromLaunch: Boolean = false) {
    val context = controller.context
    val colors = CodaTheme.colors
    val phase by UpdateManager.phase.collectAsState()
    val installedName = remember { UpdateManager.installedVersionName(context) }
    // Opening the sheet from Settings asks the server again, unless an update is already in motion.
    // The launch prompt opens right after the launch check, so it reuses that answer.
    LaunchedEffect(Unit) { if (!fromLaunch) UpdateManager.refresh(context) }

    SheetTitle("Software update")
    SheetNote("${Brand.NAME} $installedName is on this phone.")

    when (val state = phase) {
        UpdatePhase.Idle, UpdatePhase.Checking -> {
            CodaText(
                "Checking for updates…",
                style = CodaType.Body,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
            )
        }

        UpdatePhase.UpToDate -> {
            UpdateText("You're up to date", "${Brand.NAME} $installedName is the latest version.")
            UpdateTextAction("Check again", Modifier.padding(start = 12.dp, top = 4.dp)) { UpdateManager.refresh(context, force = true) }
        }

        is UpdatePhase.Available -> {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp)) {
                CodaText(localizedTemplate(R.string.ui_t_version, state.versionName), style = CodaType.SectionTitle, maxLines = 1)
                if (state.date.isNotBlank()) {
                    CodaText(state.date, style = CodaType.Caption, color = colors.textSecondary, modifier = Modifier.padding(top = 1.dp))
                }
            }
            SheetSection("What you get")
            UpdateNotes(state.notes.ifEmpty { listOf("Bug fixes and improvements.") })
            Box(Modifier.height(20.dp))
            PlayPill(
                text = "Update now",
                onClick = { UpdateManager.update(context) },
                icon = CodaIcons.DownloadSimple,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            )
            Box(Modifier.height(12.dp))
            SheetNote("Android may ask you to confirm the install. If it says the app is not trusted, tap Install anyway: updates come straight from the app's official GitHub releases.")
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                if (fromLaunch) {
                    UpdateTextAction("Remind me in 24 hours") {
                        UpdateManager.remindLater(context, state.versionCode, state.versionName)
                        // The reminder notification needs notification access; ask when it is missing.
                        if (!UpdateManager.canPostNotifications(context)) controller.requestNotificationPermission()
                        controller.sheet = null
                    }
                } else {
                    UpdateTextAction("Not now") {
                        UpdateManager.dismiss(context, state.versionCode)
                        controller.sheet = null
                    }
                }
            }
        }

        is UpdatePhase.Downloading -> {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp)) {
                CodaText(localizedTemplate(R.string.ui_t_version, state.versionName), style = CodaType.SectionTitle, maxLines = 1)
                CodaText(
                    "Downloading the update…",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            FlatProgress(state.fraction, Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CodaText(percentLabel(state.fraction), style = CodaType.Body, color = colors.textSecondary, modifier = Modifier.weight(1f))
                UpdateTextAction("Cancel") { UpdateManager.cancelDownload(context) }
            }
        }

        is UpdatePhase.Installing -> {
            UpdateText(localizedTemplate(R.string.ui_t_version, state.versionName), "The update is ready. Android will ask you to confirm the install.", bottom = 18.dp)
        }

        is UpdatePhase.NeedsPermission -> {
            UpdateText(
                "Allow installs",
                "Android must allow ${Brand.NAME} to install updates. Allow it in Settings, then come back here.",
            )
            Box(Modifier.height(18.dp))
            PlayPill(
                text = "Allow installs",
                onClick = { UpdateManager.openInstallPermission(context) },
                icon = CodaIcons.Settings,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                UpdateTextAction("Not now") {
                    UpdateManager.backToOffer()
                    controller.sheet = null
                }
            }
        }

        is UpdatePhase.Failed -> {
            val retryOffer = UpdateManager.hasOffer
            UpdateText("Could not update", state.message)
            Box(Modifier.height(18.dp))
            PlayPill(
                text = if (retryOffer) "Try again" else "Check again",
                onClick = { if (retryOffer) UpdateManager.update(context) else UpdateManager.refresh(context, force = true) },
                icon = null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                UpdateTextAction("Not now") { controller.sheet = null }
            }
        }

        is UpdatePhase.Installed -> {
            UpdateText(
                "Update finished",
                "${Brand.NAME} ${state.versionName} is installed. If the app does not restart by itself, open it again.",
            )
            Box(Modifier.height(18.dp))
            PlayPill(
                text = "Done",
                onClick = { controller.sheet = null },
                icon = null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            )
        }
    }
}

/**
 * The "What's new" sheet shown once after the app updates: the bundled
 * changelog of the version that is now installed.
 */
@Composable
fun WhatsNewSheet(controller: CodaController, version: String) {
    val entry = remember(version) { releaseFor(version) }
    SheetTitle("What's new")
    SheetNote("${Brand.NAME} ${entry.version} · ${entry.date}")
    Box(Modifier.height(8.dp))
    UpdateNotes(entry.highlights)
    Box(Modifier.height(22.dp))
    PlayPill(
        text = "Continue",
        onClick = { controller.sheet = null },
        icon = null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
    )
}

/** Heading and one calm line under it, the usual start of a state in the update sheet. */
@Composable
private fun UpdateText(title: String, note: String, bottom: androidx.compose.ui.unit.Dp = 0.dp) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        CodaText(title, style = CodaType.CardTitle)
        CodaText(note, style = CodaType.Secondary, color = CodaTheme.colors.textSecondary)
    }
}

/** The changelog lines: one plain bullet row each, like the changelog in Settings. */
@Composable
private fun UpdateNotes(notes: List<String>) {
    val colors = CodaTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        notes.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CodaText("•", style = CodaType.Body, color = colors.textSecondary)
                CodaText(line, style = CodaType.Body, color = colors.text, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** A quiet text button in the accent colour: "Not now", "Check again", "Cancel". */
@Composable
private fun UpdateTextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CodaText(
        text,
        modifier = modifier.clip(RoundedCornerShape(50)).tap(onClick).padding(horizontal = 10.dp, vertical = 12.dp),
        style = CodaType.Button.sized(15f),
        color = CodaTheme.colors.accent,
        maxLines = 1,
        textAlign = TextAlign.Center,
    )
}

/** Flat determinate download bar: a quiet track and an accent fill. */
@Composable
private fun FlatProgress(fraction: Float, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val value = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.surfaceStrong)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) },
    ) {
        if (value > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(value).clip(RoundedCornerShape(50)).background(colors.accent))
        }
    }
}
