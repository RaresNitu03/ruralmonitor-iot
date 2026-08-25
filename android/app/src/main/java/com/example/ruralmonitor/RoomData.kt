package com.example.ruralmonitor

data class RoomData(
    val name: String,
    val sensors: MutableList<SensorItem> = mutableListOf()
)
