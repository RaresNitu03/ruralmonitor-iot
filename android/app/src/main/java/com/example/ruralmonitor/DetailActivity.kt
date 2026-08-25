package com.example.ruralmonitor

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.ValueFormatter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

class DetailActivity : AppCompatActivity() {

    private lateinit var chart: LineChart
    private lateinit var txtValue: TextView

    private lateinit var btnInfo: Button
    private lateinit var btnRefresh: Button

    private lateinit var btn1h: TextView
    private lateinit var btn1d: TextView
    private lateinit var btn30d: TextView

    private lateinit var sensorPrefs: SensorPrefs

    private var currentSensorId = ""
    private var currentSensorType = ""
    private var currentPeriod = "1h"

    private val handler = Handler(Looper.getMainLooper())
    private val LIVE_UPDATE_DELAY = 3000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)

        sensorPrefs = SensorPrefs(this)

        currentSensorId = intent.getStringExtra("ID") ?: "esp32-001"
        val title = intent.getStringExtra("TITLE") ?: "Senzor"
        val unit = intent.getStringExtra("UNIT") ?: ""

        currentSensorType = when {
            title.lowercase().contains("temp") -> "temperature"
            title.lowercase().contains("umid") -> "humidity"
            title.lowercase().contains("gaz") -> "mq2"
            title.lowercase().contains("aer") -> "mq135"
            title.lowercase().contains("zgomot") -> "sound"
            else -> "temperature"
        }

        findViewById<TextView>(R.id.detailTitle).text = title
        findViewById<TextView>(R.id.detailUnit).text = unit
        txtValue = findViewById(R.id.detailValue)
        chart = findViewById(R.id.chartSensor)

        btnInfo = findViewById(R.id.btnInfo)
        btnRefresh = findViewById(R.id.btnRefresh)

        btn1h = findViewById(R.id.btn1h)
        btn1d = findViewById(R.id.btn1d)
        btn30d = findViewById(R.id.btn30d)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        setupChart()
        updateButtonStyles("1h")

        btn1h.setOnClickListener { switchPeriod("1h") }
        btn1d.setOnClickListener { switchPeriod("1d") }
        btn30d.setOnClickListener { switchPeriod("30d") }

        btnInfo.setOnClickListener { showInfoDialog(title) }

        btnRefresh.setOnClickListener {
            loadHistory()
            fetchLatestValue()
            Toast.makeText(this, "Date actualizate!", Toast.LENGTH_SHORT).show()
        }

        startLiveUpdates()
        loadHistory()
    }

    private fun showInfoDialog(sensorTitle: String) {

        val (message, icon) = when (currentSensorType) {
            "temperature" -> {
                val minTemp = sensorPrefs.getMinLimit("temp")
                val maxTemp = sensorPrefs.getMaxLimit("temp")

                val msg = "🌡️ Interpretare Temperatură (Configurată):\n\n" +
                        "• Sub ${minTemp}°C: Răcoare\n" +
                        "• ${minTemp}°C - ${maxTemp}°C: Optim\n" +
                        "• Peste ${maxTemp}°C: Cald"
                Pair(msg, android.R.drawable.ic_menu_info_details)
            }
            "humidity" -> {
                val minHumid = sensorPrefs.getMinLimit("hum")
                val maxHumid = sensorPrefs.getMaxLimit("hum")

                val msg = "💧 Interpretare Umiditate (Configurată):\n\n" +
                        "• Sub ${minHumid}%: Aer Uscat\n" +
                        "• ${minHumid}% - ${maxHumid}%: Optim\n" +
                        "• Peste ${maxHumid}%: Umed"
                Pair(msg, android.R.drawable.ic_menu_info_details)
            }
            "mq2" -> Pair(
                "🔥 Interpretare Gaz (MQ2):\n\n• 0 - 200: Aer Curat\n• 200 - 500: Prezență slabă\n• Peste 500: PERICOL!",
                android.R.drawable.stat_sys_warning
            )
            "mq135" -> Pair(
                "💨 Calitate Aer (MQ135):\n\n• 0 - 100: Excelent\n• 100 - 300: Bun\n• Peste 300: Poluat",
                android.R.drawable.ic_menu_info_details
            )
            "sound" -> Pair(
                "🔊 Nivel Zgomot:\n\n• 0: Liniște\n• 1: Zgomot detectat",
                android.R.drawable.ic_lock_silent_mode_off
            )
            else -> Pair("Nu există informații.", android.R.drawable.ic_dialog_info)
        }

        AlertDialog.Builder(this)
            .setTitle(sensorTitle)
            .setMessage(message)
            .setIcon(icon)
            .setPositiveButton("Am înțeles", null)
            .show()
    }

    private fun updateButtonStyles(activePeriod: String) {
        val activeColor = Color.parseColor("#1976D2")
        val inactiveColor = Color.parseColor("#90A4AE")

        fun applyStyle(tv: TextView, isActive: Boolean) {
            if (isActive) {
                tv.setTextColor(activeColor)
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                tv.setTextColor(inactiveColor)
                tv.setTypeface(null, Typeface.NORMAL)
            }
        }
        applyStyle(btn1h, activePeriod == "1h")
        applyStyle(btn1d, activePeriod == "1d")
        applyStyle(btn30d, activePeriod == "30d")
    }

    private fun setupChart() {
        chart.description.isEnabled = false
        chart.axisRight.isEnabled = false
        chart.setTouchEnabled(true)
        chart.setPinchZoom(true)

        chart.setNoDataText("Se încarcă datele...")
        chart.setNoDataTextColor(Color.parseColor("#1976D2"))
        chart.setNoDataTextTypeface(Typeface.DEFAULT_BOLD)

        chart.legend.isEnabled = false
        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            setDrawGridLines(false)
            granularity = 1f
            textColor = Color.DKGRAY
        }
        chart.axisLeft.textColor = Color.DKGRAY
    }

    private fun switchPeriod(period: String) {
        currentPeriod = period
        updateButtonStyles(period)

        // clear immediately so MPAndroidChart shows the "loading" text
        chart.clear()
        chart.setNoDataText("Se încarcă datele...")
        chart.fitScreen()

        loadHistory()
    }

    private fun startLiveUpdates() {
        handler.post(object : Runnable {
            override fun run() {
                fetchLatestValue()
                handler.postDelayed(this, LIVE_UPDATE_DELAY)
            }
        })
    }

    private fun fetchLatestValue() {
        lifecycleScope.launch {
            try {
                val data = NetworkSetup.api.getLatestReading(currentSensorId)
                val value = when (currentSensorType) {
                    "temperature" -> data.temperature
                    "humidity" -> data.humidity
                    "mq2" -> data.mq2?.toFloat()
                    "mq135" -> data.mq135?.toFloat()
                    "sound" -> data.sound?.toFloat()
                    else -> null
                }
                value?.let { txtValue.text = String.format("%.1f", it) }
            } catch (_: Exception) {}
        }
    }

    private fun loadHistory() {
        lifecycleScope.launch {
            try {
                val list = NetworkSetup.api.getHistory(currentSensorId, currentPeriod)
                drawChart(list)
            } catch (_: Exception) { }
        }
    }

    private fun drawChart(data: List<SensorData>) {
        val sorted = data.sortedBy { it.timestamp }
        val nowSeconds = System.currentTimeMillis() / 1000f
        val startSeconds = when (currentPeriod) {
            "1h" -> nowSeconds - 3600f
            "1d" -> nowSeconds - 86400f
            "30d" -> nowSeconds - 2592000f
            else -> nowSeconds - 3600f
        }

        val targetPoints = if (currentPeriod == "1h") 120 else 240
        val step = (sorted.size / targetPoints).coerceAtLeast(1)
        val entries = ArrayList<Entry>()

        for (i in sorted.indices step step) {
            val item = sorted[i]
            val x = item.timestamp.toFloat()
            if (x < startSeconds) continue

            val y = when (currentSensorType) {
                "temperature" -> item.temperature
                "humidity" -> item.humidity
                "mq2" -> item.mq2?.toFloat()
                "mq135" -> item.mq135?.toFloat()
                "sound" -> item.sound?.toFloat()
                else -> null
            } ?: continue
            entries.add(Entry(x, round1(y)))
        }

        if (entries.isEmpty()) { chart.clear(); return }

        chart.xAxis.valueFormatter = object : ValueFormatter() {
            private val sdfHour = SimpleDateFormat("HH:mm", Locale.getDefault())
            private val sdfDay = SimpleDateFormat("dd MMM", Locale.getDefault())
            override fun getFormattedValue(value: Float): String {
                val date = Date(value.toLong() * 1000)
                return if (currentPeriod == "30d") sdfDay.format(date) else sdfHour.format(date)
            }
        }

        val minVal = entries.minOf { it.y }
        val maxVal = entries.maxOf { it.y }
        val padding = if ((maxVal - minVal) == 0f) 1f else (maxVal - minVal) * 0.15f

        chart.axisLeft.axisMinimum = minVal - padding
        chart.axisLeft.axisMaximum = maxVal + padding
        chart.axisLeft.removeAllLimitLines()

        val limitMax = LimitLine(maxVal, "Max: %.1f".format(maxVal)).apply {
            lineWidth = 1f; lineColor = Color.RED; textColor = Color.RED
            enableDashedLine(10f, 10f, 0f)
        }
        chart.axisLeft.addLimitLine(limitMax)

        val limitMin = LimitLine(minVal, "Min: %.1f".format(minVal)).apply {
            lineWidth = 1f; lineColor = Color.BLUE; textColor = Color.BLUE
            enableDashedLine(10f, 10f, 0f)
        }
        chart.axisLeft.addLimitLine(limitMin)

        val dataSet = LineDataSet(entries, "Valori").apply {
            color = Color.parseColor("#1976D2")
            valueTextColor = Color.BLACK
            lineWidth = 2.5f

            setDrawCircles(currentPeriod == "1h")
            if (currentPeriod == "1h") {
                circleRadius = 4f
                setCircleColor(Color.parseColor("#1976D2"))
                setDrawCircleHole(false)
            }

            setDrawFilled(true)
            fillColor = Color.parseColor("#BBDEFB")
            fillAlpha = 100

            mode = LineDataSet.Mode.LINEAR

            setDrawValues(false)
        }

        chart.data = LineData(dataSet)

        chart.xAxis.axisMinimum = startSeconds
        chart.xAxis.axisMaximum = nowSeconds

        chart.invalidate()
    }

    private fun round1(v: Float) = (v * 10).roundToInt() / 10f

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
