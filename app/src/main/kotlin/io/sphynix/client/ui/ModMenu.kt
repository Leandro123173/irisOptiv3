package io.sphynix.client.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.irioptic.app.R
import io.sphynix.client.theme.IriColors
import io.sphynix.client.theme.IriOpticTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Menú de IriOptic dentro del juego (estilo panel de juegos: granate + coral). */
@Composable
fun ModMenu(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(MenuSection.Shaders) }
    var state by remember { mutableStateOf(ShaderBridge.state()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showFps by remember { mutableStateOf(MenuPrefs.showFps(context)) }
    var showHud by remember { mutableStateOf(MenuPrefs.showHud(context)) }
    var vsyncOff by remember { mutableStateOf(MenuPrefs.vsyncOff(context)) }
    var zoomButton by remember { mutableStateOf(MenuPrefs.zoomButton(context)) }
    val stats = rememberSystemStats()
    val packIcon = remember { loadPackIcon(context) }

    LaunchedEffect(Unit) {
        while (true) {
            state = ShaderBridge.state()
            delay(1000)
        }
    }
    LaunchedEffect(vsyncOff) { ShaderBridge.setVsyncOff(vsyncOff) }

    // Envía una orden al motor y avisa si el estado no cambió (formato de órdenes sin verificar)
    fun act(what: String, block: () -> Unit) {
        val before = state
        scope.launch {
            block()
            delay(400)
            val after = ShaderBridge.state()
            state = after
            notice = if (after == before) "Sin cambios: el motor no reconoció «$what»." else null
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        IriOpticTheme(darkTheme = true) {
            Box(
                Modifier.fillMaxWidth(0.97f).fillMaxHeight(0.94f)
                    .clip(RoundedCornerShape(28.dp)).background(IriColors.Outer).padding(10.dp)
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SideRail(section, { section = it }, onDismiss)

                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Header(query, { query = it }, stats.fps)
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when (section) {
                                MenuSection.Shaders -> ShadersContent(
                                    state, query, notice, packIcon,
                                    onToggleEnabled = { act("activar shaders") { ShaderActions.toggle("enabled") } },
                                    onSelect = { id -> act("pack-select") { ShaderActions.selectPack(id) } },
                                    onRescan = { act("rescan") { ShaderActions.rescan() } },
                                    onToggle = { name -> act("toggle $name") { ShaderActions.toggle(name) } },
                                    onValue = { k, v -> act("$k=$v") { ShaderActions.setValue(k, v) } },
                                    onReset = { act("reset_options") { ShaderActions.resetOptions() } }
                                )
                                MenuSection.Performance -> PerformanceContent(
                                    stats, state, showFps, showHud, vsyncOff,
                                    onFps = { showFps = it; MenuPrefs.setShowFps(context, it) },
                                    onHud = { showHud = it; MenuPrefs.setShowHud(context, it) },
                                    onVsync = { vsyncOff = it; MenuPrefs.setVsyncOff(context, it) }
                                )
                                MenuSection.Display -> DisplayContent(zoomButton) {
                                    zoomButton = it
                                    MenuPrefs.setZoomButton(context, it)
                                    FloatingOverlayInput.zoomButtonShown = it
                                }
                                MenuSection.About -> AboutContent()
                            }
                        }
                    }

                    // Columna derecha: accesos rápidos + rendimiento en vivo
                    Column(
                        Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniToggle("Shaders activados", state.enabled) { act("activar shaders") { ShaderActions.toggle("enabled") } }
                        MiniToggle("Contador de FPS", showFps) { showFps = it; MenuPrefs.setShowFps(context, it) }
                        MiniToggle("HUD CPU / GPU", showHud) { showHud = it; MenuPrefs.setShowHud(context, it) }
                        PerformancePanel(stats)
                    }

                    if (state.profiles.isNotEmpty()) {
                        ProfileRail(state) { id -> act("profile $id") { ShaderActions.applyProfile(id) } }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ estructura

@Composable
private fun SideRail(section: MenuSection, onSelect: (MenuSection) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.width(56.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(IriColors.Panel).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(painterResource(R.drawable.irioptic_logo), null, Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.height(4.dp))
        MenuSection.entries.forEach { s ->
            val sel = s == section
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) IriColors.Card else Color.Transparent).clickable { onSelect(s) },
                contentAlignment = Alignment.Center
            ) { Icon(s.icon, s.title, tint = if (sel) IriColors.Coral else IriColors.Muted) }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, IriColors.Coral, RoundedCornerShape(14.dp)).clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Close, "Cerrar", tint = IriColors.Coral) }
    }
}

@Composable
private fun Header(query: String, onQuery: (String) -> Unit, fps: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text("Buenas, jugador", color = IriColors.Muted, fontSize = 11.sp)
            Text("IriOptic", color = IriColors.Cream, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        BasicTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            textStyle = TextStyle(color = IriColors.Cream, fontSize = 13.sp),
            cursorBrush = SolidColor(IriColors.Coral),
            modifier = Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(IriColors.Panel).padding(horizontal = 12.dp),
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = IriColors.Muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Buscar shader", color = IriColors.Muted, fontSize = 13.sp)
                        inner()
                    }
                }
            }
        )
        Pill("$fps FPS")
    }
}

// ------------------------------------------------------------------- shaders

@Composable
private fun ShadersContent(
    state: ShaderState, query: String, notice: String?, icon: ImageBitmap?,
    onToggleEnabled: () -> Unit, onSelect: (String) -> Unit, onRescan: () -> Unit,
    onToggle: (String) -> Unit, onValue: (String, String) -> Unit, onReset: () -> Unit
) {
    HeroCard(state, icon, onToggleEnabled)

    SectionTitle("Shaders instalados (${state.packs.size})", "Reescanear", onRescan)
    val packs = state.packs.filter { query.isBlank() || it.second.contains(query, ignoreCase = true) }
    if (packs.isEmpty()) {
        Text(
            if (state.packs.isEmpty()) "No hay shaders. Copia packs a la carpeta de shaderpacks y pulsa Reescanear."
            else "Ningún shader coincide con la búsqueda.",
            color = IriColors.Muted, fontSize = 12.sp
        )
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(packs) { (id, label) -> ShaderCard(id, label, id == state.selected) { onSelect(id) } }
        }
    }

    SectionTitle("Ajustes de shader", "Restablecer", onReset)
    val toggles = listOf(
        Triple("Sombras", "shadows", state.shadows),
        Triple("Sombra del jugador", "playerShadow", state.playerShadow),
        Triple("Sombras suaves", "smoothShadows", state.smoothShadows),
        Triple("Balanceo (swaying)", "swaying", state.swaying)
    )
    toggles.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (title, key, on) -> Tile(Modifier.weight(1f)) { SwitchRow(title, on) { onToggle(key) } } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    ChipRow("Escala de render", listOf("auto", "0.5", "0.75", "1.0"), state.renderScale) { onValue("renderScale", it) }
    ChipRow("Resolución de sombras", listOf("1024", "2048", "4096"), state.perf("shadowMapSize", "")) { onValue("shadowMapSize", it) }
    ChipRow("Límite de FPS", listOf("30", "45", "60", "90"), state.perf("fpsCap", "")) { onValue("fpsCap", it) }
    val dyn = state.perf("dynamicResolution", "false").lowercase() in listOf("true", "1", "on")
    Tile(Modifier.fillMaxWidth()) {
        SwitchRow("Resolución dinámica", dyn) { onValue("dynamicResolution", if (dyn) "false" else "true") }
    }
    if (notice != null) Text(notice, color = IriColors.Salmon, fontSize = 12.sp)
}

@Composable
private fun HeroCard(state: ShaderState, icon: ImageBitmap?, onToggle: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(IriColors.Coral, Color(0xFFB8403F), IriColors.Card)))
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(112.dp).alpha(0.9f))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(if (state.enabled) "Activo" else "Desactivado")
            Text(state.selectedLabel, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                state.status.ifBlank { "${state.packs.size} shaders instalados" },
                color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.6f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (state.enabled) "Desactivar" else "Activar", IriColors.Ink, IriColors.Cream, onToggle)
                Pill("Gestor", Color.White.copy(alpha = 0.2f), Color.White) { ShaderBridge.openManager() }
            }
        }
    }
}

@Composable
private fun ShaderCard(id: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val hue = (abs(id.hashCode()) % 360).toFloat()
    val c1 = Color.hsv(hue, 0.55f, 0.85f)
    val c2 = Color.hsv((hue + 40f) % 360f, 0.7f, 0.35f)
    Box(
        Modifier.size(width = 132.dp, height = 108.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(c1.copy(alpha = 0.9f), c2)))
            .then(if (selected) Modifier.border(2.dp, IriColors.Cream, RoundedCornerShape(20.dp)) else Modifier)
            .clickable(onClick = onClick).padding(10.dp)
    ) {
        if (selected) Icon(Icons.Filled.CheckCircle, null, tint = IriColors.Cream, modifier = Modifier.align(Alignment.TopEnd).size(20.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart))
    }
}

// --------------------------------------------------------------- rendimiento

@Composable
private fun PerformanceContent(
    s: SystemStats.Snapshot, state: ShaderState, showFps: Boolean, showHud: Boolean, vsyncOff: Boolean,
    onFps: (Boolean) -> Unit, onHud: (Boolean) -> Unit, onVsync: (Boolean) -> Unit
) {
    val context = LocalContext.current
    SectionTitle("Medidores en vivo")
    val cards = listOf(
        "CPU (uso del juego)" to "${s.cpuPercent}%",
        "CPU (frecuencia)" to (s.cpuMhz?.let { "$it MHz" } ?: "N/D"),
        "GPU (carga)" to (s.gpuPercent?.let { "$it%" } ?: "N/D"),
        "GPU (frecuencia)" to (s.gpuMhz?.let { "$it MHz" } ?: "N/D"),
        "Temperatura" to (s.tempC?.let { "%.1f °C".format(it) + if (s.thermal.isNotEmpty()) " · ${s.thermal}" else "" } ?: "N/D"),
        "RAM" to (if (s.ramTotalMb > 0) "${s.ramUsedMb} / ${s.ramTotalMb} MB" else "N/D")
    )
    cards.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, value) ->
                Tile(Modifier.weight(1f)) {
                    Column {
                        Text(label, color = IriColors.Muted, fontSize = 11.sp)
                        Text(value, color = IriColors.Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (s.gpuPercent == null) {
        Text("N/D en la GPU: Android 10 suele bloquear esa lectura. No es un fallo de la app.", color = IriColors.Muted, fontSize = 11.sp)
    }

    SectionTitle("Historial de FPS (${s.frameMs.let { "%.1f".format(it) }} ms por fotograma)")
    Tile(Modifier.fillMaxWidth()) { Sparkline(s.fpsHistory) }

    SectionTitle("Opciones")
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Mostrar FPS en pantalla", showFps, onFps) }
    Tile(Modifier.fillMaxWidth()) { SwitchRow("HUD con CPU / GPU / temperatura", showHud, onHud) }
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Desactivar VSync (más FPS, posible tearing)", vsyncOff, onVsync) }

    SectionTitle("Ajustes del juego (al próximo arranque)")
    var view by remember { mutableStateOf(PerformanceSettings.pending(context)[PerformanceSettings.KEY_VIEW_DISTANCE] ?: "") }
    ChipRow("Distancia de render", listOf("4", "6", "8", "12"), view) {
        view = it; PerformanceSettings.setPending(context, PerformanceSettings.KEY_VIEW_DISTANCE, it)
    }
    var max by remember { mutableStateOf(PerformanceSettings.pending(context)[PerformanceSettings.KEY_MAX_FPS] ?: "") }
    ChipRow("FPS máximos del juego", listOf("30", "45", "60", "90"), max) {
        max = it; PerformanceSettings.setPending(context, PerformanceSettings.KEY_MAX_FPS, it)
    }
}

@Composable
private fun PerformancePanel(s: SystemStats.Snapshot) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(IriColors.Panel).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Tu rendimiento", color = IriColors.Cream, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
        FpsRing(s.fps)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatDot("CPU", "${s.cpuPercent}%", IriColors.Coral)
            StatDot("GPU", s.gpuPercent?.let { "$it%" } ?: "N/D", IriColors.Yellow)
            StatDot("TEMP", s.tempC?.let { "${it.toInt()}°" } ?: "N/D", IriColors.Purple)
        }
    }
}

@Composable
private fun FpsRing(fps: Int) {
    val fraction by animateFloatAsState((fps / 120f).coerceIn(0f, 1f), label = "fps")
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.12f), 135f, 270f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                Brush.linearGradient(listOf(IriColors.Purple, IriColors.Coral, IriColors.Cream)),
                135f, 270f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FPS", color = IriColors.Muted, fontSize = 10.sp)
            Text("$fps", color = IriColors.Cream, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatDot(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text(value, color = IriColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = IriColors.Muted, fontSize = 10.sp)
    }
}

@Composable
private fun Sparkline(values: List<Int>) {
    Canvas(Modifier.fillMaxWidth().height(70.dp)) {
        if (values.size < 2) return@Canvas
        val top = (values.maxOrNull() ?: 60).coerceAtLeast(60).toFloat()
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - size.height * (v / top)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, IriColors.Coral, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ------------------------------------------------------------ pantalla / info

@Composable
private fun DisplayContent(zoomButton: Boolean, onZoomButton: (Boolean) -> Unit) {
    SectionTitle("Botones flotantes")
    Tile(Modifier.fillMaxWidth()) { SwitchRow("Botón de zoom", zoomButton, onZoomButton) }
    Text("Zoom: botón flotante, tecla C (con ratón), rueda del ratón o pellizco.", color = IriColors.Muted, fontSize = 12.sp)
    Pill("Restablecer posición de los botones", IriColors.Card, IriColors.Cream) {
        FloatingOverlayInput.menuButtonOffset = Offset(24f, 24f)
        FloatingOverlayInput.zoomButtonOffset = Offset(24f, 220f)
    }
}

@Composable
private fun AboutContent() {
    SectionTitle("IriOptic 1.0")
    Text("Lanzador de Minecraft Bedrock con motor de shaders, zoom y medidores de rendimiento.", color = IriColors.Cream, fontSize = 13.sp)
    Text("Necesita Minecraft Bedrock instalado: usa sus archivos, no los incluye.", color = IriColors.Muted, fontSize = 12.sp)
}

@Composable
private fun ProfileRail(state: ShaderState, onPick: (String) -> Unit) {
    Column(
        Modifier.width(52.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(IriColors.Panel)
            .verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.profiles.forEach { (id, label) ->
            val sel = id == state.profile
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (sel) IriColors.Coral else IriColors.Card)
                    .clickable { onPick(id) },
                contentAlignment = Alignment.Center
            ) { Text(label.take(1).uppercase(), color = IriColors.Cream, fontWeight = FontWeight.Bold) }
        }
    }
}

// ------------------------------------------------------------ piezas comunes

@Composable
private fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = IriColors.Cream, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(action, color = IriColors.Muted, fontSize = 12.sp, modifier = Modifier.clickable { onAction?.invoke() })
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color = IriColors.Cream, fg: Color = IriColors.Ink, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) { Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Tile(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(IriColors.Card).padding(horizontal = 12.dp, vertical = 8.dp)) { content() }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = IriColors.Cream, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IriSwitch(checked, onChange)
    }
}

@Composable
private fun MiniToggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(IriColors.Panel).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = IriColors.Cream, fontSize = 12.sp, modifier = Modifier.weight(1f))
        IriSwitch(checked, onChange)
    }
}

@Composable
private fun IriSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange, modifier = Modifier.scale(0.8f),
        colors = SwitchDefaults.colors(
            checkedThumbColor = IriColors.Cream, checkedTrackColor = IriColors.Coral,
            uncheckedThumbColor = IriColors.Muted, uncheckedTrackColor = IriColors.Panel, uncheckedBorderColor = IriColors.Muted
        )
    )
}

@Composable
private fun ChipRow(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = IriColors.Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o ->
                val sel = o == selected
                Pill(o, if (sel) IriColors.Coral else IriColors.Card, if (sel) IriColors.Cream else IriColors.Muted) { onSelect(o) }
            }
        }
    }
}

private fun loadPackIcon(context: Context): ImageBitmap? = try {
    context.assets.open("sphynix/pack_icon.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
} catch (_: Throwable) { null }
