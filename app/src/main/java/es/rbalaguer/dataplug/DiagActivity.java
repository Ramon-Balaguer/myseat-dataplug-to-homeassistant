package es.rbalaguer.dataplug;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.Parcelable;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/**
 * Herramienta de diagnóstico para el SEAT/VW DataPlug (Texa).
 * Busca el dispositivo, lo empareja, lista sus servicios, abre canales RFCOMM
 * y prueba TLS, ELM327 y GATT, guardando todo en un registro.
 */
@SuppressLint({"MissingPermission", "SetTextI18n"})
public class DiagActivity extends Activity {

    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    static class DevInfo {
        BluetoothDevice dev;
        String name;
        int rssi = Integer.MIN_VALUE;
        boolean seenClassic, seenLe, bonded;
        final List<UUID> uuids = new ArrayList<>();
        boolean advLogged;
    }

    private BluetoothAdapter adapter;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private TextView logView, selectedView;
    private ScrollView logScroll;
    private LinearLayout deviceList;
    private EditText pinEdit, sendEdit, idEdit, keyEdit, vinEdit;

    private final Map<String, DevInfo> devices = new LinkedHashMap<>();
    private volatile BluetoothDevice selected;

    private volatile BluetoothSocket socket;
    private volatile OutputStream out;
    private final LinkedBlockingQueue<byte[]> rx = new LinkedBlockingQueue<>();
    private volatile String lastGoodMethod;
    private volatile CountDownLatch uuidLatch;

    private BluetoothGatt gatt;
    private final ArrayDeque<Runnable> gattQueue = new ArrayDeque<>();

    private File logFile;
    private FileWriter logWriter;
    private final long t0 = SystemClock.elapsedRealtime();
    private boolean scanning;

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        openLog();
        buildUi();
        BluetoothManager bm = getSystemService(BluetoothManager.class);
        adapter = bm == null ? null : bm.getAdapter();

        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_UUID);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        f.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY - 1);
        registerReceiver(btReceiver, f, Context.RECEIVER_EXPORTED);

        log("DataPlug diagnóstico · " + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        log("Registro: " + logFile.getAbsolutePath());
        if (adapter == null) {
            log("ERROR: este móvil no tiene Bluetooth.");
        } else if (!hasPerms()) {
            askPerms();
        } else {
            afterPerms();
        }
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(btReceiver); } catch (Exception ignored) { }
        stopScan();
        closeSocket();
        if (gatt != null) { gatt.close(); gatt = null; }
        worker.shutdownNow();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ interfaz

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private Button btn(String text, Runnable r) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        if (r != null) b.setOnClickListener(v -> r.run());
        return b;
    }

    private LinearLayout row(View... views) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) {
            l.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return l;
    }

    private TextView statusView;
    private LinearLayout valuesBox;
    private final Map<Integer, TextView> valueViews = new HashMap<>();

    /** Orden en el que se muestran los valores conocidos. */
    static final int[] VALUE_ORDER = {
            0x00020004, 0x00020002, 0x00020001, 0x00020005, 0x0002001a, 0x00020009,
            0x00020000, 0x00040000, 0x00040001, 0x00020030, 0x0004000f, 0x00020006,
            0x00050001, 0x00140001, 0x00070009, 0x00070012, 0x0004000c, 0x0004000d,
            0x0004000e, 0x00040016, 0x00040026, 0x00040027, 0x00040005};

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left + dp(12), i.top + dp(4), i.right + dp(12), i.bottom + dp(4));
            return WindowInsets.CONSUMED;
        });

        statusView = new TextView(this);
        statusView.setText("Desconectado");
        statusView.setTextSize(15);
        statusView.setPadding(0, dp(2), 0, dp(6));
        root.addView(statusView);

        pinEdit = new EditText(this);
        pinEdit.setHint("BT PIN de la etiqueta");
        pinEdit.setSingleLine(true);
        pinEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        pinEdit.setText(getPreferences(MODE_PRIVATE).getString("pin", ""));
        Button connect = btn("Conectar", () -> bg(this::srpConnect));
        connect.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(row(pinEdit, connect, btn("Desconectar", () -> bg(() -> {
            closeTls();
            closeSocket();
            setStatus("Desconectado");
        }))));

        ScrollView valuesScroll = new ScrollView(this);
        valuesBox = new LinearLayout(this);
        valuesBox.setOrientation(LinearLayout.VERTICAL);
        valuesBox.setPadding(0, dp(6), 0, dp(6));
        valuesScroll.addView(valuesBox);
        for (int url : VALUE_ORDER) valueRow(url);
        root.addView(valuesScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2f));

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(10);
        logView.setTextIsSelectable(true);
        logView.setTextColor(Color.rgb(200, 230, 200));
        logView.setBackgroundColor(Color.rgb(16, 20, 16));
        logView.setPadding(dp(4), dp(4), dp(4), dp(4));
        logView.setText("", TextView.BufferType.EDITABLE);
        logScroll.addView(logView);
        logScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        Button toggle = btn("Ver registro", null);
        toggle.setOnClickListener(v -> {
            boolean show = logScroll.getVisibility() != View.VISIBLE;
            logScroll.setVisibility(show ? View.VISIBLE : View.GONE);
            toggle.setText(show ? "Ocultar registro" : "Ver registro");
        });
        root.addView(row(toggle, btn("Compartir registro", this::shareLog)));
        root.addView(logScroll, lp);

        // Controles de diagnóstico: existen pero no se muestran (los usa el modo remoto).
        deviceList = new LinearLayout(this);
        selectedView = new TextView(this);
        idEdit = new EditText(this);
        keyEdit = new EditText(this);
        vinEdit = new EditText(this);
        vinEdit.setText(getPreferences(MODE_PRIVATE).getString("vin", ""));
        sendEdit = new EditText(this);

        setContentView(root);
    }

    private TextView valueRow(int url) {
        TextView tv = valueViews.get(url);
        if (tv != null) return tv;
        tv = new TextView(this);
        tv.setTextSize(SIGNALS.containsKey(url) ? 17 : 13);
        tv.setPadding(0, dp(3), 0, dp(3));
        if (!SIGNALS.containsKey(url)) tv.setTextColor(Color.GRAY);
        String[] sig = SIGNALS.get(url);
        tv.setText((sig == null ? String.format("0x%08X", url) : sig[0]) + ":  —");
        valueViews.put(url, tv);
        valuesBox.addView(tv);
        return tv;
    }

    private void showValue(int url, String text) {
        if (!SIGNALS.containsKey(url)) return;   // los no identificados solo van al registro
        ui.post(() -> {
            String[] sig = SIGNALS.get(url);
            valueRow(url).setText((sig == null ? String.format("0x%08X", url) : sig[0]) + ":  " + text);
        });
    }

    private void setStatus(String s) { ui.post(() -> statusView.setText(s)); }

    private void autoConnectIfReady() {
        if (getIntent() != null && getIntent().hasExtra("auto")) return;
        if (pinEdit.getText().toString().trim().isEmpty()) {
            setStatus("Escribe el BT PIN de la etiqueta y pulsa Conectar");
            return;
        }
        DevInfo plug = null;
        synchronized (devices) {
            for (DevInfo di : devices.values()) if (di.name != null && di.name.startsWith("DP_")) plug = di;
        }
        if (plug == null) {
            setStatus("No hay ningún DataPlug emparejado: emparéjalo en Ajustes › Bluetooth");
            return;
        }
        select(plug);
        bg(this::srpConnect);
    }

    private void bg(Runnable r) {
        worker.execute(() -> {
            try { r.run(); } catch (Throwable t) { log("ERROR: " + t); }
        });
    }

    // ------------------------------------------------------------------ registro

    private void openLog() {
        String ts = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        logFile = new File(getFilesDir(), "dataplug-" + ts + ".log");
        try { logWriter = new FileWriter(logFile, true); } catch (IOException e) { logWriter = null; }
    }

    void log(String s) {
        String line = String.format(Locale.US, "%8.3f %s", (SystemClock.elapsedRealtime() - t0) / 1000.0, s);
        synchronized (this) {
            if (logWriter != null) {
                try { logWriter.write(line); logWriter.write('\n'); logWriter.flush(); } catch (IOException ignored) { }
            }
        }
        ui.post(() -> {
            Editable e = logView.getEditableText();
            e.append(line).append('\n');
            if (e.length() > 300_000) e.delete(0, e.length() - 200_000);
            logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    static String hex(byte[] b, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format("%02X", b[off + i] & 0xff));
        }
        return sb.toString();
    }

    static String hexdump(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length; i += 16) {
            int n = Math.min(16, b.length - i);
            sb.append(String.format(Locale.US, "    %04X: ", i));
            StringBuilder asc = new StringBuilder();
            for (int j = 0; j < 16; j++) {
                if (j < n) {
                    int v = b[i + j] & 0xff;
                    sb.append(String.format("%02X ", v));
                    asc.append(v >= 32 && v < 127 ? (char) v : '.');
                } else {
                    sb.append("   ");
                }
            }
            sb.append(" |").append(asc).append('|');
            if (i + 16 < b.length) sb.append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ permisos

    private String[] neededPerms() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasPerms() {
        for (String p : neededPerms()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void askPerms() { requestPermissions(neededPerms(), 1); }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (hasPerms()) {
            log("Permisos concedidos.");
            afterPerms();
        } else {
            log("Faltan permisos de Bluetooth: sin ellos no se puede hacer nada.");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (hasPerms()) handleAuto(intent);
    }

    /** Arranque remoto por adb: am start ... --es auto psk */
    private void handleAuto(Intent intent) {
        String auto = intent == null ? null : intent.getStringExtra("auto");
        if (auto == null) return;
        intent.removeExtra("auto");
        DevInfo plug = null;
        synchronized (devices) {
            for (DevInfo di : devices.values()) if (di.name != null && di.name.startsWith("DP_")) plug = di;
        }
        if (plug == null) { log("Auto: no encuentro ningún DP_ emparejado."); return; }
        select(plug);
        log("Auto: lanzando «" + auto + "» por petición remota.");
        if (auto.equals("psk")) bg(this::pskCandidates);
        else if (auto.equals("diag")) bg(this::fullDiagnostic);
        else if (auto.equals("srp")) bg(this::srpConnect);
    }

    private void afterPerms() {
        if (adapter == null) return;
        if (!adapter.isEnabled()) {
            log("El Bluetooth está apagado: pidiendo encenderlo.");
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            return;
        }
        log("Bluetooth listo. Adaptador: " + adapter.getName());
        listBonded();
        handleAuto(getIntent());
    }

    // ------------------------------------------------------------------ dispositivos

    private static String typeName(int t) {
        switch (t) {
            case BluetoothDevice.DEVICE_TYPE_CLASSIC: return "clásico";
            case BluetoothDevice.DEVICE_TYPE_LE: return "BLE";
            case BluetoothDevice.DEVICE_TYPE_DUAL: return "dual";
            default: return "desconocido";
        }
    }

    private static String bondName(int s) {
        switch (s) {
            case BluetoothDevice.BOND_BONDED: return "emparejado";
            case BluetoothDevice.BOND_BONDING: return "emparejando…";
            default: return "no emparejado";
        }
    }

    private static boolean looksLikePlug(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("plug") || n.contains("texa") || n.contains("seat") || n.contains("vw")
                || n.contains("volkswagen") || n.contains("dp") || n.contains("obd") || n.contains("connect");
    }

    private DevInfo addDevice(BluetoothDevice d, int rssi, boolean classic, boolean le) {
        DevInfo di;
        boolean isNew;
        synchronized (devices) {
            di = devices.get(d.getAddress());
            isNew = di == null;
            if (isNew) {
                di = new DevInfo();
                di.dev = d;
                devices.put(d.getAddress(), di);
            }
        }
        String n = d.getName();
        if (n != null) di.name = n;
        if (rssi != Integer.MIN_VALUE) di.rssi = rssi;
        di.seenClassic |= classic;
        di.seenLe |= le;
        di.bonded = d.getBondState() == BluetoothDevice.BOND_BONDED;
        if (isNew) {
            log("Encontrado: " + (di.name == null ? "(sin nombre)" : di.name) + " " + d.getAddress()
                    + " tipo=" + typeName(d.getType()) + (rssi != Integer.MIN_VALUE ? " rssi=" + rssi : "")
                    + (looksLikePlug(di.name) ? "  ★ posible DataPlug" : ""));
        }
        ui.post(this::refreshDeviceList);
        return di;
    }

    private void refreshDeviceList() {
        deviceList.removeAllViews();
        List<DevInfo> list;
        synchronized (devices) { list = new ArrayList<>(devices.values()); }
        // primero los que parecen el plug, luego por intensidad
        list.sort((a, b) -> {
            int pa = looksLikePlug(a.name) ? 1 : 0, pb = looksLikePlug(b.name) ? 1 : 0;
            if (pa != pb) return pb - pa;
            return Integer.compare(b.rssi, a.rssi);
        });
        for (DevInfo di : list) {
            String label = (looksLikePlug(di.name) ? "★ " : "") + (di.name == null ? "(sin nombre)" : di.name)
                    + "\n" + di.dev.getAddress() + " · " + typeName(di.dev.getType())
                    + (di.bonded ? " · emparejado" : "")
                    + (di.rssi != Integer.MIN_VALUE ? " · " + di.rssi + " dBm" : "");
            Button b = btn(label, () -> select(di));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            if (selected != null && selected.getAddress().equals(di.dev.getAddress())) {
                b.setTextColor(Color.rgb(120, 220, 255));
            }
            deviceList.addView(b);
        }
    }

    private void select(DevInfo di) {
        selected = di.dev;
        selectedView.setText("Seleccionado: " + (di.name == null ? "(sin nombre)" : di.name) + " " + di.dev.getAddress()
                + " · " + typeName(di.dev.getType()) + " · " + bondName(di.dev.getBondState()));
        log("Seleccionado " + di.dev.getAddress() + " (" + di.name + "), tipo " + typeName(di.dev.getType())
                + ", " + bondName(di.dev.getBondState()) + ", clase " + (di.dev.getBluetoothClass() == null ? "?" : Integer.toHexString(di.dev.getBluetoothClass().hashCode())));
        ParcelUuid[] cached = di.dev.getUuids();
        if (cached != null) for (ParcelUuid u : cached) log("  UUID en caché: " + u + " " + uuidName(u.getUuid()));
        refreshDeviceList();
    }

    private void listBonded() {
        if (adapter == null || !hasPerms()) return;
        java.util.Set<BluetoothDevice> set = adapter.getBondedDevices();
        log("Emparejados en el móvil: " + (set == null ? 0 : set.size()));
        if (set != null) for (BluetoothDevice d : set) addDevice(d, Integer.MIN_VALUE, false, false);
    }

    private final ScanCallback leCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult r) {
            DevInfo di = addDevice(r.getDevice(), r.getRssi(), false, true);
            if (!di.advLogged && r.getScanRecord() != null) {
                di.advLogged = true;
                byte[] raw = r.getScanRecord().getBytes();
                StringBuilder sb = new StringBuilder("Anuncio BLE de " + r.getDevice().getAddress()
                        + " (" + r.getScanRecord().getDeviceName() + ")");
                if (r.getScanRecord().getServiceUuids() != null) {
                    sb.append(" servicios=").append(r.getScanRecord().getServiceUuids());
                }
                if (r.getScanRecord().getManufacturerSpecificData() != null) {
                    for (int i = 0; i < r.getScanRecord().getManufacturerSpecificData().size(); i++) {
                        int id = r.getScanRecord().getManufacturerSpecificData().keyAt(i);
                        byte[] v = r.getScanRecord().getManufacturerSpecificData().valueAt(i);
                        sb.append(String.format(" fabricante=0x%04X:[%s]", id, hex(v, 0, v.length)));
                    }
                }
                if (looksLikePlug(di.name) && raw != null) sb.append('\n').append(hexdump(trimAdv(raw)));
                log(sb.toString());
            }
        }

        @Override
        public void onScanFailed(int errorCode) { log("Escaneo BLE falló: código " + errorCode); }
    };

    private static byte[] trimAdv(byte[] raw) {
        int end = raw.length;
        while (end > 0 && raw[end - 1] == 0) end--;
        return Arrays.copyOf(raw, end);
    }

    private void startScan() {
        if (adapter == null) return;
        if (!hasPerms()) { askPerms(); return; }
        if (!adapter.isEnabled()) { afterPerms(); return; }
        stopScan();
        log("Buscando dispositivos (clásico + BLE, 15 s)… Asegúrate de que el coche tiene el contacto puesto.");
        adapter.startDiscovery();
        if (adapter.getBluetoothLeScanner() != null) {
            adapter.getBluetoothLeScanner().startScan(leCallback);
            scanning = true;
        }
        ui.postDelayed(this::stopScan, 15000);
    }

    private void stopScan() {
        if (adapter == null || !hasPerms()) return;
        if (scanning && adapter.getBluetoothLeScanner() != null) {
            try { adapter.getBluetoothLeScanner().stopScan(leCallback); } catch (Exception ignored) { }
            scanning = false;
            log("Escaneo BLE detenido.");
        }
        if (adapter.isDiscovering()) adapter.cancelDiscovery();
    }

    @SuppressWarnings("deprecation")
    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (a == null) return;
            switch (a) {
                case BluetoothDevice.ACTION_FOUND: {
                    int rssi = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE);
                    if (d != null) addDevice(d, rssi == Short.MIN_VALUE ? Integer.MIN_VALUE : rssi, true, false);
                    break;
                }
                case BluetoothAdapter.ACTION_DISCOVERY_STARTED:
                    log("Búsqueda clásica iniciada.");
                    break;
                case BluetoothAdapter.ACTION_DISCOVERY_FINISHED:
                    log("Búsqueda clásica terminada.");
                    break;
                case BluetoothDevice.ACTION_UUID: {
                    Parcelable[] arr = i.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID);
                    log("SDP de " + (d == null ? "?" : d.getAddress()) + ": " + (arr == null ? "sin respuesta / ningún servicio" : arr.length + " servicios"));
                    DevInfo di = null;
                    if (d != null) synchronized (devices) { di = devices.get(d.getAddress()); }
                    if (arr != null) {
                        for (Parcelable p : arr) {
                            UUID u = ((ParcelUuid) p).getUuid();
                            log("  UUID " + u + " " + uuidName(u));
                            if (di != null && !di.uuids.contains(u)) di.uuids.add(u);
                        }
                    }
                    CountDownLatch l = uuidLatch;
                    if (l != null) l.countDown();
                    break;
                }
                case BluetoothDevice.ACTION_BOND_STATE_CHANGED: {
                    int s = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
                    int prev = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1);
                    log("Emparejamiento " + (d == null ? "?" : d.getAddress()) + ": " + bondName(prev) + " → " + bondName(s)
                            + (s == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING ? "  (FALLÓ)" : ""));
                    if (d != null) addDevice(d, Integer.MIN_VALUE, false, false);
                    break;
                }
                case BluetoothDevice.ACTION_PAIRING_REQUEST: {
                    int variant = i.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1);
                    int key = i.getIntExtra(BluetoothDevice.EXTRA_PAIRING_KEY, -1);
                    log("Petición de emparejamiento: variante=" + variantName(variant) + (key >= 0 ? " clave=" + key : ""));
                    String pin = pinEdit.getText().toString().trim();
                    if (d != null && variant == BluetoothDevice.PAIRING_VARIANT_PIN && !pin.isEmpty()) {
                        try {
                            boolean ok = d.setPin(pin.getBytes(StandardCharsets.US_ASCII));
                            log("  PIN " + pin + " enviado automáticamente: " + ok);
                        } catch (Exception e) {
                            log("  No pude poner el PIN yo: " + e + " → escríbelo en el diálogo del sistema.");
                        }
                    } else if (variant == BluetoothDevice.PAIRING_VARIANT_PIN) {
                        log("  Escribe el PIN en el diálogo del sistema.");
                    }
                    break;
                }
                case BluetoothDevice.ACTION_ACL_CONNECTED:
                    log("Enlace Bluetooth abierto con " + (d == null ? "?" : d.getAddress()));
                    break;
                case BluetoothDevice.ACTION_ACL_DISCONNECTED:
                    log("Enlace Bluetooth cerrado con " + (d == null ? "?" : d.getAddress()));
                    break;
                default:
                    break;
            }
        }
    };

    private static String variantName(int v) {
        switch (v) {
            case 0: return "PIN";
            case 1: return "PASSKEY";
            case 2: return "PASSKEY_CONFIRMATION (comparar número)";
            case 3: return "CONSENT (aceptar)";
            case 4: return "DISPLAY_PASSKEY";
            case 5: return "DISPLAY_PIN";
            case 6: return "OOB";
            default: return String.valueOf(v);
        }
    }

    private static final Map<String, String> UUID_NAMES = new HashMap<>();
    static {
        UUID_NAMES.put("1101", "Serial Port (SPP)");
        UUID_NAMES.put("1200", "PnP Information");
        UUID_NAMES.put("1800", "GAP");
        UUID_NAMES.put("1801", "GATT");
        UUID_NAMES.put("180a", "Device Information");
        UUID_NAMES.put("180f", "Battery");
        UUID_NAMES.put("1000", "Service Discovery Server");
    }

    private static String uuidName(UUID u) {
        String s = u.toString().toLowerCase(Locale.ROOT);
        if (s.endsWith("-0000-1000-8000-00805f9b34fb") && s.startsWith("0000")) {
            String n = UUID_NAMES.get(s.substring(4, 8));
            return n == null ? "(estándar 0x" + s.substring(4, 8) + ")" : "(" + n + ")";
        }
        return "(propietario)";
    }

    private boolean requireSelected() {
        if (selected == null) { log("Primero selecciona un dispositivo de la lista."); return false; }
        return true;
    }

    private void pair() {
        if (!requireSelected()) return;
        stopScan();
        if (selected.getBondState() == BluetoothDevice.BOND_BONDED) {
            log("Ya está emparejado. Si quieres repetir el emparejamiento, olvídalo antes en Ajustes > Bluetooth.");
            return;
        }
        boolean ok = selected.createBond();
        log("Iniciando emparejamiento con " + selected.getAddress() + ": " + ok
                + (pinEdit.getText().length() == 0 ? " (sin PIN escrito: te lo pedirá el sistema)" : ""));
    }

    private void sdp() {
        if (!requireSelected()) return;
        stopScan();
        uuidLatch = new CountDownLatch(1);
        boolean ok = selected.fetchUuidsWithSdp();
        log("Consultando servicios (SDP) de " + selected.getAddress() + ": " + ok);
    }

    // ------------------------------------------------------------------ RFCOMM

    private boolean requireSocket() {
        if (socket != null && socket.isConnected()) return true;
        closeTls();
        log("No hay conexión RFCOMM abierta; conectando…");
        return connectAuto();
    }

    private interface SocketFactory { BluetoothSocket create() throws Exception; }

    private boolean connectAuto() {
        if (!requireSelected()) return false;
        BluetoothDevice d = selected;
        closeSocket();
        stopScan();

        LinkedHashMap<String, SocketFactory> attempts = new LinkedHashMap<>();
        List<UUID> uuids = new ArrayList<>();
        DevInfo di;
        synchronized (devices) { di = devices.get(d.getAddress()); }
        if (di != null) uuids.addAll(di.uuids);
        ParcelUuid[] cached = d.getUuids();
        if (cached != null) for (ParcelUuid p : cached) if (!uuids.contains(p.getUuid())) uuids.add(p.getUuid());
        if (!uuids.contains(SPP)) uuids.add(SPP);
        for (UUID u : uuids) {
            String s = u.toString().toLowerCase(Locale.ROOT);
            // servicios de audio/sistema que no nos interesan
            if (s.startsWith("0000110a") || s.startsWith("0000110b") || s.startsWith("0000110c") || s.startsWith("0000110e")
                    || s.startsWith("0000111e") || s.startsWith("00001108") || s.startsWith("00001112")
                    || s.startsWith("00001200") || s.startsWith("00001000")) continue;
            attempts.put("UUID " + u + " seguro", () -> d.createRfcommSocketToServiceRecord(u));
            attempts.put("UUID " + u + " inseguro", () -> d.createInsecureRfcommSocketToServiceRecord(u));
        }
        for (int ch = 1; ch <= 6; ch++) {
            final int c = ch;
            attempts.put("canal " + ch + " seguro", () -> reflectSocket(d, "createRfcommSocket", c));
            attempts.put("canal " + ch + " inseguro", () -> reflectSocket(d, "createInsecureRfcommSocket", c));
        }
        // el que funcionó la última vez, primero
        if (lastGoodMethod != null && attempts.containsKey(lastGoodMethod)) {
            LinkedHashMap<String, SocketFactory> re = new LinkedHashMap<>();
            re.put(lastGoodMethod, attempts.get(lastGoodMethod));
            re.putAll(attempts);
            attempts = re;
        }

        log("Probando " + attempts.size() + " formas de abrir RFCOMM con " + d.getAddress()
                + " (" + bondName(d.getBondState()) + ")…");
        for (Map.Entry<String, SocketFactory> e : attempts.entrySet()) {
            BluetoothSocket s = null;
            long t = SystemClock.elapsedRealtime();
            try {
                s = e.getValue().create();
                s.connect();
                long ms = SystemClock.elapsedRealtime() - t;
                log("✔ CONECTADO por " + e.getKey() + " (" + ms + " ms)");
                socket = s;
                out = s.getOutputStream();
                lastGoodMethod = e.getKey();
                startReader(s);
                return true;
            } catch (Throwable ex) {
                long ms = SystemClock.elapsedRealtime() - t;
                Throwable root = ex.getCause() != null && ex instanceof java.lang.reflect.InvocationTargetException ? ex.getCause() : ex;
                log("✘ " + e.getKey() + ": " + root.getClass().getSimpleName() + " " + root.getMessage() + " (" + ms + " ms)");
                if (s != null) try { s.close(); } catch (IOException ignored) { }
            }
        }
        log("No se pudo abrir ningún canal RFCOMM.");
        return false;
    }

    private static BluetoothSocket reflectSocket(BluetoothDevice d, String method, int ch) throws Exception {
        Method m = d.getClass().getMethod(method, int.class);
        return (BluetoothSocket) m.invoke(d, ch);
    }

    private void startReader(BluetoothSocket s) {
        rx.clear();
        Thread t = new Thread(() -> {
            byte[] buf = new byte[4096];
            try {
                InputStream in = s.getInputStream();
                int n;
                while ((n = in.read(buf)) > 0) {
                    byte[] c = Arrays.copyOf(buf, n);
                    rx.offer(c);
                    if (quietRx || tlsProto != null) continue;
                    log("RX " + n + " bytes\n" + hexdump(c));
                    describeTls(c, "plug");
                }
                log("La conexión se cerró (fin de datos).");
            } catch (IOException e) {
                if (socket == s) log("La conexión se cerró: " + e.getMessage());
            }
        }, "rx");
        t.setDaemon(true);
        t.start();
    }

    private void closeSocket() {
        BluetoothSocket s = socket;
        socket = null;
        out = null;
        if (s != null) {
            try { s.close(); } catch (IOException ignored) { }
            log("Desconectado.");
            SystemClock.sleep(500);
        }
    }

    private void send(byte[] b) { send(b, true); }

    private void send(byte[] b, boolean dump) {
        org.bouncycastle.tls.TlsClientProtocol tp = tlsProto;
        if (tp != null) {
            try {
                tp.getOutputStream().write(b);
                tp.getOutputStream().flush();
                log("TX (dentro de TLS) " + b.length + " bytes\n" + hexdump(b));
            } catch (IOException e) { log("Error al enviar por TLS: " + e.getMessage()); }
            return;
        }
        OutputStream o = out;
        if (o == null) { log("No hay conexión."); return; }
        try {
            o.write(b);
            o.flush();
            log("TX " + b.length + " bytes" + (dump ? "\n" + hexdump(b) : ""));
            if (dump) describeTls(b, "móvil");
        } catch (IOException e) {
            log("Error al enviar: " + e.getMessage());
        }
    }

    private void sendHex(String s) {
        String clean = s.replaceAll("[^0-9a-fA-F]", "");
        if (clean.length() == 0 || clean.length() % 2 != 0) { log("Hex no válido: " + s); return; }
        byte[] b = new byte[clean.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(clean.substring(2 * i, 2 * i + 2), 16);
        send(b);
    }

    /** Recoge lo que llegue durante ms milisegundos. */
    private byte[] listen(long ms) {
        log("Escuchando " + ms / 1000.0 + " s…");
        java.io.ByteArrayOutputStream acc = new java.io.ByteArrayOutputStream();
        long end = SystemClock.elapsedRealtime() + ms;
        long left;
        while ((left = end - SystemClock.elapsedRealtime()) > 0) {
            try {
                byte[] c = rx.poll(left, TimeUnit.MILLISECONDS);
                if (c != null) acc.write(c, 0, c.length);
            } catch (InterruptedException e) { break; }
        }
        log("Recibido en total: " + acc.size() + " bytes.");
        return acc.toByteArray();
    }

    // ------------------------------------------------------------------ TLS-PSK (BouncyCastle)

    private volatile boolean quietRx;
    private volatile org.bouncycastle.tls.TlsClientProtocol tlsProto;

    /** InputStream que lee de la cola rx (lo que llega del socket). */
    private class RxStream extends InputStream {
        private byte[] cur = new byte[0];
        private int pos;
        volatile boolean waitForever;
        @Override public int read() throws IOException {
            byte[] b = new byte[1];
            int n = read(b, 0, 1);
            return n < 0 ? -1 : b[0] & 0xff;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            while (pos >= cur.length) {
                if (socket == null) return -1;
                try {
                    byte[] c = rx.poll(8, TimeUnit.SECONDS);
                    if (c == null && waitForever) continue;
                    if (c == null) throw new IOException("el plug no contesta (8 s)");
                    cur = c;
                    pos = 0;
                } catch (InterruptedException e) { throw new IOException("interrumpido"); }
            }
            int n = Math.min(len, cur.length - pos);
            System.arraycopy(cur, pos, b, off, n);
            pos += n;
            return n;
        }
    }

    /** OutputStream hacia el socket, registrando lo que se envía. */
    private class TxStream extends OutputStream {
        @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }
        @Override public void write(byte[] b, int off, int len) throws IOException {
            OutputStream o = out;
            if (o == null) throw new IOException("sin conexión");
            o.write(b, off, len);
            o.flush();
            if (!quietRx) log("TX(tls) " + len + " bytes");
        }
    }

    static class PskResult { boolean ok; String alert; String error; }

    private PskResult tryPsk(byte[] identity, byte[] psk, String label, boolean keepOpen) {
        PskResult res = new PskResult();
        closeTls();
        closeSocket();
        if (!connectAuto()) { res.error = "sin RFCOMM"; return res; }
        rx.clear();
        final StringBuilder alert = new StringBuilder();
        org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto crypto =
                new org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto(new SecureRandom());
        org.bouncycastle.tls.PSKTlsClient client = new org.bouncycastle.tls.PSKTlsClient(crypto,
                new org.bouncycastle.tls.BasicTlsPSKIdentity(identity, psk)) {
            @Override protected int[] getSupportedCipherSuites() {
                return new int[]{org.bouncycastle.tls.CipherSuite.TLS_ECDHE_PSK_WITH_AES_128_CBC_SHA256};
            }
            @Override protected org.bouncycastle.tls.ProtocolVersion[] getSupportedVersions() {
                return org.bouncycastle.tls.ProtocolVersion.TLSv12.only();
            }
            @Override public void notifyAlertReceived(short level, short desc) {
                alert.append("recibida ").append(org.bouncycastle.tls.AlertDescription.getText(desc));
            }
            @Override public void notifyAlertRaised(short level, short desc, String msg, Throwable cause) {
                alert.append("enviada ").append(org.bouncycastle.tls.AlertDescription.getText(desc))
                        .append(msg == null ? "" : " (" + msg + ")");
            }
        };
        RxStream rxs = new RxStream();
        org.bouncycastle.tls.TlsClientProtocol proto = new org.bouncycastle.tls.TlsClientProtocol(rxs, new TxStream());
        try {
            proto.connect(client);
            rxs.waitForever = true;
            res.ok = true;
            log("★★★ HANDSHAKE TLS-PSK CORRECTO con " + label + " ★★★");
            if (keepOpen) {
                tlsProto = proto;
                startTlsReader(proto);
            } else {
                proto.close();
            }
        } catch (Exception e) {
            res.alert = alert.toString();
            res.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            try { proto.close(); } catch (Exception ignored) { }
        }
        return res;
    }

    private void startTlsReader(org.bouncycastle.tls.TlsClientProtocol proto) {
        quietRx = false;
        Thread t = new Thread(() -> {
            byte[] buf = new byte[4096];
            try {
                InputStream in = proto.getInputStream();
                int n;
                while ((n = in.read(buf)) > 0) {
                    log("★ DATOS DESCIFRADOS " + n + " bytes\n" + hexdump(Arrays.copyOf(buf, n)));
                }
                log("Sesión TLS cerrada por el plug.");
            } catch (IOException e) {
                if (tlsProto == proto) log("Sesión TLS terminada: " + e.getMessage());
            }
        }, "tls-rx");
        t.setDaemon(true);
        t.start();
    }

    private void closeTls() {
        org.bouncycastle.tls.TlsClientProtocol p = tlsProto;
        tlsProto = null;
        if (p != null) try { p.close(); } catch (Exception ignored) { }
    }

    private static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    private static byte[] parseHexOrNull(String s) {
        String c = s.replaceAll("[\\s:]", "");
        if (c.isEmpty() || c.length() % 2 != 0 || !c.matches("[0-9a-fA-F]+")) return null;
        byte[] b = new byte[c.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(c.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    private static byte[] digest(String alg, byte[] in) {
        try { return MessageDigest.getInstance(alg).digest(in); } catch (Exception e) { return null; }
    }

    /** Campo de texto: "hex:..." para bytes en hexadecimal; si no, texto ASCII. */
    private static byte[] fieldBytes(String s) {
        if (s.startsWith("hex:")) return parseHexOrNull(s.substring(4));
        return ascii(s);
    }

    private void pskManual() {
        if (!requireSelected()) return;
        String id = idEdit.getText().toString();
        String k = keyEdit.getText().toString();
        byte[] idb = fieldBytes(id), kb = fieldBytes(k);
        if (idb == null || kb == null || kb.length == 0) { log("Identidad o clave no válidas (usa texto, o hex:0011AA…)."); return; }
        log("— Probando PSK manual: identidad=\"" + id + "\" clave=\"" + k + "\" —");
        quietRx = false;
        PskResult r = tryPsk(idb, kb, "identidad \"" + id + "\" / clave \"" + k + "\"", true);
        if (!r.ok) log("✘ Falló: alerta " + r.alert + " · " + r.error);
    }

    private void pskCandidates() {
        if (!requireSelected()) return;
        BluetoothDevice d = selected;
        String pin = pinEdit.getText().toString().trim();
        String vin = vinEdit.getText().toString().trim().toUpperCase(Locale.ROOT);
        getPreferences(MODE_PRIVATE).edit().putString("vin", vin).putString("pin", pin).apply();
        String name = d.getName() == null ? "" : d.getName();
        String serial = name.contains("_") ? name.substring(name.lastIndexOf('_') + 1) : name;
        String mac = d.getAddress();
        byte[] macRaw = parseHexOrNull(mac);

        LinkedHashMap<String, byte[]> ids = new LinkedHashMap<>();
        String extraId = idEdit.getText().toString().trim(), extraKey = keyEdit.getText().toString().trim();
        if (!extraId.isEmpty() && fieldBytes(extraId) != null) ids.put("campo «" + extraId + "»", fieldBytes(extraId));
        for (String w : new String[]{"PA", "PP", "PT", "TA", "PK", "PS", "PI", "P", "pa", "PSK_PIN", "PIN", "PSK"}) ids.putIfAbsent(w, ascii(w));
        if (!pin.isEmpty()) {
            ids.put("PIN", ascii(pin));
            ids.put("PIN minúsculas", ascii(pin.toLowerCase(Locale.ROOT)));
            byte[] pb = parseHexOrNull(pin);
            if (pb != null) ids.put("PIN bytes", pb);
        }
        ids.put("serie " + serial, ascii(serial));
        ids.put("nombre " + name, ascii(name));
        if (!vin.isEmpty()) ids.put("VIN", ascii(vin));
        ids.put("MAC texto", ascii(mac));
        ids.put("MAC sin :", ascii(mac.replace(":", "")));
        ids.put("MAC minúsculas", ascii(mac.toLowerCase(Locale.ROOT)));
        if (macRaw != null) ids.put("MAC bytes", macRaw);
        if (adapter != null && adapter.getName() != null) ids.put("nombre del móvil", ascii(adapter.getName()));
        for (String w : new String[]{"Client_identity", "client_identity", "client", "Client", "CLIENT", "identity", "Identity",
                "texa", "Texa", "TEXA", "seat", "Seat", "SEAT", "vw", "VW", "Volkswagen", "volkswagen", "VAG", "skoda", "Skoda", "audi",
                "dataplug", "DataPlug", "Dataplug", "DATAPLUG", "data_plug", "DP", "dp", "DP_2_0", "DP2", "DP_2", "plug", "Plug",
                "app", "App", "APP", "android", "Android", "ANDROID", "ios", "iOS", "mobile", "Mobile", "smartphone", "Smartphone",
                "phone", "user", "User", "admin", "default", "Default", "guest", "psk", "PSK", "tls", "TLS", "key",
                "MySEAT", "myseat", "MySeat", "My SEAT", "SEAT ConnectApp", "SEATConnectApp", "ConnectApp", "connectapp",
                "SEAT Connect", "seatconnect", "Volkswagen Connect", "VWConnect", "vwconnect", "We Connect", "WeConnect",
                "ThinkBlue", "Think Blue", "carnet", "CarNet", "mib", "MIB", "obd", "OBD", "obdii", "0", "1", "00", "01",
                "0000", "00000000", "12345678", "test", "Test", "TEST", "id", "ID", "a", "A"}) {
            ids.putIfAbsent(w, ascii(w));
        }
        ids.put("(vacía)", new byte[0]);

        LinkedHashMap<String, byte[]> keys = new LinkedHashMap<>();
        if (!pin.isEmpty()) {
            keys.put("PIN ascii", ascii(pin));
            keys.put("PIN minúsculas", ascii(pin.toLowerCase(Locale.ROOT)));
            byte[] p = parseHexOrNull(pin.length() % 2 == 0 ? pin : "0" + pin);
            if (p != null) {
                keys.put("PIN bytes", p);
                byte[] rev = new byte[p.length];
                for (int i = 0; i < p.length; i++) rev[i] = p[p.length - 1 - i];
                keys.put("PIN bytes al revés", rev);
                keys.put("SHA-256(PIN bytes)", digest("SHA-256", p));
                keys.put("MD5(PIN bytes)", digest("MD5", p));
            }
            try {
                long v = Long.parseLong(pin);
                keys.put("PIN int32", ByteBuffer.allocate(4).putInt((int) v).array());
                keys.put("PIN int32 LE", ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt((int) v).array());
            } catch (NumberFormatException ignored) { }
            keys.put("SHA-256(PIN)", digest("SHA-256", ascii(pin)));
            keys.put("MD5(PIN)", digest("MD5", ascii(pin)));
            keys.put("SHA-1(PIN)", digest("SHA-1", ascii(pin)));
            keys.put("serie+PIN", ascii(serial + pin));
            keys.put("PIN+serie", ascii(pin + serial));
        }
        if (!extraKey.isEmpty() && fieldBytes(extraKey) != null) {
            keys.put("campo «" + extraKey + "»", fieldBytes(extraKey));
            keys.put("SHA-256(campo)", digest("SHA-256", fieldBytes(extraKey)));
            keys.put("MD5(campo)", digest("MD5", fieldBytes(extraKey)));
        }
        if (!vin.isEmpty()) {
            keys.put("VIN ascii", ascii(vin));
            keys.put("SHA-256(VIN)", digest("SHA-256", ascii(vin)));
            keys.put("MD5(VIN)", digest("MD5", ascii(vin)));
            keys.put("SHA-1(VIN)", digest("SHA-1", ascii(vin)));
            if (vin.length() >= 8) keys.put("VIN últimos 8", ascii(vin.substring(vin.length() - 8)));
            if (vin.length() >= 6) keys.put("VIN últimos 6", ascii(vin.substring(vin.length() - 6)));
            keys.put("serie+VIN", ascii(serial + vin));
            keys.put("VIN+serie", ascii(vin + serial));
            if (!pin.isEmpty()) { keys.put("VIN+PIN", ascii(vin + pin)); keys.put("PIN+VIN", ascii(pin + vin)); }
        }
        keys.put("serie ascii", ascii(serial));
        keys.put("SHA-256(serie)", digest("SHA-256", ascii(serial)));
        keys.put("nombre ascii", ascii(name));
        if (macRaw != null) keys.put("MAC bytes", macRaw);

        stopFlag = false;
        quietRx = true;
        byte[] probeKey = keys.values().iterator().next();
        List<String> goodIds = new ArrayList<>();
        Map<String, Integer> alertCount = new LinkedHashMap<>();
        try {
            log("— FASE 1: buscando la identidad (" + ids.size() + " candidatas). Si es errónea el plug responde unknown_psk_identity —");
            for (Map.Entry<String, byte[]> i : ids.entrySet()) {
                if (stopFlag) { log("Parado."); return; }
                PskResult r = tryPsk(i.getValue(), probeKey, "identidad " + i.getKey(), true);
                if (r.ok) { foundPsk(i.getValue(), probeKey); return; }
                String a = r.alert == null || r.alert.isEmpty() ? r.error : r.alert;
                if ("sin RFCOMM".equals(r.error)) { log("Se perdió la conexión con el plug."); return; }
                if (a != null && a.contains("unknown_psk_identity")) {
                    log("✘ identidad " + i.getKey() + " → no la reconoce");
                } else {
                    log("★ identidad " + i.getKey() + " → " + a + "  (¡NO dice unknown_psk_identity!)");
                    goodIds.add(i.getKey());
                    if (i.getValue().length > 0) break;   // identidad real encontrada
                }
            }
            if (goodIds.isEmpty()) {
                log("Ninguna identidad reconocida. Escribe otra en «identidad PSK» y vuelve a probar.");
                return;
            }
            String idName = goodIds.get(goodIds.size() - 1);
            byte[] id = ids.get(idName);
            log("— FASE 2: probando " + keys.size() + " claves con la identidad " + idName + " —");
            for (Map.Entry<String, byte[]> k : keys.entrySet()) {
                if (stopFlag) { log("Parado."); return; }
                PskResult r = tryPsk(id, k.getValue(), "identidad " + idName + " / clave " + k.getKey(), true);
                if (r.ok) { foundPsk(id, k.getValue()); return; }
                String a = r.alert == null || r.alert.isEmpty() ? r.error : r.alert;
                log("✘ clave " + k.getKey() + " → " + a);
                alertCount.merge(a, 1, Integer::sum);
                if ("sin RFCOMM".equals(r.error)) { log("Se perdió la conexión con el plug."); return; }
            }
        } finally {
            quietRx = false;
        }
        log("Ninguna clave ha funcionado con esa identidad. Respuestas del plug:");
        for (Map.Entry<String, Integer> e : alertCount.entrySet()) log("  " + e.getValue() + "× " + e.getKey());
    }

    private volatile boolean stopFlag;

    private void foundPsk(byte[] id, byte[] key) {
        log("Identidad en hex: " + hex(id, 0, id.length) + " · clave en hex: " + hex(key, 0, key.length));
        idEdit.post(() -> {
            idEdit.setText(id.length == 0 ? "" : "hex:" + hex(id, 0, id.length).replace(" ", ""));
            keyEdit.setText("hex:" + hex(key, 0, key.length).replace(" ", ""));
        });
        getPreferences(MODE_PRIVATE).edit()
                .putString("psk_id", hex(id, 0, id.length).replace(" ", ""))
                .putString("psk_key", hex(key, 0, key.length).replace(" ", "")).apply();
        log("Conexión TLS abierta: escuchando lo que mande el plug. Puedes enviar con «Enviar hex».");
    }

    // ------------------------------------------------------------------ TLS-SRP + protocolo del DataPlug
    // Protocolo documentado por el proyecto OpenPlug (MIT): https://github.com/respi02/openplug

    static final int[][] APP_SUBSCRIPTIONS = {
            {14, 1000}, {23, 1000}, {16, 10000}, {11, 10000}, {1, 10000}, {7, 10000},
            {4, 10000}, {8, 10000}, {20, 10000}, {44, 10000}, {6, 10000}, {9, 10000},
            {28, 1000}, {19, 10000}, {17, 1000}, {30, 1000}, {34, 1000}};

    static final Map<Integer, String[]> SIGNALS = new HashMap<>();
    static {
        Object[][] t = {
                {0x00020000, "velocidad", "km/h"}, {0x00020001, "nivel de combustible", "%"},
                {0x00020002, "combustible en el depósito", "l"}, {0x00020004, "cuentakilómetros", "km"},
                {0x00020005, "autonomía", "km"}, {0x00020006, "temperatura exterior", "°C"},
                {0x00020009, "consumo instantáneo", "l/h"}, {0x0002001a, "consumo medio", "l/100 km"},
                {0x00020030, "temperatura del aceite (cuadro)", "°C"}, {0x00040000, "régimen del motor", "rpm"},
                {0x00040001, "temperatura del refrigerante", "°C"}, {0x00040005, "carga del motor", "%"},
                {0x0004000c, "presión de admisión", "kPa"}, {0x0004000d, "temperatura de admisión", "°C"},
                {0x0004000e, "caudal de aire", "g/s"}, {0x0004000f, "temperatura del aceite", "°C"},
                {0x00040026, "acelerador (absoluto)", "%"}, {0x00040027, "acelerador (relativo)", "%"},
                {0x00050001, "tensión de batería", "V"}, {0x00140001, "tensión de batería (cuadro)", "V"}, {0x00040016, "presión de sobrealimentación", "kPa"},
                {0x00070009, "días desde la última revisión", "días"}, {0x00070012, "km desde la última revisión", "km"}};
        for (Object[] r : t) SIGNALS.put((Integer) r[0], new String[]{(String) r[1], (String) r[2]});
    }

    private final Map<Integer, Float> lastValues = new HashMap<>();
    private int txid = 1;

    private static void varint(java.io.ByteArrayOutputStream o, long v) {
        while ((v & ~0x7FL) != 0) { o.write((int) ((v & 0x7F) | 0x80)); v >>>= 7; }
        o.write((int) v);
    }

    private static byte[] frame(byte[] payload) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        varint(o, payload.length);
        o.write(payload, 0, payload.length);
        return o.toByteArray();
    }

    private byte[] buildSubscribe(int param, int rate) {
        java.io.ByteArrayOutputStream sub = new java.io.ByteArrayOutputStream();
        varint(sub, 1 << 3); varint(sub, 0);
        varint(sub, 2 << 3); varint(sub, param);
        varint(sub, 3 << 3); varint(sub, rate);
        byte[] s = sub.toByteArray();
        java.io.ByteArrayOutputStream req = new java.io.ByteArrayOutputStream();
        varint(req, (16 << 3) | 2); varint(req, s.length); req.write(s, 0, s.length);
        varint(req, 255 << 3); varint(req, txid++);
        return frame(req.toByteArray());
    }

    /** Lee un varint; devuelve {valor, posición siguiente} o null. */
    private static long[] readVarint(byte[] b, int p, int end) {
        long v = 0;
        int shift = 0;
        while (p < end && shift < 64) {
            int x = b[p++] & 0xff;
            v |= (long) (x & 0x7f) << shift;
            if ((x & 0x80) == 0) return new long[]{v, p};
            shift += 7;
        }
        return null;
    }

    /** Busca elementos 08<url> [10<estado>] 2d<float32> [50<precisión>] en un mensaje. */
    private void scanElements(byte[] b) {
        int n = b.length;
        for (int i = 0; i < n; i++) {
            if (b[i] != 0x08) continue;
            long[] u = readVarint(b, i + 1, n);
            if (u == null || u[0] == 0 || u[0] >= (1 << 24)) continue;
            int j = (int) u[1];
            long state = 0;
            if (j < n && b[j] == 0x10) {
                long[] st = readVarint(b, j + 1, n);
                if (st == null) continue;
                state = st[0];
                j = (int) st[1];
            }
            if (j + 5 > n || b[j] != 0x2d) continue;
            float val = ByteBuffer.wrap(b, j + 1, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).getFloat();
            j += 5;
            if (j < n && b[j] == 0x50) {
                long[] pr = readVarint(b, j + 1, n);
                if (pr != null) j = (int) pr[1];
            }
            onValue((int) u[0], (int) state, val);
            i = j - 1;
        }
    }

    private void onValue(int url, int state, float val) {
        String[] sig = SIGNALS.get(url);
        String name = sig == null ? String.format("objeto 0x%08X", url) : sig[0];
        String unit = sig == null ? "" : " " + sig[1];
        if (state == 4) {
            if (sig != null) showValue(url, "sin datos");
            log("  " + name + ": sin datos");
            return;
        }
        showValue(url, fmt(val) + unit);
        Float prev;
        synchronized (lastValues) { prev = lastValues.put(url, val); }
        if (prev == null || prev != val) {
            log(String.format(Locale.US, "  %s = %s%s%s", name, fmt(val), unit, state != 0 ? " (estado " + state + ")" : ""));
        }
    }

    private static String fmt(float v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return String.valueOf((long) v);
        return String.format(Locale.US, "%.2f", v);
    }

    private volatile boolean connecting;

    private void srpConnect() {
        if (connecting) { log("Ya hay una conexión en curso."); return; }
        if (tlsProto != null) { log("Ya estás conectado."); return; }
        connecting = true;
        try {
            for (int attempt = 1; attempt <= 2 && tlsProto == null; attempt++) {
                if (attempt > 1) { log("Reintentando en 3 s…"); SystemClock.sleep(3000); }
                connectOnce();
            }
        } finally {
            connecting = false;
        }
    }

    private void connectOnce() {
        if (selected == null) {
            synchronized (devices) {
                for (DevInfo di : devices.values()) if (di.name != null && di.name.startsWith("DP_")) selected = di.dev;
            }
        }
        if (!requireSelected()) { setStatus("No encuentro el DataPlug emparejado"); return; }
        setStatus("Conectando con " + selected.getName() + "…");
        String pin = pinEdit.getText().toString().trim();
        if (pin.isEmpty()) { log("Escribe el PIN de la etiqueta (BT PIN) en el campo PIN."); return; }
        getPreferences(MODE_PRIVATE).edit().putString("pin", pin).apply();
        org.bouncycastle.tls.TlsClientProtocol proto = null;
        String mode = null;
        for (boolean psk : new boolean[]{true, false}) {
            String m = psk ? "TLS-PSK" : "TLS-SRP";
            log("— Conectando por " + m + ": identidad «PA», clave = PIN " + pin + " —");
            closeTls();
            closeSocket();
            if (!connectAuto()) return;
            rx.clear();
            quietRx = true;
            final StringBuilder alert = new StringBuilder();
            org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto crypto =
                    new org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto(new SecureRandom());
            org.bouncycastle.tls.AbstractTlsClient client;
            if (psk) {
                client = new org.bouncycastle.tls.PSKTlsClient(crypto,
                        new org.bouncycastle.tls.BasicTlsPSKIdentity(ascii("PA"), ascii(pin))) {
                    @Override protected int[] getSupportedCipherSuites() {
                        return new int[]{org.bouncycastle.tls.CipherSuite.TLS_ECDHE_PSK_WITH_AES_128_CBC_SHA256};
                    }
                    @Override protected org.bouncycastle.tls.ProtocolVersion[] getSupportedVersions() {
                        return org.bouncycastle.tls.ProtocolVersion.TLSv12.only();
                    }
                    @Override public void notifyAlertReceived(short level, short desc) {
                        alert.append("recibida ").append(org.bouncycastle.tls.AlertDescription.getText(desc));
                    }
                };
            } else {
                client = new org.bouncycastle.tls.SRPTlsClient(crypto,
                        new org.bouncycastle.tls.BasicTlsSRPIdentity(ascii("PA"), ascii(pin))) {
                    @Override protected int[] getSupportedCipherSuites() {
                        return new int[]{org.bouncycastle.tls.CipherSuite.TLS_SRP_SHA_WITH_AES_128_CBC_SHA};
                    }
                    @Override protected org.bouncycastle.tls.ProtocolVersion[] getSupportedVersions() {
                        return org.bouncycastle.tls.ProtocolVersion.TLSv12.only();
                    }
                    @Override public void notifyAlertReceived(short level, short desc) {
                        alert.append("recibida ").append(org.bouncycastle.tls.AlertDescription.getText(desc));
                    }
                };
            }
            RxStream rxs = new RxStream();
            org.bouncycastle.tls.TlsClientProtocol p = new org.bouncycastle.tls.TlsClientProtocol(rxs, new TxStream());
            try {
                p.connect(client);
                rxs.waitForever = true;
                proto = p;
                mode = m;
                break;
            } catch (Exception e) {
                quietRx = false;
                log("✘ " + m + " falló: " + (alert.length() > 0 ? alert + " · " : "") + e.getMessage());
                try { p.close(); } catch (Exception ignored) { }
            }
        }
        if (proto == null) {
            setStatus("No se pudo conectar (¿contacto puesto? ¿PIN correcto?)");
            log("No se pudo conectar. Si el PIN es correcto, quita y vuelve a poner el contacto (el PIN solo vale unos minutos tras arrancar).");
            return;
        }
        final org.bouncycastle.tls.TlsClientProtocol fproto = proto;
        quietRx = false;
        tlsProto = proto;
        log("★★★ CONECTADO AL DATAPLUG (" + mode + ") ★★★");
        setStatus("● Conectado a " + selected.getName());
        synchronized (lastValues) { lastValues.clear(); }
        txid = 1;

        Thread reader = new Thread(() -> {
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] tmp = new byte[4096];
            int msgs = 0;
            try {
                InputStream in = fproto.getInputStream();
                int n;
                while ((n = in.read(tmp)) > 0) {
                    buf.write(tmp, 0, n);
                    byte[] all = buf.toByteArray();
                    int p = 0;
                    while (true) {
                        long[] len = readVarint(all, p, all.length);
                        if (len == null || len[1] + len[0] > all.length) break;
                        byte[] msg = Arrays.copyOfRange(all, (int) len[1], (int) (len[1] + len[0]));
                        p = (int) (len[1] + len[0]);
                        if (++msgs <= 5) log("Mensaje del plug (" + msg.length + " bytes)\n" + hexdump(msg));
                        scanElements(msg);
                    }
                    buf.reset();
                    buf.write(all, p, all.length - p);
                }
                log("El plug cerró la sesión.");
                setStatus("Desconectado (el plug cerró la sesión)");
            } catch (IOException e) {
                if (tlsProto == fproto) { log("Sesión terminada: " + e.getMessage()); setStatus("Desconectado"); }
            }
        }, "dongle-rx");
        reader.setDaemon(true);
        reader.start();

        try {
            for (int[] s : APP_SUBSCRIPTIONS) {
                byte[] req = buildSubscribe(s[0], s[1]);
                fproto.getOutputStream().write(req);
                fproto.getOutputStream().flush();
                SystemClock.sleep(50);
            }
            log("Suscrito a " + APP_SUBSCRIPTIONS.length + " grupos de datos. Los valores aparecen cuando cambian.");
        } catch (IOException e) {
            log("Error al suscribirse: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ ELM327

    private void elmProbe() {
        log("— Prueba ELM327 (protocolo estándar de adaptadores OBD) —");
        rx.clear();
        String[] cmds = {"ATZ", "ATI", "AT@1", "ATE0", "ATSP0", "0100", "0902"};
        StringBuilder all = new StringBuilder();
        for (String c : cmds) {
            send((c + "\r").getBytes(StandardCharsets.US_ASCII));
            byte[] r = listen(c.equals("ATZ") || c.startsWith("01") || c.startsWith("09") ? 3000 : 1500);
            String txt = new String(r, StandardCharsets.ISO_8859_1).replace("\r", "\\r").replace("\n", "\\n");
            log("  " + c + " → \"" + txt + "\"");
            all.append(txt);
            if (socket == null) break;
        }
        String a = all.toString();
        if (a.contains("ELM") || a.contains("OK")) log("★ Responde como un ELM327: se le pueden pedir datos OBD2 estándar.");
        else if (a.isEmpty()) log("No responde a comandos ELM327.");
        else log("Responde algo, pero no parece ELM327.");
    }

    // ------------------------------------------------------------------ TLS

    private volatile boolean clientCertRequested;

    private void tlsProbe() {
        log("— Prueba TLS: el móvil hace de cliente —");
        rx.clear();
        clientCertRequested = false;
        try {
            X509TrustManager tm = new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] chain, String authType) { }
                public void checkServerTrusted(X509Certificate[] chain, String authType) {
                    log("★ El plug presenta un certificado (" + authType + "), cadena de " + chain.length + ":");
                    for (X509Certificate c : chain) logCert(c);
                }
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            };
            X509ExtendedKeyManager km = new X509ExtendedKeyManager() {
                private String ask(String[] keyType, Principal[] issuers) {
                    clientCertRequested = true;
                    log("★ El plug PIDE CERTIFICADO DE CLIENTE. Tipos de clave: " + Arrays.toString(keyType));
                    if (issuers == null || issuers.length == 0) log("  (no indica qué emisores acepta)");
                    else for (Principal p : issuers) log("  Emisor aceptado: " + p.getName());
                    return null;
                }
                @Override public String chooseEngineClientAlias(String[] k, Principal[] i, SSLEngine e) { return ask(k, i); }
                @Override public String chooseClientAlias(String[] k, Principal[] i, java.net.Socket s) { return ask(k, i); }
                @Override public String[] getClientAliases(String k, Principal[] i) { return null; }
                @Override public String[] getServerAliases(String k, Principal[] i) { return null; }
                @Override public String chooseServerAlias(String k, Principal[] i, java.net.Socket s) { return null; }
                @Override public X509Certificate[] getCertificateChain(String alias) { return null; }
                @Override public PrivateKey getPrivateKey(String alias) { return null; }
            };
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(new KeyManager[]{km}, new TrustManager[]{tm}, new SecureRandom());
            SSLEngine engine = ctx.createSSLEngine();
            engine.setUseClientMode(true);
            List<String> protos = new ArrayList<>();
            for (String p : engine.getSupportedProtocols()) if (p.startsWith("TLSv1")) protos.add(p);
            engine.setEnabledProtocols(protos.toArray(new String[0]));
            log("Protocolos ofrecidos: " + protos);
            runHandshake(engine);
        } catch (Exception e) {
            log("✘ TLS falló: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            Throwable c = e.getCause();
            while (c != null) { log("   causa: " + c); c = c.getCause(); }
        }
        if (clientCertRequested) {
            log("Conclusión: es TLS con certificado de cliente. Hace falta el certificado de la app oficial.");
        }
    }

    private static ByteBuffer ensure(ByteBuffer b, int extra) {
        if (b.remaining() >= extra) return b;
        ByteBuffer n = ByteBuffer.allocate(b.position() + extra + 4096);
        b.flip();
        n.put(b);
        return n;
    }

    private void runHandshake(SSLEngine engine) throws Exception {
        SSLSession sess = engine.getSession();
        ByteBuffer empty = ByteBuffer.allocate(0);
        ByteBuffer netOut = ByteBuffer.allocate(sess.getPacketBufferSize() + 1024);
        ByteBuffer netIn = ByteBuffer.allocate(sess.getPacketBufferSize() + 1024);
        ByteBuffer appIn = ByteBuffer.allocate(sess.getApplicationBufferSize() + 1024);
        engine.beginHandshake();
        SSLEngineResult.HandshakeStatus hs = engine.getHandshakeStatus();
        long deadline = SystemClock.elapsedRealtime() + 20000;
        while (hs != SSLEngineResult.HandshakeStatus.FINISHED && hs != SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING) {
            if (SystemClock.elapsedRealtime() > deadline) throw new SSLException("tiempo agotado en el handshake");
            switch (hs) {
                case NEED_WRAP: {
                    netOut.clear();
                    SSLEngineResult r = engine.wrap(empty, netOut);
                    netOut.flip();
                    byte[] o = new byte[netOut.remaining()];
                    netOut.get(o);
                    if (o.length > 0) send(o);
                    hs = r.getHandshakeStatus();
                    if (r.getStatus() == SSLEngineResult.Status.CLOSED) throw new SSLException("motor TLS cerrado al enviar");
                    break;
                }
                case NEED_TASK: {
                    Runnable t;
                    while ((t = engine.getDelegatedTask()) != null) t.run();
                    hs = engine.getHandshakeStatus();
                    break;
                }
                default: { // NEED_UNWRAP y NEED_UNWRAP_AGAIN
                    netIn.flip();
                    SSLEngineResult r = engine.unwrap(netIn, appIn);
                    netIn.compact();
                    hs = r.getHandshakeStatus();
                    if (r.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW) {
                        long left = deadline - SystemClock.elapsedRealtime();
                        byte[] c = rx.poll(Math.max(1, left), TimeUnit.MILLISECONDS);
                        if (c == null) throw new SSLException("el plug no contesta (" + (socket == null ? "conexión cerrada" : "sin datos") + ")");
                        netIn = ensure(netIn, c.length);
                        netIn.put(c);
                    } else if (r.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW) {
                        appIn = ensure(appIn, sess.getApplicationBufferSize());
                    } else if (r.getStatus() == SSLEngineResult.Status.CLOSED) {
                        throw new SSLException("el plug cerró la sesión TLS");
                    }
                    break;
                }
            }
        }
        SSLSession s = engine.getSession();
        log("✔ HANDSHAKE TLS COMPLETADO: " + s.getProtocol() + " " + s.getCipherSuite());
        log("Escuchando datos descifrados 10 s…");
        long end = SystemClock.elapsedRealtime() + 10000;
        long left;
        while ((left = end - SystemClock.elapsedRealtime()) > 0) {
            byte[] c = rx.poll(left, TimeUnit.MILLISECONDS);
            if (c == null) break;
            netIn = ensure(netIn, c.length);
            netIn.put(c);
            while (true) {
                netIn.flip();
                appIn.clear();
                SSLEngineResult r = engine.unwrap(netIn, appIn);
                netIn.compact();
                if (r.bytesProduced() > 0) {
                    appIn.flip();
                    byte[] p = new byte[appIn.remaining()];
                    appIn.get(p);
                    log("★ DATOS DESCIFRADOS " + p.length + " bytes\n" + hexdump(p));
                }
                if (r.getStatus() != SSLEngineResult.Status.OK || r.bytesConsumed() == 0) break;
            }
        }
    }

    private void logCert(X509Certificate c) {
        try {
            String key = c.getPublicKey().getAlgorithm();
            if (c.getPublicKey() instanceof RSAKey) key += " " + ((RSAKey) c.getPublicKey()).getModulus().bitLength() + " bits";
            if (c.getPublicKey() instanceof ECKey) key += " " + ((ECKey) c.getPublicKey()).getParams().getCurve().getField().getFieldSize() + " bits";
            byte[] der = c.getEncoded();
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(der);
            log("  Sujeto:  " + c.getSubjectX500Principal().getName()
                    + "\n  Emisor:  " + c.getIssuerX500Principal().getName()
                    + "\n  Serie:   " + c.getSerialNumber().toString(16)
                    + "\n  Validez: " + c.getNotBefore() + " → " + c.getNotAfter()
                    + "\n  Clave:   " + key + ", firma " + c.getSigAlgName()
                    + "\n  SHA-256: " + hex(sha, 0, sha.length)
                    + "\n-----BEGIN CERTIFICATE-----\n" + Base64.encodeToString(der, Base64.DEFAULT).trim()
                    + "\n-----END CERTIFICATE-----");
        } catch (Exception e) {
            log("  (no pude leer el certificado: " + e + ")");
        }
    }

    private static final Map<Integer, String> SUITES = new HashMap<>();
    private static final Map<Integer, String> HS_TYPES = new HashMap<>();
    private static final Map<Integer, String> ALERTS = new HashMap<>();
    static {
        int[] k = {0x002F, 0x0035, 0x003C, 0x003D, 0x009C, 0x009D, 0x008C, 0x008D, 0x00A8, 0x00A9, 0x00AE, 0x00AF,
                0xC0A4, 0xC0A5, 0xC0A8, 0xC0A9, 0xC035, 0xC036, 0xC037, 0xC013, 0xC014, 0xC009, 0xC00A, 0xC02B, 0xC02C,
                0xC02F, 0xC030, 0xC023, 0xC027, 0xC0AC, 0xC0AE, 0xCCA8, 0xCCA9, 0xCCAB, 0x1301, 0x1302, 0x1303, 0x00FF, 0x0033, 0x0039, 0x009E};
        String[] v = {"RSA_AES128_CBC_SHA", "RSA_AES256_CBC_SHA", "RSA_AES128_CBC_SHA256", "RSA_AES256_CBC_SHA256",
                "RSA_AES128_GCM_SHA256", "RSA_AES256_GCM_SHA384", "PSK_AES128_CBC_SHA", "PSK_AES256_CBC_SHA",
                "PSK_AES128_GCM_SHA256", "PSK_AES256_GCM_SHA384", "PSK_AES128_CBC_SHA256", "PSK_AES256_CBC_SHA384",
                "PSK_AES128_CCM", "PSK_AES256_CCM", "PSK_AES128_CCM_8", "PSK_AES256_CCM_8", "ECDHE_PSK_AES128_CBC_SHA",
                "ECDHE_PSK_AES256_CBC_SHA", "ECDHE_PSK_AES128_CBC_SHA256", "ECDHE_RSA_AES128_CBC_SHA", "ECDHE_RSA_AES256_CBC_SHA",
                "ECDHE_ECDSA_AES128_CBC_SHA", "ECDHE_ECDSA_AES256_CBC_SHA", "ECDHE_ECDSA_AES128_GCM_SHA256",
                "ECDHE_ECDSA_AES256_GCM_SHA384", "ECDHE_RSA_AES128_GCM_SHA256", "ECDHE_RSA_AES256_GCM_SHA384",
                "ECDHE_ECDSA_AES128_CBC_SHA256", "ECDHE_RSA_AES128_CBC_SHA256", "ECDHE_ECDSA_AES128_CCM",
                "ECDHE_ECDSA_AES128_CCM_8", "ECDHE_RSA_CHACHA20_POLY1305", "ECDHE_ECDSA_CHACHA20_POLY1305",
                "PSK_CHACHA20_POLY1305", "TLS13_AES128_GCM_SHA256", "TLS13_AES256_GCM_SHA384", "TLS13_CHACHA20_POLY1305",
                "EMPTY_RENEGOTIATION_INFO_SCSV", "DHE_RSA_AES128_CBC_SHA", "DHE_RSA_AES256_CBC_SHA", "DHE_RSA_AES128_GCM_SHA256"};
        for (int i = 0; i < k.length; i++) SUITES.put(k[i], v[i]);
        Object[][] more = {
                {0xC024, "ECDHE_ECDSA_AES256_CBC_SHA384"}, {0xC028, "ECDHE_RSA_AES256_CBC_SHA384"},
                {0xC038, "ECDHE_PSK_AES256_CBC_SHA384"}, {0xC0AD, "ECDHE_ECDSA_AES256_CCM"}, {0xC0AF, "ECDHE_ECDSA_AES256_CCM_8"},
                {0xC09C, "RSA_AES128_CCM"}, {0xC09D, "RSA_AES256_CCM"}, {0xC0A0, "RSA_AES128_CCM_8"}, {0xC0A1, "RSA_AES256_CCM_8"},
                {0xC09E, "DHE_RSA_AES128_CCM"}, {0xC0A2, "DHE_RSA_AES128_CCM_8"},
                {0xC0A6, "DHE_PSK_AES128_CCM"}, {0xC0A7, "DHE_PSK_AES256_CCM"}, {0xC0AA, "DHE_PSK_AES128_CCM_8"},
                {0x0090, "DHE_PSK_AES128_CBC_SHA"}, {0x0091, "DHE_PSK_AES256_CBC_SHA"}, {0x00AA, "DHE_PSK_AES128_GCM_SHA256"},
                {0x00B2, "DHE_PSK_AES128_CBC_SHA256"}, {0x0094, "RSA_PSK_AES128_CBC_SHA"}, {0x0095, "RSA_PSK_AES256_CBC_SHA"},
                {0x00AC, "RSA_PSK_AES128_GCM_SHA256"}, {0x00B6, "RSA_PSK_AES128_CBC_SHA256"}, {0x00B0, "PSK_NULL_SHA256"},
                {0x002C, "PSK_NULL_SHA"}, {0x008A, "PSK_RC4_SHA"}, {0x008B, "PSK_3DES_SHA"},
                {0xD001, "ECDHE_PSK_AES128_GCM_SHA256"}, {0xD002, "ECDHE_PSK_AES256_GCM_SHA384"},
                {0xD003, "ECDHE_PSK_AES128_CCM_8_SHA256"}, {0xD005, "ECDHE_PSK_AES128_CCM_SHA256"},
                {0xC0FF, "ECJPAKE_AES128_CCM_8"}, {0xCCAC, "ECDHE_PSK_CHACHA20_POLY1305"},
                {0xCCAD, "DHE_PSK_CHACHA20_POLY1305"}, {0xCCAE, "RSA_PSK_CHACHA20_POLY1305"}, {0xCCAA, "DHE_RSA_CHACHA20_POLY1305"},
                {0x000A, "RSA_3DES_EDE_CBC_SHA"}, {0x0005, "RSA_RC4_128_SHA"}, {0x0004, "RSA_RC4_128_MD5"},
                {0x0067, "DHE_RSA_AES128_CBC_SHA256"}, {0x006B, "DHE_RSA_AES256_CBC_SHA256"}, {0x009F, "DHE_RSA_AES256_GCM_SHA384"},
                {0xC004, "ECDH_ECDSA_AES128_CBC_SHA"}, {0xC00E, "ECDH_RSA_AES128_CBC_SHA"}, {0xC02D, "ECDH_ECDSA_AES128_GCM_SHA256"},
                {0xC031, "ECDH_RSA_AES128_GCM_SHA256"}, {0xC025, "ECDH_ECDSA_AES128_CBC_SHA256"}, {0x0001, "RSA_NULL_MD5"}, {0x0002, "RSA_NULL_SHA"},
                {0x003B, "RSA_NULL_SHA256"}};
        for (Object[] m : more) SUITES.put((Integer) m[0], (String) m[1]);
        int[] hk = {0, 1, 2, 4, 8, 11, 12, 13, 14, 15, 16, 20};
        String[] hv = {"HelloRequest", "ClientHello", "ServerHello", "NewSessionTicket", "EncryptedExtensions",
                "Certificate", "ServerKeyExchange", "CertificateRequest", "ServerHelloDone", "CertificateVerify",
                "ClientKeyExchange", "Finished"};
        for (int i = 0; i < hk.length; i++) HS_TYPES.put(hk[i], hv[i]);
        int[] ak = {0, 10, 20, 40, 42, 43, 44, 45, 46, 47, 48, 50, 51, 70, 71, 80, 86, 90, 109, 112, 115, 116};
        String[] av = {"close_notify", "unexpected_message", "bad_record_mac", "handshake_failure", "bad_certificate",
                "unsupported_certificate", "certificate_revoked", "certificate_expired", "certificate_unknown",
                "illegal_parameter", "unknown_ca", "decode_error", "decrypt_error", "protocol_version",
                "insufficient_security", "internal_error", "inappropriate_fallback", "user_canceled",
                "missing_extension", "unrecognized_name", "unknown_psk_identity", "certificate_required"};
        for (int i = 0; i < ak.length; i++) ALERTS.put(ak[i], av[i]);
    }

    private static String suite(int id) {
        String n = SUITES.get(id);
        return String.format("0x%04X", id) + (n == null ? "" : " " + n);
    }

    /** Interpreta (lo mejor posible) registros TLS al inicio de un bloque. */
    private void describeTls(byte[] b, String who) {
        int pos = 0;
        while (pos + 5 <= b.length) {
            int type = b[pos] & 0xff, major = b[pos + 1] & 0xff, minor = b[pos + 2] & 0xff;
            int len = ((b[pos + 3] & 0xff) << 8) | (b[pos + 4] & 0xff);
            if (type < 20 || type > 24 || major != 3 || minor > 4) return;
            String tn = type == 20 ? "ChangeCipherSpec" : type == 21 ? "Alert" : type == 22 ? "Handshake" : type == 23 ? "ApplicationData (cifrado)" : "Heartbeat";
            StringBuilder sb = new StringBuilder("  TLS[" + who + "] " + tn + " v3." + minor + " len=" + len);
            int body = pos + 5;
            if (type == 21 && len == 2 && body + 2 <= b.length) {
                int desc = b[body + 1] & 0xff;
                sb.append(" → ").append((b[body] & 0xff) == 2 ? "FATAL " : "aviso ")
                        .append(ALERTS.getOrDefault(desc, String.valueOf(desc)));
            } else if (type == 22 && body + 4 <= b.length) {
                int ht = b[body] & 0xff;
                String hn = HS_TYPES.get(ht);
                sb.append(" → ").append(hn == null ? "(¿cifrado? tipo " + ht + ")" : hn);
                try {
                    if (ht == 1) sb.append(parseClientHello(b, body + 4, Math.min(b.length, body + len)));
                    if (ht == 2) {
                        int p = body + 4 + 2 + 32;
                        int sid = b[p] & 0xff;
                        p += 1 + sid;
                        sb.append(" · versión 3.").append(b[body + 5] & 0xff)
                                .append(" · suite elegida ").append(suite(((b[p] & 0xff) << 8) | (b[p + 1] & 0xff)));
                    }
                } catch (Exception ignored) { }
            }
            log(sb.toString());
            pos = body + len;
        }
    }

    private static String parseClientHello(byte[] b, int p, int end) {
        StringBuilder sb = new StringBuilder();
        sb.append(" · versión 3.").append(b[p + 1] & 0xff);
        p += 2 + 32;
        int sid = b[p] & 0xff;
        p += 1 + sid;
        int cl = ((b[p] & 0xff) << 8) | (b[p + 1] & 0xff);
        p += 2;
        sb.append("\n    suites ofrecidas:");
        for (int i = 0; i + 1 < cl && p + i + 1 < end; i += 2) {
            sb.append("\n      ").append(suite(((b[p + i] & 0xff) << 8) | (b[p + i + 1] & 0xff)));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ escáner TLS (ClientHello a mano)

    private static List<Integer> allSuites() {
        List<Integer> l = new ArrayList<>();
        for (int i = 0xC001; i <= 0xC0B5; i++) l.add(i);   // ECDHE/ECDH, PSK, CCM, ARIA, Camellia
        l.add(0xC0FF);                                       // ECJPAKE (mbedTLS)
        for (int i = 0xCCA8; i <= 0xCCAE; i++) l.add(i);   // ChaCha20
        for (int i = 0x0001; i <= 0x00C5; i++) l.add(i);   // RSA, DHE, PSK clásicos
        for (int i = 0xD001; i <= 0xD005; i++) l.add(i);   // ECDHE_PSK GCM/CCM
        return l;
    }

    private static void u16(java.io.ByteArrayOutputStream o, int v) { o.write((v >> 8) & 0xff); o.write(v & 0xff); }

    private static byte[] buildClientHello(int minor, List<Integer> suites) {
        java.io.ByteArrayOutputStream ext = new java.io.ByteArrayOutputStream();
        int[] groups = {0x001d, 0x0017, 0x0018, 0x0019, 0x0016, 0x001a, 0x001b, 0x001c, 0x0015, 0x0013, 0x0100, 0x0101};
        u16(ext, 0x000a); u16(ext, 2 + groups.length * 2); u16(ext, groups.length * 2);
        for (int g : groups) u16(ext, g);
        u16(ext, 0x000b); u16(ext, 2); ext.write(1); ext.write(0);            // ec_point_formats: uncompressed
        int[] sigs = {0x0403, 0x0503, 0x0603, 0x0804, 0x0805, 0x0806, 0x0401, 0x0501, 0x0601, 0x0303, 0x0301, 0x0203, 0x0201, 0x0402, 0x0302, 0x0202};
        u16(ext, 0x000d); u16(ext, 2 + sigs.length * 2); u16(ext, sigs.length * 2);
        for (int g : sigs) u16(ext, g);
        u16(ext, 0xff01); u16(ext, 1); ext.write(0);                           // renegotiation_info
        u16(ext, 0x0017); u16(ext, 0);                                         // extended_master_secret
        u16(ext, 0x0016); u16(ext, 0);                                         // encrypt_then_mac
        byte[] e = ext.toByteArray();

        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        body.write(3); body.write(minor);
        byte[] rnd = new byte[32];
        new SecureRandom().nextBytes(rnd);
        body.write(rnd, 0, 32);
        body.write(0);                                                          // session id vacío
        u16(body, suites.size() * 2);
        for (int s : suites) u16(body, s);
        body.write(1); body.write(0);                                           // compresión: ninguna
        if (minor > 0) { u16(body, e.length); body.write(e, 0, e.length); }    // SSLv3 sin extensiones
        byte[] bb = body.toByteArray();

        java.io.ByteArrayOutputStream rec = new java.io.ByteArrayOutputStream();
        rec.write(0x16); rec.write(3); rec.write(Math.min(minor, 1));
        u16(rec, bb.length + 4);
        rec.write(1); rec.write(0); u16(rec, bb.length);
        rec.write(bb, 0, bb.length);
        return rec.toByteArray();
    }

    static class Flight {
        int suite = -1, version = -1, alert = -1;
        boolean helloDone, certRequested, gotAnything;
        final List<X509Certificate> certs = new ArrayList<>();
    }

    /** Lee la respuesta del plug a un ClientHello y la interpreta. */
    private Flight readFlight(long timeoutMs) {
        Flight f = new Flight();
        java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
        java.io.ByteArrayOutputStream hs = new java.io.ByteArrayOutputStream();
        int recPos = 0, hsPos = 0;
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        while (!f.helloDone && f.alert < 0) {
            long left = deadline - SystemClock.elapsedRealtime();
            if (left <= 0) break;
            byte[] c;
            try { c = rx.poll(left, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { break; }
            if (c == null) break;
            f.gotAnything = true;
            raw.write(c, 0, c.length);
            byte[] r = raw.toByteArray();
            // registros completos
            while (recPos + 5 <= r.length) {
                int type = r[recPos] & 0xff;
                int len = ((r[recPos + 3] & 0xff) << 8) | (r[recPos + 4] & 0xff);
                if (recPos + 5 + len > r.length) break;
                if (type == 21 && len >= 2) f.alert = r[recPos + 6] & 0xff;
                if (type == 22) hs.write(r, recPos + 5, len);
                if (type < 20 || type > 24) { log("  (respuesta que no es TLS)"); f.alert = 999; break; }
                recPos += 5 + len;
            }
            // mensajes de handshake completos
            byte[] h = hs.toByteArray();
            while (hsPos + 4 <= h.length) {
                int mt = h[hsPos] & 0xff;
                int ml = ((h[hsPos + 1] & 0xff) << 16) | ((h[hsPos + 2] & 0xff) << 8) | (h[hsPos + 3] & 0xff);
                if (hsPos + 4 + ml > h.length) break;
                byte[] m = Arrays.copyOfRange(h, hsPos + 4, hsPos + 4 + ml);
                handleHs(f, mt, m);
                hsPos += 4 + ml;
            }
        }
        return f;
    }

    private void handleHs(Flight f, int type, byte[] m) {
        try {
            switch (type) {
                case 2: { // ServerHello
                    f.version = m[1] & 0xff;
                    int p = 2 + 32;
                    p += 1 + (m[p] & 0xff);
                    f.suite = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                    int comp = m[p + 2] & 0xff;
                    StringBuilder ex = new StringBuilder();
                    p += 3;
                    if (p + 2 <= m.length) {
                        int el = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                        p += 2;
                        int end = Math.min(m.length, p + el);
                        while (p + 4 <= end) {
                            int et = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                            int l = ((m[p + 2] & 0xff) << 8) | (m[p + 3] & 0xff);
                            ex.append(String.format(" 0x%04X", et));
                            p += 4 + l;
                        }
                    }
                    log("  ★ ServerHello: TLS 1." + (f.version - 1) + ", suite " + suite(f.suite) + ", compresión " + comp
                            + ", extensiones:" + (ex.length() == 0 ? " ninguna" : ex));
                    break;
                }
                case 11: { // Certificate
                    int total = ((m[0] & 0xff) << 16) | ((m[1] & 0xff) << 8) | (m[2] & 0xff);
                    int p = 3;
                    java.security.cert.CertificateFactory cf = java.security.cert.CertificateFactory.getInstance("X.509");
                    while (p + 3 <= Math.min(m.length, 3 + total)) {
                        int cl = ((m[p] & 0xff) << 16) | ((m[p + 1] & 0xff) << 8) | (m[p + 2] & 0xff);
                        p += 3;
                        X509Certificate c = (X509Certificate) cf.generateCertificate(new java.io.ByteArrayInputStream(m, p, cl));
                        f.certs.add(c);
                        p += cl;
                    }
                    log("  ★ Certificate: el plug presenta " + f.certs.size() + " certificado(s):");
                    for (X509Certificate c : f.certs) logCert(c);
                    break;
                }
                case 12: { // ServerKeyExchange
                    log("  ★ ServerKeyExchange (" + m.length + " bytes)\n" + hexdump(m));
                    String n = SUITES.get(f.suite);
                    if (n != null && n.contains("PSK") && m.length >= 2) {
                        int hl = ((m[0] & 0xff) << 8) | (m[1] & 0xff);
                        if (2 + hl <= m.length) {
                            log("  ★ Pista de identidad PSK: \"" + new String(m, 2, hl, StandardCharsets.ISO_8859_1) + "\"");
                        }
                    }
                    break;
                }
                case 13: { // CertificateRequest
                    f.certRequested = true;
                    int p = 0;
                    int nt = m[p] & 0xff;
                    log("  ★ CertificateRequest: el plug EXIGE certificado de cliente. Tipos: " + hex(m, 1, nt));
                    p += 1 + nt;
                    int sl = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                    p += 2 + sl;
                    int dl = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                    p += 2;
                    int end = Math.min(m.length, p + dl);
                    if (dl == 0) log("    (no dice qué emisores acepta)");
                    while (p + 2 <= end) {
                        int l = ((m[p] & 0xff) << 8) | (m[p + 1] & 0xff);
                        p += 2;
                        log("    Emisor aceptado: " + new javax.security.auth.x500.X500Principal(Arrays.copyOfRange(m, p, p + l)).getName());
                        p += l;
                    }
                    break;
                }
                case 14:
                    f.helloDone = true;
                    log("  ServerHelloDone");
                    break;
                default:
                    log("  Mensaje de handshake tipo " + type + " (" + m.length + " bytes)");
            }
        } catch (Exception e) {
            log("  (no pude interpretar el mensaje " + type + ": " + e + ")");
        }
    }

    private Flight tryHello(int minor, List<Integer> suites, String label) {
        closeSocket();
        if (!connectAuto()) return null;
        rx.clear();
        log("ClientHello " + label + ": TLS 1." + (minor - 1) + ", " + suites.size() + " suites");
        send(buildClientHello(minor, suites), false);
        Flight f = readFlight(4000);
        if (f.alert >= 0 && f.alert != 999) log("  → alerta " + ALERTS.getOrDefault(f.alert, String.valueOf(f.alert)));
        else if (!f.gotAnything) log("  → sin respuesta");
        return f;
    }

    private void tlsScan() {
        if (!requireSelected()) return;
        log("— Escaneo TLS: ¿qué cifrados acepta el plug? —");
        List<Integer> remaining = allSuites();
        List<Integer> accepted = new ArrayList<>();
        int workingMinor = -1;
        boolean certReq = false;

        for (int minor : new int[]{3, 1, 2}) {
            Flight f = tryHello(minor, remaining, "con todas");
            if (f == null) { log("No pude conectar por RFCOMM."); return; }
            if (f.suite >= 0) { workingMinor = minor; accepted.add(f.suite); remaining.remove((Integer) f.suite); certReq |= f.certRequested; break; }
        }

        if (workingMinor < 0) {
            log("Con la lista completa no acepta nada. Pruebo por bloques más pequeños (por si el mensaje era demasiado grande)…");
            List<Integer> all = allSuites();
            for (int i = 0; i < all.size(); i += 24) {
                List<Integer> chunk = new ArrayList<>(all.subList(i, Math.min(all.size(), i + 24)));
                Flight f = tryHello(3, chunk, String.format("bloque %04X-%04X", chunk.get(0), chunk.get(chunk.size() - 1)));
                if (f == null) break;
                if (f.suite >= 0) { accepted.add(f.suite); certReq |= f.certRequested; workingMinor = 3; }
            }
        } else {
            // enumerar el resto quitando cada vez la elegida
            for (int round = 0; round < 15 && !remaining.isEmpty(); round++) {
                Flight f = tryHello(workingMinor, remaining, "ronda " + (round + 2));
                if (f == null || f.suite < 0 || !remaining.contains(f.suite)) break;
                accepted.add(f.suite);
                remaining.remove((Integer) f.suite);
                certReq |= f.certRequested;
            }
        }
        closeSocket();

        log("════ RESULTADO TLS ════");
        if (accepted.isEmpty()) {
            log("El plug no ha aceptado ninguna suite conocida.");
        } else {
            log("Versión: TLS 1." + (workingMinor - 1) + ". Suites aceptadas (en su orden de preferencia):");
            for (int s : accepted) log("  " + suite(s));
            log(certReq ? "Pide certificado de cliente: hará falta el de la app oficial."
                    : "No pide certificado de cliente.");
        }
    }

    // ------------------------------------------------------------------ GATT (BLE)

    private void gattExplore() {
        if (!requireSelected()) return;
        stopScan();
        BluetoothDevice d = selected;
        ui.post(() -> {
            if (gatt != null) { gatt.close(); gatt = null; }
            log("— Exploración GATT (BLE) de " + d.getAddress() + " —");
            gatt = d.connectGatt(this, false, gattCb, BluetoothDevice.TRANSPORT_LE);
            ui.postDelayed(() -> {
                if (gatt != null) { log("GATT: fin de la exploración (40 s)."); gatt.disconnect(); }
            }, 40000);
        });
    }

    private int gattOpSeq;

    private void gattNext() {
        ui.post(() -> {
            int id = ++gattOpSeq;
            Runnable r = gattQueue.poll();
            if (r == null) { log("GATT: cola terminada (esperando notificaciones)."); return; }
            r.run();
            ui.postDelayed(() -> {
                if (gattOpSeq == id) { log("GATT: sin respuesta en 4 s, paso a la siguiente."); gattNext(); }
            }, 4000);
        });
    }

    private static String props(int p) {
        StringBuilder sb = new StringBuilder();
        if ((p & BluetoothGattCharacteristic.PROPERTY_READ) != 0) sb.append("read ");
        if ((p & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) sb.append("write ");
        if ((p & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) sb.append("writeNoResp ");
        if ((p & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) sb.append("notify ");
        if ((p & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) sb.append("indicate ");
        if ((p & BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE) != 0) sb.append("signedWrite ");
        return sb.toString().trim();
    }

    private void logValue(String what, UUID u, byte[] v) {
        if (v == null) v = new byte[0];
        boolean printable = v.length > 0;
        for (byte x : v) if ((x < 32 || x > 126) && x != 0) { printable = false; break; }
        log(what + " " + u + " (" + v.length + " bytes)"
                + (printable ? " = \"" + new String(v, StandardCharsets.ISO_8859_1).replace("\0", "") + "\"" : "")
                + (v.length > 0 ? "\n" + hexdump(v) : ""));
    }

    @SuppressWarnings("deprecation")
    private final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            log("GATT estado=" + (newState == BluetoothProfile.STATE_CONNECTED ? "CONECTADO" : newState == BluetoothProfile.STATE_DISCONNECTED ? "desconectado" : newState) + " status=" + status);
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices();
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                ui.post(() -> { g.close(); if (gatt == g) gatt = null; gattQueue.clear(); });
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            log("GATT servicios descubiertos (status " + status + "):");
            ui.post(gattQueue::clear);
            for (BluetoothGattService s : g.getServices()) {
                log("  Servicio " + s.getUuid() + " " + uuidName(s.getUuid()));
                for (BluetoothGattCharacteristic c : s.getCharacteristics()) {
                    log("    Caract. " + c.getUuid() + " [" + props(c.getProperties()) + "]");
                    for (BluetoothGattDescriptor d : c.getDescriptors()) log("      Descr. " + d.getUuid());
                    int p = c.getProperties();
                    if ((p & BluetoothGattCharacteristic.PROPERTY_READ) != 0) {
                        ui.post(() -> gattQueue.add(() -> {
                            boolean ok = g.readCharacteristic(c);
                            log("GATT leyendo " + c.getUuid() + ": " + ok);
                            if (!ok) gattNext();
                        }));
                    }
                    if ((p & (BluetoothGattCharacteristic.PROPERTY_NOTIFY | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0) {
                        ui.post(() -> gattQueue.add(() -> {
                            g.setCharacteristicNotification(c, true);
                            BluetoothGattDescriptor d = c.getDescriptor(CCCD);
                            if (d == null) { gattNext(); return; }
                            byte[] val = (p & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                                    ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
                            boolean ok;
                            if (Build.VERSION.SDK_INT >= 33) ok = g.writeDescriptor(d, val) == BluetoothGatt.GATT_SUCCESS;
                            else { d.setValue(val); ok = g.writeDescriptor(d); }
                            log("GATT activando notificaciones de " + c.getUuid() + ": " + ok);
                            if (!ok) gattNext();
                        }));
                    }
                }
            }
            gattNext();
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value, int status) {
            logValue("GATT lectura (status " + status + ")", c.getUuid(), value);
            gattNext();
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            if (Build.VERSION.SDK_INT >= 33) return;
            logValue("GATT lectura (status " + status + ")", c.getUuid(), c.getValue());
            gattNext();
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            log("GATT notificaciones activadas en " + d.getCharacteristic().getUuid() + " (status " + status + ")");
            gattNext();
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            logValue("GATT ★ notificación", c.getUuid(), value);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT >= 33) return;
            logValue("GATT ★ notificación", c.getUuid(), c.getValue());
        }
    };

    // ------------------------------------------------------------------ diagnóstico completo

    private void fullDiagnostic() {
        if (!requireSelected()) return;
        BluetoothDevice d = selected;
        log("════════ DIAGNÓSTICO COMPLETO de " + d.getAddress() + " (" + d.getName() + ") ════════");
        log("Tipo " + typeName(d.getType()) + ", " + bondName(d.getBondState()));
        ui.post(this::stopScan);
        SystemClock.sleep(300);

        log("1) Consultando servicios (SDP)…");
        uuidLatch = new CountDownLatch(1);
        d.fetchUuidsWithSdp();
        try { uuidLatch.await(12, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }

        if (d.getType() != BluetoothDevice.DEVICE_TYPE_LE) {
            log("2) Abriendo RFCOMM…");
            if (connectAuto()) {
                log("3) Escucha pasiva (¿el plug habla primero?)");
                byte[] first = listen(5000);
                if (first.length >= 3 && first[0] == 0x16 && first[1] == 0x03) {
                    log("★ El plug ha empezado un handshake TLS por su cuenta: actúa como CLIENTE TLS.");
                } else {
                    closeSocket();
                    log("4) Escaneando qué cifrados TLS acepta el plug…");
                    tlsScan();
                }
                closeSocket();
            }
        } else {
            log("Es solo BLE: me salto RFCOMM.");
        }

        if (d.getType() == BluetoothDevice.DEVICE_TYPE_LE || d.getType() == BluetoothDevice.DEVICE_TYPE_DUAL
                || d.getType() == BluetoothDevice.DEVICE_TYPE_UNKNOWN) {
            log("6) Explorando GATT (BLE)…");
            gattExplore();
            SystemClock.sleep(42000);
        }
        log("════════ FIN DEL DIAGNÓSTICO. Pulsa «Guardar en Descargas» o «Compartir». ════════");
    }

    // ------------------------------------------------------------------ exportar registro

    private void saveToDownloads() {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, logFile.getName());
            v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/DataPlug");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("no se pudo crear el archivo");
            try (OutputStream o = getContentResolver().openOutputStream(uri);
                 FileInputStream in = new FileInputStream(logFile)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            log("Guardado en Descargas/DataPlug/" + logFile.getName());
        } catch (Exception e) {
            log("No pude guardar: " + e);
        }
    }

    private void shareLog() {
        try {
            byte[] all;
            try (FileInputStream in = new FileInputStream(logFile)) { all = in.readAllBytes(); }
            String txt = new String(all, StandardCharsets.UTF_8);
            if (txt.length() > 150_000) txt = "[…recortado…]\n" + txt.substring(txt.length() - 150_000);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "DataPlug " + logFile.getName());
            i.putExtra(Intent.EXTRA_TEXT, txt);
            startActivity(Intent.createChooser(i, "Compartir registro"));
        } catch (Exception e) {
            log("No pude compartir: " + e);
        }
    }
}
