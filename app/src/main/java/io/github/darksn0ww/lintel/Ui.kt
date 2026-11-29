@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package io.github.darksn0ww.lintel

import androidx.compose.ui.platform.LocalView
import android.os.SystemClock
import android.app.ActivityOptions
import android.content.Context
import androidx.compose.ui.input.key.onPreviewKeyEvent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.media.tv.TvContract
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZonedDateTime

internal fun launch(ctx: Context, intent: Intent) {
    runCatching { ctx.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Straight to what's playing, if the app says where that is (its media session's own shortcut);
 * otherwise just open the app.
 */
private fun openPlayer(ctx: Context, now: NowPlaying) {
    val shortcut = now.controller.sessionActivity
    val opened = shortcut != null && runCatching {
        // From Android 14 the sender has to say the app may use this screen's right to open things.
        val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
        } else {
            null
        }
        shortcut.send(ctx, 0, null, null, null, null, options)
    }.isSuccess
    Log.i("DashboardPlaying", "Open ${now.pkg}: ${if (opened) "its now playing shortcut" else "the app"}")
    if (!opened) launchPackage(ctx, now.pkg)
}

private fun launchPackage(ctx: Context, pkg: String) {
    ctx.packageManager.getLeanbackLaunchIntentForPackage(pkg)?.let { launch(ctx, it) }
}

private fun launchInput(ctx: Context, id: String) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** Scroll only as far as needed to reveal the focused item (TV default pivots it to 30%). */
private class MinimalScroll(private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // margin leaves room for the focused tile's scale-up and the label under it
        val trailing = offset + size + margin
        // The same headroom above, for row titles and the padding over the widgets.
        val leading = offset - margin
        return when {
            leading >= 0f && trailing <= containerSize -> 0f
            leading < 0f -> leading
            else -> minOf(trailing - containerSize, leading)
        }
    }
}

// ---------- Screen ----------

@Composable
fun Dashboard(homePresses: StateFlow<Int>) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    var config by remember { mutableStateOf(Config()) }
    LaunchedEffect(resumeTick) {
        val c = withContext(Dispatchers.IO) { Config.load(ctx) }
        if (c != config) config = c
        twelveHour = c.twelveHourClock
    }

    var foundPlace by remember { mutableStateOf("") }
    val weather by produceState<Weather?>(null, config.loaded, config.autoLocation, config.latitude, config.longitude) {
        if (!config.loaded) return@produceState
        var found: Place? = null
        while (true) {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (config.autoLocation && found == null) found = Locator.find()
                    WeatherApi.fetch(found?.latitude ?: config.latitude, found?.longitude ?: config.longitude)
                }
            }.onSuccess {
                foundPlace = found?.name.orEmpty()
                value = it
            }
            delay(if (value == null) 60_000L else 15 * 60_000L)
        }
    }

    val events by produceState(emptyList<CalEvent>(), config.loaded, config.calendars) {
        if (!config.loaded) return@produceState
        val last = mutableMapOf<String, List<CalEvent>>()
        while (true) {
            val result = withContext(Dispatchers.IO) {
                // From midnight, so the calendar screen also lists what has already happened today.
                val today = ZonedDateTime.now().let { it.toLocalDate().atStartOfDay(it.zone) }
                Calendars.fetchAll(config.calendars, today, today.plusDays(31), last)
            }
            value = result.events
            // Try again soon after a failure, for instance at boot before the network is up.
            delay(60_000L * if (result.failed == 0) 15 else if (result.events.isEmpty()) 1 else 5)
        }
    }

    val update by produceState<String?>(null, config.loaded, config.updateCheck) {
        value = null
        if (!config.loaded || !config.updateCheck) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { Updates.check(ctx, Updates.interval(config.autoUpdate)) }
            delay(60 * 60_000L) // check() itself asks GitHub far less often
        }
    }

    // Ask once for the install permission that automatic updates need.
    var askInstall by remember { mutableStateOf(false) }
    LaunchedEffect(config, resumeTick) {
        askInstall = config.loaded && needsInstallPermission(ctx, config) && !alreadyAsked(ctx)
    }

    val apps by produceState(AppsData(), resumeTick, config) {
        if (config.loaded) value = withContext(Dispatchers.IO) { Apps.load(ctx) }
    }

    val shuffle = remember { Channel<Unit>(Channel.CONFLATED) }
    val photo = rememberWallpaper(config, shuffle)
    var askShuffle by remember { mutableStateOf(false) }
    fun newWallpaper() {
        if (skipsShuffleWarning(ctx)) shuffle.trySend(Unit) else askShuffle = true
    }
    // Where heating comes from: Home Assistant if it names a thermostat, else Nest, else tado directly.
    // Only the chosen source is ever polled, and only while on screen.
    val ha = config.homeAssistant
    val source = when {
        !ha?.climate.isNullOrBlank() -> "ha"
        config.nest != null -> "nest"
        config.tado -> "tado"
        ha != null && !ha.connected -> "ha"
        else -> null
    }
    val nestState by produceState<HeatingState>(HeatingState.Reading(null), source, config.nest, owner) {
        val cfg = config.nest ?: return@produceState
        if (source != "nest") return@produceState
        val nest = Nest(cfg)
        var last: Heating? = null
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = runCatching { withContext(Dispatchers.IO) { nest.read() } }.fold(
                    { last = it; Diag.ok("Nest"); HeatingState.Reading(it) },
                    { Diag.failed("Nest", it); HeatingState.Reading(last, it.message ?: "Nest unavailable") },
                )
                delay(5 * 60_000L)
            }
        }
    }
    var heatingNudge by remember { mutableIntStateOf(0) } // after changing the temperature
    val haState by produceState<HeatingState>(HeatingState.Reading(null), source, ha, owner, heatingNudge) {
        if (source != "ha" || ha == null) return@produceState
        if (!ha.ready) {
            value = HeatingState.NotConfigured
            return@produceState
        }
        val reader = HaHeating(ha, File(ctx.filesDir, "heating.json"))
        value = HeatingState.Reading(withContext(Dispatchers.IO) { reader.cached() })
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = withContext(Dispatchers.IO) { reader.read() }
                delay(60_000L)
            }
        }
    }
    val tado = remember(source) { if (source == "tado") Tado(ctx.applicationContext) else null }
    val tadoState = tado?.state?.collectAsState()?.value ?: HeatingState.NotLinked
    // Tado.refresh itself decides whether a request is due (its API is rationed).
    LaunchedEffect(tado, config.tadoZone, tadoState is HeatingState.Reading, owner) {
        if (tado == null) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { tado.refresh(config.tadoZone); delay(60_000) }
        }
    }
    val heating: HeatingState? = when (source) {
        "ha" -> haState
        "nest" -> nestState
        "tado" -> tadoState
        else -> null
    }
    var panelOpen by remember { mutableStateOf(false) }
    val panel = ha?.takeIf { it.hasPanel }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { RecentStore.load(ctx) } }
    val recent by RecentStore.items.collectAsState()
    LaunchedEffect(recent, config.webArtwork) {
        if (!config.webArtwork) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            recent.filter { Artwork.missing(it.art) }.forEach { r -> Artwork.find(r)?.let { RecentStore.setArt(ctx, r.id, it) } }
        }
    }
    val cams = config.cameras

    var fullCam by remember { mutableStateOf<Int?>(null) }
    var screen by remember { mutableStateOf<String?>(null) } // "weather" or "calendar", opened from its widget
    var lastScreen by remember { mutableStateOf<String?>(null) }
    val weatherFocus = remember { FocusRequester() }
    val calendarFocus = remember { FocusRequester() }
    var dim by remember { mutableStateOf(false) } // the music screen is showing
    val feeds = rememberCameraFeeds(cams, config.snapshotSeconds, paused = fullCam != null || screen != null || dim, ha = ha)
    var lastCam by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val firstFav = remember { FocusRequester() }
    val favRow = rememberLazyListState()
    // Favourites can be rearranged on the TV: hold OK on any app.
    var favourites by remember(config.favourites) { mutableStateOf(Favourites.load(ctx, config.favourites)) }
    var editing by remember { mutableStateOf(false) }
    var phoneSetup by remember { mutableStateOf(false) }
    var askUpdate by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<String?>(null) } // favourite being moved
    var focusApp by remember { mutableStateOf<String?>(null) } // tile to focus after the rows change
    val appFocus = remember { mutableMapOf<String, FocusRequester>() }
    val shuffles = canShuffle(config)
    val allApps = remember(apps, shuffles, update) {
        val extra = listOfNotNull(
            update?.let { AppEntry(UPDATE_TILE, "Update to $it", null, null, Intent()) },
            AppEntry(SETTINGS_TILE, "TV settings", null, null, Intent(Settings.ACTION_SETTINGS)).takeIf { onFireTv },
            AppEntry(SETUP_TILE, "Settings from phone", null, null, Intent()),
            AppEntry(WALLPAPER_TILE, "New wallpaper", null, null, Intent()).takeIf { shuffles },
        )
        (apps.all + extra).associateBy { it.pkg }
    }
    val favApps = remember(allApps, favourites) { favourites.mapNotNull { allApps[it] } }
    val otherApps = remember(allApps, favourites, config.hidden) {
        val alphabetical = allApps.values.filter { it.pkg !in favourites && it.pkg !in config.hidden }.sortedBy { it.label.lowercase() }
        appsRowOrder(alphabetical.map { it.pkg }).mapNotNull { allApps[it] }
    }
    fun open(a: AppEntry) = when (a.pkg) {
        WALLPAPER_TILE -> newWallpaper()
        SETUP_TILE -> phoneSetup = true
        UPDATE_TILE -> askUpdate = true
        else -> launch(ctx, a.intent)
    }
    fun keepFavourites(list: List<String>) {
        favourites = list
        Favourites.save(ctx, config.favourites, list)
    }
    val camFocus = remember(cams.size) { List(cams.size) { FocusRequester() } }
    val homeCount by homePresses.collectAsState()
    val hasFavs = favApps.isNotEmpty() && "favourites" in config.layout.rows
    val favouritesFirst = config.layout.rows.firstOrNull() == "favourites"
    val playing by NowPlayingStore.current.collectAsState()

    // Back to the top and the first favourite, however far either has been scrolled.
    suspend fun goHome() {
        if (!hasFavs) return
        listState.scrollToItem(0)
        favRow.scrollToItem(0)
        delay(80)
        if (runCatching { firstFav.requestFocus() }.isSuccess) return
        // Favourites sit further down in this layout: bring the row into view first.
        listState.scrollToItem(config.layout.rows.indexOf("favourites"))
        delay(80)
        runCatching { firstFav.requestFocus() }
    }
    // The music screen. `touched` isn't Compose state: a key press mustn't redraw the home screen.
    val touched = remember { LongArray(1) }
    var music by remember { mutableStateOf(false) } // playing, allowing for the gap between tracks
    val isPlaying = playing?.playing == true
    LaunchedEffect(isPlaying) {
        if (!isPlaying) delay(30_000)
        music = isPlaying
    }
    var track by remember { mutableStateOf<NowPlaying?>(null) }
    playing?.let { if (track != it) track = it }
    // The widget stays a few minutes after a pause: a long-forgotten one mustn't hide the calendar.
    var onWidget by remember { mutableStateOf(false) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) delay(5 * 60_000L)
        onWidget = isPlaying
    }
    val widgetTrack = (playing ?: track?.takeIf { music })
        ?.takeIf { config.nowPlayingWidget && "playing" in config.layout.rows && onWidget }
    val dimAllowed = config.musicScreen && music && fullCam == null && !phoneSetup && !panelOpen &&
        !askShuffle && !askUpdate && !askInstall
    fun wake() {
        dim = false
        touched[0] = SystemClock.elapsedRealtime()
        scope.launch {
            delay(100) // the home screen has to be drawn again before it can take the focus
            goHome()
        }
    }
    LaunchedEffect(dimAllowed, resumeTick) {
        if (dim) wake() // the music stopped, or you came back from elsewhere
        touched[0] = SystemClock.elapsedRealtime()
        while (dimAllowed) {
            delay(1_000)
            if (!dim && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                SystemClock.elapsedRealtime() - touched[0] >= MUSIC_SCREEN_AFTER
            ) dim = true
        }
    }
    // Vacuum and switches, read only while the music screen is showing them.
    val homeStatus by produceState<PanelState?>(null, dim, config.musicScreenStatus, panel) {
        // The heating has its own reading; only the vacuum and switches need the panel's.
        if (!dim || config.musicScreenStatus.none { it != "heating" } || panel == null) return@produceState
        val home = SmartHome(panel)
        while (true) {
            value = withContext(Dispatchers.IO) { home.read() }
            delay(30_000)
        }
    }
    // Hold Google's screensaver off while this one would take its place.
    val view = LocalView.current
    DisposableEffect(dimAllowed) {
        if (dimAllowed) view.keepScreenOn = true
        onDispose { if (dimAllowed) view.keepScreenOn = false }
    }

    // Home button (or first load).
    LaunchedEffect(homeCount, apps) {
        dim = false
        touched[0] = SystemClock.elapsedRealtime()
        editing = false
        held = null
        fullCam = null
        lastCam = -1
        panelOpen = false
        askShuffle = false
        askUpdate = false
        if (phoneSetup) {
            phoneSetup = false
            resumeTick++
        }
        screen = null
        lastScreen = null
        goHome()
    }
    LaunchedEffect(focusApp) {
        val pkg = focusApp ?: return@LaunchedEffect
        delay(80)
        runCatching { appFocus[pkg]?.requestFocus() }
        focusApp = null
    }
    // Returning from the weather or calendar screen: refocus its widget.
    LaunchedEffect(screen) {
        if (screen == null && lastScreen != null) {
            delay(120)
            runCatching { (if (lastScreen == "weather") weatherFocus else calendarFocus).requestFocus() }
            lastScreen = null
        }
    }
    // Returning from a full-screen camera: refocus its tile.
    LaunchedEffect(fullCam) {
        if (fullCam == null && lastCam in camFocus.indices) {
            delay(120)
            runCatching { camFocus[lastCam].requestFocus() }
        }
    }

    val scrollMargin = with(LocalDensity.current) { 44.dp.toPx() }
    val bringSpec = remember(scrollMargin) { MinimalScroll(scrollMargin) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides bringSpec) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent {
                touched[0] = SystemClock.elapsedRealtime()
                false // only noted; the key carries on to whatever has the focus
            },
        ) {
            if (!dim) WallpaperLayer(photo)
            if (panelOpen && panel != null) {
                SmartHomePanel(panel, heating, onHeatingChanged = { heatingNudge++ }) { panelOpen = false }
            }
            val fc = fullCam
            val onNow = track
            if (dim && onNow != null) {
                val reading = (heating as? HeatingState.Reading)?.heating
                val status = statusLines(config.musicScreenStatus, reading, homeStatus)
                MusicScreen(onNow, weather, config.place.ifBlank { foundPlace }, status, ::wake)
            } else if (phoneSetup) {
                val close: () -> Unit = {
                    phoneSetup = false
                    resumeTick++ // pick up anything that was saved
                }
                PinGate(close) { PhoneSetupScreen(close) }
            } else if (fc != null && fc in cams.indices) {
                FullCamera(cams, fc, ha, feeds.getOrNull(fc)?.still, onChange = { fullCam = it; lastCam = it }, onClose = { fullCam = null })
            } else if (screen == "weather" && weather != null) {
                WeatherScreen(weather!!, config.place.ifBlank { foundPlace }) { screen = null }
            } else if (screen == "calendar") {
                CalendarScreen(events) { screen = null }
            } else {
                // Back leaves editing first; otherwise it does what Home does.
                BackHandler {
                    if (editing) {
                        editing = false
                        held = null
                    } else scope.launch { goHome() }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 64.dp),
                ) {
                    item(key = "header") {
                        Box(
                            Modifier.onFocusChanged {
                                if (it.hasFocus) scope.launch { delay(150); listState.animateScrollToItem(0) }
                            },
                        ) {
                            update?.let {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 48.dp)
                                        .background(Color(0xE61C1C1E), RoundedCornerShape(10.dp)).padding(10.dp, 2.dp),
                                ) {
                                    val how = when {
                                        // Silent installs need Android 12.
                                        !config.autoUpdate || Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> "choose Update in your apps"
                                        needsInstallPermission(ctx, config) -> "installing isn't allowed yet"
                                        else -> "installs during the screensaver"
                                    }
                                    Txt("Update available: $it  ·  $how", 11.sp, FontWeight.SemiBold, shadow = false)
                                }
                            }
                            Header(
                                weather, events, config.place.ifBlank { foundPlace }, heating,
                                onLink = { scope.launch { tado?.link() } },
                                onPanel = if (panel != null) ({ panelOpen = true }) else null,
                                hasCalendars = config.calendars.isNotEmpty(),
                                onWeather = { if (weather != null) { lastScreen = "weather"; screen = "weather" } },
                                onCalendar = { lastScreen = "calendar"; screen = "calendar" },
                                weatherModifier = Modifier.focusRequester(weatherFocus),
                                calendarModifier = Modifier.focusRequester(calendarFocus),
                                widgets = config.layout.widgets,
                                nowPlaying = widgetTrack?.let { t ->
                                    { modifier -> NowPlayingCard(t, modifier) { openPlayer(ctx, t) } }
                                },
                            )
                        }
                    }
                    config.layout.rows.forEach { row ->
                        when (row) {
                            "favourites" -> {
                                if (hasFavs) item(key = "fav") {
                                    TileRow(
                                        when {
                                            held != null -> "Favourites  ·  ◀ ▶ move   ▼ remove   OK to drop"
                                            editing -> "Favourites  ·  OK to pick up   Back when done"
                                            else -> "Favourites"
                                        },
                                        Modifier.onFocusChanged {
                                            // Let the focus scroll settle first, then reveal the widgets above.
                                            if (it.hasFocus && favouritesFirst && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
                                                scope.launch { delay(150); listState.animateScrollToItem(0) }
                                            }
                                        },
                                        favRow,
                                    ) {
                                        itemsIndexed(favApps, key = { _, a -> a.pkg }) { i, a ->
                                            val requester = appFocus.getOrPut(a.pkg) { FocusRequester() }
                                            val moving = held == a.pkg
                                            val keys = Modifier.onPreviewKeyEvent { e ->
                                                if (!moving) return@onPreviewKeyEvent false
                                                val step = when (e.key) {
                                                    Key.DirectionLeft -> -1
                                                    Key.DirectionRight -> 1
                                                    Key.DirectionUp, Key.DirectionDown -> 0
                                                    else -> return@onPreviewKeyEvent false
                                                }
                                                if (e.type == KeyEventType.KeyDown) {
                                                    val shown = favApps.map { it.pkg }
                                                    val at = shown.indexOf(a.pkg)
                                                    if (e.key == Key.DirectionDown) {
                                                        held = null
                                                        focusApp = shown.getOrNull(at + 1) ?: shown.getOrNull(at - 1)
                                                        keepFavourites(favourites - a.pkg)
                                                    } else if (step != 0) {
                                                        keepFavourites(Favourites.move(favourites, shown, a.pkg, step))
                                                        scope.launch {
                                                            favRow.animateScrollToItem((at + step - 2).coerceAtLeast(0))
                                                            runCatching { requester.requestFocus() }
                                                        }
                                                    }
                                                }
                                                true
                                            }
                                            AppTile(
                                                a,
                                                (if (i == 0) Modifier.focusRequester(firstFav) else Modifier).focusRequester(requester).then(keys),
                                                jiggle = if (editing) i else null,
                                                badge = if (moving) "◀ ▶" else null,
                                                onLongClick = { editing = true },
                                            ) {
                                                if (editing) held = if (moving) null else a.pkg else open(a)
                                            }
                                        }
                                    }
                            }
                            }
                            "recent" -> {
                                if (recent.isNotEmpty()) item(key = "recent") {
                                    TileRow("Continue watching") {
                                        items(recent, key = { it.id }) { r ->
                                            RecentTile(r) {
                                                ctx.packageManager.getLeanbackLaunchIntentForPackage(r.pkg)?.let { launch(ctx, it) }
                                            }
                                        }
                                    }
                            }
                            }
                            "cameras" -> {
                                if (cams.isNotEmpty() && feeds.size == cams.size) item(key = "cams") {
                                    TileRow("Cameras") {
                                        itemsIndexed(cams, key = { i, c -> "$i${c.url}${c.entity}" }) { i, c ->
                                            DisposableEffect(feeds[i]) {
                                                feeds[i].visible = true
                                                onDispose { feeds[i].visible = false }
                                            }
                                            CameraTile(c, feeds[i], Modifier.focusRequester(camFocus[i])) { lastCam = i; fullCam = i }
                                        }
                                    }
                            }
                            }
                            "inputs" -> {
                                if (apps.inputs.isNotEmpty()) item(key = "inputs") {
                                    TileRow("Inputs") {
                                        items(apps.inputs, key = { it.id }) { InputTile(it) { launchInput(ctx, it.id) } }
                                    }
                            }
                            }
                            "apps" -> {
                                if (otherApps.isNotEmpty()) item(key = "apps") {
                                    TileRow(if (editing) "Apps  ·  OK to add to favourites" else "Apps") {
                                        itemsIndexed(otherApps, key = { _, a -> a.pkg }) { i, a ->
                                            AppTile(
                                                a,
                                                Modifier.focusRequester(appFocus.getOrPut(a.pkg) { FocusRequester() }),
                                                jiggle = if (editing) i else null,
                                                badge = if (editing) "+" else null,
                                                onLongClick = { editing = true },
                                            ) {
                                                if (editing) {
                                                    held = null
                                                    focusApp = otherApps.getOrNull(i + 1)?.pkg ?: otherApps.getOrNull(i - 1)?.pkg ?: a.pkg
                                                    keepFavourites(favourites - a.pkg + a.pkg)
                                                } else open(a)
                                            }
                                        }
                                    }
                            }
                            }
                            "playing" -> if (!config.nowPlayingWidget && playing != null) item(key = "playing") {
                                playing?.let { NowPlayingRow(it) { openPlayer(ctx, it) } }
                            }
                        }
                    }
                }
            }
            if (askInstall) InstallPermissionPrompt(ctx) { askInstall = false }
            val newer = update
            if (askUpdate && newer != null) UpdateNowPrompt(ctx, newer) { askUpdate = false }
            if (askShuffle) ShufflePrompt(ctx, onConfirm = { shuffle.trySend(Unit) }) { askShuffle = false }
            if (config.problem.isNotEmpty()) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(16.dp).background(Color(0xE61C1C1E), RoundedCornerShape(10.dp))
                        .padding(12.dp, 8.dp),
                ) { Txt(config.problem, 12.sp, FontWeight.SemiBold, color = Color(0xFFFF9F0A), shadow = false) }
            }
        }
    }
}
