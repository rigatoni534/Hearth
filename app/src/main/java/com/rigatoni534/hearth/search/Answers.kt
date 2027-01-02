package com.rigatoni534.hearth.search

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/** Something that can be answered right away: [text] is the answer, and [asked] what it's the answer to. */
data class Answer(val asked: String, val text: String)

/** Sums, units and what time it is somewhere, all without a connection. Null when it isn't any of those. */
fun answerTo(query: String, now: ZonedDateTime = ZonedDateTime.now(), clock24: Boolean = false, locale: Locale = Locale.getDefault()): Answer? {
    val q = query.trim().removeSuffix("=").removeSuffix("?").trim().removePrefix("what is ").removePrefix("What is ").removePrefix("what's ").removePrefix("What's ").trim()
    if (q.length < 2 || q.length > 120) return null
    return clockIn(q, now, clock24) ?: convert(q, locale) ?: sum(q, locale)?.let { Answer(pretty(q), number(it, locale)) }
}

// ---- Sums ----

private fun pretty(q: String) = q.replace("*", " × ").replace("/", " ÷ ").replace(Regex("\\s+"), " ")

/** What [q] adds up to, or null when it isn't a sum. Just a number isn't one. */
internal fun sum(q: String, locale: Locale = Locale.getDefault()): Double? {
    val commas = DecimalFormatSymbols.getInstance(locale).decimalSeparator == ','
    var text = q.lowercase().replace('×', '*').replace('÷', '/').replace('−', '-').replace('–', '-').replace("**", "^").replace("√", "sqrt").replace("π", "pi")
        .replace(Regex("(\\d)\\s*x\\s*(?=[\\d(.])"), "$1*").replace(Regex("\\btimes\\b"), "*").replace(Regex("\\bplus\\b"), "+").replace(Regex("\\bminus\\b"), "-")
        .replace(Regex("\\bdivided by\\b|\\bover\\b"), "/").replace(Regex("%\\s*of\\b"), "%*").replace(Regex("\\bmod\\b"), "#")
    // Commas are either for thousands or for what's after the point.
    text = if (commas) text.replace(Regex("(?<=\\d)\\.(?=\\d{3}(\\D|$))"), "").replace(',', '.') else text.replace(Regex("(?<=\\d),(?=\\d{3}(\\D|$))"), "")
    if (text.none { it in "+-*/^%!#(" } && !Regex("^(sqrt|root|cbrt|abs|ln|log|a?sin|a?cos|a?tan) ?[\\d.]+$").matches(text) || text.none { it.isDigit() } && "pi" !in text) return null
    val sum = Sum(text)
    return runCatching { sum.all() }.getOrNull()?.takeIf { it.isFinite() && sum.did }
}

private class Sum(text: String) {
    private val t = text.filterNot { it.isWhitespace() }
    private var i = 0

    /** It really calculated something, and it wasn't only a negative number. */
    var did = false

    /** [percent]: it ended in a % that nothing was done with yet. */
    private class Part(val value: Double, val percent: Boolean = false)

    fun all(): Double {
        val out = plus()
        require(i == t.length)
        return out.value
    }

    private fun take(c: Char) = (i < t.length && t[i] == c).also { if (it) i++ }

    private fun plus(): Part {
        var a = times()
        while (true) {
            val sign = if (take('+')) 1 else if (take('-')) -1 else return a
            val b = times()
            did = true
            // 80 + 15% is 15% more.
            a = Part(if (b.percent && !a.percent) a.value * (1 + sign * b.value) else a.value + sign * b.value)
        }
    }

    private fun times(): Part {
        var a = minus()
        while (true) {
            val by = when {
                take('*') -> '*'
                take('/') -> '/'
                take('#') -> '#'
                // 2(3+4) and 2pi
                i < t.length && (t[i] == '(' || t[i].isLetter()) -> '*'
                else -> return a
            }
            val b = minus().value
            did = true
            a = Part(when (by) { '*' -> a.value * b; '/' -> a.value / b; else -> a.value.mod(b) })
        }
    }

    private fun minus(): Part = if (take('-')) minus().let { Part(-it.value, it.percent) } else if (take('+')) minus() else power()

    private fun power(): Part {
        val a = after()
        if (!take('^')) return a
        did = true
        return Part(a.value.pow(minus().value))
    }

    private fun after(): Part {
        var v = one()
        var percent = false
        while (true) {
            if (take('!')) {
                require(v >= 0 && v <= 170 && v % 1 == 0.0)
                v = (1..v.toInt()).fold(1.0) { a, b -> a * b }
                did = true
            } else if (take('%')) {
                v /= 100
                percent = true
                did = true
            } else return Part(v, percent)
        }
    }

    private fun one(): Double {
        if (take('(')) return plus().value.also { if (i < t.length) require(take(')')) }
        val from = i
        while (i < t.length && (t[i].isDigit() || t[i] == '.')) i++
        if (i > from) {
            // 1e6
            if (i + 1 < t.length && t[i] == 'e' && (t[i + 1].isDigit() || t[i + 1] == '-' && i + 2 < t.length && t[i + 2].isDigit())) {
                i += 2
                while (i < t.length && t[i].isDigit()) i++
            }
            return t.substring(from, i).toDouble()
        }
        while (i < t.length && t[i].isLetter()) i++
        val name = t.substring(from, i)
        when (name) {
            "pi" -> return PI
            "e" -> return E
        }
        val of: (Double) -> Double = when (name) {
            "sqrt", "root" -> Math::sqrt
            "cbrt" -> Math::cbrt
            "abs" -> Math::abs
            "ln" -> Math::log
            "log" -> Math::log10
            "round" -> { v -> Math.round(v).toDouble() }
            "floor" -> Math::floor
            "ceil" -> Math::ceil
            // In degrees, like most people mean.
            "sin" -> { v -> Math.sin(Math.toRadians(v)) }
            "cos" -> { v -> Math.cos(Math.toRadians(v)) }
            "tan" -> { v -> Math.tan(Math.toRadians(v)) }
            "asin" -> { v -> Math.toDegrees(Math.asin(v)) }
            "acos" -> { v -> Math.toDegrees(Math.acos(v)) }
            "atan" -> { v -> Math.toDegrees(Math.atan(v)) }
            else -> throw IllegalArgumentException(name)
        }
        did = true
        return of(after().value)
    }
}

/** Up to ten digits, without the crumbs that computers leave. */
internal fun number(value: Double, locale: Locale = Locale.getDefault()): String {
    val signs = DecimalFormatSymbols.getInstance(locale)
    if (value == 0.0) return "0"
    if (abs(value) >= 1e15 || abs(value) < 1e-6) return BigDecimal(value).round(MathContext(6)).stripTrailingZeros().let { b ->
        val zeros = b.precision() - b.scale() - 1
        "${b.movePointLeft(zeros).stripTrailingZeros().toPlainString().replace('.', signs.decimalSeparator)} × 10^$zeros"
    }
    val rounded = BigDecimal(value).round(MathContext(if (abs(value) >= 1e10) 15 else 10, RoundingMode.HALF_EVEN)).stripTrailingZeros().toPlainString()
    val whole = rounded.substringBefore('.').trimStart('-').reversed().chunked(3).joinToString(signs.groupingSeparator.toString()).reversed()
    val rest = rounded.substringAfter('.', "")
    return (if (value < 0) "-" else "") + whole + if (rest.isEmpty()) "" else signs.decimalSeparator + rest
}

// ---- Units ----

private class Measure(val kind: String, val name: String, val size: Double, val offset: Double = 0.0)

private val Units: Map<String, Measure> = buildMap {
    fun add(kind: String, name: String, size: Double, vararg also: String, offset: Double = 0.0) {
        val it = Measure(kind, name, size, offset)
        put(name.lowercase(), it)
        for (other in also) put(other, it)
    }
    add("length", "mm", 0.001, "millimeter", "millimeters", "millimetre", "millimetres")
    add("length", "cm", 0.01, "centimeter", "centimeters", "centimetre", "centimetres")
    add("length", "m", 1.0, "meter", "meters", "metre", "metres")
    add("length", "km", 1000.0, "kilometer", "kilometers", "kilometre", "kilometres", "kms")
    add("length", "in", 0.0254, "inch", "inches", "\"")
    add("length", "ft", 0.3048, "foot", "feet", "'")
    add("length", "yd", 0.9144, "yard", "yards")
    add("length", "mi", 1609.344, "mile", "miles")
    add("weight", "mg", 1e-6, "milligram", "milligrams")
    add("weight", "g", 0.001, "gram", "grams")
    add("weight", "kg", 1.0, "kilo", "kilos", "kilogram", "kilograms", "kgs")
    add("weight", "t", 1000.0, "ton", "tons", "tonne", "tonnes")
    add("weight", "oz", 0.028349523125, "ounce", "ounces")
    add("weight", "lb", 0.45359237, "lbs", "pound", "pounds")
    add("weight", "st", 6.35029318, "stone", "stones")
    add("heat", "°C", 1.0, "c", "celsius", "degrees celsius", "degrees c", offset = 0.0)
    add("heat", "°F", 5.0 / 9, "f", "fahrenheit", "degrees fahrenheit", "degrees f", offset = -32.0)
    add("heat", "K", 1.0, "kelvin", offset = -273.15)
    add("volume", "ml", 0.001, "milliliter", "milliliters", "millilitre", "millilitres")
    add("volume", "cl", 0.01)
    add("volume", "l", 1.0, "liter", "liters", "litre", "litres")
    add("volume", "gal", 3.785411784, "gallon", "gallons")
    add("volume", "qt", 0.946352946, "quart", "quarts")
    add("volume", "pt", 0.473176473, "pint", "pints")
    add("volume", "cups", 0.2365882365, "cup")
    add("volume", "fl oz", 0.0295735295625, "floz", "fluid ounce", "fluid ounces")
    add("volume", "tbsp", 0.01478676478125, "tablespoon", "tablespoons")
    add("volume", "tsp", 0.00492892159375, "teaspoon", "teaspoons")
    add("speed", "km/h", 1.0, "kmh", "kph", "kmph")
    add("speed", "mph", 1.609344, "mi/h")
    add("speed", "m/s", 3.6, "mps")
    add("speed", "kn", 1.852, "knot", "knots")
    add("area", "m²", 1.0, "m2", "sqm", "square meters", "square metres")
    add("area", "ft²", 0.09290304, "ft2", "sqft", "sq ft", "square feet")
    add("area", "ha", 10_000.0, "hectare", "hectares")
    add("area", "acres", 4046.8564224, "acre")
    add("area", "km²", 1e6, "km2", "square kilometers", "square kilometres")
    add("area", "mi²", 2_589_988.110336, "mi2", "square miles")
    add("time", "s", 1.0, "sec", "secs", "second", "seconds")
    add("time", "min", 60.0, "mins", "minute", "minutes")
    add("time", "h", 3600.0, "hr", "hrs", "hour", "hours")
    add("time", "days", 86_400.0, "day")
    add("time", "weeks", 604_800.0, "week")
    add("time", "years", 31_557_600.0, "year")
    for ((n, name) in listOf("B", "KB", "MB", "GB", "TB", "PB").withIndex()) add("data", name, 1000.0.pow(n))
    for ((n, name) in listOf("KiB", "MiB", "GiB", "TiB").withIndex()) add("data", name, 1024.0.pow(n + 1))
}

private val Conversion = Regex("^(-?[\\d.,]*\\d|an?)\\s*([^\\d\\s-].*?)\\s+(?:to|in|into|as|=)\\s+(.+)$", RegexOption.IGNORE_CASE)

private fun convert(q: String, locale: Locale): Answer? {
    val (amount, from, to) = Conversion.find(q)?.destructured ?: return null
    fun unit(name: String) = name.trim().lowercase().let { Units[it] ?: Units[it.removePrefix("°")] }
    val a = unit(from) ?: return null
    val b = unit(to) ?: return null
    if (a.kind != b.kind) return null
    val commas = DecimalFormatSymbols.getInstance(locale).decimalSeparator == ','
    val n = if (amount.lowercase().startsWith("a")) 1.0 else (if (commas) amount.replace(".", "").replace(',', '.') else amount.replace(",", "")).toDoubleOrNull() ?: return null
    val out = (n + a.offset) * a.size / b.size - b.offset
    // Nobody needs ten digits of a mile.
    val short = BigDecimal(out).let { if (abs(out) >= 100) it.setScale(2, RoundingMode.HALF_EVEN) else it.round(MathContext(4, RoundingMode.HALF_EVEN)) }.toDouble()
    return Answer("${number(n, locale)} ${a.name}", "${number(short, locale)} ${b.name}")
}

// ---- The time somewhere ----

private val Zones: Map<String, ZoneId> by lazy {
    val cities = ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }.sorted().associate { it.substringAfterLast('/').replace('_', ' ').lowercase() to ZoneId.of(it) }
    // Big places that no time zone is named after.
    cities + mapOf(
        "san francisco" to "America/Los_Angeles", "la" to "America/Los_Angeles", "seattle" to "America/Los_Angeles", "las vegas" to "America/Los_Angeles", "california" to "America/Los_Angeles",
        "nyc" to "America/New_York", "boston" to "America/New_York", "miami" to "America/New_York", "washington" to "America/New_York", "atlanta" to "America/New_York", "florida" to "America/New_York",
        "houston" to "America/Chicago", "dallas" to "America/Chicago", "austin" to "America/Chicago", "texas" to "America/Chicago",
        "beijing" to "Asia/Shanghai", "china" to "Asia/Shanghai", "japan" to "Asia/Tokyo", "osaka" to "Asia/Tokyo", "korea" to "Asia/Seoul", "south korea" to "Asia/Seoul",
        "delhi" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata", "bangalore" to "Asia/Kolkata", "india" to "Asia/Kolkata", "abu dhabi" to "Asia/Dubai",
        "barcelona" to "Europe/Madrid", "spain" to "Europe/Madrid", "milan" to "Europe/Rome", "naples" to "Europe/Rome", "italy" to "Europe/Rome", "munich" to "Europe/Berlin", "hamburg" to "Europe/Berlin", "germany" to "Europe/Berlin",
        "france" to "Europe/Paris", "uk" to "Europe/London", "england" to "Europe/London", "manchester" to "Europe/London", "rio" to "America/Sao_Paulo", "utc" to "UTC", "gmt" to "UTC",
    ).mapValues { ZoneId.of(it.value) }
}

private val TimeIn = Regex("^(?:(?:the )?time (?:in|at)\\s+(.+)|(.+?)\\s+time)$", RegexOption.IGNORE_CASE)

private fun clockIn(q: String, now: ZonedDateTime, clock24: Boolean): Answer? {
    val found = TimeIn.find(q) ?: return null
    val name = (found.groups[1] ?: found.groups[2])!!.value.trim()
    val there = now.withZoneSameInstant(Zones[name.lowercase()] ?: return null)
    val days = there.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()
    val day = when { days > 0 -> "Tomorrow"; days < 0 -> "Yesterday"; else -> null }
    val city = name.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }.let { if (it.length <= 3) it.uppercase() else it }
    return Answer(listOfNotNull("Time in $city", day).joinToString(" · "), there.format(DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm a", Locale.getDefault())))
}
