package com.example.ruralmonitor

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.switchmaterial.SwitchMaterial

class SettingsAdapter(private val context: android.content.Context) :
    RecyclerView.Adapter<SettingsAdapter.SettingsViewHolder>() {

    private val sensorPrefs = SensorPrefs(context)
    private val sensorIds = sensorPrefs.allSensorIds

    class SettingsViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val lblName: TextView = view.findViewById(R.id.lblSensorName)
        val switchVisible: SwitchMaterial = view.findViewById(R.id.switchVisible)
        val switchAlarm: SwitchMaterial = view.findViewById(R.id.switchAlarm)

        val layoutLimits: LinearLayout = view.findViewById(R.id.layoutLimits)
        val inputMin: EditText = view.findViewById(R.id.inputMin)
        val inputMax: EditText = view.findViewById(R.id.inputMax)
        val btnSave: Button = view.findViewById(R.id.btnSave)

        val txtInfo: TextView = view.findViewById(R.id.txtInfo)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SettingsViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sensor_setting, parent, false)
        return SettingsViewHolder(view)
    }

    override fun onBindViewHolder(holder: SettingsViewHolder, position: Int) {
        val sensorId = sensorIds[position]

        val colorBlue = Color.parseColor("#1976D2")
        val colorGray = Color.parseColor("#BDBDBD")
        val colorWhite = Color.WHITE

        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )

        val thumbColors = intArrayOf(colorBlue, colorGray)
        val trackColors = intArrayOf(
            ColorUtils.setAlphaComponent(colorBlue, 120),
            ColorUtils.setAlphaComponent(colorGray, 120)
        )

        val thumbStateList = ColorStateList(states, thumbColors)
        val trackStateList = ColorStateList(states, trackColors)

        holder.switchVisible.thumbTintList = thumbStateList
        holder.switchVisible.trackTintList = trackStateList

        holder.switchAlarm.thumbTintList = thumbStateList
        holder.switchAlarm.trackTintList = trackStateList

        holder.btnSave.backgroundTintList = ColorStateList.valueOf(colorBlue)
        holder.btnSave.setTextColor(colorWhite)

        holder.lblName.text = sensorPrefs.getSensorName(sensorId)

        holder.switchVisible.isChecked = sensorPrefs.isVisible(sensorId)
        holder.switchVisible.setOnCheckedChangeListener { _, isChecked ->
            sensorPrefs.setVisible(sensorId, isChecked)
        }

        holder.switchAlarm.isChecked = sensorPrefs.isAlarmEnabled(sensorId)
        holder.switchAlarm.setOnCheckedChangeListener { _, isChecked ->
            sensorPrefs.setAlarmEnabled(sensorId, isChecked)
        }

        if (sensorId == "temp" || sensorId == "hum") {
            holder.layoutLimits.visibility = View.VISIBLE
            holder.txtInfo.visibility = View.GONE

            holder.inputMin.setText(sensorPrefs.getMinLimit(sensorId).toString())
            holder.inputMax.setText(sensorPrefs.getMaxLimit(sensorId).toString())

            holder.inputMin.setSelectAllOnFocus(true)
            holder.inputMin.setOnClickListener { holder.inputMin.selectAll() }

            holder.inputMax.setSelectAllOnFocus(true)
            holder.inputMax.setOnClickListener { holder.inputMax.selectAll() }

            holder.btnSave.setOnClickListener {
                val minStr = holder.inputMin.text.toString()
                val maxStr = holder.inputMax.text.toString()

                if (minStr.isNotEmpty() && maxStr.isNotEmpty()) {
                    val minVal = minStr.toFloat()
                    val maxVal = maxStr.toFloat()

                    if (minVal < maxVal) {
                        sensorPrefs.setLimits(sensorId, minVal, maxVal)
                        Toast.makeText(context, "Limitele pentru ${holder.lblName.text} salvate!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Minimul trebuie sa fie mai mic decat Maximul!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else {
            holder.layoutLimits.visibility = View.GONE
            holder.txtInfo.visibility = View.VISIBLE

            if (sensorId == "sound") {
                holder.txtInfo.text = "Alarma se declanșează automat la detectarea zgomotului."
            } else {
                holder.txtInfo.text = "Limitele sunt automate (Semafor)."
            }
        }
    }

    override fun getItemCount() = sensorIds.size
}
