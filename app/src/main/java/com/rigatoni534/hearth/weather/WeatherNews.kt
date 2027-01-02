package com.rigatoni534.hearth.weather

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.rigatoni534.hearth.HearthApp
import com.rigatoni534.hearth.Prefs
import com.rigatoni534.hearth.R
import com.rigatoni534.hearth.hearth
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Something worth a notification. The same [id] is only told once. */
data class News(val kind: Kind, val id: String, val title: String, val text: String) {
    enum class Kind(val label: String, val icon: Int, val loud: Boolean) {
        Morning("Morning forecast", R.drawable.ic_sun, false),
        Rain("Rain and snow", R.drawable.ic_rain, false),
        Alerts("Warnings", R.drawable.ic_warning, true),
        Changes("Big changes", R.drawable.ic_thermometer, false),
    }
}

/** What to tell about this weather at [time], out of the [wanted] kinds. [morning] is when the day's forecast is due, in minutes after midnight, on the clock where the user is. */
fun Weather.news(time: Long, unit: TempUnit, clock24: Boolean, wanted: Set<News.Kind>, morning: Int, here: ZonedDateTime = clock(time)): List<News> = buildList {
    val now = at(time)
    val date = here.toLocalDate()
    val minute = here.hour * 60 + here.minute
    val today = day(time)
    val tomorrow = day(time, 1)
    fun clockOf(t: Long) = clockText(t, clock24)
    if (News.Kind.Alerts in wanted) for (alert in alerts) if (alert.until == null || alert.until > time) {
        add(News(News.Kind.Alerts, "alert:${alert.id.ifEmpty { alert.title }}", alert.title, alert.todo.ifEmpty { alert.about }))
    }
    // A couple of hours late is fine, for a phone that was off. The evening isn't.
    if (News.Kind.Morning in wanted && today != null && minute - morning in 0..180) {
        val wet = hoursOf(today.date).filter { it.time > time && it.wet }
        val more = when {
            wet.isEmpty() -> "Dry all day"
            else -> "${wet[0].sky.label} from around ${clockOf(wet[0].time)}"
        }
        add(News(News.Kind.Morning, "morning:$date", "${today.sky.label}, ${unit.degrees(today.low)} to ${unit.degrees(today.high)}", "$more. It's ${unit.degrees(now.temp)} now."))
    }
    // Not in the middle of the night.
    if (News.Kind.Rain in wanted && here.hour in 7..21 && !now.sky.wet) {
        val next = quarters.filter { it.time > time - 900 }.take(5)
        val start = next.firstOrNull { it.falling >= 0.1 && it.sky.wet }
        if (start != null && next.firstOrNull().let { it == null || it.falling < 0.05 }) {
            val away = ((start.time - time) / 60).coerceAtLeast(0)
            val what = if (start.sky.snowy) "Snow" else if (start.sky == Sky.Thunder) "A storm" else "Rain"
            val end = hours.firstOrNull { it.time > start.time && !it.wet }
            // One for each few hours: it can stop and start.
            add(News(News.Kind.Rain, "rain:$date:${here.hour / 4}", if (away < 8) "$what any minute now" else "$what in about ${Math.round(away / 5.0) * 5} minutes", if (end == null) "It stays for a while." else "Until around ${clockOf(end.time)}."))
        }
    }
    if (News.Kind.Changes in wanted && here.hour in 17..21 && today != null && tomorrow != null) {
        val change = tomorrow.high - today.high
        val freezes = now.temp > 1 && hours.any { it.time in time..time + 14 * 3600 && it.temp <= 0 }
        when {
            freezes -> add(News(News.Kind.Changes, "change:$date", "Freezing tonight", "Down to ${unit.degrees(hours.filter { it.time in time..time + 14 * 3600 }.minOf { it.temp })}. Mind plants, pipes and the car's windows."))
            change <= -7 -> add(News(News.Kind.Changes, "change:$date", "Much colder tomorrow", "${unit.degrees(tomorrow.high)} at most, after ${unit.degrees(today.high)} today."))
            change >= 7 -> add(News(News.Kind.Changes, "change:$date", "Much warmer tomorrow", "Up to ${unit.degrees(tomorrow.high)}, after ${unit.degrees(today.high)} today."))
        }
    }
}

/** Looks at the weather every half hour or so and tells what the user wants to hear about. Nothing runs while it's all off. */
class WeatherNews(private val hearth: HearthApp) {
    private val prefs get() = hearth.prefs
    private val store = hearth.getSharedPreferences("weather_news", Context.MODE_PRIVATE)
    private val manager = hearth.getSystemService(NotificationManager::class.java)

    val wanted get() = prefs.wanted
    val canTell get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hearth.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Once Hearth starts, and whenever the user changes what they want. */
    fun plan() {
        val jobs = hearth.getSystemService(JobScheduler::class.java)
        val alarms = hearth.getSystemService(AlarmManager::class.java)
        if (wanted.isEmpty()) {
            jobs.cancel(Regular)
            alarms.cancel(ring())
            return
        }
        if (jobs.getPendingJob(Regular) == null) jobs.schedule(
            JobInfo.Builder(Regular, ComponentName(hearth, WeatherJob::class.java)).setPeriodic(30 * 60_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build(),
        )
        if (!prefs.tellMorning) return alarms.cancel(ring())
        val now = ZonedDateTime.now()
        val at = now.with(LocalTime.of(prefs.tellAt / 60, prefs.tellAt % 60)).let { if (it <= now) it.plusDays(1) else it }
        // About that time is enough, and doesn't need a permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), ring())
    }

    private fun ring() = PendingIntent.getBroadcast(hearth, 0, Intent(hearth, WeatherAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** It's morning: reads the weather as soon as there's a connection. */
    internal fun morning() {
        hearth.getSystemService(JobScheduler::class.java).schedule(
            JobInfo.Builder(Once, ComponentName(hearth, WeatherJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(true) }.build(),
        )
        plan()
    }

    suspend fun check() {
        val kinds = wanted
        if (kinds.isEmpty() || !canTell) return
        val weathers = hearth.weather
        val places = weathers.places.filter { it.encode() in prefs.weatherTold }.ifEmpty { listOf(weathers.home.where) }
        val clock24 = android.text.format.DateFormat.is24HourFormat(hearth)
        for (place in places) {
            val at = weathers.of(place)
            val weather = at.refreshed() ?: continue
            val time = System.currentTimeMillis() / 1000
            if (time - weather.readAt > 3 * 3600) continue
            for (news in weather.news(time, prefs.weatherUnit, clock24, kinds, prefs.tellAt, ZonedDateTime.now())) tell(news, place, at.name)
        }
    }

    @SuppressLint("MissingPermission") // canTell looks.
    private fun tell(news: News, place: WeatherPlace, name: String) {
        val key = "${place.encode()}#${news.id}"
        val now = System.currentTimeMillis()
        val told = store.all
        if (key in told) return
        store.edit().apply {
            putLong(key, now)
            for ((old, at) in told) if (now - (at as? Long ?: 0) > 4 * 86_400_000L) remove(old)
        }.apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(
            NotificationChannel("weather_${news.kind.name.lowercase()}", news.kind.label, if (news.kind.loud) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(hearth, key.hashCode(), WeatherActivity.intent(hearth, place), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            // A newer one of the same kind takes the place of the old one. Each warning is its own.
            if (news.kind == News.Kind.Alerts) key else "${place.encode()}#${news.kind}", 1,
            Notification.Builder(hearth, "weather_${news.kind.name.lowercase()}").setSmallIcon(news.kind.icon).setContentTitle(news.title).setContentText(news.text).setSubText(name)
                .setStyle(Notification.BigTextStyle().bigText(news.text)).setContentIntent(open).setAutoCancel(true).setCategory(if (news.kind.loud) Notification.CATEGORY_ALARM else Notification.CATEGORY_STATUS).build(),
        )
    }

    private companion object {
        const val Regular = 41
        const val Once = 42
    }
}

private val Prefs.wanted: Set<News.Kind>
    get() = setOfNotNull(News.Kind.Morning.takeIf { tellMorning }, News.Kind.Rain.takeIf { tellRain }, News.Kind.Alerts.takeIf { tellAlerts }, News.Kind.Changes.takeIf { tellChanges })

class WeatherJob : JobService() {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val running = HashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = scope.launch {
            try {
                hearth.weatherNews.check()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Hearth", "The weather's notifications didn't work", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return true
    }
}

class WeatherAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.hearth.weatherNews.morning()
}
