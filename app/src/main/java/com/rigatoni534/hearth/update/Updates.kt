package com.rigatoni534.hearth.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.rigatoni534.hearth.BuildConfig
import com.rigatoni534.hearth.Prefs
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A Hearth on GitHub that can be installed. */
data class Release(
    val version: String,
    /** What's new, as plain text. */
    val notes: String,
    val apk: String,
    /** What the file has to add up to, or null when GitHub doesn't say. */
    val sha256: String?,
)

/**
 * Updates Hearth by itself: looks at its releases on GitHub, downloads the file for this kind of device and
 * gives it to Android to install. Android only takes one that's signed with the same key as this one.
 */
class Updates(private val context: Context, private val scope: CoroutineScope, private val prefs: Prefs) {
    sealed interface Step {
        data object Resting : Step
        data object Looking : Step
        /** [done] goes from 0 to 1. */
        data class Loading(val done: Float) : Step
        data object Installing : Step
        data class Failed(val why: String) : Step
    }

    /** One that's newer than this one, or null. */
    var release by mutableStateOf<Release?>(null)
        private set
    var step by mutableStateOf<Step>(Step.Resting)
        private set

    /** Whether it's looked and got an answer since Hearth started. */
    var looked by mutableStateOf(false)
        private set

    /** Whether to bring [release] up on the homescreen. */
    val offers get() = release != null && prefs.updateLater != release?.version

    /** It's getting [release]. */
    val busy get() = step is Step.Loading || step == Step.Installing

    /** When to look by itself again. */
    private var next = 0L

    /** The user's in Android's settings, to let Hearth install apps. */
    private var asking = false

    init {
        // Android's answers while it's installing. When it worked there's none: Hearth is already starting again.
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = heard(intent)
        }, IntentFilter(Answer), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Hearth is in front again. Looks for a new one every few hours, if the user wants that. */
    fun back() {
        if (asking) {
            asking = false
            if (context.packageManager.canRequestPackageInstalls()) return install()
        }
        // Android's question can have been left without an answer.
        if (step == Step.Installing) scope.launch {
            delay(20_000)
            if (step == Step.Installing) step = Step.Resting
        }
        if (prefs.updatesAlone && !busy && SystemClock.elapsedRealtime() >= next) look(alone = true)
    }

    /** [alone] is without anyone asking, so it doesn't complain either. */
    fun look(alone: Boolean = false) {
        if (busy || step == Step.Looking) return
        next = SystemClock.elapsedRealtime() + Often
        step = Step.Looking
        scope.launch {
            val then = try {
                val found = newest()?.takeIf { compareVersions(it.version, BuildConfig.VERSION_NAME) > 0 }
                // The user can have started getting the one there was.
                if (!busy) release = found
                looked = true
                Step.Resting
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Hearth", "Couldn't look for updates", e)
                next = SystemClock.elapsedRealtime() + Soon
                if (alone) Step.Resting else Step.Failed(if (e is IOException) "Couldn't reach GitHub. Check your connection." else "GitHub's answer didn't make sense. Try again later.")
            }
            if (step == Step.Looking) step = then
        }
    }

    fun later() {
        prefs.updateLater = release?.version.orEmpty()
    }

    fun install() {
        val new = release ?: return
        if (busy) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            asking = true
            val page = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
            for (one in listOf(page, Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))) {
                if (runCatching { context.startActivity(one.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
            }
            step = Step.Failed("Allow Hearth to install apps in Android's settings first.")
            return
        }
        step = Step.Loading(0f)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { load(new) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Hearth", "The update didn't work", e)
                step = Step.Failed(
                    when (e) {
                        is Damaged -> "The download was damaged. Try again."
                        is IOException -> "The download stopped. Check your connection and try again."
                        else -> "Android couldn't start installing it."
                    },
                )
            }
        }
    }

    private class Damaged : Exception()

    /** Downloads [new] right into Android's installer, and lets it go on when it's all there. */
    private fun load(new: Release) {
        val installer = context.packageManager.packageInstaller
        // Ones that stopped halfway.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        // The button was the question. Android still asks when it wants to.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                val sum = MessageDigest.getInstance("SHA-256")
                open(new.apk) { connection ->
                    val size = connection.contentLengthLong
                    session.openWrite("hearth.apk", 0, size).use { out ->
                        connection.inputStream.use { from ->
                            val some = ByteArray(64 * 1024)
                            var done = 0L
                            var shown = 0
                            while (true) {
                                val n = from.read(some)
                                if (n < 0) break
                                out.write(some, 0, n)
                                sum.update(some, 0, n)
                                done += n
                                val percent = if (size > 0) (done * 100 / size).toInt() else 0
                                if (percent != shown) {
                                    shown = percent
                                    scope.launch { if (step is Step.Loading) step = Step.Loading(percent / 100f) }
                                }
                            }
                            if (size > 0 && done != size) throw IOException("Got $done of $size")
                        }
                        session.fsync(out)
                    }
                }
                val got = sum.digest().joinToString("") { "%02x".format(it) }
                if (new.sha256 != null && !got.equals(new.sha256, ignoreCase = true)) throw Damaged()
                scope.launch { step = Step.Installing }
                val answer = Intent(Answer).setPackage(context.packageName)
                session.commit(PendingIntent.getBroadcast(context, id, answer, PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun heard(intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_SUCCESS) return
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            if (question != null && runCatching { context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
        Log.w("Hearth", "The update wasn't installed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        step = when (status) {
            // The user said no.
            PackageInstaller.STATUS_FAILURE_ABORTED -> Step.Resting
            PackageInstaller.STATUS_FAILURE_STORAGE -> Step.Failed("There isn't enough space for it.")
            PackageInstaller.STATUS_FAILURE_CONFLICT -> Step.Failed("This Hearth was signed with another key. Uninstall it, then install the one from GitHub once.")
            else -> Step.Failed("Android didn't install it.")
        }
    }

    /** The newest release with a file for this kind of device. */
    private suspend fun newest(): Release? = withContext(Dispatchers.IO) {
        open(BuildConfig.UPDATES) { connection ->
            releasesIn(JSONArray(connection.inputStream.bufferedReader().readText()), BuildConfig.TV)
        }.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    }

    private fun <T> open(url: String, use: (HttpURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Hearth")
        try {
            if (connection.responseCode != 200) throw IOException("$url answered ${connection.responseCode}")
            return use(connection)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val Answer = "com.rigatoni534.hearth.INSTALLED"
        const val Often = 6 * 60 * 60 * 1000L

        /** After it couldn't get an answer. */
        const val Soon = 15 * 60 * 1000L
    }
}

/** The ones out of GitHub's list that are published and have a file for a TV, or else for a phone. */
internal fun releasesIn(list: JSONArray, tv: Boolean): List<Release> = (0 until list.length()).map(list::getJSONObject)
    .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }
    .mapNotNull { one ->
        val version = versionOf(one.optString("tag_name")) ?: return@mapNotNull null
        val files = one.optJSONArray("assets") ?: return@mapNotNull null
        val file = (0 until files.length()).map(files::getJSONObject).firstOrNull { it.optString("name") == fileOf(version, tv) } ?: return@mapNotNull null
        Release(version, plain(one.optString("body")), file.getString("browser_download_url"), file.optString("digest").substringAfter("sha256:", "").takeIf { it.length == 64 })
    }

/** What release.yml calls the file. */
internal fun fileOf(version: String, tv: Boolean) = if (tv) "Hearth-TV-$version.apk" else "Hearth-$version.apk"

/** "v0.1.0" is 0.1.0. Anything else isn't one of Hearth's. */
internal fun versionOf(tag: String): String? = Regex("v(\\d+\\.\\d+\\.\\d+)").matchEntire(tag)?.groupValues?.get(1)

/** Release notes without their markup, and without the lines about the files at the end. */
internal fun plain(notes: String): String = notes.lines()
    .filterNot { "SHA-256" in it }
    .joinToString("\n") { it.trim().replace("**", "").replace(Regex("^[-*] "), "• ") }
    .replace(Regex("\n{3,}"), "\n\n").trim()

/** Above 0 when [a] is newer than [b]. */
internal fun compareVersions(a: String, b: String): Int {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    return (0 until maxOf(x.size, y.size)).map { (x.getOrElse(it) { 0 }).compareTo(y.getOrElse(it) { 0 }) }.firstOrNull { it != 0 } ?: 0
}
