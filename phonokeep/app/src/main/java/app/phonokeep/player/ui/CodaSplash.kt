package app.phonokeep.player.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.phonokeep.player.R

/**
 * Launch screen: the app icon on the window background, the same white tile
 * with the black note as the launcher icon. It stays up while the playback
 * service connects, then fades into the app.
 */
@Composable
fun CodaSplash() {
    Box(
        modifier = Modifier.fillMaxSize().background(colorResource(R.color.window_background)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_icon),
            contentDescription = null,
            modifier = Modifier.size(192.dp),
        )
    }
}
