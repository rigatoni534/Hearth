package com.rigatoni534.hearth.weather

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** What it's doing outside. [wet] when something's falling. */
enum class Sky(val label: String, val wet: Boolean = false, val snowy: Boolean = false) {
    Clear("Clear"),
    FewClouds("Partly cloudy"),
    Cloudy("Cloudy"),
    Fog("Fog"),
    Drizzle("Light rain", wet = true),
    Rain("Rain", wet = true),
    Downpour("Heavy rain", wet = true),
    Sleet("Sleet", wet = true),
    Snow("Snow", wet = true, snowy = true),
    Blizzard("Heavy snow", wet = true, snowy = true),
    Thunder("Thunderstorms", wet = true);

    /** Whether there are drops, to hear and to feel. */
    val rainy get() = wet && !snowy

    companion object {
        /** From the WMO's code, which every weather service knows. */
        fun of(code: Int): Sky = when (code) {
            0, 1 -> Clear
            2 -> FewClouds
            3 -> Cloudy
            45, 48 -> Fog
            51, 53, 55 -> Drizzle
            56, 57, 66, 67 -> Sleet
            61, 63, 80, 81 -> Rain
            65, 82 -> Downpour
            71, 73, 77, 85 -> Snow
            75, 86 -> Blizzard
            95, 96, 99 -> Thunder
            else -> Cloudy
        }
    }
}

enum class Season {
    Spring, Summer, Autumn, Winter;

    companion object {
        /** South of the equator it's the other way around, and near it, it's always summer. */
        fun at(date: LocalDate, latitude: Double): Season {
            if (abs(latitude) < 18) return Summer
            val north = when (date.monthValue) {
                in 3..5 -> Spring
                in 6..8 -> Summer
                in 9..11 -> Autumn
                else -> Winter
            }
            return if (latitude >= 0) north else entries[(north.ordinal + 2) % 4]
        }
    }
}

/** The light outside. Golden is around sunrise and sunset. */
enum class Light { Day, Golden, Night }

/** Where it's about. */
data class Place(val name: String, val latitude: Double, val longitude: Double)

/** Everything's in °C, km/h, mm and cm. Times are seconds since 1970. */
data class Weather(
    val place: Place,
    val zone: ZoneId,
    val readAt: Long,
    private val measured: Now,
    val quarters: List<Quarter>,
    val hours: List<Hour>,
    val days: List<Day>,
    val air: Air? = null,
    val alerts: List<Alert> = emptyList(),
) {
    data class Now(val time: Long, val temp: Double, val feels: Double, val humidity: Int, val sky: Sky, val day: Boolean, val wind: Double, val gusts: Double, val falling: Double)
    data class Quarter(val time: Long, val falling: Double, val sky: Sky)
    data class Hour(val time: Long, val temp: Double, val feels: Double, val humidity: Int, val sky: Sky, val chance: Int, val falling: Double, val wind: Double, val gusts: Double, val snowDepth: Double, val day: Boolean, val more: More = More()) {
        /** Whether it's likely enough to say so. */
        val wet get() = sky.wet && (chance >= 45 || falling >= 0.3)
    }

    /** What only the full forecast shows. [sight] is in meters, [pressure] in hPa, and [from] is where the wind comes from, in degrees. */
    data class More(val dew: Double = 0.0, val uv: Double = 0.0, val clouds: Int = 0, val sight: Double = 0.0, val pressure: Double = 0.0, val from: Int = 0)

    data class Day(
        val date: LocalDate, val sky: Sky, val high: Double, val low: Double, val sunrise: Long, val sunset: Long, val uv: Double, val chance: Int, val falling: Double,
        val snow: Double = 0.0, val wind: Double = 0.0, val gusts: Double = 0.0, val from: Int = 0,
    )

    /** The hour that [time] is in. */
    fun hour(time: Long): Hour? = hours.lastOrNull { it.time <= time }
    fun hoursOf(date: LocalDate) = hours.filter { clock(it.time).toLocalDate() == date }

    /** How it is at [time]. Measured if that's recent, and what was expected for this hour if there hasn't been a connection for a while. */
    fun at(time: Long): Now {
        if (time - measured.time < 75 * 60) return measured
        val h = hours.lastOrNull { it.time <= time } ?: return measured
        return Now(h.time, h.temp, h.feels, h.humidity, h.sky, h.day, h.wind, h.gusts, h.falling)
    }

    fun clock(time: Long): ZonedDateTime = Instant.ofEpochSecond(time).atZone(zone)
    fun day(time: Long, ahead: Long = 0): Day? = clock(time).toLocalDate().plusDays(ahead).let { d -> days.firstOrNull { it.date == d } }

    fun light(time: Long): Light {
        val today = day(time) ?: return if (at(time).day) Light.Day else Light.Night
        val golden = 45 * 60
        return when {
            abs(time - today.sunrise) < golden || abs(time - today.sunset) < golden -> Light.Golden
            time in today.sunrise..today.sunset -> Light.Day
            else -> Light.Night
        }
    }

    fun season(time: Long) = Season.at(clock(time).toLocalDate(), place.latitude)

    /** Whether there's snow lying around, also after it stopped. */
    fun snowOnGround(time: Long) = (hours.lastOrNull { it.time <= time }?.snowDepth ?: 0.0) >= 0.02

    /** Too old to go by, even as a forecast. */
    fun isStale(time: Long) = hours.none { it.time > time }

    companion object {
        /** Reads what Open-Meteo answered. */
        fun read(json: JSONObject, place: Place, readAt: Long, air: Air? = null, alerts: List<Alert> = emptyList()): Weather {
            val zone = ZoneId.of(json.getString("timezone"))
            val c = json.getJSONObject("current")
            val q = json.getJSONObject("minutely_15")
            val h = json.getJSONObject("hourly")
            val d = json.getJSONObject("daily")
            return Weather(
                place, zone, readAt,
                Now(
                    c.getLong("time"), c.getDouble("temperature_2m"), c.optDouble("apparent_temperature", c.getDouble("temperature_2m")),
                    c.optInt("relative_humidity_2m"), Sky.of(c.optInt("weather_code", 3)), c.optInt("is_day", 1) == 1,
                    c.optDouble("wind_speed_10m", 0.0), c.optDouble("wind_gusts_10m", 0.0), c.optDouble("precipitation", 0.0),
                ),
                q.rows { i -> Quarter(long("time", i), number("precipitation", i), Sky.of(int("weather_code", i, 3))) },
                h.rows { i ->
                    Hour(
                        long("time", i), getJSONArray("temperature_2m").getDouble(i), number("apparent_temperature", i), int("relative_humidity_2m", i),
                        Sky.of(int("weather_code", i, 3)), int("precipitation_probability", i), number("precipitation", i),
                        number("wind_speed_10m", i), number("wind_gusts_10m", i), number("snow_depth", i), int("is_day", i, 1) == 1,
                        More(number("dew_point_2m", i), number("uv_index", i), int("cloud_cover", i), number("visibility", i), number("pressure_msl", i), int("wind_direction_10m", i)),
                    )
                },
                d.rows { i ->
                    val times = long("time", i)
                    Day(
                        // Noon, so a clock that's set forward or back can't make it the day before.
                        Instant.ofEpochSecond(times + 12 * 3600).atZone(zone).toLocalDate(), Sky.of(int("weather_code", i, 3)),
                        getJSONArray("temperature_2m_max").getDouble(i), getJSONArray("temperature_2m_min").getDouble(i),
                        long("sunrise", i), long("sunset", i), number("uv_index_max", i), int("precipitation_probability_max", i), number("precipitation_sum", i),
                        number("snowfall_sum", i), number("wind_speed_10m_max", i), number("wind_gusts_10m_max", i), int("wind_direction_10m_dominant", i),
                    )
                },
                air, alerts,
            )
        }

        /** Rows out of a table that's stored by column. One that misses its main numbers is left out: the last days can be empty. */
        private fun <T> JSONObject.rows(row: JSONObject.(Int) -> T): List<T> =
            (0 until getJSONArray("time").length()).mapNotNull { runCatching { row(it) }.getOrNull() }

        private fun JSONObject.column(name: String): JSONArray? = optJSONArray(name)
        private fun JSONObject.long(name: String, i: Int) = getJSONArray(name).getLong(i)
        private fun JSONObject.number(name: String, i: Int) = column(name)?.optDouble(i, 0.0)?.takeIf { !it.isNaN() } ?: 0.0
        private fun JSONObject.int(name: String, i: Int, otherwise: Int = 0) = column(name)?.optInt(i, otherwise) ?: otherwise
    }
}

/** How clean the air is. [index] is the US one or the European one, whichever the user's country goes by. The rest is in µg/m³, and grains/m³ for pollen. */
data class Air(val index: Int, val us: Boolean, val fine: Double, val coarse: Double, val ozone: Double, val nitrogen: Double, val pollen: List<Pair<String, Double>>) {
    private val steps get() = if (us) listOf(50, 100, 150, 200, 300) else listOf(20, 40, 60, 80, 100)

    /** From 0 (good) to 5. */
    val level get() = steps.indexOfFirst { index <= it }.let { if (it < 0) 5 else it }
    val label get() = (if (us) listOf("Good", "Moderate", "Bad for sensitive groups", "Unhealthy", "Very unhealthy", "Hazardous") else listOf("Good", "Fair", "Moderate", "Poor", "Very poor", "Extremely poor"))[level]

    /** How far along the scale it is, from 0 to 1. */
    val part get() = (index / (if (us) 300f else 100f)).coerceIn(0f, 1f)

    companion object {
        fun read(json: JSONObject, us: Boolean): Air? {
            val c = json.optJSONObject("current") ?: return null
            fun number(name: String) = c.optDouble(name, Double.NaN).takeIf { !it.isNaN() }
            val index = number(if (us) "us_aqi" else "european_aqi") ?: return null
            val pollen = listOf("alder", "birch", "grass", "mugwort", "olive", "ragweed").mapNotNull { name -> number("${name}_pollen")?.takeIf { it >= 1 }?.let { name.replaceFirstChar(Char::uppercase) to it } }
            return Air(index.toInt(), us, number("pm2_5") ?: 0.0, number("pm10") ?: 0.0, number("ozone") ?: 0.0, number("nitrogen_dioxide") ?: 0.0, pollen.sortedByDescending { it.second })
        }
    }
}

/** An official warning, for now only from the US National Weather Service. */
data class Alert(val id: String, val title: String, val about: String, val todo: String, val from: String, val severe: Boolean, val until: Long?) {
    companion object {
        fun read(json: JSONObject): List<Alert> {
            val all = json.optJSONArray("features") ?: return emptyList()
            fun time(text: String?) = text?.let { runCatching { java.time.OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() }
            return (0 until all.length()).mapNotNull { i ->
                val p = all.optJSONObject(i)?.optJSONObject("properties") ?: return@mapNotNull null
                fun text(name: String) = if (p.isNull(name)) "" else p.optString(name)
                if (text("status").let { it.isNotEmpty() && it != "Actual" }) return@mapNotNull null
                Alert(
                    text("id"), text("event").ifEmpty { return@mapNotNull null }, tidy(text("description")), tidy(text("instruction")), text("senderName"),
                    text("severity") in setOf("Extreme", "Severe"), time(text("ends")) ?: time(text("expires")),
                )
                // The same thing is sent again for each update.
            }.distinctBy { it.title }.sortedByDescending { it.severe }
        }

        /** They break their lines for typewriters. */
        private fun tidy(text: String) = text.replace(Regex("(?<!\n)\n(?!\n|\\*)"), " ").trim()
    }
}

/** How far along the moon is: 0 and 1 are a new one, and a half is a full one. */
fun moonOn(date: LocalDate): Float {
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.of(2000, 1, 6), date) % MoonDays
    return (days / MoonDays).toFloat().let { if (it < 0) it + 1 else it }
}

const val MoonDays = 29.530588853

fun moonName(along: Float) = when (along) {
    in 0f..0.03f, in 0.97f..1f -> "New moon"
    in 0.03f..0.22f -> "Waxing crescent"
    in 0.22f..0.28f -> "First quarter"
    in 0.28f..0.47f -> "Waxing gibbous"
    in 0.47f..0.53f -> "Full moon"
    in 0.53f..0.72f -> "Waning gibbous"
    in 0.72f..0.78f -> "Last quarter"
    else -> "Waning crescent"
}

/** Where the wind comes from. */
fun compass(degrees: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[Math.floorMod(Math.round(degrees / 45f), 8)]

fun TempUnit.rain(mm: Double) = if (fahrenheit) "${trim(mm / 25.4, 2)} in" else "${trim(mm, 1)} mm"
fun TempUnit.snow(cm: Double) = if (fahrenheit) "${trim(cm / 2.54, 1)} in" else "${trim(cm, 1)} cm"
fun TempUnit.sight(m: Double) = (if (fahrenheit) m / 1609.344 else m / 1000).let { (if (it >= 10) "${Math.round(it)}" else trim(it, 1)) + if (fahrenheit) " mi" else " km" }
fun TempUnit.pressure(hpa: Double) = if (fahrenheit) "${String.format(java.util.Locale.getDefault(), "%.2f", hpa / 33.8639)} inHg" else "${Math.round(hpa)} hPa"
private fun trim(value: Double, digits: Int) = java.text.NumberFormat.getInstance().apply { maximumFractionDigits = digits }.format(value)
