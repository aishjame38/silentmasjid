package com.silentmasjid

import android.content.Context
import android.content.SharedPreferences

object Preferences {
    private const val FILE = "silent_masjid"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LATITUDE = "latitude"
    private const val KEY_LONGITUDE = "longitude"
    private const val KEY_RADIUS = "radius"
    private const val KEY_PREVIOUS_RINGER_MODE = "previous_ringer_mode"
    private const val KEY_PREVIOUS_DND_FILTER = "previous_dnd_filter"
    private const val KEY_IS_INSIDE = "is_inside"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setLocation(context: Context, latitude: Double, longitude: Double) {
        prefs(context).edit()
            .putFloat(KEY_LATITUDE, latitude.toFloat())
            .putFloat(KEY_LONGITUDE, longitude.toFloat())
            .apply()
    }

    fun getLocation(context: Context): Pair<Double, Double>? {
        val preferences = prefs(context)
        if (!preferences.contains(KEY_LATITUDE) || !preferences.contains(KEY_LONGITUDE)) return null
        return preferences.getFloat(KEY_LATITUDE, 0f).toDouble() to
            preferences.getFloat(KEY_LONGITUDE, 0f).toDouble()
    }

    fun getRadius(context: Context): Float = prefs(context).getFloat(KEY_RADIUS, 100f)

    fun setRadius(context: Context, radius: Float) {
        prefs(context).edit().putFloat(KEY_RADIUS, radius).apply()
    }

    fun getPreviousRingerMode(context: Context): Int =
        prefs(context).getInt(KEY_PREVIOUS_RINGER_MODE, android.media.AudioManager.RINGER_MODE_NORMAL)

    fun setPreviousRingerMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_PREVIOUS_RINGER_MODE, mode).apply()
    }

    fun getPreviousDndFilter(context: Context): Int =
        prefs(context).getInt(
            KEY_PREVIOUS_DND_FILTER,
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        )

    fun setPreviousDndFilter(context: Context, filter: Int) {
        prefs(context).edit().putInt(KEY_PREVIOUS_DND_FILTER, filter).apply()
    }

    fun isInside(context: Context): Boolean = prefs(context).getBoolean(KEY_IS_INSIDE, false)

    fun setInside(context: Context, inside: Boolean) {
        prefs(context).edit().putBoolean(KEY_IS_INSIDE, inside).apply()
    }
}
