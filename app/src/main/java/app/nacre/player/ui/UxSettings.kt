@file:OptIn(ExperimentalLayoutApi::class)

package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.nacre.player.ux.DEFAULT_NOW_PLAYING_ACTIONS
import app.nacre.player.ux.InterfaceScale
import app.nacre.player.ux.MiniPlayerProgressStyle
import app.nacre.player.ux.NavBarCorner
import app.nacre.player.ux.NavLayout
import app.nacre.player.ux.NowPlayingAction
import app.nacre.player.ux.PlayPauseShape
import app.nacre.player.ux.SeekBarStyle
import app.nacre.player.ux.SongTapAction
import app.nacre.player.ux.UxSettings
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.moveNowPlayingAction
import app.nacre.player.ux.sanitizeActionOrder

/**
 * Cards in Settings → Appearance added in Segment 15: Now Playing look (seek
 * bar, play/pause shape and spin, album carousel), Now Playing buttons
 * (order and visibility), Mini-player progress, Gestures and Layout
 * (navigation layout, navigation-bar corners with live preview, compact mode,
 * interface scale, smooth corners, scrollbar and system font).
 */

@Composable
private fun UxCardColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
private fun UxLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UxBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UxToggle(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> UxChips(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
            )
        }
    }
}

// --- Appearance → Now Playing look -------------------------------------------------

@Composable
fun NowPlayingLookSection() {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    fun update(transform: (UxSettings) -> UxSettings) {
        UxSettingsStore.set(context, transform(settings))
    }
    UxCardColumn {
        UxLabel("Seek bar")
        UxChips(SeekBarStyle.entries, settings.seekBarStyle, { it.label }) { option ->
            update { it.copy(seekBarStyle = option) }
        }
        UxBody(
            when (settings.seekBarStyle) {
                SeekBarStyle.Wavy -> "A wavy line that moves while the song plays."
                SeekBarStyle.Waveform -> "Loudness bars read from the local file. A stable pattern shows until the read is done."
                SeekBarStyle.Flat -> "A plain, thin line."
            },
        )
        UxLabel("Play/pause shape")
        UxChips(PlayPauseShape.entries, settings.playPauseShape, { it.label }) { option ->
            update { it.copy(playPauseShape = option) }
        }
        UxBody("The shape behind the glass play/pause button.")
        UxToggle(
            title = "Spin while playing",
            body = "Slowly turn the play/pause shape while a song plays.",
            checked = settings.playPauseSpin,
            onChange = { on -> update { it.copy(playPauseSpin = on) } },
        )
        UxToggle(
            title = "Album carousel",
            body = "Swipe the cover art left or right to move between albums. Tap another album's art to play it.",
            checked = settings.albumCarousel,
            onChange = { on -> update { it.copy(albumCarousel = on) } },
        )
    }
}

// --- Appearance → Now Playing buttons ----------------------------------------------

@Composable
fun NowPlayingButtonsSection() {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    val order = sanitizeActionOrder(settings.actionOrder)
    fun update(transform: (UxSettings) -> UxSettings) {
        UxSettingsStore.set(context, transform(settings))
    }
    UxCardColumn {
        UxBody("Choose which buttons show under the seek bar and in what order. Use the arrows to move a button.")
        order.forEachIndexed { index, action ->
            val shown = action !in settings.hiddenActions
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (shown) "Shown" else "Hidden",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    enabled = index > 0,
                    onClick = {
                        update { it.copy(actionOrder = moveNowPlayingAction(it.actionOrder, action, up = true)) }
                    },
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${action.label} up")
                }
                IconButton(
                    enabled = index < order.lastIndex,
                    onClick = {
                        update { it.copy(actionOrder = moveNowPlayingAction(it.actionOrder, action, up = false)) }
                    },
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${action.label} down")
                }
                Switch(
                    checked = shown,
                    onCheckedChange = { on ->
                        update {
                            it.copy(
                                hiddenActions = if (on) it.hiddenActions - action else it.hiddenActions + action,
                            )
                        }
                    },
                )
            }
        }
        OutlinedButton(
            onClick = {
                update { it.copy(actionOrder = DEFAULT_NOW_PLAYING_ACTIONS, hiddenActions = emptySet()) }
            },
        ) {
            Text("Reset buttons")
        }
    }
}

// --- Appearance → Mini-player --------------------------------------------------------

@Composable
fun MiniPlayerSection() {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    UxCardColumn {
        UxLabel("Progress style")
        UxChips(MiniPlayerProgressStyle.entries, settings.miniPlayerProgress, { it.label }) { option ->
            UxSettingsStore.set(context, settings.copy(miniPlayerProgress = option))
        }
        UxBody(
            when (settings.miniPlayerProgress) {
                MiniPlayerProgressStyle.Line -> "A thin straight line along the top of the mini-player."
                MiniPlayerProgressStyle.Wave -> "A wavy line that moves while a song plays."
                MiniPlayerProgressStyle.Segmented -> "Six blocks that fill from left to right."
                MiniPlayerProgressStyle.Dots -> "Twelve dots that fill from left to right."
            },
        )
    }
}

// --- Appearance → Gestures -----------------------------------------------------------

@Composable
fun GesturesSection() {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    fun update(transform: (UxSettings) -> UxSettings) {
        UxSettingsStore.set(context, transform(settings))
    }
    UxCardColumn {
        UxToggle(
            title = "Haptics",
            body = "Short vibrations for swipes, double taps and button actions.",
            checked = settings.haptics,
            onChange = { on -> update { it.copy(haptics = on) } },
        )
        UxLabel("Song tap")
        UxChips(SongTapAction.entries, settings.songTapAction, { it.label }) { option ->
            update { it.copy(songTapAction = option) }
        }
        UxBody(settings.songTapAction.body)
        UxToggle(
            title = "Swipe rows for queue",
            body = "Swipe a song row left to add the song to the queue.",
            checked = settings.swipeRowToQueue,
            onChange = { on -> update { it.copy(swipeRowToQueue = on) } },
        )
        UxToggle(
            title = "Swipe rows for play next",
            body = "Swipe a song row right to play the song next.",
            checked = settings.swipeRowToPlayNext,
            onChange = { on -> update { it.copy(swipeRowToPlayNext = on) } },
        )
        UxToggle(
            title = "Mini-player swipe",
            body = "Swipe the mini-player left for the next song, right for the previous one.",
            checked = settings.swipeMiniPlayer,
            onChange = { on -> update { it.copy(swipeMiniPlayer = on) } },
        )
        UxToggle(
            title = "Tap background to close",
            body = "Tap the empty area around Now Playing to close it.",
            checked = settings.tapBackgroundToClose,
            onChange = { on -> update { it.copy(tapBackgroundToClose = on) } },
        )
        UxToggle(
            title = "Double-tap cover to seek",
            body = "Double-tap the left side of the cover to go back 10 seconds, the right side to go forward 10 seconds.",
            checked = settings.doubleTapSeek,
            onChange = { on -> update { it.copy(doubleTapSeek = on) } },
        )
    }
}

// --- Appearance → Layout ---------------------------------------------------------------

@Composable
fun LayoutSection() {
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    fun update(transform: (UxSettings) -> UxSettings) {
        UxSettingsStore.set(context, transform(settings))
    }
    UxCardColumn {
        UxLabel("Navigation layout")
        UxChips(NavLayout.entries, settings.navLayout, { it.label }) { option ->
            update { it.copy(navLayout = option) }
        }
        UxBody(
            "Auto uses the bottom bar on phones, the navigation rail from 600 dp wide and the sidebar from " +
                "840 dp wide. The sidebar falls back to the bottom bar below 600 dp.",
        )
        UxLabel("Navigation bar corners")
        UxChips(NavBarCorner.entries, settings.navBarCorner, { it.label }) { option ->
            update { it.copy(navBarCorner = option) }
        }
        NavBarCornerPreview(corner = settings.navBarCorner)
        UxBody("Corner radius of the dock behind the bottom tab bar, the navigation rail and the sidebar.")
        UxToggle(
            title = "Compact mode",
            body = "Tighter spacing on Now Playing and the mini-player.",
            checked = settings.compactMode,
            onChange = { on -> update { it.copy(compactMode = on) } },
        )
        UxLabel("Interface scale")
        UxChips(InterfaceScale.entries, settings.interfaceScale, { it.label }) { option ->
            update { it.copy(interfaceScale = option) }
        }
        UxBody("Scales text and controls across the whole app.")
        UxToggle(
            title = "Smooth corners",
            body = "Extra rounding on song rows, cover art and sheets.",
            checked = settings.smoothCorners,
            onChange = { on -> update { it.copy(smoothCorners = on) } },
        )
        UxToggle(
            title = "Scrollbar",
            body = "Show a thin scrollbar on long lists.",
            checked = settings.showScrollbar,
            onChange = { on -> update { it.copy(showScrollbar = on) } },
        )
        UxToggle(
            title = "System font",
            body = "Use the phone's system font. Turn off for the app's tighter type style.",
            checked = settings.systemFont,
            onChange = { on -> update { it.copy(systemFont = on) } },
        )
    }
}
