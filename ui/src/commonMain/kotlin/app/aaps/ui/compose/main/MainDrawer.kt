package app.aaps.ui.compose.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.IconButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.ui.compose.LocalAppIcon
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.core.ui.compose.navigation.description
import app.aaps.core.ui.compose.navigation.icon
import app.aaps.core.ui.compose.navigation.label
import app.aaps.core.ui.compose.stringResourceOrNull

@Composable
fun MainDrawer(
    /**
     * The drawer's state. With it the sheet closes the drawer on Back. Without it nothing took Back while
     * the drawer was open, and Back left the app.
     */
    drawerState: DrawerState,
    versionName: String,
    onNavigate: (NavigationRequest) -> Unit,
    isTreatmentsEnabled: Boolean,
    /** False on iOS, where the app may not close itself. See `MainViewModel.showExit`. */
    showExit: Boolean,
    modifier: Modifier = Modifier
) {
    val style = LocalSakharokGlass.current
    val glass = glassMenus()
    if (glass) {
        val scope = rememberCoroutineScope()
        ModalDrawerSheet(
            drawerState = drawerState, modifier = modifier.width(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 420.dp else 360.dp),
            drawerContainerColor = menuBase()
        ) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x2210B7AB), Color.Transparent))).verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f) {
                        OwlMark(Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Сахарок", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("AAPS $versionName · LinX TEST", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { scope.launch { drawerState.close() } }) {
                        Icon(Icons.Default.Close, "Закрыть меню")
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinxCheckButton()
                SectionTitle("Дневник")
                MenuGroup(Modifier.padding(horizontal = 16.dp)) {
                    GlassDestination(ElementType.TREATMENTS, Color(0xFF2878DF), onNavigate, isTreatmentsEnabled)
                    MenuRule()
                    GlassDestination(ElementType.HISTORY_BROWSER, Color(0xFF008C95), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.STATISTICS, Color(0xFF8351CA), onNavigate)
                }
                SectionTitle("Приложение")
                Spacer(Modifier.height(6.dp))
                MenuGroup(Modifier.padding(horizontal = 16.dp)) {
                    GlassDestination(ElementType.PROFILE_HELPER, Color(0xFFDE780C), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.MAINTENANCE, Color(0xFF2277CE), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.SETUP_WIZARD, Color(0xFF5C68BB), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.CONFIGURATION, Color(0xFF54687F), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.ABOUT, Color(0xFF535CCB), onNavigate)
                }
                SectionTitle("Оформление")
                StyleSelector(true) { style?.value = false }
                if (showExit) {
                    Spacer(Modifier.height(18.dp))
                    MenuLine(stringResourceOrNull(ElementType.EXIT.label()).orEmpty(),
                        ElementType.EXIT.icon(), Color(0xFFE95260), Modifier.padding(horizontal = 16.dp),
                        opensPage = false) { onNavigate(NavigationRequest.Element(ElementType.EXIT)) }
                }
            }
        }
        return
    }
    ModalDrawerSheet(
        drawerState = drawerState,
        modifier = modifier.width(320.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            LocalAppIcon.current(Modifier.size(40.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "AAPS $versionName",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            LinxCheckButton()
            if (style != null) StyleSelector(false) { style.value = true }
            DrawerMenuItem(ElementType.TREATMENTS, enabled = isTreatmentsEnabled) { onNavigate(NavigationRequest.Element(ElementType.TREATMENTS)) }
            DrawerMenuItem(ElementType.HISTORY_BROWSER) { onNavigate(NavigationRequest.Element(ElementType.HISTORY_BROWSER)) }
            DrawerMenuItem(ElementType.STATISTICS) { onNavigate(NavigationRequest.Element(ElementType.STATISTICS)) }
            DrawerMenuItem(ElementType.PROFILE_HELPER) { onNavigate(NavigationRequest.Element(ElementType.PROFILE_HELPER)) }
            DrawerMenuItem(ElementType.MAINTENANCE) { onNavigate(NavigationRequest.Element(ElementType.MAINTENANCE)) }
            DrawerMenuItem(ElementType.SETUP_WIZARD) { onNavigate(NavigationRequest.Element(ElementType.SETUP_WIZARD)) }
            DrawerMenuItem(ElementType.CONFIGURATION) { onNavigate(NavigationRequest.Element(ElementType.CONFIGURATION)) }
        }

        // Bottom section with About and Exit
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(8.dp))

        DrawerMenuItem(ElementType.ABOUT) { onNavigate(NavigationRequest.Element(ElementType.ABOUT)) }
        if (showExit) DrawerMenuItem(ElementType.EXIT) { onNavigate(NavigationRequest.Element(ElementType.EXIT)) }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/** DrawerMenuItem that derives icon, label, and description from [ElementType]. */
@Composable
private fun DrawerMenuItem(
    elementType: ElementType,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val desc = elementType.description()
    DrawerMenuItem(
        icon = elementType.icon(),
        label = (stringResourceOrNull(elementType.label()) ?: ""),
        description = stringResourceOrNull(desc),
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
private fun DrawerMenuItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    description: String? = null,
    enabled: Boolean = true,
) {
    val iconPainter = icon?.let { rememberVectorPainter(it) }
        ?: error("DrawerMenuItem requires an icon")
    val tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val textColor = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (description != null) 8.dp else 12.dp)
    ) {
        Icon(
            painter = iconPainter,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = textColor
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = tint
                )
            }
        }
    }
}
@Composable
private fun SectionTitle(label: String) {
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
private fun GlassDestination(type: ElementType, tint: Color, navigate: (NavigationRequest) -> Unit, enabled: Boolean = true) {
    MenuLine(stringResourceOrNull(type.label()).orEmpty(), type.icon(), tint, enabled = enabled) {
        navigate(NavigationRequest.Element(type))
    }
}

@Composable
private fun StyleSelector(glass: Boolean, onChangeStyle: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(3.dp).selectableGroup()
    ) {
        val stacked = SakharokLayout.stackedStyle(maxWidth.value, androidx.compose.ui.platform.LocalDensity.current.fontScale)
        val choice: @Composable (Boolean, Modifier) -> Unit = { option, size ->
            val selected = glass == option
            val colors = MaterialTheme.colorScheme
            Text(
                if (option) "Стекло" else "Классика",
                modifier = size.heightIn(min = 48.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (selected) Color(0x4425DACC) else Color.Transparent)
                    .selectable(selected, role = Role.RadioButton, onClick = { if (!selected) onChangeStyle() })
                    .padding(vertical = 12.dp),
                textAlign = TextAlign.Center,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant
            )
        }
        if (stacked) {
            Column {
                choice(true, Modifier.fillMaxWidth())
                choice(false, Modifier.fillMaxWidth())
            }
        } else {
            Row {
                choice(true, Modifier.weight(1f))
                choice(false, Modifier.weight(1f))
            }
        }
    }
}
