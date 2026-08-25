package com.example.ruralmonitor

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RoomAdapter(
    private var rooms: List<RoomData>,
    private val onSensorClick: (SensorItem) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val TYPE_ROOM_HEADER = 0
    private val TYPE_SENSOR = 1

    // flattened as [room name, sensor, sensor, room name, sensor, ...]
    private var flattenedList: List<Any> = emptyList()

    init {
        updateFlattenedList()
    }

    private fun updateFlattenedList() {
        val newList = mutableListOf<Any>()
        for (room in rooms) {
            if (room.sensors.isNotEmpty()) {
                newList.add(room.name)
                newList.addAll(room.sensors)
            }
        }
        flattenedList = newList
    }

    fun updateData(newRooms: List<RoomData>) {
        this.rooms = newRooms
        updateFlattenedList()
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (flattenedList[position] is String) TYPE_ROOM_HEADER else TYPE_SENSOR
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_ROOM_HEADER) {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_room_header, parent, false)
            RoomHeaderViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_sensor_card, parent, false)
            SensorViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = flattenedList[position]
        if (holder is RoomHeaderViewHolder) {
            holder.roomTitle.text = item as String
        } else if (holder is SensorViewHolder) {
            val sensor = item as SensorItem
            holder.bind(sensor, onSensorClick)
        }
    }

    override fun getItemCount(): Int = flattenedList.size

    class RoomHeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val roomTitle: TextView = view.findViewById(R.id.txtRoomHeader)
    }

    class SensorViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val card = view.findViewById<androidx.cardview.widget.CardView>(R.id.cardViewContainer)
        private val title = view.findViewById<TextView>(R.id.sensorTitle)
        private val value = view.findViewById<TextView>(R.id.sensorValue)
        private val unit = view.findViewById<TextView>(R.id.sensorUnit)

        fun bind(item: SensorItem, onClick: (SensorItem) -> Unit) {
            title.text = item.title
            value.text = item.value
            unit.text = item.unit

            val (bgColor, txtColor) = when (item.statusLevel) {
                2 -> android.graphics.Color.parseColor("#FFEBEE") to android.graphics.Color.parseColor("#C62828")
                1 -> android.graphics.Color.parseColor("#FFFDE7") to android.graphics.Color.parseColor("#F9A825")
                else -> android.graphics.Color.parseColor("#E8F5E9") to android.graphics.Color.parseColor("#2E7D32")
            }

            card.setCardBackgroundColor(bgColor)
            title.setTextColor(txtColor)
            value.setTextColor(txtColor)
            unit.setTextColor(txtColor)

            itemView.setOnClickListener { onClick(item) }
        }
    }
}
