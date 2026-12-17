# Privacy policy — DataPlug Bridge for Home Assistant

*Last updated: 17 December 2026* · Also published at https://ramon-balaguer.github.io/privacy/

DataPlug Bridge ("the app") reads data from your own vehicle through a DataPlug OBD
Bluetooth dongle and sends it to an MQTT broker that **you** configure.

## Data the app handles

- **Vehicle data** (odometer, fuel, range, consumption, speed, engine speed,
  temperatures, battery voltage, service counters and similar values).
- **Settings** you enter: the dongle's BT PIN, the Bluetooth device of your car, and the
  address, user and password of your MQTT broker.

## Where it goes

- Everything is stored **only on your phone**, in the app's private storage (settings,
  last values and the history used for the charts).
- Vehicle data is sent **only to the MQTT broker you configure** (normally your own
  Home Assistant server). The app has no server of its own, no analytics, no ads, no
  crash reporting and no third-party SDKs that collect data.
- The developer never receives any of your data.

## Permissions

- *Nearby devices (Bluetooth)*: to connect to the DataPlug and to detect when the phone
  connects to your car.
- *Notifications*: to show the ongoing notification while the app is connected to the car.
- *Companion device association*: you associate your car's Bluetooth once so the app can
  start automatically when you get in the car.
- *Internet / network state*: to reach your MQTT broker.

## Deleting your data

Uninstalling the app, or clearing its storage in Android settings, deletes all data
stored by the app. Data already published to your broker is under your control there.

## Contact

Open an issue at https://github.com/Ramon-Balaguer/myseat-dataplug-to-homeassistant/issues

---

## Política de privacidad (resumen en español)

La app lee datos de tu propio coche mediante el DataPlug y los envía **solo** al
broker MQTT que tú configuras (normalmente tu Home Assistant). Todo se guarda únicamente
en tu móvil. No hay servidores propios, analítica, anuncios ni SDK de terceros, y el
desarrollador no recibe ningún dato. Desinstalar la app o borrar sus datos elimina toda
la información guardada.
