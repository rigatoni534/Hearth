package com.example.coffee

import android.content.Context
import android.graphics.drawable.Icon
import androidx.core.content.edit
import com.rigatoni534.betterwidgets.BetterWidgetProvider
import com.rigatoni534.betterwidgets.BetterWidgets
import com.rigatoni534.betterwidgets.Choice
import com.rigatoni534.betterwidgets.Widget
import com.rigatoni534.betterwidgets.action
import com.rigatoni534.betterwidgets.widget

/** Counts cups of coffee. Small, it's a number and a button. Bigger, there's the cup to pick and how long ago the last one was. */
class CoffeeWidgets : BetterWidgetProvider() {
    private fun saved(context: Context) = context.getSharedPreferences("coffee", Context.MODE_PRIVATE)

    override fun content(context: Context, id: String, size: Size): Widget? {
        if (id != "cups") return null
        val cups = saved(context).getInt("cups", 0)
        val last = saved(context).getLong("last", 0)
        val kind = saved(context).getString("kind", "filter")
        return widget {
            column(gap = 10, arrange = "center") {
                row(gap = 12) {
                    icon("cup", 28, "on_primary").background("primary").shape("cookie_7").padding(10)
                    column {
                        text(if (cups == 1) "1 cup" else "$cups cups", "title_large", bold = true)
                        if (last > 0 && size.widthDp >= 200) time(since = last, style = "body", color = "muted")
                    }.weight()
                    button("Drink").tap(action("drink"))
                }
                if (size.heightDp >= 150) {
                    choices(listOf(Choice("filter", "Filter"), Choice("espresso", "Espresso"), Choice("latte", "Latte")), picked = kind).tap(action("kind"))
                }
            }
        }.image("cup", Icon.createWithResource(context, R.drawable.ic_cup))
    }

    override fun action(context: Context, id: String, action: String, value: Any?) {
        val saved = saved(context)
        when (action) {
            "drink" -> saved.edit { putInt("cups", saved.getInt("cups", 0) + 1).putLong("last", System.currentTimeMillis()) }
            "kind" -> saved.edit { putString("kind", value as? String) }
        }
        // Another one of the same widget can be on the homescreen too.
        BetterWidgets.changed(context, id)
    }
}
