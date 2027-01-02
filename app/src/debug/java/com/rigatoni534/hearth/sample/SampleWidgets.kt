package com.rigatoni534.hearth.sample

import android.content.Context
import android.graphics.drawable.Icon
import com.rigatoni534.betterwidgets.BetterWidgetProvider
import com.rigatoni534.betterwidgets.Choice
import com.rigatoni534.betterwidgets.Widget
import com.rigatoni534.betterwidgets.action
import com.rigatoni534.betterwidgets.widget
import com.rigatoni534.hearth.R

/** Better Widgets for trying them out, in debug builds only. They're made the way any other app would. */
class SampleWidgets : BetterWidgetProvider() {
    override fun content(context: Context, id: String, size: Size): Widget? = when (id) {
        "stats" -> widget {
            column(gap = 10) {
                row(gap = 12) {
                    icon("sign", 24, "on_tertiary").background("tertiary").shape("cookie_9").padding(10)
                    column {
                        text("$words words", "title_large", bold = true)
                        text("Today", color = "muted")
                    }.weight()
                    button("Add", style = "tonal").tap(action("add"))
                }
                if (size.heightDp >= 200) {
                    bars(listOf(120, 480, 300, 900, 650, 210, words), listOf("M", "T", "W", "T", "F", "S", "S"), marked = 6).weight()
                    choices(Themes, theme).tap(action("theme"))
                }
            }
        }.image("sign", Icon.createWithResource(context, R.drawable.ms_text_fields))
        "parts" -> widget(seed = "#2E7D32") {
            column(gap = 6) {
                time(style = "display", bold = true)
                switch(on, "A switch").tap(action("switch"))
                slider(slid, 0.0, 10.0).tap(action("slide"))
                progress(0.6)
                row(gap = 8) {
                    progress(0.4, circle = true)
                    button("Filled").tap(action("add"))
                    button("Third", style = "tertiary").tap(action("add"))
                    button(image = "sign", style = "tonal").tap(action("add")).describe("A picture")
                }
            }
        }.image("sign", Icon.createWithResource(context, R.drawable.ms_add))
        else -> null
    }

    override fun action(context: Context, id: String, action: String, value: Any?) {
        when (action) {
            "add" -> words += 100
            "theme" -> theme = value as String
            "switch" -> on = value as Boolean
            "slide" -> slid = value as Double
        }
    }

    override fun added(context: Context, id: String, instance: String) {
        known += instance
    }

    override fun removed(context: Context, id: String, instance: String) {
        known -= instance
    }

    companion object {
        @Volatile var words = 700
        @Volatile var theme = "ocean"
        @Volatile var on = false
        @Volatile var slid = 4.0
        @Volatile var known = emptySet<String>()
        private val Themes = listOf(
            Choice("ocean", "Ocean", listOf("#1565C0", "#90CAF9", "#00838F")), Choice("berry", "Berry", listOf("#AD1457", "#F48FB1", "#6A1B9A")),
            Choice("forest", "Forest", listOf("#2E7D32", "#A5D6A7", "#827717")), Choice("night", "Night", listOf("#000000", "#37474F", "#B0BEC5")),
        )
    }
}
