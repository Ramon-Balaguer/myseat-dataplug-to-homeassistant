# DataPlug Bridge for Home Assistant

*(My SEAT DataPlug → Home Assistant)*

An Android app that talks to the **SEAT DataPlug** (the Bluetooth OBD dongle made by
TEXA for the retired *My SEAT* / *SEAT ConnectApp* apps), reads live data from the car
and publishes it to **Home Assistant over MQTT**, with automatic discovery.

The official app is gone, but the dongle still works: everything happens locally
between the phone and the dongle — no account, no cloud. The only secret you need is
the **BT PIN printed on the dongle's label / box**.

> Not affiliated with or endorsed by SEAT, Volkswagen or TEXA. It reimplements an
> interface for interoperability with hardware you own. It contains no vendor code,
> firmware or keys.

---

## What you get

- **Live values** from the car: odometer, fuel in tank (L and %), range, average and
  instantaneous consumption, vehicle speed, engine speed, coolant / oil / intake-air
  temperatures, battery voltage, intake pressure, boost pressure, air mass flow,
  throttle position, days and km since the last service… (whatever your car provides).
- **Automatic start**: when the phone connects to the car's Bluetooth (head unit), a
  foreground service starts, connects to the DataPlug and keeps reading until the
  ignition goes off. No buttons to press.
- **Android Auto**: a screen with the connection status and the main values (IoT
  category). Tap a value to see it live with a 1‑minute or 1‑hour chart; *Minigráficas*
  shows live 1‑minute "ring + trend" mini charts of every value. The chart images follow
  the theme chosen on the phone ([mockups](docs/android-auto)).
- **Themes**: five visual styles chosen in *Ajustes → Tema* — Aurora Glass, Neón Velocidad,
  Cockpit Carbono, Pista Minimal, Océano Fluido ([mockups](docs/estilos)) — and a
  full‑screen, always‑on **live view** (*En vivo*). For sideloaded builds enable *Unknown sources* in Android Auto's developer
  settings.
- **Home Assistant via MQTT discovery**: a `SEAT` device appears with one sensor per
  value, a `Connected` binary sensor and a `Last reading` timestamp.
- **Works offline**: values are stored on the phone and published as soon as the broker
  is reachable again (home Wi‑Fi, VPN such as Tailscale, …). While connected to the car the
  app retries every 15 s (then every minute); after the car disconnects it keeps trying for
  15 minutes and then a background job retries every 10 minutes or more (10, 20, 30…).
  A *Reconectar MQTT* button forces an immediate attempt.
- **History and charts in the app**: tap any value to see its chart (1 min and 1 h live,
  24 h, 7 d, 30 d, 1 year) with a touch read‑out and the list of recorded values; the
  *Minigráficas* button opens live 1‑minute mini charts of every value.
- **Calculated instantaneous consumption**: many cars report the instantaneous
  consumption as "no data", so the app derives it from the intake air mass flow:
  `L/h = MAF[g/s] × 3600 / (AFR × fuel density)` with AFR 14.7 and 745 g/L for petrol
  (diesel can be selected, but the result is only indicative because diesel engines run
  with a variable air/fuel ratio), and `L/100 km = L/h ÷ speed × 100`.
- **Unidentified data** section in the app: every object the dongle sends that is not in
  the catalogue yet, with its value, time and chart, plus the objects your car reports
  as "no data". Useful to identify them by comparing with the dashboard.
- **Demo mode**: simulated trip data (in memory only, never stored or published) to try the
  app and Android Auto without a DataPlug — *Probar modo demostración* on the phone, or the
  *Demo* button in Android Auto when no PIN is configured.
- **Diagnostics screen** (Settings → *Diagnóstico avanzado*) to explore the dongle:
  SDP/UUIDs, RFCOMM channels, a TLS cipher-suite scanner, PSK identity search, GATT…

The UI is in Spanish; the code is small and easy to translate.

## Requirements

- A SEAT DataPlug (tested with `DP_2_0_…`, firmware `0705`). Other TEXA DataPlugs
  (VW, Škoda, Audi) use the same protocol family and may work too — see
  [Compatibility](#compatibility).
- The **BT PIN** from the label (8 hex characters, e.g. `1A2B3C4D`).
- Android 11 or newer.
- An MQTT broker reachable from the phone (e.g. Mosquitto) and the MQTT integration in
  Home Assistant.

## Getting started

1. **Pair the DataPlug** with the phone in *Settings → Bluetooth* (ignition on). It shows
   up as `DP_2_0_<serial>`.
2. **Install the app** (build it as described below) and open it. Grant the *Nearby
   devices* and *Notifications* permissions.
3. Open **Ajustes** (Settings) and fill in:
   - **BT PIN** from the label.
   - **Bluetooth del coche**: pick your car's head unit (the device the phone connects
     to when you get in the car) and accept the system's *associate* dialog
     (Companion Device Manager). This is what lets the app start by itself in the
     background when you get in the car.
   - **MQTT**: broker host, port (1883), user and password.
4. Turn the ignition on. The notification *SEAT · Conectado al coche* appears and values
   start flowing. You can also press **Conectar ahora** to connect manually.

### Creating an MQTT user (Mosquitto)

```sh
mosquitto_passwd -b /etc/mosquitto/passwd seat '<a-long-random-password>'
systemctl reload mosquitto
```

## Home Assistant

The app uses [MQTT discovery](https://www.home-assistant.io/integrations/mqtt/#mqtt-discovery),
so there is nothing to configure in Home Assistant. A device called **SEAT** is created
with these entities (only the values your car actually sends are created). The app sends
`default_entity_id` (and the older `object_id`) so new installs get the ids below;
installs created with versions before 1.0.1 may have ids derived from the Spanish names
instead (e.g. `sensor.seat_cuentakilometros`).

| Entity | Unit | Notes |
|---|---|---|
| `sensor.seat_odometro` | km | `total_increasing` |
| `sensor.seat_combustible` | L | fuel in tank |
| `sensor.seat_nivel_combustible` | % | |
| `sensor.seat_autonomia` | km | range |
| `sensor.seat_consumo_medio` | L/100km | |
| `sensor.seat_consumo_instantaneo` | L/h | only if the car provides it (many don't) |
| `sensor.seat_consumo_calc_lh` | L/h | calculated on the phone from air mass flow |
| `sensor.seat_consumo_calc_l100` | L/100km | calculated: L/h ÷ speed (above 3 km/h) |
| `sensor.seat_velocidad` | km/h | |
| `sensor.seat_rpm` | rpm | |
| `sensor.seat_temp_refrigerante` | °C | coolant |
| `sensor.seat_temp_aceite_cuadro` / `sensor.seat_temp_aceite` | °C | oil |
| `sensor.seat_temp_exterior` | °C | |
| `sensor.seat_bateria` / `sensor.seat_bateria_cuadro` | V | battery voltage |
| `sensor.seat_dias_revision` / `sensor.seat_km_revision` | d / km | since last service |
| `sensor.seat_presion_admision` / `sensor.seat_presion_turbo` | kPa | |
| `sensor.seat_temp_admision` | °C | |
| `sensor.seat_caudal_aire` | g/s | |
| `sensor.seat_acelerador_abs` / `sensor.seat_acelerador_rel` | % | |
| `sensor.seat_carga_motor` | % | |
| `sensor.seat_temp_catalizador` | °C | catalyst temperature |
| `sensor.seat_ultima_lectura` | timestamp | time of the last value |
| `binary_sensor.seat_conectado` | — | phone ↔ car link (connectivity) |

### MQTT topics

`<id>` is `dataplug_<serial>` (e.g. `dataplug_tofkt012345`).

| Topic | Retained | Content |
|---|---|---|
| `homeassistant/sensor/<id>/<key>/config` | yes | discovery config for each sensor |
| `homeassistant/binary_sensor/<id>/conectado/config` | yes | discovery config for the link sensor |
| `dataplug/<id>/state` | yes | JSON with every known value, max. 2 decimals, plus `actualizado` (ISO time) |
| `dataplug/<id>/link` | yes | `online` while connected to the car, `offline` otherwise (also the MQTT *last will*) |
| `dataplug/<id>/sin_identificar` | yes | JSON with values the app receives but cannot name yet, keyed by object id (`0x00070006`, …) |

Example state:

```json
{"odometro":128159,"combustible":54.7,"nivel_combustible":90.98,"autonomia":529,
 "consumo_medio":9.7,"velocidad":0,"rpm":0,"temp_refrigerante":90,"bateria":12.2,
 "actualizado":"2026-12-17T08:27:54.086+01:00"}
```

Sensors are **not** tied to the link: when the car is off, slow‑changing values keep their
last value (fuel, odometer, range, temperatures at the moment you parked), while values
that change continuously — speed, engine speed, consumptions, throttle, air mass flow,
engine load — are set to **0** when the connection ends. `binary_sensor.seat_conectado`
tells you whether the data is live. The calculated L/100 km is 0 while the car is stopped
(≤ 3 km/h).

> Home Assistant records each value at the time it *receives* it. If you drive without
> connectivity, the latest values arrive when the phone reconnects; the full per‑trip
> history stays in the app (charts).

## How it works

```
 Car head unit BT connects ──► BtReceiver ──► CarService (foreground service)
                                                 │
            ┌────────────────────────────────────┴───────────────────┐
            ▼                                                        ▼
   DongleClient (Bluetooth SPP)                              Sync / Mqtt (MQTT 3.1.1)
   TLS 1.2  ECDHE-PSK  identity "PA", key = BT PIN           HA discovery + state JSON
   protobuf: subscribe → stream of values ──► Store (SQLite history + last values)
                                                             FlushJob: send pending data
                                                             when the network returns
```

### 1. Transport

The DataPlug is a dual‑mode Bluetooth device. On Android the app opens an RFCOMM
channel to its **Serial Port Profile** service (`00001101-0000-1000-8000-00805F9B34FB`),
falling back to RFCOMM channel 1. The dongle must be paired (bonded) with the phone.

### 2. Encryption and authentication

Over the serial channel runs **TLS 1.2** with **no certificates**:

| Variant | Cipher suite | Identity | Secret |
|---|---|---|---|
| SEAT `DP_2_0` (tested) | `TLS_ECDHE_PSK_WITH_AES_128_CBC_SHA256` (0xC037) | `PA` | BT PIN as ASCII text (e.g. `"1A2B3C4D"`) |
| Škoda `DP_2_1` (per OpenPlug) | `TLS_SRP_SHA_WITH_AES_128_CBC_SHA` (0xC01D), RFC 5054 1536‑bit group | `PA` | BT PIN |

The app tries PSK first and SRP second. A wrong identity is answered with the TLS alert
`unknown_psk_identity`; a wrong PIN with `bad_record_mac`. TLS is implemented with
[Bouncy Castle](https://www.bouncycastle.org/) (`bctls`), because Android's TLS stack has
no PSK or SRP support.

The PIN seems to be accepted only for a few minutes after the ignition is switched on;
if the connection is refused, turn the ignition off and on again.

### 3. Messages

Inside the tunnel each message is `varint(length) ‖ protobuf`. Requests carry a
transaction id in field 255. To receive values the app sends one **Subscribe**
(`field 16 = { mode: 0, paramId, rateMs }`) per parameter group, the same 17 groups the
original app used (`14, 23, 16, 11, 1, 7, 4, 8, 20, 44, 6, 9, 28, 19, 17, 30, 34`).

The dongle then streams **data elements**, each one
`08 <url varint> [10 <state>] 2d <float32 LE> [50 <precision>]`, where `url` is a
numeric object id (`category << 16 | index`) and `state` is `0` = OK, `4` = no data.
Values are sent **only when they change**. The dongle also sends status messages
(`2a 02 08 <n>`: configured & connected, not connected, verifying…).

| url | value | url | value |
|---|---|---|---|
| `0x00020004` | odometer (km) | `0x00040000` | engine speed (rpm) |
| `0x00020002` | fuel in tank (L) | `0x00040001` | coolant temperature (°C) |
| `0x00020001` | fuel level (%) | `0x0004000c` | intake pressure (kPa) |
| `0x00020005` | range (km) | `0x0004000d` | intake air temperature (°C) |
| `0x0002001a` | average consumption (L/100 km) | `0x0004000e` | air mass flow (g/s) |
| `0x00020009` | instantaneous consumption (L/h) | `0x00040016` | boost pressure (kPa) |
| `0x00020000` | vehicle speed (km/h) | `0x00040026` / `27` | throttle abs. / rel. (%) |
| `0x00020030` | oil temperature, dashboard (°C) | `0x00050001` | battery voltage (V) |
| `0x00070009` | days since last service | `0x00140001` | battery voltage, dashboard (V) |
| `0x00070012` | km since last service | `0x00040029` | catalyst temperature (°C) |

More objects arrive and are still being identified. Observations so far: `0x00070008`
increases exactly with the odometer (a km counter), `0x00070006` decreases in 10 km
steps and `0x00070007` by one per day (probably km / days to the next service),
`0x00070000/01` = 365 / 15000 and `0x00070010/11` = 365 / 30000 (service intervals?).
Dashboard indicators are expected in group 11. These objects are published under `dataplug/<id>/sin_identificar` until they are
identified. Contributions welcome.

### 4. Activation and battery

The app does **not** scan or poll. A manifest receiver listens for the system broadcast
`ACL_CONNECTED` / `ACL_DISCONNECTED` of the car's head unit (chosen in Settings). When the
phone connects to the car, `CarService` starts as a foreground service
(`connectedDevice`), connects to the dongle and retries every few seconds while the car
is on. When the head unit disconnects, it closes the session, publishes the final state
and stops. Anything not yet published is sent later by a `JobScheduler` job that waits
for network.

Starting a foreground service from the background is allowed because the car's
Bluetooth is associated with the app through **Companion Device Manager**
(`REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND`). The association also
lets the system notify `CarPresenceService` when the car appears or disappears.

## Building

Requirements: JDK 17 and the Android SDK (platform 36). Then:

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio. Dependencies: `org.bouncycastle:bctls-jdk18on`
(TLS‑PSK/SRP) and `androidx.car.app:app` (Android Auto). The UI uses plain Android views
and the MQTT client is a small built‑in implementation (`Mqtt.java`).

Release bundle for Google Play: put the upload key in `~/.gradle/gradle.properties`
(never in the repository) and run `./gradlew bundleRelease`:

```properties
DATAPLUG_STORE_FILE=/path/to/upload.keystore
DATAPLUG_STORE_PASSWORD=…
DATAPLUG_KEY_ALIAS=upload
DATAPLUG_KEY_PASSWORD=…
```

### Automated releases (GitHub Actions)

[`.github/workflows/release.yml`](.github/workflows/release.yml) builds the signed bundle
and uploads it to Google Play:

- **Trigger:** pushing a tag `v*` (→ internal testing) or *Run workflow* on a `v*` tag,
  choosing the track (`internal`, `alpha`, `beta`, `production`). Releases are rolled out
  to 100 % of the track.
- **Version:** `versionName` comes from the tag (`v1.2.3` → `1.2.3`), `versionCode` is
  `run_number + 100`.
- **Protection:** the job runs in the `play` environment, which only accepts `v*` tags
  and requires the owner's approval before it gets the secrets; a ruleset lets only
  admins create, move or delete `v*` tags; the job also checks the actor.
- **Secrets (environment `play`):** `DATAPLUG_KEYSTORE_B64`, `DATAPLUG_STORE_PASSWORD`,
  `DATAPLUG_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON`; variable `DATAPLUG_KEY_ALIAS`.
- Release notes: `distribution/whatsnew/whatsnew-es-ES`.

Store listing texts and graphics are in [`docs/play`](docs/play); the privacy policy is
[`PRIVACY.md`](PRIVACY.md).

### Project layout

| File | Purpose |
|---|---|
| `DongleClient.java` | Bluetooth SPP + TLS‑PSK/SRP + protobuf subscribe/decode |
| `CarService.java` | foreground service: dongle loop, MQTT loop, notification, log |
| `BtReceiver.java` | car Bluetooth connected/disconnected → start/stop |
| `CarPresenceService.java` | Companion Device Manager presence of the associated car |
| `CarDataService.java`, `ValuesScreen.java`, `DetailScreen.java`, `MiniChartsScreen.java` | Android Auto screens |
| `MiniChartsActivity.java`, `MiniGauge.java` | live 1‑minute "ring + trend" mini charts |
| `ThemeSpec.java`, `BackgroundView.java`, `SpeedRing.java`, `DashboardView.java`, `Ui.java` | themes and live dashboard |
| `LiveActivity.java` | full‑screen live view |
| `Sync.java`, `Mqtt.java` | HA discovery, state JSON, minimal MQTT 3.1.1 client |
| `Store.java` | last values + SQLite history (`historico.db`) |
| `FlushJob.java` | sends pending data when the network comes back |
| `MainActivity.java` | status, values, settings |
| `ChartActivity.java`, `LineChart.java` | history chart and table per value |
| `Signals.java` | catalogue: object id → key, name, unit, HA device class |
| `DiagActivity.java` | exploration tools used to reverse the protocol |

## Compatibility

| Dongle | Status |
|---|---|
| SEAT DataPlug `DP_2_0`, SW 0705 | ✅ works (TLS‑PSK) |
| Škoda DataPlug `DP_2_1` | protocol documented by OpenPlug (TLS‑SRP); the app falls back to SRP — untested here |
| VW / Audi DataPlug (TEXA) | same family, untested |

If yours behaves differently, open *Diagnóstico avanzado* → *Escanear TLS* and share the
log in an issue (remove your PIN first).

## Limitations and ideas

- Fault codes (DTC): the dongle can forward raw OBD/UDS requests (`sendPDU` in the
  original library), but that path is not implemented yet. Writing to control units
  (coding/adaptations) is intentionally out of scope.
- Several object ids are still unnamed (see `sin_identificar`).
- iOS: the dongle also speaks BLE; not implemented here.

## Security and privacy

- The BT PIN and MQTT password are stored only in the app's private storage on the
  phone. Nothing is sent anywhere except to your own MQTT broker.
- The MQTT client does not use TLS; use it on your LAN or through a VPN.
- Pairing the dongle and knowing the PIN gives full read access to the car's data, so
  keep the PIN private.

## Credits

- [OpenPlug](https://github.com/respi02/openplug) (MIT) — reverse‑engineering notes of the
  Škoda DataPlug protocol (TLS‑SRP with identity `PA`, protobuf framing, subscriptions
  and the object catalogue). This project would not exist without it.
- [Bouncy Castle](https://www.bouncycastle.org/) for TLS‑PSK/SRP.

## Resumen en español

App Android que se conecta al **SEAT DataPlug** (el adaptador OBD Bluetooth de TEXA de
la antigua app My SEAT), lee los datos del coche y los publica en **Home Assistant por
MQTT** con descubrimiento automático. Arranca sola al conectarse el móvil al Bluetooth
del coche, guarda los datos si no hay conexión y los envía después, y muestra el
histórico con gráficas. Solo necesitas el **BT PIN** de la etiqueta del plug. Instrucciones
de instalación y funcionamiento arriba.

## License

[MIT](LICENSE)
