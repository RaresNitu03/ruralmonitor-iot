package com.example.ruralmonitor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ruralmonitor.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sharedPref: SharedPreferences
    private lateinit var sensorPrefs: SensorPrefs
    private lateinit var roomAdapter: RoomAdapter

    private val handler = Handler(Looper.getMainLooper())
    private val REFRESH_INTERVAL: Long = 3000
    private val notifiedSensors = HashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPref = getSharedPreferences("IoTSettings", MODE_PRIVATE)
        sensorPrefs = SensorPrefs(this)

        binding.btnSettings.setOnClickListener {
            startActivity(android.content.Intent(this, SettingsActivity::class.java))
        }

        binding.fabAddRoom.setOnClickListener {
            showAddRoomDialog()
        }

        setupRecyclerView()
        startAutoRefresh()
    }

    private fun setupRecyclerView() {
        roomAdapter = RoomAdapter(emptyList()) { sensorItem ->
            val intent = android.content.Intent(this, DetailActivity::class.java)
            intent.putExtra("ID", "esp32-001")
            intent.putExtra("TITLE", sensorItem.title)
            intent.putExtra("VALUE", sensorItem.value)
            intent.putExtra("UNIT", sensorItem.unit)
            startActivity(intent)
        }

        binding.sensorRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.sensorRecyclerView.adapter = roomAdapter
    }

    private fun startAutoRefresh() {
        handler.post(object : Runnable {
            override fun run() {
                fetchSensorData()
                handler.postDelayed(this, REFRESH_INTERVAL)
            }
        })
    }

    private fun fetchSensorData() {
        lifecycleScope.launch {
            try {
                val data = NetworkSetup.api.getLatestReading("esp32-001")
                binding.txtStatus.text = "Online 🟢"
                updateListData(data)
            } catch (e: Exception) {
                binding.txtStatus.text = "Offline 🔴"
            }
        }
    }

    private fun updateListData(data: SensorData) {
        val allSensors = listOf(
            evaluateTempHum("temp", "TEMPERATURĂ", data.temperature?.toDouble(), "°C"),
            evaluateTempHum("hum", "UMIDITATE", data.humidity?.toDouble(), "%"),
            evaluateGas("gas", "GAZ / FUM", data.mq2?.toDouble()),
            evaluateAirQuality("air", "CALITATE AER", data.mq135?.toDouble()),
            evaluateSound("sound", "ZGOMOT", data.sound?.toDouble())
        ).filter { sensorPrefs.isVisible(it.id) }

        val roomsMap = mutableMapOf<String, MutableList<SensorItem>>()
        val unassignedSensors = mutableListOf<SensorItem>()

        for (sensor in allSensors) {
            val roomName = sensorPrefs.getSensorRoom(sensor.id)
            if (roomName != null) {
                roomsMap.getOrPut(roomName) { mutableListOf() }.add(sensor)
            } else {
                unassignedSensors.add(sensor)
            }
        }

        val finalRoomList = mutableListOf<RoomData>()

        if (unassignedSensors.isNotEmpty()) {
            finalRoomList.add(RoomData("Senzori Nealocați", unassignedSensors))
        }

        // only include rooms that actually got a visible sensor this refresh
        sensorPrefs.getRoomsList().forEach { roomName ->
            val sensorsInRoom = roomsMap[roomName]
            if (sensorsInRoom != null && sensorsInRoom.isNotEmpty()) {
                finalRoomList.add(RoomData(roomName, sensorsInRoom))
            }
        }

        roomAdapter.updateData(finalRoomList)
        checkCustomAlarms(allSensors)
    }

    private fun showAddRoomDialog() {
        val input = EditText(this)
        input.hint = "Ex: Bucătărie, Living..."

        AlertDialog.Builder(this)
            .setTitle("Nume Cameră Nouă")
            .setView(input)
            .setPositiveButton("Pasul următor") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    showAssignSensorsDialog(name)
                }
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun showAssignSensorsDialog(roomName: String) {
        val availableSensors = listOf("temp", "hum", "gas", "air", "sound")
            .filter { sensorPrefs.getSensorRoom(it) == null }
            .map { it to sensorPrefs.getSensorName(it) }

        if (availableSensors.isEmpty()) {
            AlertDialog.Builder(this)
                .setMessage("Toți senzorii sunt deja alocați în alte camere.")
                .setPositiveButton("OK", null).show()
            return
        }

        val sensorDisplayNames = availableSensors.map { it.second }.toTypedArray()
        val checkedItems = BooleanArray(availableSensors.size)

        AlertDialog.Builder(this)
            .setTitle("Alege senzori pentru $roomName")
            .setMultiChoiceItems(sensorDisplayNames, checkedItems) { _, which, isChecked ->
                checkedItems[which] = isChecked
            }
            .setPositiveButton("Finalizează") { _, _ ->
                sensorPrefs.addRoom(roomName)
                for (i in checkedItems.indices) {
                    if (checkedItems[i]) {
                        sensorPrefs.setSensorRoom(availableSensors[i].first, roomName)
                    }
                }
                fetchSensorData()
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun evaluateTempHum(id: String, title: String, value: Double?, unit: String): SensorItem {
        val currentVal = value ?: 0.0
        val displayVal = if (value != null) String.format("%.1f", value) else "--"
        val min = sensorPrefs.getMinLimit(id)
        val max = sensorPrefs.getMaxLimit(id)
        var status = 0
        if (currentVal > max || currentVal < min) status = 2
        else if (currentVal > (max - 2.0) || currentVal < (min + 2.0)) status = 1
        return SensorItem(id, title, displayVal, unit, status)
    }

    private fun evaluateGas(id: String, title: String, value: Double?): SensorItem {
        val currentVal = value ?: 0.0
        val displayVal = if (value != null) String.format("%.0f", value) else "--"
        val status = if (currentVal >= 300) 2 else if (currentVal >= 100) 1 else 0
        return SensorItem(id, title, displayVal, "ppm", status)
    }

    private fun evaluateAirQuality(id: String, title: String, value: Double?): SensorItem {
        val currentVal = value ?: 0.0
        val displayVal = if (value != null) String.format("%.0f", value) else "--"
        val status = if (currentVal < 60) 2 else if (currentVal < 80) 1 else 0
        return SensorItem(id, title, displayVal, "%", status)
    }

    private fun evaluateSound(id: String, title: String, value: Double?): SensorItem {
        val isDetected = value == 1.0
        return SensorItem(id, title, if (isDetected) "DETECTAT" else "Liniște", "", if (isDetected) 2 else 0)
    }

    private fun checkCustomAlarms(sensors: List<SensorItem>) {
        for (sensor in sensors) {
            if (sensor.statusLevel == 2 && sensorPrefs.isAlarmEnabled(sensor.id)) {
                if (!notifiedSensors.contains(sensor.id) && sensor.value != "--") {
                    showNotification(sensor.title, "${sensor.value} ${sensor.unit}")
                    notifiedSensors.add(sensor.id)
                }
            } else notifiedSensors.remove(sensor.id)
        }
    }

    private fun showNotification(title: String, message: String) {
        val channelId = "sensor_alarm_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(channelId, "Alarme", NotificationManager.IMPORTANCE_HIGH))
        }
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠️ CRITIC: $title")
            .setContentText("Pericol: $message")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        nm.notify(title.hashCode(), builder.build())
    }
}
