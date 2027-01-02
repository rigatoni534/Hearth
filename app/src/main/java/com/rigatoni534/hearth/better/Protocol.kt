package com.rigatoni534.hearth.better

/**
 * Better Widgets: how any app puts a widget on a homescreen that draws it itself. Version 1.
 *
 * The app describes what's in it, and the homescreen draws that in the user's own colors, shapes and
 * glass. Everything an app's developer needs is on the branch `betterwidgets`: keep the two in step. Once an
 * app depends on these names they don't change anymore.
 */
object Protocol {
    const val Version = 1

    /** On an app's provider: it has Better Widgets. They're listed in [Meta]. */
    const val ActionProvider = "com.rigatoni534.betterwidgets.PROVIDER"
    const val Meta = "com.rigatoni534.betterwidgets"

    /** On a homescreen's provider: it shows Better Widgets. */
    const val ActionHost = "com.rigatoni534.betterwidgets.HOST"

    /** On a music app's playback service (Better Together): the homescreen can show what it plays. */
    const val ActionPlayer = "com.rigatoni534.coolintegration.PLAYER"
    const val PlayerId = "player"

    // The homescreen calls the app.
    const val Content = "content"
    const val Action = "action"
    const val Added = "added"
    const val Removed = "removed"

    // The app calls the homescreen.
    const val Hello = "hello"
    const val RequestAdd = "request_add"
}
