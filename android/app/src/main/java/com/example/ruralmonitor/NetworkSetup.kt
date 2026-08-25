package com.example.ruralmonitor

import android.content.Context
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object NetworkSetup {

    // set via local.properties (BASE_URL=...)
    private val BASE_URL = BuildConfig.BASE_URL

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val prefs = appContext.getSharedPreferences("IoTSettings", Context.MODE_PRIVATE)
            val token = prefs.getString("auth_token", "") ?: ""

            val requestBuilder = original.newBuilder()
                .addHeader("ngrok-skip-browser-warning", "true")
                .addHeader("x-auth-token", token)
                .method(original.method, original.body)

            chain.proceed(requestBuilder.build())
        }
        .build()

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
