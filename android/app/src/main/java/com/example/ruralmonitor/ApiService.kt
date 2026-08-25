package com.example.ruralmonitor

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("latest/{sensor_id}")
    suspend fun getLatestReading(@Path("sensor_id") sensorId: String): SensorData

    @GET("history/{sensor_id}")
    suspend fun getHistory(
        @Path("sensor_id") sensorId: String,
        @Query("period") period: String
    ): List<SensorData>
}
