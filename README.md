# RuralMonitor

An end-to-end IoT system that watches an unattended rural or vacation house for the three things that quietly ruin one: fire, gas leaks, and damp. An ESP32 with four sensors publishes over MQTT, a FastAPI service ingests and stores the readings, and a native Android client shows live status, per-room organization, configurable alarm thresholds, and history charts.

Every tier is built here: firmware, backend, deployment manifests, and mobile client. Nothing is a hosted-platform integration.

> Developed as a "Sisteme de Programare" project (Tema 8) at the Faculty of Electronics, Telecommunications and Information Technology, POLITEHNICA Bucharest.

<p>
  <img src="https://img.shields.io/badge/ESP32-C%2B%2B-E7352C?style=flat-square&logo=espressif&logoColor=white" alt="ESP32">
  <img src="https://img.shields.io/badge/MQTT-Mosquitto-660066?style=flat-square&logo=eclipsemosquitto&logoColor=white" alt="MQTT">
  <img src="https://img.shields.io/badge/FastAPI-Python-009688?style=flat-square&logo=fastapi&logoColor=white" alt="FastAPI">
  <img src="https://img.shields.io/badge/PostgreSQL-15-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL">
  <img src="https://img.shields.io/badge/Kubernetes-deployed-326CE5?style=flat-square&logo=kubernetes&logoColor=white" alt="Kubernetes">
  <img src="https://img.shields.io/badge/Android-Kotlin-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android">
</p>

---

## The problem

A house nobody lives in full time has no one to notice things. A gas bottle seeps, an old stove smoulders, a room that's never aired grows mould behind the furniture. The owner finds out on the next visit, which is usually weeks too late and by then expensive.

Commercial smart-home kits exist, but they assume a permanent resident, a subscription, and a vendor cloud that decides what happens to the data. This is a self-hosted alternative: at prototype stage (parts bought individually, 3D-printed enclosure) it costs roughly 150 RON per unit to build.

---

## App Preview

| Login | Dashboard |
| :---: | :---: |
| <img src="screenshots/01-login.png" height="360"> | <img src="screenshots/02-dashboard.png" height="360"> |
| Username and password, checked against the backend. | Live readings grouped by room, colour-coded by status. |

| Sensor history | Sensor settings |
| :---: | :---: |
| <img src="screenshots/03-history-temperature.png" height="360"> | <img src="screenshots/04-sensor-settings.png" height="360"> |
| Temperature over the last hour with min/max lines, pinch to zoom. | Per-sensor visibility, sound alerts, alarm thresholds, and logout. |

The app UI is in Romanian, since that's who it was built for.

---

## Architecture

```mermaid
flowchart LR
    subgraph house [In the house]
        S[DHT22, MQ-2<br/>MQ-135, sound sensor] --> E[ESP32<br/>read, smooth, encode JSON]
    end

    E -->|MQTT publish<br/>rural/sensors/id/data| M[Mosquitto broker]

    subgraph cluster [Kubernetes cluster]
        M --> B[FastAPI<br/>paho-mqtt subscriber<br/>+ REST API]
        B -->|SQLAlchemy| D[(PostgreSQL<br/>PVC-backed)]
    end

    B -->|HTTP, X-Auth-Token| A[Android app<br/>Kotlin]

    A --> A1[Login]
    A --> A2[Dashboard grouped by room]
    A --> A3[Per-sensor thresholds]
    A --> A4[History charts]
```

Three processes, three languages, one data path. A reading taken on the ESP32 lands in Postgres without anything in between holding state, which is what makes the history screen possible at all.

---

## Features

- **Four-sensor environmental module**: temperature and humidity (DHT22), combustible gas and smoke (MQ-2), general air quality (MQ-135), and ambient noise.
- **MQTT publish/subscribe ingestion**: the device never talks to the API directly, so the broker absorbs reconnects and the backend can restart without losing the device.
- **Login with token-based access**: the app authenticates against `/login`, stores the returned token, and attaches it as `X-Auth-Token` on every subsequent request.
- **Ownership-scoped API**: a user can only read devices they own; requesting someone else's `device_id` returns 403, not data.
- **Real Kubernetes deployment**: a Deployment, a Service, and a PVC-backed Postgres, applied with `kubectl` to an actual cluster rather than a `docker-compose` stand-in.
- **Sensors organized by room**: users create rooms and assign sensors to them; unassigned sensors show in their own section.
- **Configurable per-sensor thresholds**: the user decides what "too warm" or "too damp" means for their own house.
- **Traffic-light dashboard**: cards go green, yellow, or red. Only red raises a notification, so yellow can act as an early warning without becoming noise.
- **History charts with MPAndroidChart**: 1h / 1d / 30d windows, pinch-to-zoom to find the moment something changed.

---

## Technical Overview

### Why MQTT and not plain HTTP POST

An ESP32 on rural Wi-Fi drops off. If the device posted straight to the API, every dropout would need retry logic, backoff, and a local buffer on a microcontroller with very little room for any of it.

Publishing to a broker moves that problem off the device. The ESP32 publishes and forgets; Mosquitto holds the connection state. It also decouples the two halves of the system: the backend can be redeployed mid-flight without the device noticing, which matters a great deal when the backend lives in a cluster that gets rescheduled.

### Sensor smoothing on the device

Raw MQ-2 and MQ-135 readings are noisy. A door opening, a draught, someone cooking, and the ADC jumps hard enough that a naive threshold check would fire constantly.

Readings are averaged on the ESP32 before publishing, so what reaches the backend is already smoothed. Doing this at the edge rather than server-side means the stored history is the smoothed series, and the phone doesn't have to re-derive it every time the chart is opened.

**Calibration is the honest weak point here.** The MQ-series raw-ADC-to-percentage mapping uses constants tuned by hand against this specific pair of sensors, in one room, at room temperature. It is not traceable to a calibrated reference gas. The readings are consistent and comparable over time on this hardware, which is enough for "is it rising?", but they should not be read as absolute PPM.

### Ingestion as a background subscriber, not a request handler

The FastAPI process runs a `paho-mqtt` client alongside the HTTP server. The subscriber callback writes each incoming reading to Postgres; the REST endpoints only ever read.

Keeping writes out of the request path means a burst of app refreshes can't slow ingestion, and a device publishing rapidly can't block a user's dashboard load. The two workloads share a database and nothing else.

### Login and ownership scoping

The app logs in against `/login`, which returns a token (the username itself) that gets saved to `SharedPreferences` and attached to every request as `X-Auth-Token`. On the backend, every device row carries an owner; `/latest/{device_id}` and `/history/{device_id}` both resolve the caller from that header, look up the device, and compare: a mismatch is a 403 before any query runs.

Logging out only clears the session (`auth_token`), not the user's rooms, thresholds, or visibility settings, so signing back in restores the same dashboard layout.

The identity behind the token is weak, though, since it's just the username with no signature or expiry: see Limitations.

### Kubernetes deployment

The backend runs as a containerized Deployment behind a Service, with Postgres backed by a PersistentVolumeClaim so the data survives pod restarts. Both were applied with `kubectl` to a real cluster, not just written and left untested; the manifests in `deployment/k8s/` are what was actually used.

### Rooms and thresholds as user state, not server config

Room assignments and alarm limits live on the phone in `SensorPrefs`, not in the database. Every user gets sensible defaults, then organizes sensors into rooms and adjusts limits if their house disagrees.

The trade-off is deliberate and worth naming: this state doesn't follow the user to a second device, and the server can't evaluate alarms on its own. What it buys is that reorganizing sensors or changing a threshold is instant and works offline, and the backend stays a dumb, fast store. For a single-owner house this is the right side of the trade. For a multi-user product it wouldn't be.

---

## Testing

The system was tested against the physical world rather than only against mock payloads.

**Gas detection.** A lighter was held near the MQ-2 with the gas released but unlit. The reading climbed, crossed the configured threshold, the card turned red, and the notification arrived on the phone. Repeated across several runs to confirm it wasn't a one-off spike.

**24-hour continuous run.** A room was monitored for a full day. The history screenshot above is from that run: temperature falling steadily overnight, which is the expected pattern. The series has no gaps, which also suggests the device reconnects cleanly after Wi-Fi hiccups.

**What isn't tested.** There is no automated test suite yet. See Limitations.

---

## Tech Stack

| Layer            | Technology                                                        |
| ---------------- | ------------------------------------------------------------------ |
| Firmware         | C++ on ESP32 (PlatformIO)                                         |
| Sensors          | DHT22, MQ-2, MQ-135, analog sound sensor                          |
| Transport        | MQTT over Mosquitto                                               |
| Backend          | Python, FastAPI, SQLAlchemy, paho-mqtt                            |
| Database         | PostgreSQL                                                        |
| Containerization | Docker                                                            |
| Orchestration    | Kubernetes (Deployment, Service, PersistentVolumeClaim)            |
| Mobile           | Kotlin, Android SDK, Retrofit + OkHttp, MPAndroidChart            |

---

## Project Structure

```
firmware/           ESP32 source (PlatformIO): sensor reads, smoothing, MQTT publish
backend/
  app/main.py       FastAPI app, REST endpoints, MQTT subscriber
  app/models.py     SQLAlchemy models (users, devices, readings)
  app/database.py   DB session and engine setup
  seed_user.py      creates a user and assigns a device
  Dockerfile
  requirements.txt
  .env.example
android/            Android Studio project (Kotlin): login, room-organized
                     dashboard, sensor detail/history, settings
deployment/k8s/     Deployment, Service, PVC, and Postgres manifests
screenshots/        app screenshots used in this README
```

---

## Setup

### Prerequisites

- Python 3.10+
- PostgreSQL 14+
- An MQTT broker (Mosquitto)
- Android Studio (Ladybug or newer)
- PlatformIO, for the firmware
- The hardware: ESP32 dev board, DHT22, MQ-2, MQ-135, sound sensor

### 1. Backend

```bash
cd backend
python -m venv venv

# Windows
venv\Scripts\activate
# Linux / macOS
source venv/bin/activate

pip install -r requirements.txt
cp .env.example .env        # set DB and MQTT connection details
uvicorn app.main:app --reload
```

Postgres and the broker both need to be reachable before the app starts; the MQTT subscriber connects at startup.

Create a user and bind a device to them:

```bash
python seed_user.py <username> <password> <device_id>
```

### 2. Kubernetes

```bash
cd deployment/k8s
cp postgres-secret.example.yaml postgres-secret.yaml   # fill in real values
kubectl apply -f postgres-secret.yaml
kubectl apply -f postgres-k8s.yaml
kubectl apply -f backend-k8s.yaml
```

Build and push the backend image first, then point `image:` in `backend-k8s.yaml` at it.

`postgres-secret.yaml` is gitignored. Only the `.example` file is tracked.

### 3. Android app

Open `android/` in Android Studio, then:

```bash
cp local.properties.example local.properties
```

Set `BASE_URL` to wherever the backend is reachable. The default `http://10.0.2.2:8000` maps to the host machine's localhost from inside the emulator. On a physical device, use the machine's LAN address or a tunnel. Log in with a user created via `seed_user.py`.

### 4. Firmware

Pin assignments, wiring, and the MQ-series warm-up procedure are in [`firmware/README.md`](firmware/README.md).

---

## API

All endpoints except `/login` require an `X-Auth-Token` header.

| Method | Endpoint                | Description                                                        |
| ------ | ----------------------- | ------------------------------------------------------------------ |
| `POST` | `/login`                | Username and password in, auth token out                           |
| `GET`  | `/latest/{device_id}`   | Most recent reading for each sensor on that device                  |
| `GET`  | `/history/{device_id}`  | Time-series readings for the chart views; accepts a `period` query parameter (`1h`, `1d`, `30d`) |

Devices publish to `rural/sensors/<device_id>/data` as JSON. The backend subscribes; the device never calls the REST API.

---

## Limitations & Future Work

Known weak points, roughly in order of how much they'd bother a reviewer:

- **The auth token is weak.** `/login` returns the username as the token, with no expiry, no signature, and no revocation. Ownership scoping is enforced correctly on top of it, but the identity it's scoping is trivially forgeable: guess a valid username and you are that user. Passwords are hashed with bcrypt, so the storage side is fine; the fix needed is issuing signed, expiring JWTs instead of the raw username.
- **No automated tests.** The Android test files are still the Android Studio template, and the backend has none. The highest-value first targets would be the ownership check on `/latest` and `/history`, and the threshold-evaluation logic on the client.
- **Single hardcoded device.** The app displays `esp32-001` and nothing else, even though the schema already supports multiple devices per user. Adding a device picker is mostly UI work; the data model is already there.
- **Sensor calibration is hand-tuned.** As above: consistent on this hardware, not traceable to a reference. A proper calibration against known gas concentrations would make the PPM figures meaningful rather than merely comparable.
- **No server-side alarm evaluation.** Because thresholds live on the phone, alarms only fire while the app can reach the backend. If the phone is offline the event is stored but nobody is told. Moving threshold evaluation server-side and pushing via FCM would fix this, at the cost of the offline-edit property described above.
- **No battery backup.** A power cut takes the device down silently. A small LiPo and a last-gasp "going offline" publish would at least make the gap visible in the history rather than indistinguishable from a quiet room.
- **Single broker, no TLS.** Mosquitto runs unauthenticated on the local network. On anything facing the internet this needs TLS and per-device credentials.

---

## References & Useful Links

- [ESP32 documentation (Espressif)](https://docs.espressif.com/projects/esp-idf/en/latest/esp32/): the SoC used for the sensor module
- [MQTT 5.0 specification (OASIS)](https://docs.oasis-open.org/mqtt/mqtt/v5.0/mqtt-v5.0.html): the messaging protocol behind the ingestion path
- [Eclipse Mosquitto](https://mosquitto.org/): the broker used here
- [`paho-mqtt` documentation](https://eclipse.dev/paho/index.php?page=clients/python/index.php): the Python MQTT client used by the backend subscriber
- [FastAPI documentation](https://fastapi.tiangolo.com/): the backend framework
- [SQLAlchemy documentation](https://docs.sqlalchemy.org/): ORM and session handling
- [Kubernetes documentation](https://kubernetes.io/docs/home/): Deployments, Services, and PersistentVolumeClaims
- [MPAndroidChart](https://github.com/PhilJay/MPAndroidChart): the charting library behind the history screens
- [Retrofit](https://square.github.io/retrofit/): the HTTP client used by the Android app
- [DHT22 datasheet](https://www.sparkfun.com/datasheets/Sensors/Temperature/DHT22.pdf): temperature and humidity sensor characteristics
