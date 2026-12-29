package app.aaps.ui.compose.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

// Provided above the navigator so the management sheet and overview share appearance.
val LocalSakharokGlass = staticCompositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun glassMenus() = LocalSakharokGlass.current?.value == true

@Composable
internal fun menuBase(): Color =
    if (!glassMenus()) MaterialTheme.colorScheme.surface
    else if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF0B2034)
    else Color(0xFFE6F4FA)

@Composable
internal fun MenuGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(Color(0x241DB9C5), ink.copy(alpha = 0.055f))))
        .border(1.dp, ink.copy(alpha = 0.14f), shape), content = content)
}

@Composable
internal fun MenuLine(
    label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier,
    enabled: Boolean = true, note: String? = null, opensPage: Boolean = true,
    onClick: () -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = if (tint == Color.Unspecified || tint.alpha == 0f) Color(0xFF437CC6) else tint
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else 0.48f).padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (accent.luminance() > 0.42f) Color(0xFF082034) else Color.White,
            modifier = Modifier.size(32.dp).background(accent, RoundedCornerShape(9.dp)).padding(6.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = ink, style = MaterialTheme.typography.bodyLarge)
            if (!note.isNullOrBlank()) Text(note, color = ink.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
        }
        if (opensPage) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            modifier = Modifier.size(18.dp), tint = ink.copy(alpha = 0.65f))
    }
}

@Composable
internal fun MenuRule() {
    HorizontalDivider(Modifier.padding(start = 54.dp, end = 12.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
}
