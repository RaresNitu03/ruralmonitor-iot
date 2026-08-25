# Firmware

ESP32 sensor node, PlatformIO project.

## Pins

| Sensor | Pin |
|---|---|
| DHT22 (temperature/humidity) | GPIO 4 |
| MQ-2 (gas/smoke) | GPIO 34 |
| MQ-135 (air quality) | GPIO 35 |
| Sound sensor | GPIO 27 |

## Setup

1. Install [PlatformIO](https://platformio.org/).
2. `cp include/secrets.h.example include/secrets.h` and fill in WiFi
   credentials, MQTT broker address, and device ID.
3. If needed, set the serial port in `platformio.ini` (`upload_port`).
4. `pio run -t upload`, then `pio device monitor`.

## Behavior

Every ~25 seconds it reads all sensors and publishes a JSON message to
`rural/sensors/<DEVICE_ID>/data`:

```json
{"deviceId": "esp32-001", "temperature": 22.4, "humidity": 51.0, "mq2": 12, "mq135": 82, "sound": 0}
```

MQ-2 and MQ-135 are averaged over 50 ADC samples (`readFilteredADC`) to cut
down on noise, then mapped using calibration constants (`MQ135_BASELINE`,
`MQ2_BASELINE`, etc. in `src/main.cpp`) tuned by testing against this
specific pair of sensors - not lab-calibrated values, just what worked in
practice. Recalibrate if you swap sensors.

Reconnects automatically to WiFi/MQTT if the connection drops.
