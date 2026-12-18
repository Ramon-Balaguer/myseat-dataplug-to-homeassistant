package es.rbalaguer.dataplug;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;

/** Publicación en MQTT con descubrimiento automático de Home Assistant. */
final class Sync {

    static String base(Context c) { return "dataplug/" + Config.deviceId(c); }

    static Mqtt connect(Context c) throws IOException {
        String id = Config.deviceId(c);
        return new Mqtt(Config.mqttHost(c), Config.mqttPort(c), "dataplug-" + id,
                Config.mqttUser(c), Config.mqttPass(c), base(c) + "/link", "offline", 60);
    }

    private static JSONObject device(Context c) throws JSONException {
        return new JSONObject()
                .put("identifiers", new JSONArray().put(Config.deviceId(c)))
                .put("name", "SEAT")
                .put("manufacturer", "SEAT / TEXA")
                .put("model", "DataPlug")
                .put("serial_number", Config.serial(c));
    }

    /**
     * Publica lo pendiente. «discovered» recuerda qué configuraciones ya se enviaron en esta
     * sesión MQTT. «link» es el estado de conexión con el coche a publicar (o null).
     */
    static void publish(Mqtt m, Context c, Set<String> discovered, String link) throws IOException {
        Store st = Store.get(c);
        String id = Config.deviceId(c);
        String base = base(c);
        try {
            JSONObject dev = device(c);
            if (discovered.add("_conectado")) {
                m.publish("homeassistant/binary_sensor/" + id + "/conectado/config", new JSONObject()
                        .put("name", "Conectado").put("unique_id", id + "_conectado")
                        .put("object_id", "seat_conectado").put("default_entity_id", "binary_sensor.seat_conectado")
                        .put("state_topic", base + "/link").put("payload_on", "online").put("payload_off", "offline")
                        .put("device_class", "connectivity").put("device", dev).toString(), true, 1);
                m.publish("homeassistant/sensor/" + id + "/actualizado/config", new JSONObject()
                        .put("name", "Última lectura").put("unique_id", id + "_actualizado")
                        .put("object_id", "seat_ultima_lectura").put("default_entity_id", "sensor.seat_ultima_lectura")
                        .put("state_topic", base + "/state").put("value_template", "{{ value_json.actualizado }}")
                        .put("device_class", "timestamp").put("device", dev).toString(), true, 1);
            }
            Map<Integer, Float> vals = st.values();
            for (Integer url : vals.keySet()) {
                Signals.Sig s = Signals.get(url);
                if (s == null || !discovered.add(s.key)) continue;
                JSONObject cfg = new JSONObject()
                        .put("name", s.name).put("unique_id", id + "_" + s.key)
                        .put("object_id", "seat_" + s.key).put("default_entity_id", "sensor.seat_" + s.key)
                        .put("state_topic", base + "/state")
                        .put("value_template", "{{ value_json." + s.key + " }}")
                        .put("device", dev);
                if (!s.unit.isEmpty()) cfg.put("unit_of_measurement", s.unit);
                if (s.deviceClass != null) cfg.put("device_class", s.deviceClass);
                if (s.stateClass != null) cfg.put("state_class", s.stateClass);
                m.publish("homeassistant/sensor/" + id + "/" + s.key + "/config", cfg.toString(), true, 1);
            }
            if (st.dirty() || discovered.add("_state")) {
                long snap = st.lastUpdate();
                JSONObject state = new JSONObject();
                JSONObject raw = new JSONObject();
                for (Map.Entry<Integer, Float> e : vals.entrySet()) {
                    Signals.Sig s = Signals.get(e.getKey());
                    if (s != null) state.put(s.key, round2(e.getValue()));
                    else raw.put(String.format("0x%08X", e.getKey()), round2(e.getValue()));
                }
                // datos aún sin identificar: aparte, sin crear sensores en Home Assistant
                if (raw.length() > 0) m.publish(base + "/sin_identificar", raw.toString(), true, 0);
                if (snap > 0) state.put("actualizado", Instant.ofEpochMilli(snap).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString());
                m.publish(base + "/state", state.toString(), true, 1);
                st.clearDirty(snap);
            }
            if (link != null) m.publish(base + "/link", link, true, 1);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Como máximo 2 decimales (y enteros sin «.0»). */
    static Number round2(float v) {
        double r = Math.round(v * 100d) / 100d;
        if (r == Math.rint(r) && Math.abs(r) < 1e15) return (long) r;
        return r;
    }

    /** Conecta, publica todo con el coche desconectado y cierra. */
    static boolean flushOnce(Context c) {
        try {
            Mqtt m = connect(c);
            publish(m, c, new java.util.HashSet<>(), "offline");
            m.disconnect();
            Config.p(c).edit().putString("mqtt_last", "enviado " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date())).apply();
            CarService.log(c, "Reenvío MQTT completado.");
            return true;
        } catch (IOException e) {
            Config.p(c).edit().putString("mqtt_last", "sin conexión (" + e.getMessage() + ")").apply();
            CarService.log(c, "Reenvío MQTT pendiente: " + e.getMessage());
            return false;
        }
    }

    private Sync() { }
}
