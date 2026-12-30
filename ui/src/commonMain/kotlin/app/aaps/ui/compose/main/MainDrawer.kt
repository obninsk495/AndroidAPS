package app.aaps.ui.compose.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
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
import app.aaps.core.ui.compose.LocalConfig
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.core.ui.compose.navigation.description
import app.aaps.core.ui.compose.navigation.icon
import app.aaps.core.ui.compose.navigation.label
import app.aaps.core.ui.compose.stringResourceOrNull

val LocalSakharokDiagnostics = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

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
    modifier: Modifier = Modifier,
    client: Boolean = false,
    glass: Boolean = false,
    onChangeStyle: () -> Unit = {},
    shortcuts: @Composable () -> Unit = {}
) {
    if (client && glass && glassMenus()) {
        val scope = rememberCoroutineScope()
        ModalDrawerSheet(
            drawerState = drawerState, modifier = modifier.width(360.dp),
            drawerContainerColor = menuBase()
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    LocalAppIcon.current(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Сахарок", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("AAPS $versionName", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { scope.launch { drawerState.close() } }) {
                        Icon(Icons.Default.Close, "Закрыть меню")
                    }
                }
                SectionTitle("Дневник и отчёты")
                MenuGroup(Modifier.padding(horizontal = 16.dp)) {
                    GlassDestination(ElementType.TREATMENTS, Color(0xFF2878DF), onNavigate, isTreatmentsEnabled)
                    MenuRule()
                    GlassDestination(ElementType.HISTORY_BROWSER, Color(0xFF008C95), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.STATISTICS, Color(0xFF8351CA), onNavigate)
                }
                SectionTitle("Приложение")
                shortcuts()
                Spacer(Modifier.height(6.dp))
                MenuGroup(Modifier.padding(horizontal = 16.dp)) {
                    GlassDestination(ElementType.PROFILE_HELPER, Color(0xFFDE780C), onNavigate)
                    LocalSakharokDiagnostics.current?.let { show ->
                        MenuRule()
                        MenuLine("Диагностика фоновой работы", Icons.Default.Refresh, Color(0xFF008B70), onClick = show)
                    }
                    MenuRule()
                    GlassDestination(ElementType.MAINTENANCE, Color(0xFF2277CE), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.SETUP_WIZARD, Color(0xFF5C68BB), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.CONFIGURATION, Color(0xFF54687F), onNavigate)
                    MenuRule()
                    GlassDestination(ElementType.ABOUT, Color(0xFF535CCB), onNavigate)
                    if (showExit) {
                        MenuRule()
                        GlassDestination(ElementType.EXIT, Color(0xFF963A43), onNavigate)
                    }
                }
                SectionTitle("Оформление")
                StyleSelector(glass, onChangeStyle)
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
            if (client) Column {
                Text("Сахарок", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("AAPS $versionName", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(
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

            if (client) {
                SectionTitle("Оформление")
                StyleSelector(glass, onChangeStyle)
                shortcuts()
                SectionTitle("Дневник и отчёты")
            }
            DrawerMenuItem(ElementType.TREATMENTS, enabled = isTreatmentsEnabled) { onNavigate(NavigationRequest.Element(ElementType.TREATMENTS)) }
            DrawerMenuItem(ElementType.HISTORY_BROWSER) { onNavigate(NavigationRequest.Element(ElementType.HISTORY_BROWSER)) }
            DrawerMenuItem(ElementType.STATISTICS) { onNavigate(NavigationRequest.Element(ElementType.STATISTICS)) }
            DrawerMenuItem(ElementType.PROFILE_HELPER) { onNavigate(NavigationRequest.Element(ElementType.PROFILE_HELPER)) }
            if (client) {
                SectionTitle("Приложение")
                LocalSakharokDiagnostics.current?.let { show ->
                    androidx.compose.material3.TextButton(
                        onClick = show,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Диагностика фоновой работы") }
                }
            }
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
    val client = LocalConfig.current.AAPSCLIENT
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
            .then(if (client) Modifier.heightIn(min = 48.dp) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (description != null) 8.dp else 12.dp)
    ) {
        Icon(
            painter = iconPainter,
            contentDescription = null,
            tint = tint,
            modifier = if (client) Modifier.size(32.dp)
                .background(tint.copy(alpha = 0.09f), RoundedCornerShape(10.dp)).padding(5.dp)
            else Modifier.size(24.dp)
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
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(3.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (option in listOf(true, false)) {
            val selected = glass == option
            val colors = MaterialTheme.colorScheme
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (selected) colors.surface else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(selected, role = Role.RadioButton, onClick = {
                        if (!selected) onChangeStyle()
                    }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (option) "Стекло" else "Классика",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) colors.primary else colors.onSurfaceVariant
                )
            }
        }
    }
}
