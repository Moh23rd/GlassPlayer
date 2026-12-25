package app.nacre.player.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nacre.player.settings.ProfileStore
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The profile photo as a bitmap, read off the main thread and reloaded when the saved photo changes. */
@Composable
private fun rememberProfilePhoto(): ImageBitmap? {
    val photo = ProfileStore.photoState
    var bitmap by remember(photo) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photo) {
        bitmap = if (photo.path.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(photo.path)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    return bitmap
}

/** The listener's circle avatar: the chosen photo, or the first letter of the name on a tonal disc. */
@Composable
fun ProfileAvatar(
    size: Dp,
    ring: Boolean = false,
) {
    val bitmap = rememberProfilePhoto()
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(scheme.primaryContainer)
            .then(
                if (ring) Modifier.border(2.dp, scheme.outlineVariant.copy(alpha = 0.45f), CircleShape) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val fontSize = with(LocalDensity.current) { (size * 0.40f).toSp() }
            Text(
                text = ProfileStore.initial(),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.1f,
                    fontWeight = FontWeight.Bold,
                ),
                color = scheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * The profile avatar in a glass circle, where the settings icon sat in the tab
 * headers. It uses the navigation bar's glass tint and appearance, so the
 * header control and the floating bar read as one family. Tapping it opens
 * Settings.
 */
@Composable
fun GlassScope.ProfileAvatarButton(onClick: () -> Unit) {
    val colours = rememberShellNavColours()
    val size = 56.dp
    Box(
        modifier = Modifier
            .size(size)
            .glass(
                cornerRadius = size / 2,
                tint = colours.tint,
                appearance = ShellNavGlassAppearance,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Profile and settings" },
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatar(size = size - 10.dp)
    }
}
