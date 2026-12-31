package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.phonokeep.player.R
import app.phonokeep.player.library.allSelected
import app.phonokeep.player.library.batchLikeValue
import app.phonokeep.player.library.foldersToHide
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

/** A quiet text button in the accent colour, used by the selection top bar. */
@Composable
private fun SelectionTextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CodaText(
        text,
        modifier = modifier.clip(RoundedCornerShape(50)).tap(onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        style = CodaType.Button.sized(15f),
        color = CodaTheme.colors.accent,
        maxLines = 1,
        textAlign = TextAlign.Center,
    )
}

/** "Select" button in the top row of a song list. Puts the page into selection mode. */
@Composable
fun SelectButton(controller: CodaController, show: Boolean = true, modifier: Modifier = Modifier) {
    if (!show) return
    SelectionTextAction("Select", modifier, onClick = { controller.startSelection() })
}

/**
 * Top row while songs are picked: Cancel on the left, the count in the middle and
 * Select all / Deselect all on the right. [visibleIds] are the songs the page shows now.
 */
@Composable
fun SelectionTopRow(controller: CodaController, visibleIds: List<Long>, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val allPicked = allSelected(controller.selectedIds, visibleIds)
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionTextAction("Cancel") { controller.stopSelection() }
        CodaText(
            text = localizedTemplate(R.string.ui_t_selected, controller.selectedIds.size.toString()),
            style = CodaType.TrackTitle,
            color = colors.text,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        SelectionTextAction(if (allPicked) "Deselect all" else "Select all") {
            controller.setSelection(if (allPicked) emptyList() else visibleIds)
        }
    }
}

/** Round check on the left of a song row in selection mode. */
@Composable
fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Transparent)
            .border(1.5.dp, if (selected) colors.accent else colors.textTertiary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) CodaIcon(CodaIcons.Check, Color.White, size = 15.dp)
    }
}

/**
 * Bottom bar shown while songs are picked: add them to the queue or a playlist,
 * like or unlike them, or hide the folders they live in. The tab bar and the mini
 * player step aside so the four actions have the room.
 */
@Composable
fun SelectionActionBar(controller: CodaController, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val picked = controller.pickedTracks()
    val any = picked.isNotEmpty()
    val allLiked = any && !batchLikeValue(picked, controller.liked)
    val canHide = any && foldersToHide(picked).isNotEmpty()
    Column(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().cutoutSidePadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(colors.surface)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionAction(CodaIcons.AddToQueue, "Add to queue", Modifier.weight(1f), enabled = any) { controller.addSelectionToQueue() }
            SelectionAction(CodaIcons.Plus, "Add to playlist", Modifier.weight(1f), enabled = any) { controller.addSelectionToPlaylist() }
            SelectionAction(
                icon = if (allLiked) CodaIcons.HeartOff else CodaIcons.Heart,
                label = if (allLiked) "Unlike" else "Add to Liked Songs",
                modifier = Modifier.weight(1f),
                enabled = any,
            ) { controller.likeSelection() }
            SelectionAction(CodaIcons.Folder, "Hide folder", Modifier.weight(1f), enabled = canHide) { controller.hideSelectionFolders() }
        }
    }
}

/** One action of the selection bar: its icon over a short caption that may wrap to two lines. */
@Composable
private fun SelectionAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = CodaTheme.colors
    val tint = if (enabled) colors.text else colors.textTertiary
    val shape = RoundedCornerShape(18.dp)
    val base = modifier.clip(shape)
    Column(
        modifier = (if (enabled) base.tap(onClick) else base).padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CodaIcon(icon, tint, size = 22.dp)
        CodaText(
            label,
            style = CodaType.Caption.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
    }
}
