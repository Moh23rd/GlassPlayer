package app.phonokeep.player.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import app.phonokeep.player.R
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.settings.LikedStore
import com.google.common.collect.ImmutableList

/**
 * The custom MediaSession commands behind the two extra notification buttons:
 * Like (hearts or unhearts the playing song) and Repeat (cycles Off, All, One).
 * PlaybackService advertises them and handles them, so the notification works
 * without opening the app.
 */
object NotificationCommands {
    private const val PREFIX = "app.phonokeep.player.action.NOTIFY_"

    const val ACTION_TOGGLE_LIKE = PREFIX + "TOGGLE_LIKE"
    const val ACTION_CYCLE_REPEAT = PREFIX + "CYCLE_REPEAT"

    val toggleLike = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
    val cycleRepeat = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)

    val all: List<SessionCommand> = listOf(toggleLike, cycleRepeat)

    fun isNotificationCommand(command: SessionCommand): Boolean =
        all.any { it.customAction == command.customAction }
}

/**
 * Notification provider for Phonokeep: the app's own small icon instead of the
 * generic Media3 one, and the standard transport buttons followed by Like and
 * Repeat. The two extra buttons come from the session's media button
 * preferences, so their icons follow the liked state and the repeat mode.
 */
@OptIn(UnstableApi::class)
class PhonokeepNotificationProvider(context: Context) : DefaultMediaNotificationProvider(context) {
    init {
        setSmallIcon(R.drawable.ic_notification)
    }

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPlayButtonIfSuppressed: Boolean,
    ): ImmutableList<CommandButton> {
        // Standard buttons first: previous, play/pause, next. Then the custom
        // Like and Repeat buttons. Passing an empty list to super keeps the
        // standard three in their usual slots, so the compact view still shows
        // previous, play/pause and next.
        val standard = super.getMediaButtons(session, playerCommands, ImmutableList.of(), showPlayButtonIfSuppressed)
        return ImmutableList.builder<CommandButton>()
            .addAll(standard)
            .addAll(mediaButtonPreferences)
            .build()
    }
}

/**
 * The Like and Repeat buttons for the notification, with the icon and name for
 * the current [trackId] and [repeat] mode. [context] is the service context, so
 * the names follow the app's language.
 */
@OptIn(UnstableApi::class)
fun notificationButtons(context: Context, trackId: Long?, repeat: RepeatMode): List<CommandButton> {
    val liked = trackId != null && LikedStore.isLiked(trackId)
    val like = CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
        .setSessionCommand(NotificationCommands.toggleLike)
        .setDisplayName(context.getString(if (liked) R.string.ui_0122 else R.string.ui_0013))
        .build()
    // Three different repeat glyphs, so the notification shows the mode at a
    // glance: Off is the plain repeat mark, All adds a dot under the loop and
    // One puts a 1 in the middle. The built-in Media3 repeat icons do not tell
    // Off and All apart (Off is the same glyph at 30% opacity, which reads as a
    // disabled button instead of a repeat mode).
    val repeatIcon = when (repeat) {
        RepeatMode.Off -> R.drawable.ic_repeat_off
        RepeatMode.All -> R.drawable.ic_repeat_all
        RepeatMode.One -> R.drawable.ic_repeat_one
    }
    val repeatButton = CommandButton.Builder(CommandButton.ICON_REPEAT_ALL)
        .setIconResId(repeatIcon)
        .setSessionCommand(NotificationCommands.cycleRepeat)
        .setDisplayName(context.getString(if (repeat == RepeatMode.One) R.string.ui_0283 else R.string.ui_0272))
        .build()
    return listOf(like, repeatButton)
}
