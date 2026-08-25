package com.example.ruralmonitor

import android.content.Context
import android.content.SharedPreferences

class SensorPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("IoTSettings", Context.MODE_PRIVATE)

    val allSensorIds = listOf("temp", "hum", "gas", "air", "sound")

    fun getSensorName(id: String): String {
        return when (id) {
            "temp" -> "Temperatură"
            "hum" -> "Umiditate"
            "gas" -> "Gaz / Fum (MQ-2)"
            "air" -> "Calitate Aer (MQ-135)"
            "sound" -> "Senzor Sunet / Zgomot"
            else -> "Senzor Necunoscut"
        }
    }

    fun isVisible(id: String): Boolean = prefs.getBoolean("visible_$id", true)

    fun setVisible(id: String, value: Boolean) {
        prefs.edit().putBoolean("visible_$id", value).apply()
    }

    fun isAlarmEnabled(id: String): Boolean = prefs.getBoolean("alarm_enable_$id", true)

    fun setAlarmEnabled(id: String, value: Boolean) {
        prefs.edit().putBoolean("alarm_enable_$id", value).apply()
    }

    fun getMaxLimit(id: String): Float {
        val default = when (id) {
            "temp" -> 30f
            "hum" -> 70f
            else -> 9999f
        }
        return prefs.getFloat("limit_max_$id", default)
    }

    fun getMinLimit(id: String): Float {
        val default = when (id) {
            "temp" -> 18f
            "hum" -> 30f
            else -> -9999f
        }
        return prefs.getFloat("limit_min_$id", default)
    }

    fun setLimits(id: String, min: Float, max: Float) {
        prefs.edit()
            .putFloat("limit_min_$id", min)
            .putFloat("limit_max_$id", max)
            .apply()
    }

    // room a sensor is assigned to, e.g. "temp" -> "Living"
    fun setSensorRoom(sensorId: String, roomId: String?) {
        prefs.edit().putString("room_of_$sensorId", roomId).apply()
    }

    fun getSensorRoom(sensorId: String): String? {
        return prefs.getString("room_of_$sensorId", null)
    }

    fun getRoomsList(): Set<String> {
        return prefs.getStringSet("created_rooms", setOf("Implicit")) ?: setOf("Implicit")
    }

    fun addRoom(name: String) {
        val rooms = getRoomsList().toMutableSet()
        rooms.add(name)
        prefs.edit().putStringSet("created_rooms", rooms).apply()
    }
}
