package app.aaps.ui.compose.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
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
    else if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF071929)
    else Color(0xFFE6F4FA)

@Composable
internal fun MenuGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(Color(0x201DB9C5), ink.copy(alpha = 0.055f))))
        .border(1.dp, ink.copy(alpha = 0.09f), shape), content = content)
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
        Icon(icon, null, tint = androidx.compose.ui.graphics.lerp(accent, ink, 0.34f),
            modifier = Modifier.size(32.dp).background(accent.copy(alpha = 0.21f), RoundedCornerShape(9.dp)).padding(6.dp))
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

@Composable
internal fun OwlMark(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val drop = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * .5f, 0f)
            cubicTo(w * .42f, h * .22f, w * .07f, h * .4f, w * .07f, h * .62f)
            cubicTo(w * .07f, h * 1.12f, w * .93f, h * 1.12f, w * .93f, h * .62f)
            cubicTo(w * .93f, h * .4f, w * .58f, h * .22f, w * .5f, 0f)
            close()
        }
        drawPath(drop, Brush.linearGradient(listOf(Color(0xFFFFF1A2), Color(0xFFF5A212))))
        val navy = Color(0xFF071929)
        for (side in listOf(-1f, 1f)) {
            val eye = androidx.compose.ui.geometry.Offset(w * (.5f + side * .15f), h * .61f)
            drawCircle(navy, w * .165f, eye)
            drawCircle(Color(0xFFFFCE51), w * .091f, eye)
            drawCircle(navy, w * .054f, eye)
            drawLine(navy, androidx.compose.ui.geometry.Offset(w * .5f, h * .60f),
                androidx.compose.ui.geometry.Offset(w * (.5f + side * .31f), h * .43f), w * .072f)
        }
        drawPath(androidx.compose.ui.graphics.Path().apply {
            moveTo(w * .40f, h * .70f)
            lineTo(w * .60f, h * .70f)
            lineTo(w * .5f, h * .85f)
            close()
        }, navy)
    }
}

val LocalLinxCheck = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun LinxCheckButton() {
    val open = LocalLinxCheck.current ?: return
    MenuGroup(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        MenuLine("LinX · Монитор", Icons.Default.Search, Color(0xFF11B3A7),
            note = "Тестовый приём Bluetooth", onClick = open)
    }
}
