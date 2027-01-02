package com.rigatoni534.hearth.search

import android.content.Intent
import android.provider.Settings

/** A page of Android's settings, and the words it's found by. */
internal class SettingsPage(val name: String, val action: String, words: String = "") {
    val words = (name.lowercase().split(' ') + words.split(' ')).filter { it.isNotBlank() }
}

internal val SettingsPages = listOf(
    SettingsPage("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, "wifi internet wireless network"),
    SettingsPage("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, "pair headphones earbuds devices"),
    SettingsPage("Mobile network", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, "data cellular sim 5g 4g lte roaming"),
    SettingsPage("Airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, "flight"),
    SettingsPage("Hotspot and tethering", "android.settings.TETHER_SETTINGS", "share internet"),
    SettingsPage("VPN", Settings.ACTION_VPN_SETTINGS, "private"),
    SettingsPage("Data usage", Settings.ACTION_DATA_USAGE_SETTINGS, "mobile saver"),
    SettingsPage("NFC", Settings.ACTION_NFC_SETTINGS, "contactless pay tap"),
    SettingsPage("Display", Settings.ACTION_DISPLAY_SETTINGS, "screen brightness dark mode theme timeout rotate font size refresh rate"),
    SettingsPage("Night light", "android.settings.NIGHT_DISPLAY_SETTINGS", "blue eye comfort warm"),
    SettingsPage("Sound", Settings.ACTION_SOUND_SETTINGS, "volume ringtone vibrate vibration audio"),
    SettingsPage("Do Not Disturb", "android.settings.ZEN_MODE_SETTINGS", "dnd silent quiet focus modes"),
    SettingsPage("Notifications", "android.settings.NOTIFICATION_SETTINGS", "alerts bubbles"),
    SettingsPage("Battery", Intent.ACTION_POWER_USAGE_SUMMARY, "power charge charging"),
    SettingsPage("Battery saver", Settings.ACTION_BATTERY_SAVER_SETTINGS, "low power"),
    SettingsPage("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "space free clean memory"),
    SettingsPage("Apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, "uninstall permissions applications manage"),
    SettingsPage("Default apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "browser homescreen launcher"),
    SettingsPage("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps"),
    SettingsPage("Security", Settings.ACTION_SECURITY_SETTINGS, "lock fingerprint face pin password unlock"),
    SettingsPage("Privacy", Settings.ACTION_PRIVACY_SETTINGS, "permissions camera microphone"),
    SettingsPage("Accounts", Settings.ACTION_SYNC_SETTINGS, "google sync"),
    SettingsPage("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, "talkback magnify captions vision hearing"),
    SettingsPage("Date and time", Settings.ACTION_DATE_SETTINGS, "clock timezone zone"),
    SettingsPage("Language", Settings.ACTION_LOCALE_SETTINGS, "region translate"),
    SettingsPage("Keyboards", Settings.ACTION_INPUT_METHOD_SETTINGS, "input typing autocorrect pastaboard gboard"),
    SettingsPage("Screen saver", Settings.ACTION_DREAM_SETTINGS, "screensaver dream dock"),
    SettingsPage("Cast", Settings.ACTION_CAST_SETTINGS, "chromecast mirror tv screen"),
    SettingsPage("Printing", Settings.ACTION_PRINT_SETTINGS, "printer"),
    SettingsPage("System update", "android.settings.SYSTEM_UPDATE_SETTINGS", "software upgrade"),
    SettingsPage("About phone", Settings.ACTION_DEVICE_INFO_SETTINGS, "version model build number android imei"),
    SettingsPage("Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "usb wireless debugging adb animation"),
    SettingsPage("Settings", Settings.ACTION_SETTINGS, "android options"),
)
