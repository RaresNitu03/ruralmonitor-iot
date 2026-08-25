import json
import time
import threading
import os

import paho.mqtt.client as mqtt
from sqlalchemy.orm import Session

from .database import SessionLocal
from .models import SensorReading

# reads from env, defaults to localhost
MQTT_BROKER = os.getenv("MQTT_BROKER", "127.0.0.1")
MQTT_PORT = int(os.getenv("MQTT_PORT", "1883"))
MQTT_TOPIC = "rural/sensors/+/data"

def save_reading_to_db(payload: dict):
    db: Session = SessionLocal()
    try:
        reading = SensorReading(
            device_id=payload.get("deviceId", "unknown"),
            timestamp=int(time.time()),
            temperature=payload.get("temperature"),
            humidity=payload.get("humidity"),
            sound=payload.get("sound"),
            mq135=payload.get("mq135"),
            mq2=payload.get("mq2"),
        )
        db.add(reading)
        db.commit()
        print(f"[DB] Date salvate pentru {reading.device_id}") # Confirmare in log
    except Exception as e:
        print(f"[MQTT] Eroare la salvarea in DB: {e}")
        db.rollback()
    finally:
        db.close()

def on_connect(client, userdata, flags, rc):
    print(f"[MQTT] Conectat cu codul {rc}")
    client.subscribe(MQTT_TOPIC)
    print(f"[MQTT] Subscribed la topic: {MQTT_TOPIC}")

def on_message(client, userdata, msg):
    try:
        payload_str = msg.payload.decode("utf-8")
        print(f"[MQTT] Mesaj primit pe {msg.topic}: {payload_str}")
        payload = json.loads(payload_str)
        save_reading_to_db(payload)
    except Exception as e:
        print(f"[MQTT] Eroare la procesarea mesajului: {e}")

def start_mqtt_client():
    client = mqtt.Client()
    client.on_connect = on_connect
    client.on_message = on_message

    print(f"[MQTT] Incercare conectare la broker: {MQTT_BROKER}...")
    
    try:
        client.connect(MQTT_BROKER, MQTT_PORT, 60)
        # ruleaza loop-ul MQTT intr-un thread separat
        thread = threading.Thread(target=client.loop_forever, daemon=True)
        thread.start()
        print("[MQTT] Client MQTT pornit cu succes in background.")
    except Exception as e:
        print(f"[MQTT] EROARE CRITICA la conectare: {e}")