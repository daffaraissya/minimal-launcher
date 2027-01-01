package com.minimallauncher

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class App(val id: String, val label: String) {
    val pkg: String get() = id.substringBefore('/')
}

data class Contact(val name: String, val number: String)

/** What stands between a tap and an app. */
sealed interface Gate {
    val app: App
    data class Blocked(override val app: App, val until: LocalDateTime) : Gate
    data class Pause(override val app: App) : Gate
}

enum class Screen { SETTINGS, HOME_APPS, DOCK_APPS, BLOCKED, DISTRACTING, SOURCES, WEEK }

class Launcher(application: Application) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    private val store = Store(application)
    private val toSave = MutableStateFlow<Saved?>(null)
    private val newsFile = File(application.filesDir, "news.json")

    var saved by mutableStateOf<Saved?>(null); private set
    var apps by mutableStateOf<List<App>>(emptyList()); private set
    var now: LocalDateTime by mutableStateOf(LocalDateTime.now()); private set
    var gate by mutableStateOf<Gate?>(null); private set
    /** Goes up each time the launcher should return to the Home page. */
    var homeSignal by mutableIntStateOf(0); private set
    val screens = mutableStateListOf<Screen>()

    var news by mutableStateOf<List<Headline>>(emptyList()); private set
    var newsTime by mutableStateOf(0L); private set
    var loadingNews by mutableStateOf(false); private set
    /** Source address to how its last load went. */
    val newsStatus = mutableStateMapOf<String, String>()

    private var dialer: String? = null

    /** The tag of a newer release, when there is one. */
    var newVersion by mutableStateOf<String?>(null); private set
    var updateStatus by mutableStateOf(""); private set
    private var lastCheck = 0L
    private val installed = PackageInfoCompat.getLongVersionCode(application.packageManager.getPackageInfo(application.packageName, 0))

    init {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { findApps() }
            val loaded = store.load()
            apps = found
            saved = loaded ?: firstState(found)
            withContext(Dispatchers.IO) { readNews() }?.let { (time, list) -> newsTime = time; news = list }
            toSave.filterNotNull().collect { store.save(it) }
        }
    }

    fun update(change: (Saved) -> Saved) {
        val next = change(saved ?: return)
        saved = next
        toSave.value = next
    }

    fun tick() { now = LocalDateTime.now() }

    fun goHome() {
        gate = null
        screens.clear()
        homeSignal++
    }

    // Apps

    fun reloadApps() {
        viewModelScope.launch { apps = withContext(Dispatchers.IO) { findApps() } }
    }

    private fun findApps(): List<App> {
        val pm = context.packageManager
        dialer = pm.resolveActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")), 0)?.activityInfo?.packageName
            ?.takeIf { it != "android" }
            ?: context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { App(it.activityInfo.packageName + "/" + it.activityInfo.name, it.loadLabel(pm).toString().trim()) }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    private fun firstState(found: List<App>): Saved {
        fun byPackage(vararg names: String) = names.firstNotNullOfOrNull { n -> found.firstOrNull { it.pkg == n } }
        fun byCategory(category: String): App? {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val pkg = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            return found.firstOrNull { it.pkg == pkg }
        }
        val dock = listOfNotNull(
            byPackage("com.whatsapp", "com.whatsapp.w4b"),
            byCategory(Intent.CATEGORY_APP_GALLERY)
                ?: byPackage("com.sec.android.gallery3d", "com.miui.gallery", "com.google.android.apps.photos")
                ?: found.firstOrNull { it.label.contains("gallery", true) || it.label.contains("galeri", true) },
            byCategory(Intent.CATEGORY_APP_CALENDAR)
                ?: byPackage("com.google.android.calendar", "com.samsung.android.calendar")
                ?: found.firstOrNull { it.label.contains("calendar", true) || it.label.contains("kalender", true) },
        ).map { it.id }.distinct()
        return Saved(dock = dock, exempt = setOfNotNull(byPackage("com.google.android.apps.maps")?.id))
    }

    fun app(id: String): App? = apps.firstOrNull { it.id == id }
    fun isPhone(app: App) = app.pkg == dialer
    fun isExempt(app: App) = isPhone(app) || app.id in saved?.exempt.orEmpty()

    fun opensToday(app: App): Int = saved?.opens?.get(now.toLocalDate().toEpochDay())?.get(app.id) ?: 0

    fun opensThisWeek(): List<Pair<App, Int>> {
        val monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
        val totals = HashMap<String, Int>()
        saved?.opens.orEmpty().filterKeys { it >= monday }.values.forEach { day ->
            day.forEach { (id, n) -> totals.merge(id, n, Int::plus) }
        }
        return totals.mapNotNull { (id, n) -> app(id)?.let { it to n } }.sortedByDescending { it.second }
    }

    // Opening and blocking

    fun open(app: App) {
        val s = saved ?: return
        tick()
        val unlocked = (s.unlockedUntil[app.id] ?: 0) > System.currentTimeMillis()
        val until = if (isExempt(app) || unlocked) null else s.rules[app.id]?.activeUntil(now)
        when {
            until != null -> gate = Gate.Blocked(app, until)
            app.id in s.distracting && !unlocked -> gate = Gate.Pause(app)
            else -> launchApp(app)
        }
    }

    /** Emergency unlocks left today, for all apps together. */
    fun unlocksLeft(): Int {
        val s = saved ?: return 0
        return if (s.unlockDay == now.toLocalDate().toEpochDay()) (UNLOCKS_A_DAY - s.unlocksUsed).coerceAtLeast(0) else UNLOCKS_A_DAY
    }

    fun unlockAndOpen(app: App) {
        tick()
        val left = unlocksLeft()
        if (left == 0) return
        val time = System.currentTimeMillis()
        update { s ->
            s.copy(
                unlockedUntil = s.unlockedUntil.filterValues { it > time } + (app.id to time + 5 * 60_000),
                unlockDay = now.toLocalDate().toEpochDay(),
                unlocksUsed = UNLOCKS_A_DAY - left + 1,
            )
        }
        launchApp(app)
    }

    fun launchApp(app: App) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app.pkg, app.id.substringAfter('/')))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (!start(intent, "Couldn't open ${app.label}")) { reloadApps(); return }
        val day = now.toLocalDate().toEpochDay()
        update { s ->
            val counts = s.opens[day].orEmpty()
            s.copy(opens = s.opens.filterKeys { it > day - 14 } + (day to counts + (app.id to (counts[app.id] ?: 0) + 1)))
        }
        goHome()
    }

    fun closeGate() { gate = null }

    fun setRule(app: App, rule: Rule?) = update { s ->
        s.copy(rules = if (rule == null) s.rules - app.id else s.rules + (app.id to rule), unlockedUntil = s.unlockedUntil - app.id)
    }

    fun setExempt(app: App, on: Boolean) = update { s ->
        s.copy(exempt = if (on) s.exempt + app.id else s.exempt - app.id, rules = if (on) s.rules - app.id else s.rules)
    }

    fun start(intent: Intent, failure: String): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(context, failure, Toast.LENGTH_SHORT).show() }.isSuccess

    fun openLink(url: String) {
        if (url.startsWith("http")) start(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "No browser found")
    }

    /** Saves the one number the person chose. Android gives access to that entry only, so no permission is needed. */
    fun addFavorite(chosen: Uri) {
        viewModelScope.launch {
            val columns = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            val contact = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(chosen, columns, null, null, null)?.use { c ->
                        if (c.moveToFirst()) Contact(c.getString(0).orEmpty(), c.getString(1).orEmpty()) else null
                    }
                }.getOrNull()
            }
            if (contact == null || contact.number.isEmpty()) {
                Toast.makeText(context, "Couldn't add that contact", Toast.LENGTH_SHORT).show()
            } else {
                update { s -> s.copy(favorites = (s.favorites + contact).distinct()) }
            }
        }
    }

    // Updates

    fun checkForUpdate(force: Boolean = false) {
        val time = SystemClock.elapsedRealtime()
        if (!force && lastCheck != 0L && time - lastCheck < 12 * 3600_000L) return
        lastCheck = time
        updateStatus = "Checking"
        viewModelScope.launch {
            val tag = withContext(Dispatchers.IO) {
                get(Updates.LATEST, "application/vnd.github+json")?.let { runCatching { JSONObject(it).getString("tag_name") }.getOrNull() }
            }
            val build = tag?.let(Updates::build)
            newVersion = tag.takeIf { build != null && build > installed }
            updateStatus = when {
                build == null -> "Couldn't check"
                newVersion != null -> "Ready to install"
                else -> "Up to date"
            }
        }
    }

    /** The browser downloads the new version and Android asks before installing it over this one. */
    fun getUpdate() { newVersion?.let { openLink(Updates.download(it)) } }

    // News

    fun refreshIfOld() {
        if (System.currentTimeMillis() - newsTime > 30 * 60_000) refreshNews()
    }

    fun refreshNews() {
        val sources = saved?.sources ?: return
        if (loadingNews) return
        loadingNews = true
        viewModelScope.launch {
            try {
                coroutineScope { sources.forEach { source -> launch { load(source) } } }
                if (newsStatus.values.any { it != FAILED }) newsTime = System.currentTimeMillis()
                val time = newsTime
                val list = news
                withContext(Dispatchers.IO) { writeNews(time, list) }
            } finally {
                loadingNews = false
            }
        }
    }

    private suspend fun load(source: Source) {
        val result = withContext(Dispatchers.IO) { runCatching { fetch(source) }.getOrNull() }
        if (result == null) { newsStatus[source.url] = FAILED; return }
        newsStatus[source.url] = if (result.google) "Through Google News" else "Working"
        news = (news.filter { it.source != source.name } + result.items).sortedByDescending { it.time }
        if (!result.google && result.feed != source.feed) {
            update { s -> s.copy(sources = s.sources.map { if (it.url == source.url) it.copy(feed = result.feed) else it }) }
        }
    }

    private class Loaded(val feed: String, val google: Boolean, val items: List<Headline>)

    private fun fetch(source: Source): Loaded? {
        fun from(address: String, body: String?): Loaded? {
            if (body == null || !Feed.isFeed(body)) return null
            val items = Feed.parse(body, source.name).sortedByDescending { it.time }.take(12)
            return if (items.isEmpty()) null else Loaded(address, false, items)
        }
        source.feed?.let { from(it, get(it)) }?.let { return it }
        val page = get(source.url)
        from(source.url, page)?.let { return it }
        page?.let { Feed.discover(it, source.url) }?.let { found -> from(found, get(found))?.let { return it } }
        for (guess in Feed.guesses(source.url.substringBefore('?'))) from(guess, get(guess))?.let { return it }
        val google = Feed.googleNews(source.url)
        return from(google, get(google))?.let { g ->
            Loaded(google, true, g.items.map { it.copy(title = it.title.substringBeforeLast(" - ")) })
        }
    }

    private fun get(address: String, accept: String = FEEDS): String? = runCatching {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", "MinimalLauncher/1.0 (personal RSS reader)")
            c.setRequestProperty("Accept", accept)
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16384)
                while (out.size() < 2_000_000) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            val declared = Regex("charset=\"?([\\w-]+)", RegexOption.IGNORE_CASE).find(c.contentType.orEmpty())
                ?: Regex("encoding=[\"']([\\w-]+)").find(String(bytes, 0, minOf(200, bytes.size), Charsets.ISO_8859_1))
            val charset = declared?.groupValues?.get(1)?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
            String(bytes, charset)
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    private fun writeNews(time: Long, list: List<Headline>) {
        runCatching {
            val items = JSONArray()
            list.forEach { items.put(JSONObject().put("t", it.title).put("l", it.link).put("s", it.source).put("d", it.time)) }
            newsFile.writeText(JSONObject().put("time", time).put("items", items).toString())
        }
    }

    private fun readNews(): Pair<Long, List<Headline>>? = runCatching {
        val o = JSONObject(newsFile.readText())
        val a = o.getJSONArray("items")
        o.getLong("time") to (0 until a.length()).map { i ->
            a.getJSONObject(i).let { Headline(it.getString("t"), it.getString("l"), it.getString("s"), it.getLong("d")) }
        }
    }.getOrNull()

    companion object {
        const val FAILED = "Couldn't load"
        const val UNLOCKS_A_DAY = 5
        const val UNLOCK_WAIT = 30
        private const val FEEDS = "application/rss+xml, application/atom+xml, application/xml, text/html;q=0.8"
    }
}
