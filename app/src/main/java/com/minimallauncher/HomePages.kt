package com.minimallauncher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SEARCH = 0
private const val HOME = 1
private const val NEWS = 2

@Composable
fun Pages(vm: Launcher, s: Saved, show: (Sheet) -> Unit) {
    val pager = rememberPagerState(initialPage = HOME) { 3 }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    LaunchedEffect(vm.homeSignal) { if (pager.currentPage != HOME) pager.scrollToPage(HOME) }
    LaunchedEffect(pager.settledPage) {
        if (pager.settledPage != SEARCH) { focus.clearFocus(); query = "" }
        if (pager.settledPage == NEWS) vm.refreshIfOld()
    }
    // Back does nothing on Home, and returns to Home from the other two pages.
    BackHandler { if (pager.currentPage != HOME) scope.launch { pager.animateScrollToPage(HOME) } }
    HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black), beyondViewportPageCount = 1) { page ->
        when (page) {
            SEARCH -> SearchPage(vm, s, query, { query = it }, pager.settledPage == SEARCH, show)
            HOME -> HomePage(vm, s, show)
            else -> NewsPage(vm, s)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomePage(vm: Launcher, s: Saved, show: (Sheet) -> Unit) {
    val quiet = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val side = if (s.centered) Alignment.CenterHorizontally else Alignment.Start
    Column(
        Modifier.fillMaxSize()
            .combinedClickable(
                quiet, indication = null, onLongClickLabel = "Settings", onClick = {},
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.screens.add(Screen.SETTINGS) },
            )
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp).padding(top = 24.dp, bottom = 16.dp),
        horizontalAlignment = side,
    ) {
        if (s.showClock) T(vm.now.format(pattern(if (s.clock24) "HH:mm" else "h:mm")), 88, maxLines = 1)
        T(vm.now.format(pattern("EEEE d MMMM")), 19, color = Gray)
        if (vm.newVersion != null) T("Update ready", 15, Modifier.clickable { vm.getUpdate() }.padding(vertical = 10.dp))
        val home = s.home.mapNotNull(vm::app)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp)) {
            val row = min(64.dp, maxHeight / home.size.coerceAtLeast(1))
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = side) {
                if (home.isEmpty()) T("Long-press an empty area to open Settings and choose your apps.", 19, color = Gray)
                home.forEach { app ->
                    Row(
                        Modifier.height(row).combinedClickable(
                            onLongClick = { show(if (vm.isPhone(app)) Sheet.Contacts else Sheet.Block(app)) },
                            onClick = { vm.open(app) },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(app.label, listOf(26, 31, 36)[s.textSize], Modifier.weight(1f, fill = false), tint(vm, s, app), maxLines = 1)
                        val opens = vm.opensToday(app)
                        if (opens > 0) T("$opens", 14, Modifier.padding(start = 10.dp, top = 8.dp), Dim)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            s.dock.mapNotNull(vm::app).forEach { app ->
                Box(
                    Modifier.size(60.dp).combinedClickable(
                        onClickLabel = app.label,
                        onLongClick = { show(if (vm.isPhone(app)) Sheet.Contacts else Sheet.Block(app)) },
                        onClick = { vm.open(app) },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    val icon = icon(vm, app)
                    if (icon != null) Image(painterResource(icon), app.label, Modifier.size(28.dp))
                    else T(app.label, 14, maxLines = 1)
                }
            }
        }
    }
}

private fun pattern(p: String) = DateTimeFormatter.ofPattern(p, Locale.ENGLISH)

/** Distracting and currently blocked apps are gray. */
private fun tint(vm: Launcher, s: Saved, app: App): Color =
    if (app.id in s.distracting || blocked(vm, s, app)) Dim else White

private fun blocked(vm: Launcher, s: Saved, app: App) = !vm.isExempt(app) && s.rules[app.id]?.activeUntil(vm.now) != null

private fun icon(vm: Launcher, app: App): Int? {
    val name = (app.pkg + " " + app.label).lowercase(Locale.ROOT)
    fun has(vararg words: String) = words.any { it in name }
    return when {
        vm.isPhone(app) -> R.drawable.ic_phone
        has("calendar", "kalender") -> R.drawable.ic_calendar
        has("gallery", "galeri", "photos") -> R.drawable.ic_gallery
        has("whatsapp", "messag", "telegram", "signal", "pesan") -> R.drawable.ic_chat
        has("camera", "kamera") -> R.drawable.ic_camera
        else -> null
    }
}

@Composable
private fun SearchPage(vm: Launcher, s: Saved, query: String, onQuery: (String) -> Unit, active: Boolean, show: (Sheet) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(active) { if (active) { focus.requestFocus(); keyboard?.show() } else keyboard?.hide() }
    val found = vm.apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp).padding(top = 20.dp)) {
        T("Search apps", 15, color = Gray)
        Field(
            query, onQuery, "Search apps", Modifier.focusRequester(focus),
            keyboard = KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false),
            onDone = { if (query.isNotBlank()) found.firstOrNull()?.let(vm::open) },
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (found.isEmpty()) item { T("No app with that name.", 17, Modifier.padding(top = 12.dp), Gray) }
            items(found, key = { it.id }) { app ->
                Line(
                    app.label, if (blocked(vm, s, app)) "Blocked" else "", 21, tint(vm, s, app),
                    onLongClick = { keyboard?.hide(); show(if (vm.isPhone(app)) Sheet.Contacts else Sheet.Block(app)) },
                ) { vm.open(app) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewsPage(vm: Launcher, s: Saved) {
    val names = s.sources.map { it.name }.toSet()
    val failed = s.sources.filter { vm.newsStatus[it.url] == Launcher.FAILED }
    val shown = vm.news.filter { it.source in names }
    PullToRefreshBox(vm.loadingNews, vm::refreshNews, Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(28.dp, 20.dp, 28.dp, 40.dp)) {
            item {
                T("News", 30)
                T(
                    when {
                        vm.loadingNews -> "Loading headlines"
                        vm.newsTime == 0L -> "Pull down to load headlines."
                        else -> "Updated " + LocalDateTime.ofInstant(Instant.ofEpochMilli(vm.newsTime), ZoneId.systemDefault()).format(pattern("HH:mm, d MMM")) + ". Pull down to refresh."
                    },
                    15, Modifier.padding(bottom = 16.dp), Gray,
                )
            }
            items(shown) { h ->
                Column(Modifier.fillMaxWidth().clickable { vm.openLink(h.link) }.padding(vertical = 13.dp)) {
                    T(h.title, 20)
                    T(h.source, 14, Modifier.padding(top = 4.dp), Gray)
                }
            }
            items(failed) { T("${it.name} couldn't load", 14, Modifier.padding(vertical = 10.dp), Gray) }
        }
    }
}

@Composable
fun GateScreen(vm: Launcher, s: Saved, gate: Gate) {
    BackHandler { vm.closeGate() }
    val app = gate.app
    Column(
        Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        Spacer(Modifier.weight(0.8f))
        when (gate) {
            is Gate.Blocked -> {
                var wait by remember(gate) { mutableIntStateOf(-1) }
                LaunchedEffect(gate, wait >= 0) {
                    while (wait > 0) { delay(1000); wait-- }
                    if (wait == 0) vm.unlockAndOpen(app)
                }
                T(app.label, 21, color = Gray)
                T(if (gate.until == LocalDateTime.MAX) "Always blocked" else "Blocked until " + gate.until.format(pattern("HH:mm")), 44)
                Spacer(Modifier.weight(1.2f))
                Word("Go back", 24) { vm.closeGate() }
                if (s.unlockAllowed) {
                    val left = vm.unlocksLeft()
                    // The wait can outlast the screen timeout.
                    val view = LocalView.current
                    DisposableEffect(wait >= 0) {
                        view.keepScreenOn = wait >= 0
                        onDispose { view.keepScreenOn = false }
                    }
                    when {
                        wait >= 0 -> Word("Unlocking in $wait. Tap to cancel.", 17, color = Gray) { wait = -1 }
                        left > 0 -> Word("Emergency unlock, $left of ${Launcher.UNLOCKS_A_DAY} left today", 17, color = Gray) { wait = Launcher.UNLOCK_WAIT }
                        else -> T("No emergency unlocks left today", 17, Modifier.padding(vertical = 14.dp), Gray)
                    }
                }
            }
            is Gate.Pause -> {
                var left by remember(gate) { mutableIntStateOf(5) }
                LaunchedEffect(gate) { while (left > 0) { delay(1000); left-- } }
                T("Open ${app.label}?", 44)
                T(if (left > 0) "Breathe. $left" else "Breathe.", 24, Modifier.padding(top = 6.dp), Gray)
                Spacer(Modifier.weight(1.2f))
                Word("Cancel", 24) { vm.closeGate() }
                Word(if (left > 0) "You can open it in a moment" else "Open ${app.label}", 17, color = Gray) { if (left == 0) vm.launchApp(app) }
            }
        }
    }
}
