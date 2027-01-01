package com.minimallauncher

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/** A menu that slides over whatever is open. */
sealed interface Sheet {
    data class Block(val app: App) : Sheet
    data object Contacts : Sheet
    data object LockHelp : Sheet
    data class EditSource(val source: Source) : Sheet
    data object AddSource : Sheet
}

@Composable
fun Root(vm: Launcher, isDefault: Boolean, askDefault: () -> Unit) {
    val s = vm.saved
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val show = { it: Sheet -> sheet = it }
    LaunchedEffect(vm.homeSignal) { sheet = null }
    MaterialTheme(darkColorScheme(primary = White, background = Color.Black, surface = Color.Black, surfaceContainerHigh = SheetColor, onSurfaceVariant = White)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (s == null) return@Box
            if (!s.setupDone) {
                Setup(vm, s, isDefault, askDefault, show)
            } else {
                // One at a time, so a tap can never reach a page underneath.
                val gate = vm.gate
                val screen = vm.screens.lastOrNull()
                when {
                    gate != null -> GateScreen(vm, s, gate)
                    screen != null -> SettingsScreen(vm, s, screen, isDefault, askDefault, show)
                    else -> Pages(vm, s, show)
                }
            }
            sheet?.let { open ->
                BackHandler { sheet = null }
                SheetContent(vm, s, open) { sheet = null }
            }
        }
    }
}

// First start

@Composable
private fun Setup(vm: Launcher, s: Saved, isDefault: Boolean, askDefault: () -> Unit, show: (Sheet) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler { if (step > 0) step-- }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp).padding(top = 28.dp, bottom = 8.dp),
    ) {
        when (step) {
            0 -> {
                T("Choose 7 apps for Home", 30)
                T("They appear in the order you tap them.", 17, Modifier.padding(top = 4.dp, bottom = 8.dp), Gray)
                Box(Modifier.weight(1f)) { PickList(vm.apps, s.home, 7) { home -> vm.update { it.copy(home = home) } } }
                Word(if (s.home.isEmpty()) "${s.home.size} of 7 chosen" else "Continue with ${s.home.size} of 7", 24, Modifier.fillMaxWidth(), if (s.home.isEmpty()) Gray else White) {
                    if (s.home.isNotEmpty()) step = 1
                }
            }
            1 -> {
                T("Choose apps to block", 30)
                T("Tap an app to pick when it's blocked. You can change this any time in Settings.", 17, Modifier.padding(top = 4.dp, bottom = 8.dp), Gray)
                Box(Modifier.weight(1f)) { RuleList(vm, s, show) }
                Word(if (s.rules.isEmpty()) "Continue without blocking" else "Continue with ${s.rules.size} blocked", 24, Modifier.fillMaxWidth()) { step = 2 }
            }
            else -> {
                Spacer(Modifier.weight(0.8f))
                T("Make this your home screen", 44)
                T("Swipe left for news and right to search all apps. Long-press an empty area for Settings, or an app to block it.", 19, Modifier.padding(top = 12.dp), Gray)
                Spacer(Modifier.weight(1.2f))
                if (!isDefault) Word("Set as default home", 24, Modifier.fillMaxWidth(), onClick = askDefault)
                Word(if (isDefault) "Start" else "Do this later", if (isDefault) 24 else 17, Modifier.fillMaxWidth(), if (isDefault) White else Gray) {
                    vm.update { it.copy(setupDone = true) }
                }
            }
        }
    }
}

/** Picks up to [max] apps, numbered in the order they were tapped. */
@Composable
private fun PickList(apps: List<App>, chosen: List<String>, max: Int, onChange: (List<String>) -> Unit) {
    val installed = apps.map { it.id }.toSet()
    val current = chosen.filter { it in installed }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(apps, key = { it.id }) { app ->
            val place = current.indexOf(app.id)
            Line(app.label, if (place >= 0) "${place + 1}" else "", 21, if (place >= 0 || current.size < max) White else Dim, White) {
                if (place >= 0) onChange(current - app.id) else if (current.size < max) onChange(current + app.id)
            }
        }
    }
}

@Composable
private fun RuleList(vm: Launcher, s: Saved, show: (Sheet) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(vm.apps, key = { it.id }) { app ->
            val rule = s.rules[app.id]
            val exempt = vm.isExempt(app)
            Line(
                app.label, if (exempt) "Never blocked" else rule?.let(::describe) ?: "Off", 21,
                if (exempt) Dim else White, if (rule != null && !exempt) White else Gray,
            ) { if (!vm.isPhone(app)) show(Sheet.Block(app)) }
        }
    }
}

private fun describe(rule: Rule) =
    if (rule.kind == RuleKind.CUSTOM) "${hhmm(rule.from)} to ${hhmm(rule.until)}" else rule.kind.label

// Settings

@Composable
private fun SettingsScreen(vm: Launcher, s: Saved, screen: Screen, isDefault: Boolean, askDefault: () -> Unit, show: (Sheet) -> Unit) {
    val back: () -> Unit = { vm.screens.removeAt(vm.screens.lastIndex) }
    BackHandler(onBack = back)
    when (screen) {
        Screen.SETTINGS -> Page("Home", "Settings", back) {
            val go = { it: Screen -> vm.screens.add(it); Unit }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Line("Home apps", "${s.home.count { vm.app(it) != null }}") { go(Screen.HOME_APPS) }
                    Line("Dock apps", "${s.dock.count { vm.app(it) != null }}") { go(Screen.DOCK_APPS) }
                    Spacer(Modifier.height(18.dp))
                    Line("Blocked apps", "${s.rules.keys.count { vm.app(it) != null }}") { go(Screen.BLOCKED) }
                    Line("Distracting apps", "${s.distracting.count { vm.app(it) != null }}") { go(Screen.DISTRACTING) }
                    Line("Weekly summary") { go(Screen.WEEK) }
                    Spacer(Modifier.height(18.dp))
                    Line("News sources", "${s.sources.size}") { go(Screen.SOURCES) }
                    Spacer(Modifier.height(18.dp))
                    Line("Text size", listOf("Small", "Medium", "Large")[s.textSize]) { vm.update { it.copy(textSize = (it.textSize + 1) % 3) } }
                    Line("Alignment", if (s.centered) "Center" else "Left") { vm.update { it.copy(centered = !it.centered) } }
                    Line("Clock", onOff(s.showClock)) { vm.update { it.copy(showClock = !it.showClock) } }
                    Line("Clock format", if (s.clock24) "24h" else "12h") { vm.update { it.copy(clock24 = !it.clock24) } }
                    if (LockService.supported) {
                        Line("Double tap to lock", onOff(s.doubleTapLock)) { vm.update { it.copy(doubleTapLock = !it.doubleTapLock) } }
                    }
                    Spacer(Modifier.height(18.dp))
                    Line(if (isDefault) "Default home app" else "Set as default home", if (isDefault) "Yes" else "", onClick = askDefault)
                }
            }
        }
        Screen.HOME_APPS -> Page("Settings", "Home apps", back) {
            T("Up to 7, in the order you tap them. Tap a chosen app to remove it.", 16, Modifier.padding(bottom = 8.dp), Gray)
            PickList(vm.apps, s.home, 7) { home -> vm.update { it.copy(home = home) } }
        }
        Screen.DOCK_APPS -> Page("Settings", "Dock apps", back) {
            T("Up to 3, in the order you tap them. Tap a chosen app to remove it.", 16, Modifier.padding(bottom = 8.dp), Gray)
            PickList(vm.apps, s.dock, 3) { dock -> vm.update { it.copy(dock = dock) } }
        }
        Screen.BLOCKED -> Page("Settings", "Blocked apps", back) {
            Line("Emergency unlock", onOff(s.unlockAllowed)) { vm.update { it.copy(unlockAllowed = !it.unlockAllowed) } }
            Spacer(Modifier.height(14.dp))
            RuleList(vm, s, show)
        }
        Screen.DISTRACTING -> Page("Settings", "Distracting apps", back) {
            T("These turn gray and ask you to wait 5 seconds before they open.", 16, Modifier.padding(bottom = 8.dp), Gray)
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(vm.apps, key = { it.id }) { app ->
                    val on = app.id in s.distracting
                    Line(app.label, onOff(on), 21, valueColor = if (on) White else Gray) {
                        vm.update { it.copy(distracting = if (on) it.distracting - app.id else it.distracting + app.id) }
                    }
                }
            }
        }
        Screen.SOURCES -> Page("Settings", "News sources", back) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(s.sources, key = { it.url }) { source ->
                    Line(source.name, vm.newsStatus[source.url].orEmpty()) { show(Sheet.EditSource(source)) }
                }
                item {
                    Spacer(Modifier.height(18.dp))
                    Line("Add a source") { show(Sheet.AddSource) }
                }
            }
        }
        Screen.WEEK -> Page("Settings", "${vm.opensThisWeek().sumOf { it.second }} opens this week", back) {
            val week = vm.opensThisWeek()
            val most = week.firstOrNull()?.second ?: 1
            T("Since Monday, counting apps opened from this launcher.", 16, Modifier.padding(bottom = 12.dp), Gray)
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(week, key = { it.first.id }) { (app, n) ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            T(app.label, 19, Modifier.weight(1f), maxLines = 1)
                            T("$n", 19)
                        }
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth(n / most.toFloat()).height(3.dp).background(White))
                    }
                }
            }
        }
    }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"

// Sheets

@Composable
private fun SheetContent(vm: Launcher, s: Saved, sheet: Sheet, close: () -> Unit) {
    val context = LocalContext.current
    when (sheet) {
        is Sheet.Block -> BlockSheet(vm, s, sheet.app, close)
        Sheet.Contacts -> ContactsSheet(vm, close)
        Sheet.LockHelp -> SheetFrame("Turn on double tap to lock", close) {
            T("Android needs your permission once. Open Accessibility, find Minimal Launcher, and switch it on. It can only turn the screen off.", 17, color = Gray)
            if (Build.VERSION.SDK_INT >= 33) {
                T("If the switch is gray: open App info, tap the three dots, choose Allow restricted settings, then try again.", 17, Modifier.padding(top = 10.dp), Gray)
            }
            Line("Open Accessibility") { close(); vm.start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Open Accessibility in your phone's Settings") }
            Line("Open App info") {
                close()
                vm.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)), "Open App info in your phone's Settings")
            }
            Line("Don't use double tap") { vm.update { it.copy(doubleTapLock = false) }; close() }
        }
        is Sheet.EditSource -> SourceSheet(vm, s, sheet.source, close)
        Sheet.AddSource -> SourceSheet(vm, s, null, close)
    }
}

@Composable
private fun BlockSheet(vm: Launcher, s: Saved, app: App, close: () -> Unit) {
    val context = LocalContext.current
    val rule = s.rules[app.id]
    var custom by remember { mutableStateOf(false) }
    if (app.id in s.exempt) {
        SheetFrame("${app.label} is never blocked", close) {
            Line("Allow blocking") { vm.setExempt(app, false) }
            Line("Close", onClick = close)
        }
        return
    }
    val set = { r: Rule? -> vm.setRule(app, r); close() }
    SheetFrame("Block ${app.label}", close) {
        if (!custom) {
            Line("Always") { set(Rule.always) }
            Line(RuleKind.NIGHTS.label, RuleKind.NIGHTS.detail) { set(Rule.nights) }
            Line(RuleKind.WORK.label, RuleKind.WORK.detail) { set(Rule.work) }
            Line(RuleKind.CUSTOM.label, RuleKind.CUSTOM.detail) { custom = true }
            if (rule != null) Line("Remove block", describe(rule)) { set(null) }
            else Line("Never block this app") { vm.setExempt(app, true); close() }
        } else {
            val old = rule?.takeIf { it.kind == RuleKind.CUSTOM }
            var from by remember { mutableIntStateOf(old?.from ?: (20 * 60)) }
            var until by remember { mutableIntStateOf(old?.until ?: (6 * 60)) }
            var days by remember { mutableStateOf(old?.days ?: Rule.EVERY_DAY) }
            val pick = { start: Int, done: (Int) -> Unit ->
                TimePickerDialog(context, android.R.style.Theme_Material_Dialog_Alert, { _, h, m -> done(h * 60 + m) }, start / 60, start % 60, true).show()
            }
            Line("From", hhmm(from), valueColor = White) { pick(from) { from = it } }
            Line("Until", hhmm(until) + if (until <= from) ", next day" else "", valueColor = White) { pick(until) { until = it } }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEachIndexed { i, name ->
                    val day = i + 1
                    val on = day in days
                    Box(
                        Modifier.weight(1f).height(44.dp).background(if (on) White else SheetColor)
                            .toggleable(on) { days = if (it) days + day else days - day },
                        contentAlignment = Alignment.Center,
                    ) { T(name, 15, color = if (on) Color.Black else Color(0xFFA6A6A6)) }
                }
            }
            Line(if (days.isEmpty()) "Pick at least one day" else "Save rule", color = if (days.isEmpty()) Gray else White) {
                if (days.isNotEmpty()) set(Rule.custom(from, until, days))
            }
        }
    }
}

@Composable
private fun ContactsSheet(vm: Launcher, close: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var contacts by remember { mutableStateOf<List<Contact>?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(allowed) { if (allowed) contacts = vm.favoriteContacts() }
    SheetFrame("Favorite contacts", close) {
        val list = contacts
        when {
            !allowed -> {
                T("Allow contacts to see the people you starred in your phone's contact list.", 17, color = Gray)
                Line("Allow contacts") { ask.launch(Manifest.permission.READ_CONTACTS) }
            }
            list == null -> Unit
            list.isEmpty() -> T("No favorites yet. Star someone in your Contacts app and they appear here.", 17, color = Gray)
            else -> list.take(20).forEach { c ->
                Line(c.name, c.number) { close(); vm.start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.number, null)), "No phone app found") }
            }
        }
    }
}

@Composable
private fun SourceSheet(vm: Launcher, s: Saved, source: Source?, close: () -> Unit) {
    var name by remember { mutableStateOf(source?.name.orEmpty()) }
    var address by remember { mutableStateOf(source?.url.orEmpty()) }
    var problem by remember { mutableStateOf("") }
    fun save() {
        val url = Feed.tidyAddress(address)
        val title = name.trim().ifEmpty { url?.let { Uri.parse(it).host?.removePrefix("www.") }.orEmpty() }
        val others = s.sources.filter { it != source }
        problem = when {
            url == null -> "That doesn't look like a web address."
            others.any { it.url == url } -> "You already have that address."
            others.any { it.name.equals(title, true) } -> "You already have a source with that name."
            else -> ""
        }
        if (url == null || problem.isNotEmpty()) return
        val next = Source(title, url, source?.feed?.takeIf { source.url == url })
        vm.update { st -> st.copy(sources = if (source == null) st.sources + next else st.sources.map { if (it == source) next else it }) }
        vm.refreshNews()
        close()
    }
    SheetFrame(source?.name ?: "Add a source", close) {
        T("Name", 15, color = Gray)
        Field(name, { name = it }, "Name", size = 19, keyboard = KeyboardOptions(imeAction = ImeAction.Next))
        T("Website or feed address", 15, Modifier.padding(top = 14.dp), Gray)
        Field(address, { address = it }, "Website or feed address", size = 19, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), onDone = ::save)
        if (problem.isNotEmpty()) T(problem, 15, Modifier.padding(top = 8.dp))
        Spacer(Modifier.size(8.dp))
        Line("Save", onClick = ::save)
        if (source != null) {
            val at = s.sources.indexOf(source)
            if (at > 0) Line("Move up") {
                vm.update { st -> st.copy(sources = st.sources.toMutableList().apply { add(at - 1, removeAt(at)) }) }
                close()
            }
            Line("Remove") { vm.update { st -> st.copy(sources = st.sources - source) }; close() }
        }
    }
}
