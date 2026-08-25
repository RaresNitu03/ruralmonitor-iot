package com.example.ruralmonitor

data class SensorData(
    val timestamp: Long,
    val temperature: Float?,
    val humidity: Float?,
    val sound: Int?,
    val mq135: Int?,
    val mq2: Int?
)
