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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * The weather, from Open-Meteo (open-meteo.com, CC BY 4.0). It only gets asked while something shows
 * the weather, and only hears about where within a kilometre or so. The last answer is kept, so
 * there's something to show right away and without a connection.
 */
class WeatherStore(private val context: Context, private val scope: CoroutineScope, private val prefs: Prefs) {
    enum class Trouble { NoLocation, NoConnection }

    /** The last one that was read. */
    var weather by mutableStateOf<Weather?>(null)
        private set
    var trouble by mutableStateOf<Trouble?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    /** The time, in seconds, moving on by itself while someone's watching. */
    var time by mutableLongStateOf(System.currentTimeMillis() / 1000)
        private set

    private val file = AtomicFile(File(context.filesDir, "weather.json"))
    private var asking: Job? = null
    private var asked = 0L

    val canLocate get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    init {
        scope.launch {
            val kept = withContext(Dispatchers.IO) {
                runCatching {
                    val o = JSONObject(String(file.readFully()))
                    Weather.read(o.getJSONObject("answer"), Place(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude")), o.getLong("read"))
                }.getOrNull()
            }
            if (weather == null && prefs.weatherPlace != WeatherPlace.None) {
                val wanted = (prefs.weatherPlace as? WeatherPlace.At)?.place
                weather = kept?.takeIf { !it.isStale(time) && (wanted == null || wanted == it.place) }
            }
        }
    }

    /** Keeps it up to date for as long as this runs. */
    suspend fun watch() {
        while (true) {
            time = System.currentTimeMillis() / 1000
            refresh()
            delay(60_000)
        }
    }

    /** Asks again if the last answer is getting old, or anyway with [force]. */
    fun refresh(force: Boolean = false) {
        if (prefs.weatherPlace == WeatherPlace.None) return
        if (!force) {
            val fresh = weather != null && trouble == null && time - weather!!.readAt in 0 until FreshFor
            if (fresh || time - asked in 0 until RetryAfter || asking?.isActive == true) return
        }
        asked = time
        asking?.cancel()
        asking = scope.launch {
            loading = true
            try {
                read()
            } finally {
                loading = false
            }
        }
    }

    /** Somewhere else. Its weather replaces what's there. */
    fun moveTo(place: WeatherPlace) {
        prefs.weatherPlace = place
        weather = null
        trouble = null
        asking?.cancel()
        file.delete()
        refresh(force = true)
    }

    private suspend fun read() {
        val place = when (val wanted = prefs.weatherPlace) {
            WeatherPlace.None -> return
            is WeatherPlace.At -> wanted.place
            WeatherPlace.Here -> locate() ?: weather?.place ?: run {
                trouble = Trouble.NoLocation
                return
            }
        }
        val at = System.currentTimeMillis() / 1000
        val answer = withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject(get(forecastUrl(place)))
                val read = Weather.read(json, place, at)
                keep(JSONObject().put("name", place.name).put("latitude", place.latitude).put("longitude", place.longitude).put("read", at).put("answer", json))
                read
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
        "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m,snow_depth,is_day" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum" +
        "&minutely_15=precipitation,weather_code&past_minutely_15=4&forecast_minutely_15=16&past_days=1&forecast_days=8&timezone=auto&timeformat=unixtime"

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

    private fun keep(json: JSONObject) {
        val out = file.startWrite()
        try {
            out.write(json.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
        }
    }

    /** About where the phone is. */
    @SuppressLint("MissingPermission") // canLocate looks. The TV app never asks for it.
    private suspend fun locate(): Place? {
        if (!canLocate) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val sources = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER,
        ).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val last = sources.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val found = if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000) last
        else sources.firstNotNullOfOrNull { source -> withTimeoutOrNull(12_000) { ask(manager, source) } } ?: last
        found ?: return null
        val known = weather?.place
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
