package io.github.darksn0ww.lintel

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Power
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Grey = Color(0xFF2C2C2E)
private val SideColor = Color(0xFF1C1C1E)
private val FullColor = Color(0xFF111A2B)
private val Dim = Color(0xFFAEAEB2)
private val Amber = Color(0xFFFF9F0A)
private val Cool = Color(0xFF64D2FF)

private fun tint(h: Heating, idle: Color) = if (h.active) Amber else if (h.cooling) Cool else idle

private class PanelModel(
    val cfg: HaConfig,
    val state: PanelState?,
    val map: ImageBitmap?,
    val heating: Heating?,
    val stale: String?,
    val problem: String?,
    val start: () -> Unit,
    val pause: () -> Unit,
    val dock: () -> Unit,
    val toggle: (HaDevice) -> Unit,
    val target: Double?, // the temperature just asked for, until the thermostat reports it
    val adjust: ((up: Boolean) -> Unit)?, // null while heating can't be changed from here
    val chooseRooms: (() -> Unit)?,
    val emptyBin: () -> Unit,
) {
    val emptying = state?.emptying
    fun on(d: HaDevice) = state?.devices?.firstOrNull { it.device == d }?.on
    val lightsOn = cfg.devices.count { on(it) == true && it.entity.startsWith("light.") }
    val vacuum = state?.vacuum?.state?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
}

/**
 * A column on the right that expands to the whole screen. A dialog, so the remote stays inside it.
 * Back shrinks an expanded panel first, then closes it. Heating is read-only unless
 * `heatingControl` is on. [onHeatingChanged] asks for a fresh heating reading.
 */
@Composable
fun SmartHomePanel(cfg: HaConfig, heating: HeatingState?, onHeatingChanged: () -> Unit, onClose: () -> Unit) {
    val home = remember(cfg) { SmartHome(cfg) }
    var state by remember { mutableStateOf<PanelState?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val scope = rememberCoroutineScope()
    val sideSize = remember { FocusRequester() }
    val fullSize = remember { FocusRequester() }
    // Both layouts are kept, so expanding only fades between them. Building one mid-animation
    // stalled it. The full screen is built just after the panel opens, so opening stays quick.
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(600)
        warm = true
    }

    val map = state?.map
    LaunchedEffect(map) {
        if (map == null) return@LaunchedEffect
        picture = withContext(Dispatchers.IO) {
            home.mapImage(map)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.trimmed()?.asImageBitmap() }
        } ?: picture
    }
    LaunchedEffect(home, reload) {
        while (true) {
            state = withContext(Dispatchers.IO) { home.read() }
            delay(4_000)
        }
    }
    fun command(run: () -> String?) {
        scope.launch {
            failed = withContext(Dispatchers.IO) { run() }
            delay(800) // give Home Assistant a moment to see the change
            reload++
        }
    }

    val reading = heating as? HeatingState.Reading
    var target by remember { mutableStateOf<Double?>(null) }
    var rooms by remember { mutableStateOf<List<VacuumRoom>?>(null) } // set while choosing rooms
    val current = reading?.heating
    // Presses are gathered up, and only the temperature you settle on is sent.
    LaunchedEffect(target) {
        val wanted = target ?: return@LaunchedEffect
        val h = current ?: return@LaunchedEffect
        delay(900)
        failed = withContext(Dispatchers.IO) { home.setTemperature(wanted, h.min, h.max) }
        if (failed == null) {
            delay(2_000)
            onHeatingChanged()
            delay(30_000) // give up waiting for it to be reported back
        }
        target = null
    }
    LaunchedEffect(current?.target) { if (current?.target == target) target = null }
    // A range (heat and cool) needs two numbers, and "off" has none: neither is adjusted here.
    val adjustable = cfg.heatingControl && source(cfg) && current?.target != null && current.upperTarget == null &&
        reading.problem == null
    val model = PanelModel(
        cfg, state, picture, reading?.heating, reading?.problem, failed ?: state?.problem,
        start = { command { home.vacuum("start") } },
        pause = { command { home.vacuum("pause") } },
        dock = { command { home.vacuum("return_to_base") } },
        emptyBin = {
            val emptying = state?.emptying == true
            // The dock can only empty a vacuum that is sitting in it.
            if (!emptying && state?.vacuum?.state != "docked") failed = "Send the vacuum to its dock before emptying it"
            else command { home.emptyBin(start = !emptying) }
        },
        toggle = { d -> state?.devices?.firstOrNull { it.device == d }?.on?.let { on -> command { home.set(d, !on) } } },
        target = target,
        adjust = if (!adjustable) null else ({ up ->
            val h = current!!
            target = nextTarget(target ?: h.target!!, up, h.min, h.max)
        }),
        chooseRooms = if (cfg.vacuum.isBlank()) null else ({
            val blocked = roomsBlocked(state?.floor, state?.selectedFloor)
            if (blocked != null) failed = blocked else scope.launch {
                val found = withContext(Dispatchers.IO) { home.rooms(state?.selectedFloor) }
                if (found.isEmpty()) failed = "no rooms to choose from" else rooms = found
            }
        }),
    )
    rooms?.let { found ->
        RoomPicker(found, state?.selectedFloor, onClose = { rooms = null }) { ids ->
            rooms = null
            command { home.cleanRooms(ids) }
        }
    }
    fun resize() {
        expanded = !expanded
    }

    Dialog(
        onDismissRequest = { if (expanded) resize() else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Expanding grows the panel's background out to the edges while the contents cross over.
        // One filled rectangle and two fades, all in the draw phase: anything more drops frames.
        val progress = animateFloatAsState(if (expanded) 1f else 0f, tween(360, easing = FastOutSlowInEasing), label = "size")
        Box(
            Modifier.fillMaxSize().drawBehind {
                val p = progress.value
                val inset = 12.dp.toPx() * (1 - p)
                val left = (size.width - 408.dp.toPx()) * (1 - p)
                drawRoundRect(
                    lerp(SideColor, FullColor, p), Offset(left, inset),
                    Size(size.width - left - inset, size.height - 2 * inset), CornerRadius(30.dp.toPx() * (1 - p)),
                )
            },
        ) {
            Layer(shown = !expanded, alpha = { (1 - progress.value * 2).coerceIn(0f, 1f) }) {
                SidePanel(model, Modifier.focusRequester(sideSize), ::resize)
            }
            if (warm || expanded) {
                Layer(shown = expanded, alpha = { (progress.value * 2 - 1).coerceIn(0f, 1f) }) {
                    FullHome(model, Modifier.focusRequester(fullSize), ::resize)
                }
            }
        }
        // Always start on expand / shrink, never on a control: a second press of OK on the heating
        // card must not start the vacuum or switch something.
        LaunchedEffect(expanded) {
            delay(80)
            runCatching { (if (expanded) fullSize else sideSize).requestFocus() }
        }
    }
}

/** False inside the hidden layout. Read by every button: lists don't pass a parent's focus rule on. */
private val LocalReachable = compositionLocalOf { true }

/** One of the two layouts. While not [shown] the remote can't reach it. */
@Composable
private fun Layer(shown: Boolean, alpha: () -> Float, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            this.alpha = alpha()
        },
        contentAlignment = Alignment.CenterEnd,
    ) { CompositionLocalProvider(LocalReachable provides shown, content = content) }
}

// ---------- Side panel ----------

@Composable
private fun SidePanel(m: PanelModel, sizing: Modifier, onExpand: () -> Unit) {
    Column(
        Modifier.padding(12.dp).width(396.dp).fillMaxHeight().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("Home", 20.sp, FontWeight.Bold, shadow = false)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (m.lightsOn > 0) Txt(lights(m.lightsOn), 12.sp, FontWeight.Medium, color = Dim, shadow = false)
            }
            RoundButton(Icons.Filled.OpenInFull, "Expand to full screen", sizing, 36.dp, onClick = onExpand)
        }

        m.heating?.let { h ->
            Row(
                Modifier.fillMaxWidth().height(108.dp).background(Grey, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dial(h, 86.dp, 8.dp) { Txt(deg(h.current), 19.sp, FontWeight.SemiBold, shadow = false) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Txt(h.zone, 15.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
                    Txt(heatingLine(h), 13.sp, FontWeight.SemiBold, color = tint(h, Color.White), shadow = false)
                    val extra = listOfNotNull(
                        h.nextAt?.let { "Next ${clockTime(it)} → ${deg(h.nextTarget)}" },
                        h.humidity?.let { "${it.roundToInt()}% humidity" },
                    ).joinToString(" · ")
                    Txt(m.target?.let { "Setting ${deg(it)}…" } ?: m.stale?.let { "Stale · $it" } ?: extra, 12.sp, color = Dim, maxLines = 1, shadow = false)
                }
                m.adjust?.let { adjust ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RoundButton(Icons.Filled.Add, "Warmer", Modifier, 38.dp) { adjust(true) }
                        RoundButton(Icons.Filled.Remove, "Cooler", Modifier, 38.dp) { adjust(false) }
                    }
                }
            }
        }

        if (m.cfg.vacuum.isNotBlank()) {
            // Without lights or plugs the vacuum gets the rest of the panel.
            val size = if (m.cfg.devices.isEmpty()) Modifier.weight(1f) else Modifier.height(226.dp)
            Column(size.fillMaxWidth().background(Grey, RoundedCornerShape(22.dp)).padding(12.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Robot", 15.sp, FontWeight.SemiBold, Modifier.weight(1f), shadow = false)
                    VacuumStatus(m)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxSize()) {
                    MapTile(m.map, Color(0xFF1C1C1E), Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                        // With a dock that empties, four buttons: two by two, as four don't fit in a column.
                        val emptying = m.emptying
                        val buttons: List<@Composable () -> Unit> = listOfNotNull(
                            { RoundButton(Icons.Filled.PlayArrow, "Start cleaning", Modifier, 50.dp, Color(0xFF0A84FF), m.start) },
                            { RoundButton(Icons.Filled.Pause, "Pause", Modifier, 50.dp, onClick = m.pause) },
                            { RoundButton(Icons.Filled.Home, "Return to dock", Modifier, 50.dp, onClick = m.dock) },
                            if (emptying == null) null else ({
                                RoundButton(
                                    Icons.Filled.Delete, if (emptying) "Stop emptying" else "Empty dustbin", Modifier, 50.dp,
                                    if (emptying) Color(0xFF30A14E) else Color(0xFF48484A), m.emptyBin,
                                )
                            }),
                        )
                        buttons.chunked(if (emptying == null) 1 else 2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { row.forEach { it() } }
                        }
                    }
                }
            }
        }

        if (m.cfg.devices.isNotEmpty()) {
            LazyRow(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(m.cfg.devices) { d ->
                    DeviceTile(d, m.on(d), Modifier.width(116.dp).fillMaxHeight(), Grey, wide = false) { m.toggle(d) }
                }
            }
        }

        m.problem?.let { Problem(it) }
    }
}

// ---------- Full screen ----------

@Composable
private fun FullHome(m: PanelModel, sizing: Modifier, onShrink: () -> Unit) {
    val card = Color(0xFF1C1C1E)
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("Home", 28.sp, FontWeight.Bold, Modifier.weight(1f), shadow = false)
            m.heating?.let { Pill("${deg(it.current)} ${it.zone}") }
            if (m.lightsOn > 0) Pill(lights(m.lightsOn))
            m.vacuum?.let { Pill("Vacuum ${it.lowercase()}") }
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.Filled.CloseFullscreen, "Shrink to side panel", sizing, 36.dp, onClick = onShrink)
        }
        Spacer(Modifier.height(14.dp))
        // A weight, not the full height, so a problem line below still has room.
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            m.heating?.let { h ->
                Section("Climate", Modifier.width(270.dp)) {
                    Column(
                        Modifier.fillMaxSize().background(card, RoundedCornerShape(26.dp)).padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Dial(h, 212.dp, 18.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (h.active || h.cooling) {
                                    Txt(if (h.cooling) "COOLING" else "HEATING", 12.sp, FontWeight.Bold, color = tint(h, Dim), shadow = false)
                                }
                                Txt(deg(h.current), 40.sp, FontWeight.SemiBold, shadow = false)
                                Txt(setting(h), 13.sp, FontWeight.Medium, color = Dim, shadow = false)
                            }
                        }
                        m.adjust?.let { adjust ->
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                RoundButton(Icons.Filled.Remove, "Cooler", Modifier, 42.dp) { adjust(false) }
                                Txt(deg(m.target ?: h.target), 20.sp, FontWeight.SemiBold, shadow = false)
                                RoundButton(Icons.Filled.Add, "Warmer", Modifier, 42.dp) { adjust(true) }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        h.nextAt?.let { Line("Next", "${clockTime(it)} → ${deg(h.nextTarget)}") }
                        h.humidity?.let { Line("Humidity", "${it.roundToInt()}%") }
                        m.stale?.let { Line("Stale", it) }
                    }
                }
            }
            if (m.cfg.vacuum.isNotBlank()) {
                Section("Robot", Modifier.width(366.dp), trailing = { VacuumStatus(m) }) {
                    Column(Modifier.fillMaxSize().background(card, RoundedCornerShape(26.dp)).padding(14.dp)) {
                        MapTile(m.map, card, Modifier.fillMaxWidth().weight(1f))
                        Spacer(Modifier.height(12.dp))
                        m.chooseRooms?.let {
                            PillButton("Clean rooms…", Modifier.fillMaxWidth(), Color(0xFF3A3A3C), it)
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("Start", Modifier.weight(1f), Color(0xFF0A64D6), m.start)
                            PillButton("Pause", Modifier.weight(1f), Color(0xFF3A3A3C), m.pause)
                            PillButton("Dock", Modifier.weight(1f), Color(0xFF3A3A3C), m.dock)
                            m.emptying?.let {
                                PillButton(if (it) "Stop" else "Empty", Modifier.weight(1f), Color(0xFF3A3A3C), m.emptyBin)
                            }
                        }
                    }
                }
            }
            if (m.cfg.devices.isNotEmpty()) {
                Section("Lights & plugs", Modifier.weight(1f)) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(m.cfg.devices) { d ->
                            DeviceTile(d, m.on(d), Modifier.fillMaxWidth().height(74.dp), Color(0xFF2A3550), wide = true) { m.toggle(d) }
                        }
                    }
                }
            } else if (m.state?.care?.isNotEmpty() == true) {
                Section("Robot care", Modifier.weight(1f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        m.state.care.forEach { (name, left) ->
                            Column(Modifier.fillMaxWidth().background(card, RoundedCornerShape(22.dp)).padding(14.dp, 10.dp)) {
                                Txt(name, 12.sp, FontWeight.Medium, color = Dim, maxLines = 1, shadow = false)
                                Txt(left, 20.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
                            }
                        }
                    }
                }
            }
        }
        m.problem?.let {
            Spacer(Modifier.height(8.dp))
            Problem(it)
        }
    }
}

// ---------- Rooms ----------

/** Only the thermostat read through Home Assistant can be changed. */
private fun source(cfg: HaConfig) = cfg.climate.isNotBlank()

/** Tick the rooms, then start. Nothing is sent until you press "Clean". */
@Composable
private fun RoomPicker(rooms: List<VacuumRoom>, floor: String?, onClose: () -> Unit, onClean: (List<Int>) -> Unit) {
    var chosen by remember { mutableStateOf(emptySet<Int>()) }
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.width(380.dp).background(SideColor, RoundedCornerShape(24.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Txt(listOfNotNull("Clean rooms", floor).joinToString(" · "), 18.sp, FontWeight.SemiBold, shadow = false)
            LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(rooms) { i, room ->
                    val on = room.id in chosen
                    PillButton(
                        (if (on) "✓  " else "     ") + room.name,
                        Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                        if (on) Color(0xFF0A64D6) else Grey,
                    ) { chosen = if (on) chosen - room.id else chosen + room.id }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Cancel", Modifier.weight(1f), Color(0xFF3A3A3C), onClose)
                val count = chosen.size
                PillButton(
                    if (count == 0) "Pick a room" else "Clean $count room${if (count == 1) "" else "s"}",
                    Modifier.weight(1.4f), if (count == 0) Grey else Color(0xFF0A64D6),
                ) { if (count > 0) onClean(chosen.sorted()) }
            }
        }
        LaunchedEffect(Unit) {
            delay(80)
            runCatching { first.requestFocus() }
        }
    }
}

// ---------- Pieces ----------

private fun lights(n: Int) = if (n == 1) "1 light on" else "$n lights on"

private fun setting(h: Heating): String {
    if (h.auto) return "Auto"
    if (h.target == null) return "Off"
    return "Set to ${deg(h.target)}" + h.upperTarget?.let { "–${deg(it)}" }.orEmpty()
}

private fun heatingLine(h: Heating) = when {
    h.target != null && h.active -> "Heating to ${deg(h.target)}"
    h.target != null && h.cooling -> "Cooling to ${deg(h.upperTarget ?: h.target)}"
    else -> setting(h)
} + if (h.boost) " · boost" else ""

/** A read-only gauge over the thermostat's own range. */
@Composable
private fun Dial(h: Heating, size: Dp, stroke: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val arc = Size(this.size.width - width, this.size.height - width)
            val corner = Offset(width / 2, width / 2)
            val style = Stroke(width, cap = StrokeCap.Round)
            drawArc(Color(0xFF48484A), 135f, 270f, false, corner, arc, style = style)
            val part = (((h.current ?: h.min) - h.min) / (h.max - h.min)).toFloat().coerceIn(0f, 1f)
            drawArc(tint(h, Color(0xFF8E8E93)), 135f, 270f * part, false, corner, arc, style = style)
        }
        content()
    }
}

@Composable
private fun VacuumStatus(m: PanelModel) {
    val battery = m.state?.vacuum?.battery?.let { "$it%" }
    val doing = if (m.emptying == true) "Emptying" else m.vacuum ?: "…"
    val text = listOfNotNull(doing, battery, m.state?.floor).joinToString(" · ")
    Txt(text, 12.sp, FontWeight.Medium, color = Dim, maxLines = 1, shadow = false)
}

@Composable
private fun MapTile(map: ImageBitmap?, color: Color, modifier: Modifier) {
    Box(modifier.background(color, RoundedCornerShape(16.dp)).padding(6.dp), contentAlignment = Alignment.Center) {
        if (map != null) Image(map, "Vacuum map", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Txt("No map", 12.sp, color = Dim, shadow = false)
    }
}

@Composable
private fun Section(
    title: String, modifier: Modifier, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxHeight()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(title, 14.sp, FontWeight.SemiBold, Modifier.weight(1f), shadow = false)
            trailing()
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Pill(text: String) {
    Box(Modifier.padding(start = 8.dp).background(Color(0xFF2A3550), RoundedCornerShape(20.dp)).padding(12.dp, 7.dp)) {
        Txt(text, 12.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Txt(label, 13.sp, modifier = Modifier.weight(1f), color = Dim, shadow = false)
        Txt(value, 13.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
    }
}

@Composable
private fun Problem(text: String) =
    Txt(text.replaceFirstChar { it.uppercase() }, 12.sp, color = Amber, maxLines = 2, shadow = false)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PanelSurface(
    onClick: () -> Unit, modifier: Modifier, shape: Shape, color: Color, content: @Composable BoxScope.() -> Unit,
) {
    val reachable = LocalReachable.current
    Surface(
        onClick = onClick,
        modifier = modifier.focusProperties { canFocus = reachable },
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = color, focusedContainerColor = if (color == Color.White) color else Color(0xFF636366),
            contentColor = Color.White, focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape)),
        content = content,
    )
}

@Composable
private fun RoundButton(
    icon: ImageVector, label: String, modifier: Modifier, size: Dp,
    color: Color = Color(0xFF48484A), onClick: () -> Unit,
) {
    PanelSurface(onClick, modifier.size(size), CircleShape, color) {
        Image(icon, label, Modifier.align(Alignment.Center).size(size * 0.46f), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
private fun PillButton(label: String, modifier: Modifier, color: Color, onClick: () -> Unit) {
    PanelSurface(onClick, modifier.height(44.dp), RoundedCornerShape(22.dp), color) {
        Txt(label, 14.sp, FontWeight.SemiBold, Modifier.align(Alignment.Center), shadow = false)
    }
}

/** White when on, as in Apple's Home app. */
@Composable
private fun DeviceTile(d: HaDevice, on: Boolean?, modifier: Modifier, offColor: Color, wide: Boolean, onClick: () -> Unit) {
    val lit = on == true
    val text = if (lit) Color(0xFF1C1C1E) else Color.White
    val status = when (on) { true -> "On"; false -> "Off"; null -> "Unavailable" }
    val icon = if (d.entity.startsWith("light.")) Icons.Filled.Lightbulb else Icons.Filled.Power
    PanelSurface(onClick, modifier, RoundedCornerShape(22.dp), if (lit) Color.White else offColor) {
        val badge: @Composable () -> Unit = {
            Box(
                Modifier.size(if (wide) 38.dp else 28.dp).background(if (lit) Color(0xFFFFD60A) else Color(0xFF48484A), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Image(icon, null, Modifier.size(if (wide) 22.dp else 17.dp), colorFilter = ColorFilter.tint(text)) }
        }
        val labels: @Composable () -> Unit = {
            Column {
                Txt(d.name, 13.sp, FontWeight.SemiBold, color = text, maxLines = 1, shadow = false)
                Txt(status, 12.sp, FontWeight.Medium, color = if (lit) Color(0xFF636366) else Dim, maxLines = 1, shadow = false)
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                badge()
                Spacer(Modifier.width(12.dp))
                labels()
            }
        } else {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                badge()
                labels()
            }
        }
    }
}

/** Roborock maps sit in a wide transparent border; cut to what is drawn. */
private fun Bitmap.trimmed(): Bitmap {
    val row = IntArray(width)
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        for (x in 0 until width) {
            if (row[x] ushr 24 == 0) continue
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = y
        }
    }
    return if (right < 0) this else Bitmap.createBitmap(this, left, top, right - left + 1, bottom - top + 1)
}
