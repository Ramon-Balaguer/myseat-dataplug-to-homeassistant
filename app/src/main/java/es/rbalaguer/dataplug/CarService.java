package es.rbalaguer.dataplug;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.SystemClock;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Servicio en primer plano: mientras el coche está encendido (Bluetooth del coche conectado)
 * mantiene la conexión con el DataPlug, guarda los valores y los publica por MQTT.
 */
@SuppressLint("MissingPermission")
public class CarService extends Service {

    public interface UiListener {
        void onStatus();
        void onValue(int url, float v);
        void onLog(String line);
    }

    static final String ACTION_CAR_ON = "car_on", ACTION_MANUAL = "manual", ACTION_STOP = "stop";
    static volatile CarService instance;
    static volatile UiListener ui;
    static volatile String plugStatus = "Esperando al coche", mqttStatus = "—";

    private volatile boolean carPresent, manual, running = true;
    private volatile DongleClient client;
    private Thread dongleThread;
    private volatile String link = "offline";
    private volatile boolean linkDirty = true;
    private Mqtt mqtt;
    private final Set<String> discovered = new HashSet<>();
    private volatile long idleSince;
    private volatile long backoffUntil;
    private volatile int mqttFails;

    /** Botón «Reconectar MQTT»: cierra la conexión y lo intenta ya. */
    void reconnectMqtt() {
        closeMqtt(false);
        backoffUntil = 0;
        mqttFails = 0;
        linkDirty = true;
        setMqtt("reconectando…");
        log(this, "Reconexión MQTT pedida por el usuario.");
    }

    // ------------------------------------------------------------------ arranque

    static void start(Context c, String action) {
        try {
            c.startForegroundService(new Intent(c, CarService.class).setAction(action));
        } catch (Exception e) {
            log(c, "No pude arrancar el servicio: " + e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("coche", "Conexión con el coche", NotificationManager.IMPORTANCE_LOW));
        goForeground();
        Thread sync = new Thread(this::syncLoop, "mqtt");
        sync.setDaemon(true);
        sync.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (!running) {
            running = true;
            Thread sync = new Thread(this::syncLoop, "mqtt");
            sync.setDaemon(true);
            sync.start();
        }
        String a = intent == null || intent.getAction() == null ? ACTION_CAR_ON : intent.getAction();
        switch (a) {
            case ACTION_MANUAL: manual = true; ensureDongle(); break;
            case ACTION_STOP: manual = false; carPresent = false; stopDongle(); break;
            default: carPresent = true; ensureDongle(); break;
        }
        return START_NOT_STICKY;
    }

    void carOff() {
        carPresent = false;
        if (!manual) stopDongle();
    }

    @Override
    public void onDestroy() {
        running = false;
        stopDongle();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private Notification notification() {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "coche")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("DataPlug · " + plugStatus)
                .setContentText("MQTT: " + mqttStatus)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    private void goForeground() {
        try {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } catch (Exception e) {
            log(this, "No puedo ponerme en primer plano: " + e);
        }
    }

    private void refresh() {
        try { getSystemService(NotificationManager.class).notify(1, notification()); } catch (Exception ignored) { }
        UiListener u = ui;
        if (u != null) u.onStatus();
    }

    private void setPlug(String s) { plugStatus = s; refresh(); }
    private void setMqtt(String s) { mqttStatus = s; refresh(); }

    private void setLink(String s) {
        if (!s.equals(link)) { link = s; linkDirty = true; }
    }

    // ------------------------------------------------------------------ DataPlug

    private synchronized void ensureDongle() {
        if (dongleThread != null && dongleThread.isAlive()) return;
        idleSince = 0;
        dongleThread = new Thread(this::dongleLoop, "dataplug");
        dongleThread.start();
    }

    private void stopDongle() {
        DongleClient c = client;
        if (c != null) c.close();
    }

    private BluetoothDevice findPlug() {
        BluetoothManager bm = getSystemService(BluetoothManager.class);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null || !ad.isEnabled()) return null;
        String saved = Config.plugAddr(this);
        for (BluetoothDevice d : ad.getBondedDevices()) {
            if (saved != null ? d.getAddress().equalsIgnoreCase(saved) : (d.getName() != null && d.getName().startsWith("DP_"))) {
                if (saved == null) Config.p(this).edit().putString("plug_addr", d.getAddress()).putString("plug_name", d.getName()).apply();
                return d;
            }
        }
        return null;
    }

    private final DongleClient.Listener dongleListener = new DongleClient.Listener() {
        @Override public void onStatus(String s) { setPlug(s); }
        @Override public void onConnected(String mode) {
            setPlug("● Conectado al coche");
            setLink("online");
            CarService.log(CarService.this, "Conectado al DataPlug (" + mode + ").");
        }
        private final java.util.Set<Integer> seenUnknown = new java.util.HashSet<>();

        @Override public void onValue(int url, int state, float v) {
            if (Signals.get(url) == null && seenUnknown.add(url * 8 + Math.min(state, 7))) {
                CarService.log(CarService.this, String.format(Locale.ROOT, "Dato sin identificar 0x%08X = %s%s",
                        url, Signals.fmt(v), state != 0 ? " (estado " + state + ")" : ""));
            }
            Store st = Store.get(CarService.this);
            if (state != 0) { if (state == 4) st.markNoData(url); return; }
            long now = System.currentTimeMillis();
            st.put(url, v, now);
            UiListener u = ui;
            if (u != null) u.onValue(url, v);
            if (url == Signals.URL_MAF || url == Signals.URL_SPEED) computeConsumption(st, now);
        }
        @Override public void log(String s) { CarService.log(CarService.this, s); }
    };

    /** Consumo instantáneo a partir del caudal de aire (g/s) y la velocidad. */
    private void computeConsumption(Store st, long now) {
        Float maf = st.values().get(Signals.URL_MAF);
        if (maf == null) return;
        boolean diesel = "diesel".equals(Config.fuel(this));
        // relación aire/combustible y densidad (g/L); en diésel es solo orientativo
        double afr = diesel ? 22.0 : 14.7, density = diesel ? 832 : 745;
        float lh = (float) (maf * 3600.0 / (afr * density));
        st.put(Signals.CALC_LH, lh, now);
        UiListener u = ui;
        if (u != null) u.onValue(Signals.CALC_LH, lh);
        Float speed = st.values().get(Signals.URL_SPEED);
        if (speed != null) {
            // parado (≤ 3 km/h): el consumo por 100 km no tiene sentido y se publica 0
            float l100 = speed > 3 ? Math.min(99.9f, lh / speed * 100f) : 0f;
            st.put(Signals.CALC_L100, l100, now);
            if (u != null) u.onValue(Signals.CALC_L100, l100);
        }
    }

    /** Al perder la conexión con el coche, los datos que cambian continuamente pasan a 0. */
    private void zeroVolatile() {
        Store st = Store.get(this);
        long now = System.currentTimeMillis();
        java.util.Map<Integer, Float> vals = st.values();
        UiListener u = ui;
        for (int url : Signals.VOLATILE) {
            Float v = vals.get(url);
            if (v != null && v != 0f) {
                st.put(url, 0f, now);
                if (u != null) u.onValue(url, 0f);
            }
        }
    }

    private void dongleLoop() {
        int failures = 0;
        while (running && (carPresent || manual)) {
            BluetoothDevice dev = findPlug();
            String pin = Config.pin(this);
            if (dev == null) { setPlug("No encuentro el DataPlug emparejado (o el Bluetooth está apagado)"); break; }
            if (pin.isEmpty()) { setPlug("Falta el BT PIN"); break; }
            setPlug("Conectando con el DataPlug…");
            DongleClient c = new DongleClient(dev, pin, dongleListener);
            client = c;
            boolean ok = c.run();
            client = null;
            setLink("offline");
            if (ok) zeroVolatile();
            if (!running || !(carPresent || manual)) break;
            failures = ok ? 0 : failures + 1;
            // si nos despertó el coche pero el plug no contesta, no insistir indefinidamente
            if (!manual && failures >= 6) {
                log(this, "El DataPlug no responde tras 6 intentos: dejo de intentarlo hasta la próxima conexión del coche.");
                carPresent = false;
                break;
            }
            setPlug(ok ? "Conexión perdida, reintentando…" : plugStatus + " · reintentando…");
            SystemClock.sleep(ok ? 3000 : 10000);
        }
        if (!(carPresent || manual)) setPlug("Coche apagado");
        idleSince = SystemClock.elapsedRealtime();
    }

    // ------------------------------------------------------------------ MQTT

    private void closeMqtt(boolean graceful) {
        Mqtt m = mqtt;
        mqtt = null;
        if (m != null) { if (graceful) m.disconnect(); else m.close(); }
    }

    private void syncLoop() {
        long lastPing = 0;
        backoffUntil = 0;
        while (running) {
            SystemClock.sleep(2000);
            long now = SystemClock.elapsedRealtime();
            boolean active = dongleThread != null && dongleThread.isAlive();
            boolean pending = Store.get(this).dirty() || linkDirty;
            if (!active) {
                if (idleSince == 0) idleSince = now;
                if (!pending && now - idleSince > 10_000) break;
                // sin coche: seguir intentando 15 min (la VPN puede tardar) y luego dejarlo a FlushJob
                if (pending && now - idleSince > 15 * 60_000) break;   // lo deja a FlushJob (abajo)
            }
            if (Config.mqttPass(this).isEmpty()) { setMqtt("sin configurar"); if (!active && now - idleSince > 10_000) break; continue; }
            if (now < backoffUntil) continue;
            try {
                if (mqtt == null) {
                    mqtt = Sync.connect(this);
                    discovered.clear();
                    linkDirty = true;
                    mqttFails = 0;
                    setMqtt("conectado a " + Config.mqttHost(this));
                    log(this, "MQTT conectado.");
                }
                if (pending) {
                    boolean l = linkDirty;
                    linkDirty = false;
                    try {
                        Sync.publish(mqtt, this, discovered, l ? link : null);
                    } catch (IOException e) {
                        if (l) linkDirty = true;
                        throw e;
                    }
                    lastPing = now;
                } else if (now - lastPing > 30_000) {
                    mqtt.ping();
                    lastPing = now;
                }
            } catch (IOException e) {
                mqttFails++;
                long wait = mqttFails <= 8 ? 15_000 : 60_000;   // 2 min cada 15 s, luego cada minuto
                backoffUntil = now + wait;
                String at = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date(System.currentTimeMillis() + wait));
                setMqtt("sin conexión (" + e.getMessage() + ") · reintento a las " + at);
                if (mqttFails == 1 || mqttFails % 10 == 0) log(this, "MQTT sin conexión (" + mqttFails + "): " + e.getMessage());
                closeMqtt(false);
            }
        }
        closeMqtt(true);
        if (Store.get(this).dirty()) FlushJob.schedule(this, true);
        running = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        plugStatus = "Esperando al coche";
        UiListener u = ui;
        if (u != null) u.onStatus();
    }

    // ------------------------------------------------------------------ registro

    private static final Object LOG_LOCK = new Object();

    static void log(Context c, String s) {
        String line = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date()) + "  " + s;
        synchronized (LOG_LOCK) {
            File f = new File(c.getFilesDir(), "servicio.log");
            if (f.length() > 1_000_000) {
                File old = new File(c.getFilesDir(), "servicio.log.1");
                old.delete();
                f.renameTo(old);
            }
            try (FileWriter w = new FileWriter(f, true)) { w.write(line + "\n"); } catch (IOException ignored) { }
        }
        UiListener u = ui;
        if (u != null) u.onLog(line);
    }
}
