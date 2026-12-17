package es.rbalaguer.dataplug;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes de la app. */
public final class Config {
    static SharedPreferences p(Context c) {
        SharedPreferences sp = c.getSharedPreferences("config", Context.MODE_PRIVATE);
        if (!sp.contains("pin")) {
            // migración desde la versión de diagnóstico
            String old = c.getSharedPreferences("MainActivity", Context.MODE_PRIVATE).getString("pin", "");
            sp.edit().putString("pin", old).apply();
        }
        return sp;
    }

    static String pin(Context c) { return p(c).getString("pin", "").trim(); }
    static String carAddr(Context c) { return p(c).getString("car_addr", null); }
    static String carName(Context c) { return p(c).getString("car_name", null); }
    static String plugAddr(Context c) { return p(c).getString("plug_addr", null); }
    static String plugName(Context c) { return p(c).getString("plug_name", null); }
    /** "gasolina" o "diesel". */
    static String fuel(Context c) { return p(c).getString("fuel", "gasolina"); }
    static String mqttHost(Context c) { return p(c).getString("mqtt_host", ""); }
    static int mqttPort(Context c) { return p(c).getInt("mqtt_port", 1883); }
    static String mqttUser(Context c) { return p(c).getString("mqtt_user", "seat"); }
    static String mqttPass(Context c) { return p(c).getString("mqtt_pass", ""); }

    /** Identificador estable del coche/plug para MQTT y Home Assistant. */
    static String deviceId(Context c) {
        String n = plugName(c);
        String serial = n == null ? "plug" : n.substring(n.lastIndexOf('_') + 1);
        return "dataplug_" + serial.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    static String serial(Context c) {
        String n = plugName(c);
        return n == null ? "" : n.substring(n.lastIndexOf('_') + 1);
    }

    private Config() { }
}
