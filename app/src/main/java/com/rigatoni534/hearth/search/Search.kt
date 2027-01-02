package com.rigatoni534.hearth.search

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.annotation.DrawableRes
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.apps.AppEntry
import com.rigatoni534.hearth.apps.IconEntry
import com.rigatoni534.hearth.home.currentBrowser
import com.rigatoni534.hearth.settings.Part
import com.rigatoni534.hearth.settings.SettingsActivity
import com.rigatoni534.hearth.weather.degrees
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Where suggestions for the web come from. */
enum class WebEngine(val label: String) { Google("Google"), Duck("DuckDuckGo"), Off("Off") }

/** Something that's found besides an app. [go] is what touching it does. */
class Find(val id: String, val name: String, val about: String?, @DrawableRes val icon: Int, val image: IconEntry? = null, val also: Also? = null, val go: (Context) -> Unit) {
    /** A second thing it can do, with a button of its own. */
    class Also(@DrawableRes val icon: Int, val name: String, val go: (Context) -> Unit)
}

/** What's found of one kind. */
class Finds(val kind: Kind, val all: List<Find>) {
    enum class Kind(val label: String) { Do("Do"), Shortcuts("In your apps"), Settings("Settings"), People("People"), Files("Files"), Web("On the web") }
}

/** Looks for what someone types, all over the phone. Everything but the web's suggestions stays on it. */
class Search(private val hearth: HearthApp) {
    private val prefs get() = hearth.prefs
    val canRead get() = allowedFiles(hearth)
    val canCall get() = hearth.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    // ---- Right away ----

    /** The apps with [query] in their name, the best ones first. */
    fun apps(apps: List<AppEntry>, query: String): List<AppEntry> {
        val q = query.trim()
        if (q.isEmpty()) return apps
        val ranked = apps.map { it to rank(it.label, q).coerceAtMost(rank(it.ownLabel, q) + 1) }.filter { it.second < NoMatch }.sortedBy { it.second }
        // Typos only count when there's nothing better.
        return if (ranked.any { it.second < Typo }) ranked.filter { it.second < Typo }.map { it.first } else ranked.map { it.first }
    }

    /** Things to do: a timer, the flashlight, a link. */
    fun todo(query: String): Finds? {
        val q = query.trim()
        val low = q.lowercase()
        val all = ArrayList<Find>()
        Link.find(q)?.let { link ->
            val url = if ("://" in q) q else "https://$q"
            all += Find("link", link.value.removePrefix("https://").removePrefix("http://").trimEnd('/'), "Open this page", R.drawable.ic_globe) { it.open(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(currentBrowser(it))) }
        }
        timerIn(low)?.let { s ->
            all += Find("timer", "Start a timer for ${DateUtils.formatElapsedTime(s.toLong())}", null, R.drawable.ic_timer) {
                it.open(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Timer started")
            }
        }
        alarmIn(low)?.let { (h, m) ->
            val at = if (android.text.format.DateFormat.is24HourFormat(hearth)) String.format(Locale.getDefault(), "%d:%02d", h, m) else String.format(Locale.getDefault(), "%d:%02d %s", (h + 11) % 12 + 1, m, if (h < 12) "AM" else "PM")
            all += Find("alarm", "Set an alarm for $at", null, R.drawable.ic_alarm) {
                it.open(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m).putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Alarm set for $at")
            }
        }
        if (low.length >= 3 && Torch.any { it.startsWith(low) } && hasFlash()) all += Find("torch", if (torch) "Turn the flashlight off" else "Turn the flashlight on", null, R.drawable.ic_flashlight) { flip() }
        if (low.length >= 4 && ("weather".startsWith(low) || "forecast".startsWith(low))) hearth.weather.weather?.let { w ->
            val now = w.at(hearth.weather.time)
            all += Find("weather", "${prefs.weatherUnit.degrees(now.temperature)} and ${now.sky.label.lowercase()}", w.place.name, R.drawable.ic_sun) { it.startActivity(Intent(it, com.rigatoni534.hearth.MainActivity::class.java).putExtra(com.rigatoni534.hearth.MainActivity.Show, com.rigatoni534.hearth.MainActivity.ShowWeather)) }
        }
        return all.takeIf { it.isNotEmpty() }?.let { Finds(Finds.Kind.Do, it) }
    }

    /** Pages of Android's settings, and Hearth's own. */
    fun settings(query: String): Finds? {
        val q = query.trim().lowercase()
        if (q.length < 2) return null
        val words = q.split(' ').filter { it.isNotBlank() && it !in Filler }.ifEmpty { return null }
        fun rank(all: List<String>, name: String): Int = when {
            name.lowercase().startsWith(q) -> 0
            words.all { w -> all.any { it.startsWith(w) } } -> if (words.any { w -> name.lowercase().split(' ').any { it.startsWith(w) } }) 1 else 2
            else -> NoMatch
        }
        val android = SettingsPages.map { it to rank(it.words, it.name) }.filter { it.second < NoMatch }.sortedBy { it.second }.map { it.first }
            .filter { Intent(it.action).resolveActivity(hearth.packageManager) != null }
            .map { page -> Find("set:${page.name}", page.name, "Android settings", R.drawable.ms_settings) { it.open(Intent(page.action)) } }
        val own = Part.entries.map { it to rank((it.title + " " + it.about + " hearth").lowercase().split(' ', ','), it.title) }.filter { it.second < NoMatch }.sortedBy { it.second }.map { it.first }
            .map { part -> Find("hearth:${part.name}", part.title, "Hearth settings", part.icon) { it.startActivity(Intent(it, SettingsActivity::class.java).putExtra(SettingsActivity.Open, part.name)) } }
        return (android.take(3) + own.take(2)).takeIf { it.isNotEmpty() }?.let { Finds(Finds.Kind.Settings, it) }
    }

    // ---- In a moment ----

    /** What apps let people do straight away, like a new chat. */
    suspend fun shortcuts(query: String, shown: List<AppEntry>): Finds? = withContext(Dispatchers.IO) {
        val launcher = hearth.getSystemService(LauncherApps::class.java)
        if (query.trim().length < 2 || !launcher.hasShortcutHostPermission()) return@withContext null
        val q = query.trim()
        val best = shown.take(1).map { it.component.packageName }.toSet()
        val found = runCatching {
            launcher.getShortcuts(
                LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST),
                Process.myUserHandle(),
            ).orEmpty()
        }.getOrDefault(emptyList()).filter { it.isEnabled }.mapNotNull { info ->
            val name = (info.shortLabel ?: info.longLabel)?.toString() ?: return@mapNotNull null
            val at = rank(name, q).takeIf { it < Typo } ?: if (info.`package` in best) Typo else return@mapNotNull null
            info to at
        }.sortedWith(compareBy({ it.second }, { it.first.rank })).take(4).map { it.first }
        found.map { info ->
            ensureActive()
            val entry = hearth.shortcuts.entry(info)
            Find("short:${entry.key}", entry.label, hearth.apps.ofPackage(info.`package`)?.label, R.drawable.ms_extension, entry) { hearth.shortcuts.open(entry, Rect()) }
        }.takeIf { it.isNotEmpty() }?.let { Finds(Finds.Kind.Shortcuts, it) }
    }

    @SuppressLint("MissingPermission")
    suspend fun people(query: String): Finds? = withContext(Dispatchers.IO) {
        if (!prefs.searchPeople || !canCall || query.trim().length < 2) return@withContext null
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        val columns = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.HAS_PHONE_NUMBER)
        val all = ArrayList<Find>()
        runCatching {
            hearth.contentResolver.query(uri, columns, null, null, "${ContactsContract.Contacts.STARRED} DESC, ${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY}")?.use { c ->
                while (c.moveToNext() && all.size < 4) {
                    val id = c.getLong(0)
                    val card = ContactsContract.Contacts.getLookupUri(id, c.getString(1))
                    val number = if (c.getInt(3) > 0) numberOf(id) else null
                    all += Find(
                        "who:$id", c.getString(2) ?: continue, number, R.drawable.ic_person,
                        also = number?.let { n -> Find.Also(R.drawable.ic_call, "Call") { it.open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null))) } },
                    ) { it.open(Intent(Intent.ACTION_VIEW, card)) }
                }
            }
        }.onFailure { Log.w("Hearth", "Contacts couldn't be read: ${it.javaClass.simpleName}") }
        all.takeIf { it.isNotEmpty() }?.let { Finds(Finds.Kind.People, it) }
    }

    private fun numberOf(id: Long): String? = hearth.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf("$id"), "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
    )?.use { if (it.moveToFirst()) it.getString(0) else null }

    suspend fun files(query: String): Finds? = withContext(Dispatchers.IO) {
        val words = query.trim().split(' ').filter { it.isNotBlank() }
        if (!prefs.searchFiles || !canRead || query.trim().length < 3) return@withContext null
        val table = MediaStore.Files.getContentUri("external")
        val m = MediaStore.Files.FileColumns.DISPLAY_NAME
        val columns = arrayOf(MediaStore.Files.FileColumns._ID, m, MediaStore.Files.FileColumns.MIME_TYPE, MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.DATE_MODIFIED)
        val all = ArrayList<Find>()
        runCatching {
            hearth.contentResolver.query(
                table, columns, words.joinToString(" AND ") { "$m LIKE ? ESCAPE '!'" } + " AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL",
                words.map { "%${it.replace("!", "!!").replace("%", "!%").replace("_", "!_")}%" }.toTypedArray(), "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )?.use { c ->
                while (c.moveToNext() && all.size < 5) {
                    val uri = ContentUris.withAppendedId(table, c.getLong(0))
                    val type = c.getString(2)
                    val about = Formatter.formatShortFileSize(hearth, c.getLong(3)) + " · " + DateUtils.getRelativeTimeSpanString(c.getLong(4) * 1000)
                    val icon = when (type.substringBefore('/')) { "image", "video" -> R.drawable.ic_picture; "audio" -> R.drawable.ms_music_note_fill; else -> R.drawable.ic_file }
                    all += Find("file:${c.getLong(0)}", c.getString(1) ?: continue, about, icon) {
                        it.open(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                }
            }
        }.onFailure { Log.w("Hearth", "Files couldn't be read: ${it.javaClass.simpleName}") }
        all.takeIf { it.isNotEmpty() }?.let { Finds(Finds.Kind.Files, it) }
    }

    /** What's asked of the web: [query] itself first, then what others ask that starts like it. */
    fun web(query: String, suggested: List<String>): Finds {
        val q = query.trim()
        val all = (listOf(q) + suggested).distinctBy { it.lowercase() }.take(6)
        return Finds(Finds.Kind.Web, all.mapIndexed { i, one -> Find("web:$i", one, if (i == 0) "Search with ${browserName()}" else null, R.drawable.ms_search) { it.searchWeb(one) } } +
            Find("store", "“$q” in the Play Store", null, R.drawable.ic_store) { it.open(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(q)}&c=apps"))) })
    }

    private fun browserName() = hearth.apps.ofPackage(currentBrowser(hearth))?.label ?: "your browser"

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2 || prefs.searchWeb == WebEngine.Off) return@withContext emptyList()
        val asked = URLEncoder.encode(q, "UTF-8")
        val language = Locale.getDefault().language
        runCatching {
            // Both answer like ["cat",["cat videos","cat food"]].
            val url = if (prefs.searchWeb == WebEngine.Duck) "https://duckduckgo.com/ac/?type=list&q=$asked" else "https://suggestqueries.google.com/complete/search?client=firefox&hl=$language&q=$asked"
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            connection.setRequestProperty("User-Agent", "Hearth")
            try {
                check(connection.responseCode == 200)
                // Google says which letters it uses, and it isn't always UTF-8.
                val letters = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(connection.contentType.orEmpty())?.groupValues?.get(1)
                readSuggestions(connection.inputStream.readBytes().toString(letters?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8))
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    // ---- The flashlight ----

    private val cameras = hearth.getSystemService(CameraManager::class.java)
    private var torch = false
    private val flash: String? by lazy {
        runCatching { cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull().also { found ->
            if (found != null) cameras.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == found) torch = enabled
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
    }

    private fun hasFlash() = flash != null
    private fun flip() {
        runCatching { cameras.setTorchMode(flash ?: return, !torch) }.onFailure { Toast.makeText(hearth, "The camera's busy", Toast.LENGTH_SHORT).show() }
    }

    fun copy(text: String) {
        hearth.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Answer", text))
        // Newer Androids say so themselves.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(hearth, "Copied", Toast.LENGTH_SHORT).show()
    }

    private companion object {
        val Torch = listOf("flashlight", "torch")
        val Filler = setOf("settings", "setting", "the", "turn", "on", "off", "change", "open", "my")
        val Link = Regex("^(https?://\\S+|(?:[a-z0-9-]+\\.)+(?:com|org|net|io|dev|app|gov|edu|co|me|tv|gg|uk|de|fr|es|it|nl|ca|au|jp|us|eu|info|xyz|ai|ly)(?:/\\S*)?)$", RegexOption.IGNORE_CASE)
    }
}

internal const val Typo = 4
internal const val NoMatch = 5

/** How well [name] goes with [q], from 0 (starts with it) to [NoMatch]. */
internal fun rank(name: String, q: String): Int {
    val words = name.split(' ', '-', '.', '_').filter { it.isNotEmpty() }
    return when {
        name.startsWith(q, ignoreCase = true) -> 0
        words.any { it.startsWith(q, ignoreCase = true) } -> 1
        q.length >= 2 && words.size >= 2 && words.joinToString("") { it.take(1) }.startsWith(q, ignoreCase = true) -> 2
        name.replace(" ", "").contains(q.replace(" ", ""), ignoreCase = true) -> 3
        q.length >= 4 && (words + name).any { closeTo(it.take(q.length + 1).lowercase(), q.lowercase()) } -> Typo
        else -> NoMatch
    }
}

/** One letter wrong, missing, too many, or two swapped. [name] may go on after it. */
internal fun closeTo(name: String, q: String): Boolean {
    var i = 0
    while (i < minOf(name.length, q.length) && name[i] == q[i]) i++
    if (i == q.length) return true
    val n = name.drop(i)
    val r = q.drop(i)
    return n.drop(1).startsWith(r.drop(1)) || n.startsWith(r.drop(1)) || n.drop(1).startsWith(r) || n.length >= 2 && r.length >= 2 && n[0] == r[1] && n[1] == r[0] && n.drop(2).startsWith(r.drop(2))
}

internal fun readSuggestions(answer: String): List<String> = JSONArray(answer).optJSONArray(1)?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty().filter { it.isNotBlank() }

/** "timer 5 min", "1h 30m timer": in seconds. */
internal fun timerIn(q: String): Int? {
    if (!Regex("\\btimer\\b").containsMatchIn(q)) return null
    val parts = Regex("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)?\\b").findAll(q).toList()
    if (parts.isEmpty()) return null
    val s = parts.sumOf { it.groupValues[1].toDouble() * when (it.groupValues[2].firstOrNull()) { 'h' -> 3600; 's' -> 1; else -> 60 } }
    return s.toInt().takeIf { it in 1..86_400 }
}

/** "alarm 7:30", "wake me at 6 am": hour and minute. */
internal fun alarmIn(q: String): Pair<Int, Int>? {
    if (!Regex("\\b(alarm|wake)\\b").containsMatchIn(q)) return null
    val (h, m, half) = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a|p)?\\b").find(q)?.destructured ?: return null
    val hour = h.toInt().let { if (half.startsWith("p") && it < 12) it + 12 else if (half.startsWith("a") && it == 12) 0 else it }
    val minute = m.ifEmpty { "0" }.toInt()
    return if (hour in 0..23 && minute in 0..59) hour to minute else null
}

fun allowedFiles(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
    else context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

/** With the browser that the user picked, and with whichever search engine that one uses. */
private fun Context.searchWeb(q: String) {
    val browser = currentBrowser(this)
    val find = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).setPackage(browser)
    if (browser != null && find.resolveActivity(packageManager) != null) open(find)
    else open(Intent(Intent.ACTION_VIEW, Uri.parse("https://${if (hearthSearch == WebEngine.Duck) "duckduckgo.com/" else "www.google.com/search"}?q=${Uri.encode(q)}")))
}

private val Context.hearthSearch get() = (applicationContext as HearthApp).prefs.searchWeb

private fun Context.open(intent: Intent, done: String? = null) {
    try {
        startActivity(if (this is Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (done != null) Toast.makeText(this, done, Toast.LENGTH_SHORT).show()
    } catch (e: RuntimeException) {
        // There's no app for it, or it doesn't let others in.
        Log.i("Hearth", "Nothing opened ${intent.action}: $e")
        Toast.makeText(this, "No app here can open that", Toast.LENGTH_SHORT).show()
    }
}
