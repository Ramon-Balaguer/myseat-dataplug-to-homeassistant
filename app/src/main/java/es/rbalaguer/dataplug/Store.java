package es.rbalaguer.dataplug;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Último valor de cada dato (para MQTT) e histórico de muestras (para las gráficas). */
public final class Store extends SQLiteOpenHelper {
    private static Store instance;
    private final SharedPreferences sp;

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        super(c, "historico.db", null, 1);
        sp = c.getSharedPreferences("estado", Context.MODE_PRIVATE);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE muestras (ts INTEGER NOT NULL, url INTEGER NOT NULL, valor REAL NOT NULL)");
        db.execSQL("CREATE INDEX muestras_url_ts ON muestras(url, ts)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    public synchronized void put(int url, float v, long ts) {
        float prev = sp.getFloat("v_" + url, Float.NaN);
        sp.edit().putFloat("v_" + url, v).putLong("t_" + url, ts)
                .putLong("last", ts).putBoolean("dirty", true).apply();
        if (prev != v) {
            ContentValues cv = new ContentValues();
            cv.put("ts", ts);
            cv.put("url", url);
            cv.put("valor", v);
            getWritableDatabase().insert("muestras", null, cv);
        }
    }

    public synchronized Map<Integer, Float> values() {
        Map<Integer, Float> m = new LinkedHashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith("v_") && e.getValue() instanceof Float) {
                m.put(Integer.parseInt(e.getKey().substring(2)), (Float) e.getValue());
            }
        }
        return m;
    }

    /** Objetos que el plug declara pero para los que el coche no da datos. */
    public synchronized void markNoData(int url) {
        java.util.Set<String> set = new java.util.HashSet<>(sp.getStringSet("nodata", new java.util.HashSet<>()));
        if (set.add(String.valueOf(url))) sp.edit().putStringSet("nodata", set).apply();
    }

    public java.util.Set<Integer> noData() {
        java.util.Set<Integer> r = new java.util.TreeSet<>();
        for (String x : sp.getStringSet("nodata", new java.util.HashSet<>())) r.add(Integer.parseInt(x));
        return r;
    }

    public long time(int url) { return sp.getLong("t_" + url, 0); }
    public long lastUpdate() { return sp.getLong("last", 0); }
    public boolean dirty() { return sp.getBoolean("dirty", false); }

    /** Marca como enviado si no ha llegado nada nuevo desde «snapshot». */
    public synchronized void clearDirty(long snapshot) {
        if (sp.getLong("last", 0) == snapshot) sp.edit().putBoolean("dirty", false).apply();
    }

    /** Muestras de un dato desde «since» (ms), en orden. Cada elemento: {ts, valor}. */
    public synchronized List<double[]> samples(int url, long since) {
        List<double[]> out = new ArrayList<>();
        // el último valor anterior a la ventana, para que la línea empiece en el borde
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT ts, valor FROM muestras WHERE url=? AND ts<? ORDER BY ts DESC LIMIT 1",
                new String[]{String.valueOf(url), String.valueOf(since)})) {
            if (c.moveToFirst()) out.add(new double[]{since, c.getDouble(1)});
        }
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT ts, valor FROM muestras WHERE url=? AND ts>=? ORDER BY ts",
                new String[]{String.valueOf(url), String.valueOf(since)})) {
            while (c.moveToNext()) out.add(new double[]{c.getLong(0), c.getDouble(1)});
        }
        return out;
    }
}
