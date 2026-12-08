package app.radioreplay.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon

/**
 * Drawn icons instead of text symbols (♥ ▶ ❚❚ ⌕ ✓ →): the TV's fonts don't contain those
 * characters, so they showed up as boxes.
 */
enum class MoujaIcon { PLAY, PAUSE, SEARCH, HEART, HEART_OUTLINE, CHECK, ARROW }

private val PauseVector: ImageVector by lazy {
    ImageVector.Builder("pause", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(6f, 19f); close()
            moveTo(14f, 5f); lineTo(18f, 5f); lineTo(18f, 19f); lineTo(14f, 19f); close()
        }
    }.build()
}

private fun MoujaIcon.vector(): ImageVector = when (this) {
    MoujaIcon.PLAY -> Icons.Filled.PlayArrow
    MoujaIcon.PAUSE -> PauseVector
    MoujaIcon.SEARCH -> Icons.Filled.Search
    MoujaIcon.HEART -> Icons.Filled.Favorite
    MoujaIcon.HEART_OUTLINE -> Icons.Filled.FavoriteBorder
    MoujaIcon.CHECK -> Icons.Filled.Check
    @Suppress("DEPRECATION") MoujaIcon.ARROW -> Icons.Filled.ArrowForward
}

/** An icon that takes the surrounding content colour unless [tint] is given. */
@Composable
fun Glyph(icon: MoujaIcon, size: Dp = 18.dp, tint: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    if (tint == Color.Unspecified) {
        Icon(icon.vector(), contentDescription = null, modifier = modifier.size(size))
    } else {
        Icon(icon.vector(), contentDescription = null, modifier = modifier.size(size), tint = tint)
    }
}
