package com.example.ruralmonitor

data class SensorItem(
    val id: String,
    var title: String,
    var value: String,
    var unit: String,
    var statusLevel: Int // 0 = green, 1 = yellow, 2 = red
)
