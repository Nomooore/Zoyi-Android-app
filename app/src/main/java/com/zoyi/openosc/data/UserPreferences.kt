package com.zoyi.openosc.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight persistent preferences backed by SharedPreferences.
 * Synchronous reads prevent startup theme flicker.
 */
class UserPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("zoyi_openosc_prefs", Context.MODE_PRIVATE)

    var isDarkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()

    var useLanczos: Boolean
        get() = prefs.getBoolean(KEY_USE_LANCZOS, true)
        set(value) = prefs.edit().putBoolean(KEY_USE_LANCZOS, value).apply()

    var steppedZoom: Boolean
        get() = prefs.getBoolean(KEY_STEPPED_ZOOM, false)
        set(value) = prefs.edit().putBoolean(KEY_STEPPED_ZOOM, value).apply()

    var persistenceEnabled: Boolean
        get() = prefs.getBoolean(KEY_PERSISTENCE, false)
        set(value) = prefs.edit().putBoolean(KEY_PERSISTENCE, value).apply()

    var lastWifiHost: String
        get() = prefs.getString(KEY_WIFI_HOST, "192.168.4.1") ?: "192.168.4.1"
        set(value) = prefs.edit().putString(KEY_WIFI_HOST, value).apply()

    var lastWifiPort: Int
        get() = prefs.getInt(KEY_WIFI_PORT, 80)
        set(value) = prefs.edit().putInt(KEY_WIFI_PORT, value).apply()

    var lastBleAddress: String
        get() = prefs.getString(KEY_BLE_ADDR, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BLE_ADDR, value).apply()

    var lastBleName: String
        get() = prefs.getString(KEY_BLE_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BLE_NAME, value).apply()

    companion object {
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_USE_LANCZOS = "use_lanczos"
        private const val KEY_STEPPED_ZOOM = "stepped_zoom"
        private const val KEY_PERSISTENCE = "persistence_enabled"
        private const val KEY_WIFI_HOST = "last_wifi_host"
        private const val KEY_WIFI_PORT = "last_wifi_port"
        private const val KEY_BLE_ADDR = "last_ble_addr"
        private const val KEY_BLE_NAME = "last_ble_name"
    }
}
