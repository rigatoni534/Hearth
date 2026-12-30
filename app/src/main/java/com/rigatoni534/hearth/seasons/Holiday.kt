package com.rigatoni534.hearth.seasons

import com.rigatoni534.hearth.weather.Season
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The days that get their own shapes and decorations. */
enum class Holiday(val label: String) {
    NewYear("New Year"),
    Valentines("Valentine's"),
    StPatricks("St. Patrick's"),
    Easter("Easter"),
    Independence("4th of July"),
    Halloween("Halloween"),
    Thanksgiving("Thanksgiving"),
    Christmas("Christmas");

    companion object {
        /** What's celebrated on [date], or a bit before. Two of them are only for the [country] US. */
        fun on(date: LocalDate, country: String): Holiday? {
            val day = date.monthValue * 100 + date.dayOfMonth
            val easter = easter(date.year)
            val thanksgiving = LocalDate.of(date.year, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
            return when {
                day >= 1231 || day <= 102 -> NewYear
                day in 1210..1230 -> Christmas
                day in 212..214 -> Valentines
                day in 316..317 -> StPatricks
                date in easter.minusDays(6)..easter.plusDays(1) -> Easter
                day in 1018..1031 -> Halloween
                country == "US" && day in 702..705 -> Independence
                country == "US" && date in thanksgiving.minusDays(4)..thanksgiving.plusDays(1) -> Thanksgiving
                else -> null
            }
        }

        /** The first Sunday after the first full moon of spring, as churches count it. */
        fun easter(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val n = h + l - 7 * m + 114
            return LocalDate.of(year, n / 31, n % 31 + 1)
        }
    }
}

/** A choice between what the calendar says, nothing, and always the same. */
sealed interface Pick<out T> {
    data object Auto : Pick<Nothing>
    data object Off : Pick<Nothing>
    data class Always<T>(val it: T) : Pick<T>
}

fun <T> Pick<T>.or(auto: () -> T?): T? = when (this) {
    Pick.Auto -> auto()
    Pick.Off -> null
    is Pick.Always -> it
}

/** What shapes to mix in now. A holiday goes before the season. */
internal fun costumes(season: Season?, holiday: Holiday?): List<Costume> = when (holiday) {
    Holiday.NewYear -> listOf(Costumes.Star, Costumes.Clock)
    Holiday.Valentines -> listOf(Costumes.Heart)
    Holiday.StPatricks -> listOf(Costumes.Shamrock)
    Holiday.Easter -> listOf(Costumes.Egg, Costumes.Bunny)
    Holiday.Independence -> listOf(Costumes.Star)
    Holiday.Halloween -> listOf(Costumes.JackOLantern, Costumes.Ghost, Costumes.CandyCorn)
    Holiday.Thanksgiving -> listOf(Costumes.Pumpkin, Costumes.MapleLeaf, Costumes.Acorn)
    Holiday.Christmas -> listOf(Costumes.Ornament, Costumes.Tree, Costumes.Gift, Costumes.Snowflake)
    null -> when (season) {
        Season.Spring -> listOf(Costumes.Blossom, Costumes.Leaf, Costumes.Butterfly)
        Season.Summer -> listOf(Costumes.Sun, Costumes.Watermelon, Costumes.BeachBall)
        Season.Autumn -> listOf(Costumes.MapleLeaf, Costumes.Acorn, Costumes.Pumpkin)
        Season.Winter -> listOf(Costumes.Snowflake)
        null -> emptyList()
    }
}
