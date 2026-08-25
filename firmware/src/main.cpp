#include <Arduino.h>
#include <WiFi.h>
#include <PubSubClient.h>
#include "DHT.h"

#include "secrets.h"

// ==================================================
// 1. WIFI & MQTT CONFIG
// ==================================================
const char* ssid = WIFI_SSID;
const char* password = WIFI_PASSWORD;
const char* mqtt_server = MQTT_BROKER_HOST;
const int mqtt_port = MQTT_BROKER_PORT;

WiFiClient espClient;
PubSubClient client(espClient);

// ==================================================
// 2. PINS & SENSORS
// ==================================================
#define DHTPIN    4
#define DHTTYPE   DHT22

#define MQ135_PIN 34
#define MQ2_PIN   35
#define SOUND_PIN 27

DHT dht(DHTPIN, DHTTYPE);

// ==================================================
// 3. CALIBRATION
// ==================================================
// MQ-135 (air quality): clean air reads ~700 (100%), dense smoke ~2000 (0%)
const int MQ135_BASELINE = 700;
const int MQ135_RANGE    = 1300;

// MQ-2 (gas ppm): below 1200 is clean air (0 ppm), above 3500 is danger (1000 ppm)
const int MQ2_BASELINE   = 1200;
const int MQ2_RANGE      = 2300;

// ==================================================
// 4. HELPERS
// ==================================================
int readFilteredADC(int pin) {
  long sum = 0;
  for (int i = 0; i < 50; i++) {
    sum += analogRead(pin);
    delayMicroseconds(200);
  }
  return sum / 50;
}

void reconnectMQTT() {
  while (!client.connected()) {
    Serial.print("Conectare MQTT...");
    if (client.connect("esp32_sensor_device")) {
      Serial.println("SISTEM CALIBRAT - Conectat!");
    } else {
      Serial.print("Eroare (");
      Serial.print(client.state());
      Serial.println("). Reincerc in 3 sec...");
      delay(3000);
    }
  }
}

// ==================================================
// 5. SETUP
// ==================================================
void setup() {
  Serial.begin(115200);
  delay(1000);

  analogReadResolution(12); // 0 - 4095
  analogSetPinAttenuation(MQ135_PIN, ADC_11db);
  analogSetPinAttenuation(MQ2_PIN, ADC_11db);

  pinMode(SOUND_PIN, INPUT);
  dht.begin();

  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  Serial.println("\nWiFi Conectat!");

  client.setServer(mqtt_server, mqtt_port);
}

// ==================================================
// 6. LOOP
// ==================================================
void loop() {
  if (!client.connected()) reconnectMQTT();
  client.loop();

  // temp/humidity
  float temperature = dht.readTemperature();
  float humidity    = dht.readHumidity();
  if (isnan(temperature)) temperature = 0.0;
  if (isnan(humidity)) humidity = 0.0;

  // MQ-135: inverted, higher raw value -> lower percent
  int raw_mq135 = readFilteredADC(MQ135_PIN);
  int air_quality_percent = map(raw_mq135, MQ135_BASELINE, MQ135_BASELINE + MQ135_RANGE, 100, 0);
  air_quality_percent = constrain(air_quality_percent, 0, 100);

  // MQ-2: direct, higher raw value -> higher ppm
  int raw_mq2 = readFilteredADC(MQ2_PIN);
  int mq2_ppm_est = map(raw_mq2, MQ2_BASELINE, MQ2_BASELINE + MQ2_RANGE, 0, 1000);
  mq2_ppm_est = constrain(mq2_ppm_est, 0, 1000);

  int sound_detected = digitalRead(SOUND_PIN);

  String jsonPayload = "{";
  jsonPayload += "\"deviceId\":\"" DEVICE_ID "\",";
  jsonPayload += "\"temperature\":" + String(temperature, 1) + ",";
  jsonPayload += "\"humidity\":" + String(humidity, 1) + ",";
  jsonPayload += "\"mq2\":" + String(mq2_ppm_est) + ",";
  jsonPayload += "\"mq135\":" + String(air_quality_percent) + ",";
  jsonPayload += "\"sound\":" + String(sound_detected);
  jsonPayload += "}";

  Serial.println("--- DATE NOI ---");
  Serial.print("MQ135 Raw: "); Serial.print(raw_mq135); Serial.print(" -> "); Serial.print(air_quality_percent); Serial.println("%");
  Serial.print("MQ2 Raw:   "); Serial.print(raw_mq2);   Serial.print(" -> "); Serial.print(mq2_ppm_est);   Serial.println(" PPM");
  Serial.println("JSON: " + jsonPayload);

  client.publish("rural/sensors/" DEVICE_ID "/data", jsonPayload.c_str());

  delay(25000);
}
