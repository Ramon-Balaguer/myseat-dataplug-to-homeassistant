# Ficha de Google Play — DataPlug Bridge for HA

## Datos básicos

- **Título (≤30):** DataPlug Bridge for HA
- **Paquete:** `es.rbalaguer.dataplug`
- **Categoría:** Auto y vehículos
- **Precio:** gratis, sin anuncios ni compras
- **Política de privacidad:** https://github.com/Ramon-Balaguer/myseat-dataplug-to-homeassistant/blob/main/PRIVACY.md
- **Icono:** `icon-512.png` · **Gráfico destacado:** `feature-1024x500.png`

## Descripción breve (≤80)

Lee tu coche con el DataPlug de SEAT por Bluetooth y envía los datos a Home Assistant

## Descripción completa

DataPlug Bridge da una segunda vida al DataPlug (el adaptador OBD Bluetooth de TEXA que
usaban las apps My SEAT / SEAT ConnectApp): lee los datos de tu coche y los envía a tu
Home Assistant por MQTT.

• Datos en directo: cuentakilómetros, combustible (litros y %), autonomía, consumo medio
  y consumo instantáneo calculado, velocidad, revoluciones, temperaturas del motor, del
  aceite y del catalizador, tensión de la batería, revisiones y más (según el coche).
• Arranque automático: al subir al coche y conectarse el Bluetooth, la app se conecta
  sola al DataPlug. Sin botones.
• Home Assistant: crea automáticamente un dispositivo con un sensor por dato gracias al
  descubrimiento MQTT, más un sensor de «conectado».
• Sin conexión no se pierde nada: los datos se guardan en el móvil y se envían cuando
  vuelve a haber red (Wi‑Fi de casa o VPN).
• Histórico y gráficas de cada dato en la app.
• Pantalla en Android Auto con los datos principales.
• Local y privado: sin cuentas, sin nube, sin anuncios. Los datos solo van a tu broker.
• Código abierto (MIT).

Necesitas: el DataPlug emparejado con el móvil, su BT PIN (está en la etiqueta del
plug o de la caja) y un broker MQTT accesible desde el móvil.

No está afiliada ni respaldada por SEAT, Volkswagen, TEXA ni Home Assistant / Nabu Casa.
«SEAT» y «Home Assistant» se mencionan solo para indicar compatibilidad.

## Declaraciones en Play Console

### Seguridad de los datos
- ¿Recoge o comparte datos? **No**: los datos de usuario no salen del dispositivo salvo
  hacia el servidor que configura el propio usuario (no se transfieren al desarrollador
  ni a terceros).
- Cifrado en tránsito: depende del broker del usuario (MQTT sin TLS por defecto; se
  recomienda usarlo en la red local o por VPN).
- Eliminación: desinstalar o borrar datos de la app.

### Servicio en primer plano (`connectedDevice`)
Uso: mantener la conexión Bluetooth con el DataPlug (un dispositivo conectado del coche)
mientras el coche está encendido, para leer los datos y enviarlos al servidor Home
Assistant del usuario. Se inicia cuando el móvil se conecta al Bluetooth del coche
(dispositivo asociado mediante Companion Device Manager) o cuando el usuario pulsa
«Conectar», y se detiene al desconectarse el coche. Hace falta un vídeo corto que lo
muestre.

### Android Auto
Categoría IoT (`androidx.car.app.category.IOT`), plantilla de lista con estado y datos
principales y un botón Conectar/Desconectar.

### Clasificación de contenido
Utilidad, sin contenido sensible.
