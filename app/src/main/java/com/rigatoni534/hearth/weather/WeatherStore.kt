package com.rigatoni534.hearth.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.hearth.Prefs
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * The weather in all of the user's places, from Open-Meteo (open-meteo.com, CC BY 4.0). It only gets asked while something
 * shows the weather, or for the notifications that are on, and only hears about where within a kilometre or so. The last
 * answers are kept, so there's something to show right away and without a connection.
 */
class WeatherStore(private val context: Context, private val scope: CoroutineScope, private val prefs: Prefs) {
    enum class Trouble { NoLocation, NoConnection }

    /** The time, in seconds, moving on by itself while someone's watching. */
    var time by mutableLongStateOf(System.currentTimeMillis() / 1000)
        private set

    private val folder = File(context.filesDir, "weather")
    private val all = HashMap<String, PlaceWeather>()

    init {
        // There was only one place before 1.1.0.
        if (prefs.weatherPlaces.isEmpty() && prefs.weatherPlace != WeatherPlace.None) prefs.weatherPlaces = listOf(prefs.weatherPlace)
    }

    /** The weather in [place], as it's known now. */
    fun of(place: WeatherPlace): PlaceWeather = all.getOrPut(place.encode()) { PlaceWeather(place) }

    /** The place that the homescreen shows. */
    val home get() = of(prefs.weatherPlace)
    val places: List<WeatherPlace> get() = prefs.weatherPlaces
    val weather get() = home.weather
    val trouble get() = home.trouble
    val loading get() = home.loading

    val canLocate get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Keeps the home one up to date for as long as this runs, and what [others] there are to see. */
    suspend fun watch(others: () -> Collection<WeatherPlace> = { emptyList() }) {
        while (true) {
            time = System.currentTimeMillis() / 1000
            refresh()
            others().forEach { of(it).refresh() }
            delay(60_000)
        }
    }

    fun refresh(force: Boolean = false) = home.refresh(force)

    /** [place] is the home one from now on. */
    fun moveTo(place: WeatherPlace) {
        add(place)
        prefs.weatherPlace = place
        refresh()
    }

    fun add(place: WeatherPlace) {
        if (place == WeatherPlace.None) return
        if (place !in places) prefs.weatherPlaces = places + place
        if (prefs.weatherPlace == WeatherPlace.None) prefs.weatherPlace = place
    }

    fun remove(place: WeatherPlace) {
        prefs.weatherPlaces = places - place
        prefs.weatherTold -= place.encode()
        if (prefs.weatherPlace == place) prefs.weatherPlace = places.firstOrNull() ?: WeatherPlace.None
        all.remove(place.encode())?.forget()
    }

    fun move(from: Int, to: Int) {
        if (from !in places.indices || to !in places.indices) return
        prefs.weatherPlaces = places.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** The weather in one place. */
    @Stable
    inner class PlaceWeather internal constructor(val where: WeatherPlace) {
        /** The last one that was read. */
        var weather by mutableStateOf<Weather?>(null)
            private set
        var trouble by mutableStateOf<Trouble?>(null)
            private set
        var loading by mutableStateOf(false)
            private set

        private val file = AtomicFile(File(folder, where.encode().substringBeforeLast('|').replace('|', '_') + ".json"))
        private var asking: Job? = null
        private var asked = 0L
        private val kept: Job? = if (where == WeatherPlace.None) null else scope.launch {
            val old = withContext(Dispatchers.IO) {
                runCatching {
                    val o = JSONObject(String(file.readFully()))
                    understand(o, Place(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude")), o.getLong("read"))
                }.getOrNull()
            }
            if (weather == null) weather = old?.takeIf { !it.isStale(System.currentTimeMillis() / 1000) }
        }

        /** Short enough for a small space. */
        val name: String get() = weather?.place?.name?.substringBefore(", ") ?: (where as? WeatherPlace.At)?.place?.name?.substringBefore(", ") ?: "Where you are"

        private val fresh get() = weather.let { it != null && trouble == null && System.currentTimeMillis() / 1000 - it.readAt in 0 until FreshFor }

        /** Asks again if the last answer is getting old, or anyway with [force]. */
        fun refresh(force: Boolean = false) {
            if (where == WeatherPlace.None) return
            val now = System.currentTimeMillis() / 1000
            if (!force && (fresh || now - asked in 0 until RetryAfter || asking?.isActive == true)) return
            asked = now
            asking?.cancel()
            asking = scope.launch {
                kept?.join()
                // What was kept can still be new enough.
                if (!force && fresh) return@launch
                loading = true
                try {
                    read()
                } finally {
                    loading = false
                }
            }
        }

        /** The same, and waits for it. */
        suspend fun refreshed(force: Boolean = false): Weather? {
            refresh(force)
            asking?.join()
            return weather
        }

        private suspend fun read() {
            val place = when (where) {
                WeatherPlace.None -> return
                is WeatherPlace.At -> where.place
                WeatherPlace.Here -> locate(weather?.place) ?: weather?.place ?: run {
                    trouble = Trouble.NoLocation
                    return
                }
            }
            val at = System.currentTimeMillis() / 1000
            val answer = withContext(Dispatchers.IO) {
                coroutineScope {
                    // Without these two there's still a forecast.
                    val air = async { runCatching { JSONObject(get(airUrl(place))) }.getOrNull() }
                    val alerts = async { if (inAmerica(place)) runCatching { JSONObject(get("https://api.weather.gov/alerts/active?point=${near(place.latitude)},${near(place.longitude)}")) }.getOrNull() else null }
                    runCatching {
                        val json = JSONObject().put("name", place.name).put("latitude", place.latitude).put("longitude", place.longitude).put("read", at)
                            .put("answer", JSONObject(get(forecastUrl(place)))).put("air", air.await()).put("alerts", alerts.await())
                        val read = understand(json, place, at)
                        keep(json)
                        read
                    }
                }
            }
            answer.onSuccess {
                time = at
                weather = it
                trouble = null
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                // Not the address: that has where it is in it.
                Log.w("Hearth", "The weather couldn't be read: ${it.javaClass.simpleName}")
                trouble = Trouble.NoConnection
            }
        }

        private fun understand(o: JSONObject, place: Place, at: Long) =
            Weather.read(o.getJSONObject("answer"), place, at, o.optJSONObject("air")?.let { Air.read(it, usesAmericanIndex()) }, o.optJSONObject("alerts")?.let(Alert::read).orEmpty())

        private fun keep(json: JSONObject) {
            folder.mkdirs()
            val out = file.startWrite()
            try {
                out.write(json.toString().toByteArray())
                file.finishWrite(out)
            } catch (e: java.io.IOException) {
                file.failWrite(out)
            }
        }

        internal fun forget() {
            asking?.cancel()
            file.delete()
        }
    }

    private fun usesAmericanIndex() = Locale.getDefault().country in setOf("US", "CA", "MX", "")

    /** About where the National Weather Service knows things: the states, Alaska, Hawaii, Puerto Rico. */
    private fun inAmerica(p: Place) = p.latitude in 13.0..72.0 && p.longitude in -180.0..-64.0

    /** Towns and cities called something like [name]. Null when there's no connection. */
    suspend fun search(name: String): List<Place>? = withContext(Dispatchers.IO) {
        runCatching {
            val language = Locale.getDefault().language
            val found = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=8&format=json&language=$language&name=${URLEncoder.encode(name.trim(), "UTF-8")}")).optJSONArray("results")
            (0 until (found?.length() ?: 0)).map { i ->
                val o = found!!.getJSONObject(i)
                val where = listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() && it != o.getString("name") }.distinct()
                Place((listOf(o.getString("name")) + where).joinToString(", "), o.getDouble("latitude"), o.getDouble("longitude"))
            }
        }.getOrNull()
    }

    private fun forecastUrl(p: Place) = "https://api.open-meteo.com/v1/forecast?latitude=${near(p.latitude)}&longitude=${near(p.longitude)}" +
        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m,wind_gusts_10m,precipitation" +
        "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m,snow_depth,is_day,dew_point_2m,uv_index,cloud_cover,visibility,pressure_msl,wind_direction_10m" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant" +
        "&minutely_15=precipitation,weather_code&past_minutely_15=4&forecast_minutely_15=16&past_days=1&forecast_days=10&timezone=auto&timeformat=unixtime"

    private fun airUrl(p: Place) = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${near(p.latitude)}&longitude=${near(p.longitude)}" +
        "&current=us_aqi,european_aqi,pm2_5,pm10,ozone,nitrogen_dioxide,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen&timezone=auto&timeformat=unixtime"

    /** Within a kilometre or so. The weather's the same, and nobody needs to know the street. */
    private fun near(degrees: Double) = String.format(Locale.ROOT, "%.2f", degrees)

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "Hearth")
        try {
            check(connection.responseCode == 200) { "It answered ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** About where the phone is. */
    @SuppressLint("MissingPermission") // canLocate looks. The TV app never asks for it.
    private suspend fun locate(known: Place?): Place? {
        if (!canLocate) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val sources = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER,
        ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val last = sources.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val found = if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000) last
        else sources.firstNotNullOfOrNull { source -> withTimeoutOrNull(12_000) { ask(manager, source) } } ?: last
        found ?: return null
        // Still about the same place, so it still has the same name.
        if (known != null && near(known.latitude) == near(found.latitude) && near(known.longitude) == near(found.longitude)) return known
        return Place(nameOf(found), found.latitude, found.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun ask(manager: LocationManager, source: String): Location? = suspendCancellableCoroutine { answer ->
        val stop = CancellationSignal()
        answer.invokeOnCancellation { stop.cancel() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.getCurrentLocation(source, stop, context.mainExecutor) { if (answer.isActive) answer.resume(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(source, { if (answer.isActive) answer.resume(it) }, context.mainLooper)
        }
    }

    private suspend fun nameOf(at: Location): String = withContext(Dispatchers.IO) {
        runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context).getFromLocation(near(at.latitude).toDouble(), near(at.longitude).toDouble(), 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        }.getOrNull() ?: "Here"
    }

    private companion object {
        /** In seconds. Open-Meteo has something new every 15 minutes. */
        const val FreshFor = 20 * 60L
        const val RetryAfter = 60L
    }
}

/** Where the weather's from. */
sealed interface WeatherPlace {
    /** Not picked yet. */
    data object None : WeatherPlace

    /** Wherever the phone is. */
    data object Here : WeatherPlace
    data class At(val place: Place) : WeatherPlace

    fun encode() = when (this) {
        None -> ""
        Here -> "here"
        is At -> "${place.latitude}|${place.longitude}|${place.name}"
    }

    companion object {
        fun decode(text: String): WeatherPlace? = when (text) {
            "" -> None
            "here" -> Here
            else -> text.split('|', limit = 3).let { p ->
                val latitude = p.getOrNull(0)?.toDoubleOrNull()
                val longitude = p.getOrNull(1)?.toDoubleOrNull()
                if (latitude == null || longitude == null || p.size < 3) null else At(Place(p[2], latitude, longitude))
            }
        }
    }
}

enum class TempUnit(val label: String) {
    Auto("Auto"), Celsius("°C"), Fahrenheit("°F");

    val fahrenheit get() = this == Fahrenheit || this == Auto && Locale.getDefault().country in setOf("US", "BS", "BZ", "KY", "PW", "LR", "FM", "MH")
}

/** Degrees the way the user reads them. */
fun TempUnit.degrees(celsius: Double) = "${Math.round(if (fahrenheit) celsius * 9 / 5 + 32 else celsius)}°"
fun TempUnit.speed(kmh: Double) = if (fahrenheit) "${Math.round(kmh / 1.609)} mph" else "${Math.round(kmh)} km/h"
