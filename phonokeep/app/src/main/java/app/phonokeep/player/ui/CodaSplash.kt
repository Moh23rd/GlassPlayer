package app.phonokeep.player.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.phonokeep.player.R

/**
 * Launch screen: the app icon on the window background, the same picture the
 * system splash shows, so the hand-over from the system splash has no jump.
 * It stays up while the playback service connects, then fades into the app.
 */
@Composable
fun CodaSplash() {
    Box(
        modifier = Modifier.fillMaxSize().background(colorResource(R.color.window_background)),
        contentAlignment = Alignment.Center,
    ) {
        // The app icon as the launcher masks it: a white circle with the black
        // Coda double note, at the size the system splash draws it.
        Box(
            modifier = Modifier.size(192.dp).clip(CircleShape).background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_notification),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.Black),
                modifier = Modifier.size(160.dp),
            )
        }
    }
}
