package es.rbalaguer.dataplug;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Catálogo de datos del DataPlug (ids según OpenPlug, research/notes/live_protocol.md). */
public final class Signals {
    public static final class Sig {
        public final int url;
        public final String key, name, unit, deviceClass, stateClass;
        Sig(int url, String key, String name, String unit, String deviceClass, String stateClass) {
            this.url = url; this.key = key; this.name = name; this.unit = unit;
            this.deviceClass = deviceClass; this.stateClass = stateClass;
        }
    }

    /** Valores calculados en el móvil (no vienen del DataPlug). */
    public static final int CALC_LH = 0x7F000001, CALC_L100 = 0x7F000002;
    public static final int URL_SPEED = 0x00020000, URL_MAF = 0x0004000e;

    /** Datos que cambian continuamente: vuelven a 0 al desconectarse del coche. */
    public static final java.util.Set<Integer> VOLATILE = new java.util.HashSet<>(java.util.Arrays.asList(
            0x00020000, 0x00040000, 0x00020009, CALC_LH, CALC_L100,
            0x00040026, 0x00040027, 0x0004000e, 0x00040005));

    /** Datos que no se muestran en la app: el consumo se enseña siempre en L/100 km. */
    public static final java.util.Set<Integer> HIDDEN_UI = new java.util.HashSet<>(java.util.Arrays.asList(CALC_LH, 0x00020009));

    /** En el orden en que se muestran. */
    public static final Map<Integer, Sig> ALL = new LinkedHashMap<>();

    private static void add(int url, String key, String name, String unit, String dc, String sc) {
        ALL.put(url, new Sig(url, key, name, unit, dc, sc));
    }

    static {
        add(0x00020004, "odometro", "Cuentakilómetros", "km", "distance", "total_increasing");
        add(0x00020002, "combustible", "Combustible en el depósito", "L", "volume_storage", "measurement");
        add(0x00020001, "nivel_combustible", "Nivel de combustible", "%", null, "measurement");
        add(0x00020005, "autonomia", "Autonomía", "km", "distance", "measurement");
        add(0x0002001a, "consumo_medio", "Consumo medio", "L/100km", null, "measurement");
        add(CALC_L100, "consumo_calc_l100", "Consumo instantáneo", "L/100km", null, "measurement");
        add(0x00020009, "consumo_instantaneo", "Consumo instantáneo (coche, L/h)", "L/h", null, "measurement");
        add(CALC_LH, "consumo_calc_lh", "Consumo instantáneo (L/h)", "L/h", null, "measurement");
        add(0x00020000, "velocidad", "Velocidad", "km/h", "speed", "measurement");
        add(0x00040000, "rpm", "Régimen del motor", "rpm", null, "measurement");
        add(0x00040001, "temp_refrigerante", "Temperatura del refrigerante", "°C", "temperature", "measurement");
        add(0x00020030, "temp_aceite_cuadro", "Temperatura del aceite (cuadro)", "°C", "temperature", "measurement");
        add(0x0004000f, "temp_aceite", "Temperatura del aceite", "°C", "temperature", "measurement");
        add(0x00020006, "temp_exterior", "Temperatura exterior", "°C", "temperature", "measurement");
        add(0x00050001, "bateria", "Tensión de batería", "V", "voltage", "measurement");
        add(0x00140001, "bateria_cuadro", "Tensión de batería (cuadro)", "V", "voltage", "measurement");
        add(0x00070009, "dias_revision", "Días desde la última revisión", "d", "duration", "measurement");
        add(0x00070012, "km_revision", "Km desde la última revisión", "km", "distance", "measurement");
        add(0x0004000c, "presion_admision", "Presión de admisión", "kPa", "pressure", "measurement");
        add(0x0004000d, "temp_admision", "Temperatura de admisión", "°C", "temperature", "measurement");
        add(0x0004000e, "caudal_aire", "Caudal de aire", "g/s", null, "measurement");
        add(0x00040016, "presion_turbo", "Presión de sobrealimentación", "kPa", "pressure", "measurement");
        add(0x00040026, "acelerador_abs", "Acelerador (absoluto)", "%", null, "measurement");
        add(0x00040027, "acelerador_rel", "Acelerador (relativo)", "%", null, "measurement");
        add(0x00040005, "carga_motor", "Carga del motor", "%", null, "measurement");
        add(0x00040029, "temp_catalizador", "Temperatura del catalizador", "°C", "temperature", "measurement");
    }

    public static Sig get(int url) { return ALL.get(url); }

    /** Rango típico de cada dato, para llenar el anillo de las minigráficas (null = usar el del minuto). */
    public static float[] range(int url) {
        switch (url) {
            case 0x00020000: return new float[]{0, 200};      // velocidad
            case 0x00040000: return new float[]{0, 6500};     // rpm
            case CALC_L100: return new float[]{0, 30};
            case CALC_LH: case 0x00020009: return new float[]{0, 20};
            case 0x0002001a: return new float[]{0, 20};
            case 0x00040026: case 0x00040027: case 0x00040005: case 0x00020001: return new float[]{0, 100};
            case 0x00040001: return new float[]{0, 130};      // refrigerante
            case 0x00020030: case 0x0004000f: return new float[]{0, 150};
            case 0x0004000d: case 0x00020006: return new float[]{-10, 80};
            case 0x00040029: return new float[]{0, 900};      // catalizador
            case 0x00050001: case 0x00140001: return new float[]{11, 15};
            case 0x00020002: return new float[]{0, 60};       // litros
            case 0x00020005: return new float[]{0, 900};      // autonomía
            case 0x0004000c: case 0x00040016: return new float[]{0, 250};
            case 0x0004000e: return new float[]{0, 200};
            default: return null;
        }
    }

    public static String fmt(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** Decimales con sentido para mostrar cada dato en grande. */
    public static int decimals(int url) {
        switch (url) {
            case CALC_L100: case CALC_LH: case 0x00020009: case 0x0002001a:
            case 0x00020002: case 0x00050001: case 0x00140001: case 0x0004000e:
                return 1;
            default:
                return 0;
        }
    }

    /** Número con coma decimal y separador de miles español (p. ej. «7,2», «128.167»). */
    public static String fmtEs(int url, double v) {
        return String.format(java.util.Locale.GERMANY, "%,." + decimals(url) + "f", v);
    }

    public static String fmtWithUnit(int url, double v) {
        Sig s = get(url);
        return fmtEs(url, v) + (s == null || s.unit.isEmpty() ? "" : " " + s.unit);
    }

    private Signals() { }
}
