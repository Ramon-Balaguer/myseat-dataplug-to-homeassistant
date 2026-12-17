# Ficha de Google Play — DataPlug Bridge for HA

## Datos básicos

- **Título (≤30):** DataPlug Bridge for HA
- **Paquete:** `es.rbalaguer.dataplug`
- **Categoría:** Auto y vehículos
- **Precio:** gratis, sin anuncios ni compras
- **Política de privacidad:** https://ramon-balaguer.github.io/privacy/
- **Icono:** `icon-512.png` · **Gráfico destacado:** `feature-1024x500.png`

## Descripción breve (≤80)

Datos de tu coche con el DataPlug de SEAT, en directo en Home Assistant

## Descripción completa (≤4000)

DataPlug Bridge da una segunda vida al DataPlug, el adaptador OBD Bluetooth de TEXA que usaban las antiguas apps My SEAT y SEAT ConnectApp. La app lee los datos de tu coche y los envía a tu Home Assistant por MQTT, sin cuentas ni nube.

★ DATOS EN DIRECTO
• Cuentakilómetros, combustible en el depósito (litros y %) y autonomía
• Consumo medio y consumo instantáneo (calculado a partir del caudal de aire)
• Velocidad y revoluciones del motor
• Temperaturas del refrigerante, del aceite, de admisión y del catalizador
• Tensión de la batería
• Presión de admisión y de sobrealimentación, caudal de aire, acelerador
• Días y kilómetros desde la última revisión
Los datos disponibles dependen de cada coche.

★ ARRANQUE AUTOMÁTICO
Asocia una vez el Bluetooth de tu coche. Cuando subas y el móvil se conecte al coche, la app se conecta sola al DataPlug y empieza a leer. Al quitar el contacto, se desconecta. No tienes que abrir la app ni pulsar nada.

★ HOME ASSISTANT
Gracias al descubrimiento MQTT, Home Assistant crea automáticamente un dispositivo con un sensor por cada dato, un sensor de «conectado» y la hora de la última lectura. Úsalos en paneles, automatizaciones y estadísticas: avisos de combustible bajo, batería débil, revisión próxima…

★ FUNCIONA SIN CONEXIÓN
Si durante el viaje el móvil no llega a tu servidor, los datos se guardan en el móvil y se envían en cuanto vuelve a haber conexión: la Wi‑Fi de casa o tu VPN.

★ HISTÓRICO Y GRÁFICAS
Toca cualquier dato para ver su gráfica de la última hora, el día, la semana, el mes o el año, y la lista de valores registrados.

★ ANDROID AUTO
Pantalla con el estado de la conexión y los datos principales: consumo, combustible, autonomía, temperatura y batería.

★ PRIVADA Y ABIERTA
• Todo ocurre entre tu móvil, el DataPlug y tu propio servidor.
• Sin cuentas, sin anuncios, sin analítica y sin servidores del desarrollador.
• Código abierto con licencia MIT.

QUÉ NECESITAS
• Un DataPlug de TEXA (probado con el DataPlug de SEAT, modelo DP 2.0) emparejado con el móvil.
• Su BT PIN, impreso en la etiqueta del DataPlug o de su caja.
• Un servidor MQTT (por ejemplo Mosquitto) accesible desde el móvil y la integración MQTT de Home Assistant.

CÓMO EMPEZAR
1. Empareja el DataPlug en los ajustes de Bluetooth del móvil, con el contacto puesto.
2. Abre la app, escribe el BT PIN y los datos de tu servidor MQTT.
3. Elige el Bluetooth de tu coche y acepta la asociación.
4. Pon el contacto: la app se conecta sola.

AVISO
App independiente, no afiliada ni respaldada por SEAT, Volkswagen, TEXA, Google ni Home Assistant / Nabu Casa. Estas marcas se mencionan solo para indicar compatibilidad. La app solo lee datos: no modifica ningún ajuste del coche. No la manejes mientras conduces.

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
