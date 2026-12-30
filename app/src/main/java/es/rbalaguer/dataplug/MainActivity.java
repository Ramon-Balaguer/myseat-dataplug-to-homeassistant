package es.rbalaguer.dataplug;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothDeviceFilter;
import android.companion.CompanionDeviceManager;
import android.content.IntentSender;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@SuppressLint({"MissingPermission", "SetTextI18n"})
public class MainActivity extends Activity implements CarService.UiListener {

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView plugView, mqttView, carView, bgView, logView;
    private EditText pinEdit, hostEdit, portEdit, userEdit, passEdit;
    private LinearLayout valuesBox, settingsBox, unknownBox;
    private Button fuelBtn;
    private ScrollView logScroll;
    private final Map<Integer, TextView> rows = new HashMap<>();

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private ThemeSpec th;
    private DashboardView dash;
    private BackgroundView bgv;
    private TextView themeView;
    private Button demoBtn;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (Store.isDemo()) buildValues();
            if (dash != null) {
                dash.update();
                Float sp = dash.speed();
                bgv.setSpeed(sp == null ? 0 : sp);
            }
            h.postDelayed(this, 1000);
        }
    };

    private Button btn(String t, View.OnClickListener l) {
        return Ui.button(this, th, t, l);
    }

    private LinearLayout row(View... vs) {
        LinearLayout l = new LinearLayout(this);
        for (int i = 0; i < vs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(8);
            lp.topMargin = dp(6);
            l.addView(vs[i], lp);
        }
        return l;
    }

    private EditText field(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(type);
        Ui.styleField(this, th, e);
        return e;
    }

    private TextView section(String t) {
        return Ui.section(this, th, t);
    }

    private TextView plain(float size) {
        return Ui.text(this, th.text, size, false);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        th = ThemeSpec.current(this);
        th.applyBars(this);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        bgv = new BackgroundView(this, th);
        root.addView(bgv, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        sv.addView(c);
        root.addView(sv);
        sv.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left + dp(16), i.top + dp(8), i.right + dp(16), i.bottom + dp(8));
            return WindowInsets.CONSUMED;
        });

        // cabecera: minigráficas (izquierda) · en vivo (derecha)
        LinearLayout top = new LinearLayout(this);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.addView(btn("↗ Minigráficas", v -> startActivity(new Intent(this, MiniChartsActivity.class))));
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(btn("◉ En vivo", v -> startActivity(new Intent(this, LiveActivity.class))));
        c.addView(top);

        plugView = Ui.text(this, th.text, 15, true);
        plugView.setPadding(dp(4), dp(14), 0, 0);
        c.addView(plugView);
        mqttView = Ui.text(this, th.text2, 12, false);
        mqttView.setPadding(dp(4), dp(2), 0, dp(10));
        c.addView(mqttView);

        dash = new DashboardView(this, th, false, false);
        c.addView(dash);

        c.addView(row(
                btn("Conectar ahora", v -> { saveSettings(); CarService.start(this, CarService.ACTION_MANUAL); }),
                btn("Desconectar", v -> { Demo.stop(this); CarService.start(this, CarService.ACTION_STOP); }),
                btn("Reconectar MQTT", v -> reconnectMqtt())));
        demoBtn = btn("▶ Probar modo demostración (sin DataPlug)", v -> {
            if (Store.isDemo()) Demo.stop(this); else Demo.start(this);
            refreshStatus();
            buildValues();
        });
        c.addView(row(demoBtn));

        c.addView(section("Todos los datos · toca uno para ver su histórico"));
        valuesBox = new LinearLayout(this);
        valuesBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(valuesBox);

        Button toggleUnknown = btn("Datos sin identificar", null);
        c.addView(toggleUnknown);
        unknownBox = new LinearLayout(this);
        unknownBox.setOrientation(LinearLayout.VERTICAL);
        unknownBox.setVisibility(View.GONE);
        toggleUnknown.setOnClickListener(v -> {
            boolean show = unknownBox.getVisibility() != View.VISIBLE;
            if (show) buildUnknown();
            unknownBox.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        c.addView(unknownBox);

        Button toggleSettings = btn("Ajustes", null);
        c.addView(toggleSettings);
        settingsBox = new LinearLayout(this);
        settingsBox.setOrientation(LinearLayout.VERTICAL);
        settingsBox.setVisibility(View.GONE);
        toggleSettings.setOnClickListener(v -> settingsBox.setVisibility(settingsBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        c.addView(settingsBox);

        SharedPreferences p = Config.p(this);
        settingsBox.addView(section("Tema"));
        themeView = plain(15);
        settingsBox.addView(row(themeView, btn("Cambiar", v -> chooseTheme())));
        settingsBox.addView(section("DataPlug"));
        pinEdit = field("BT PIN de la etiqueta", Config.pin(this), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        settingsBox.addView(pinEdit);
        settingsBox.addView(section("Activación: Bluetooth del coche"));
        carView = plain(15);
        settingsBox.addView(row(carView, btn("Elegir", v -> chooseCar())));
        bgView = plain(14);
        settingsBox.addView(row(bgView, btn("Asociar", v -> associateCar())));
        settingsBox.addView(section("Combustible (para el consumo calculado)"));
        fuelBtn = btn("", v -> {
            String f = "diesel".equals(Config.fuel(this)) ? "gasolina" : "diesel";
            Config.p(this).edit().putString("fuel", f).apply();
            refreshStatus();
        });
        settingsBox.addView(fuelBtn);
        settingsBox.addView(section("MQTT"));
        hostEdit = field("broker (IP o nombre)", Config.mqttHost(this), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        portEdit = field("puerto", String.valueOf(Config.mqttPort(this)), InputType.TYPE_CLASS_NUMBER);
        settingsBox.addView(row(hostEdit, portEdit));
        userEdit = field("usuario", Config.mqttUser(this), InputType.TYPE_CLASS_TEXT);
        passEdit = field("contraseña", Config.mqttPass(this), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        settingsBox.addView(row(userEdit, passEdit));
        settingsBox.addView(btn("Guardar ajustes", v -> { saveSettings(); refreshStatus(); }));
        settingsBox.addView(btn("Diagnóstico avanzado", v -> startActivity(new Intent(this, DiagActivity.class))));

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(10);
        logView.setTextIsSelectable(true);
        logView.setTextColor(Color.rgb(200, 230, 200));
        logView.setBackgroundColor(Color.rgb(16, 20, 16));
        logView.setPadding(dp(4), dp(4), dp(4), dp(4));
        logScroll.addView(logView);
        logScroll.setVisibility(View.GONE);
        Button tl = btn("Ver registro", null);
        tl.setOnClickListener(v -> {
            boolean show = logScroll.getVisibility() != View.VISIBLE;
            if (show) loadLog();
            logScroll.setVisibility(show ? View.VISIBLE : View.GONE);
            tl.setText(show ? "Ocultar registro" : "Ver registro");
        });
        c.addView(row(tl, btn("Compartir registro", v -> shareLog())));
        c.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        setContentView(root);
        autoPickCar();
        askPermissions();
        handleAuto(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleAuto(i);
    }

    /** Control remoto por adb: am start -n es.rbalaguer.dataplug/.MainActivity --es auto manual|stop */
    private void handleAuto(Intent i) {
        if (!BuildConfig.DEBUG) return;
        String a = i == null ? null : i.getStringExtra("auto");
        if (a == null) return;
        i.removeExtra("auto");
        if (a.startsWith("chart:")) {
            // chart:URLHEX[:desde_ms:hasta_ms]
            String[] p = a.split(":");
            Intent ci = new Intent(this, ChartActivity.class).putExtra("url", (int) Long.parseLong(p[1], 16))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (p.length >= 4) ci.putExtra("from", Long.parseLong(p[2])).putExtra("to", Long.parseLong(p[3]));
            startActivity(ci);
        } else if (a.equals("demo")) {
            Demo.start(this);
        } else if (a.equals("aatest")) {
            aaSelfTest();
        } else if (a.equals("manual")) CarService.start(this, CarService.ACTION_MANUAL);
        else if (a.equals("stop")) CarService.start(this, CarService.ACTION_STOP);
    }

    @Override
    protected void onResume() {
        super.onResume();
        CarService.ui = this;
        buildValues();
        refreshStatus();
        h.post(tick);
    }

    @Override
    protected void onPause() {
        if (CarService.ui == this) CarService.ui = null;
        h.removeCallbacks(tick);
        super.onPause();
    }

    // ------------------------------------------------------------------ ajustes

    private void saveSettings() {
        int port = 1883;
        try { port = Integer.parseInt(portEdit.getText().toString().trim()); } catch (NumberFormatException ignored) { }
        Config.p(this).edit()
                .putString("pin", pinEdit.getText().toString().trim().toUpperCase())
                .putString("mqtt_host", hostEdit.getText().toString().trim())
                .putInt("mqtt_port", port)
                .putString("mqtt_user", userEdit.getText().toString().trim())
                .putString("mqtt_pass", passEdit.getText().toString())
                .apply();
    }

    /** Monta las pantallas de Android Auto sin coche para detectar errores de plantilla. */
    private void aaSelfTest() {
        androidx.car.app.model.OnClickListener noop = () -> { };
        if (Store.get(this).values().isEmpty()) {           // solo en depuración: datos de ejemplo
            long t0 = System.currentTimeMillis() - 60_000L;
            for (int k = 0; k < 60; k++) {
                Store.get(this).put(Signals.URL_SPEED, (float) (60 + 15 * Math.sin(k / 6.0)), t0 + k * 1000L);
                Store.get(this).put(0x00040000, (float) (2000 + 400 * Math.sin(k / 5.0)), t0 + k * 1000L);
            }
            Store.get(this).put(0x00040001, 90f, System.currentTimeMillis());
            Store.get(this).put(0x00050001, 14.1f, System.currentTimeMillis());
        }
        String[] names = {"lista", "detalle 1 min", "detalle 1 h", "minigráficas", "detalle 1 min (API 8)", "detalle 1 h (API 8)", "minigráficas (API 8)"};
        for (int i = 0; i < names.length; i++) {
            try {
                switch (i) {
                    case 0: ValuesScreen.template(this, 6, noop, noop, u -> noop); break;
                    case 1: DetailScreen.template(this, Signals.URL_SPEED, 60_000L, 7, sp -> noop); break;
                    case 2: DetailScreen.template(this, Signals.URL_SPEED, 3600_000L, 7, sp -> noop); break;
                    case 3: MiniChartsScreen.template(this, 12, 7, u -> noop); break;
                    case 4: DetailScreen.template(this, Signals.URL_SPEED, 60_000L, 8, sp -> noop); break;
                    case 5: DetailScreen.template(this, Signals.URL_SPEED, 3600_000L, 8, sp -> noop); break;
                    default: MiniChartsScreen.template(this, 12, 8, u -> noop); break;
                }
                CarService.log(this, "Autoprueba Android Auto · " + names[i] + ": OK");
            } catch (Throwable e) {
                App.report(this, "autoprueba " + names[i], e);
            }
        }
        // imagen de muestra de la gráfica grande con datos sintéticos (para revisarla)
        try {
            java.util.List<double[]> fake = new java.util.ArrayList<>();
            long now = System.currentTimeMillis();
            for (int k = 0; k < 60; k++) {
                fake.add(new double[]{now - 60_000L + k * 1000L, 62 + 18 * Math.sin(k / 6.0) + 6 * Math.sin(k / 2.3)});
            }
            android.graphics.Bitmap[] parts = DetailChart.renderStrip(ThemeSpec.current(this), Signals.URL_SPEED, fake, now - 60_000L, now, 640, 640, 4);
            for (int k = 0; k < parts.length; k++) {
                try (java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "aa-trozo-" + k + ".png"))) {
                    parts[k].compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
                }
            }
            for (ThemeSpec t : ThemeSpec.ALL) {
                android.graphics.Bitmap bmp = DetailChart.render(t, Signals.URL_SPEED, fake, now - 60_000L, now, 960, 640, true);
                try (java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "aa-detalle-" + t.id + ".png"))) {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
                }
            }
            CarService.log(this, "Autoprueba Android Auto · imágenes de muestra guardadas");
        } catch (Throwable e) {
            App.report(this, "autoprueba imagen", e);
        }
    }

    private void chooseTheme() {
        String[] names = new String[ThemeSpec.ALL.length];
        for (int i = 0; i < names.length; i++) names[i] = ThemeSpec.ALL[i].name;
        new AlertDialog.Builder(this)
                .setTitle("Tema")
                .setItems(names, (dlg, i) -> {
                    Config.p(this).edit().putString("theme", ThemeSpec.ALL[i].id).apply();
                    recreate();
                })
                .show();
    }

    private List<BluetoothDevice> bonded() {
        List<BluetoothDevice> l = new ArrayList<>();
        BluetoothManager bm = getSystemService(BluetoothManager.class);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return l;
        l.addAll(ad.getBondedDevices());
        return l;
    }

    private void autoPickCar() {
        if (Config.carAddr(this) != null) return;
        for (BluetoothDevice d : bonded()) {
            String n = d.getName();
            if (n != null && n.toUpperCase().startsWith("SEAT") && !n.startsWith("DP_")) {
                Config.p(this).edit().putString("car_addr", d.getAddress()).putString("car_name", n).apply();
                return;
            }
        }
    }

    private void chooseCar() {
        List<BluetoothDevice> l = bonded();
        String[] names = new String[l.size()];
        for (int i = 0; i < l.size(); i++) names[i] = l.get(i).getName() + "  (" + l.get(i).getAddress() + ")";
        new AlertDialog.Builder(this)
                .setTitle("Bluetooth del coche")
                .setItems(names, (dlg, i) -> {
                    Config.p(this).edit().putString("car_addr", l.get(i).getAddress()).putString("car_name", l.get(i).getName()).apply();
                    refreshStatus();
                    associateCar();
                })
                .show();
    }

    /** ¿Está el Bluetooth del coche asociado con la app (Companion Device Manager)? */
    @SuppressWarnings("deprecation")
    private boolean associated() {
        String addr = Config.carAddr(this);
        CompanionDeviceManager cdm = getSystemService(CompanionDeviceManager.class);
        if (addr == null || cdm == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                for (AssociationInfo ai : cdm.getMyAssociations()) {
                    if (ai.getDeviceMacAddress() != null && addr.equalsIgnoreCase(ai.getDeviceMacAddress().toString())) return true;
                }
            } else {
                for (String a : cdm.getAssociations()) if (addr.equalsIgnoreCase(a)) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /**
     * Asocia el Bluetooth del coche. Así Android permite que la app arranque sola en segundo
     * plano cuando el coche se conecta, y avisa de su presencia a CarPresenceService.
     */
    private void associateCar() {
        String addr = Config.carAddr(this);
        if (addr == null) { chooseCar(); return; }
        if (associated()) { observeCar(); refreshStatus(); return; }
        CompanionDeviceManager cdm = getSystemService(CompanionDeviceManager.class);
        AssociationRequest req = new AssociationRequest.Builder()
                .addDeviceFilter(new BluetoothDeviceFilter.Builder().setAddress(addr).build())
                .setSingleDevice(true)
                .build();
        cdm.associate(req, new CompanionDeviceManager.Callback() {
            @Override
            @SuppressWarnings("deprecation")
            public void onDeviceFound(IntentSender sender) { launch(sender); }
            @Override public void onAssociationPending(IntentSender sender) { launch(sender); }
            @Override public void onAssociationCreated(AssociationInfo info) { h.post(() -> { observeCar(); refreshStatus(); }); }
            @Override public void onFailure(CharSequence error) {
                CarService.log(MainActivity.this, "No se pudo asociar el coche: " + error);
                h.post(() -> bgView.setText("No se pudo asociar (¿coche encendido y cerca?)"));
            }
        }, null);
    }

    private void launch(IntentSender sender) {
        try {
            startIntentSenderForResult(sender, 2, null, 0, 0, 0);
        } catch (IntentSender.SendIntentException e) {
            CarService.log(this, "No se pudo mostrar la asociación: " + e);
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 2 && result == RESULT_OK) { observeCar(); refreshStatus(); }
    }

    @SuppressWarnings("deprecation")
    private void observeCar() {
        String addr = Config.carAddr(this);
        if (addr == null) return;
        try {
            getSystemService(CompanionDeviceManager.class).startObservingDevicePresence(addr);
        } catch (Exception e) {
            CarService.log(this, "Sin aviso de presencia del sistema: " + e.getMessage());
        }
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN,
                Build.VERSION.SDK_INT >= 33 ? Manifest.permission.POST_NOTIFICATIONS : null}) {
            if (p != null && checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        autoPickCar();
        refreshStatus();
    }

    // ------------------------------------------------------------------ estado y valores

    /** Si el servicio está activo, reconecta ya; si no, intenta un envío ahora mismo. */
    private void reconnectMqtt() {
        saveSettings();
        CarService s = CarService.instance;
        if (s != null) { s.reconnectMqtt(); return; }
        mqttView.setText("MQTT: conectando…");
        new Thread(() -> {
            boolean ok = Sync.flushOnce(this);
            if (ok) FlushJob.cancel(this);
            else if (Store.get(this).dirty()) FlushJob.schedule(this, true);
            h.post(this::refreshStatus);
        }).start();
    }

    private void refreshStatus() {
        plugView.setText(Store.isDemo() ? Demo.status()
                : CarService.instance != null ? CarService.plugStatus
                : Config.pin(this).isEmpty() ? "Sin DataPlug configurado · prueba el modo demostración" : "Esperando al coche");
        if (demoBtn != null) demoBtn.setText(Store.isDemo() ? "■ Salir del modo demostración" : "▶ Probar modo demostración (sin DataPlug)");
        String mq;
        if (CarService.instance != null) {
            mq = CarService.mqttStatus;
        } else {
            mq = Store.get(this).dirty() ? "datos pendientes de enviar" : "al día";
            String last = Config.p(this).getString("mqtt_last", null);
            if (last != null) mq += " · último intento: " + last;
            long retry = Config.p(this).getLong("mqtt_retry_at", 0);
            if (retry > System.currentTimeMillis() && Store.get(this).dirty()) {
                mq += " · reintento hacia las " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date(retry));
            }
        }
        mqttView.setText("MQTT: " + mq);
        if (themeView != null) themeView.setText(th.name);
        String car = Config.carName(this);
        carView.setText(car == null ? "Sin elegir" : car);
        fuelBtn.setText("diesel".equals(Config.fuel(this)) ? "Diésel (cálculo orientativo) · cambiar" : "Gasolina · cambiar");
        bgView.setText(associated() ? "Arranque automático: activado" : "Arranque automático: falta asociar el coche");
    }

    private void buildValues() {
        valuesBox.removeAllViews();
        rows.clear();
        Map<Integer, Float> vals = Store.get(this).values();
        for (Signals.Sig s : Signals.ALL.values()) {
            Float v = vals.get(s.url);
            if (v == null || Signals.HIDDEN_UI.contains(s.url)) continue;
            valueRow(s.url).setText(s.name + ":  " + Signals.fmtWithUnit(s.url, v));
        }
        if (rows.isEmpty()) {
            TextView tv = plain(14);
            tv.setText("Todavía no hay datos. Pon el contacto y pulsa «Conectar ahora».");
            valuesBox.addView(tv);
        }
    }

    private void buildUnknown() {
        unknownBox.removeAllViews();
        Store st = Store.get(this);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.ROOT);
        TextView help = plain(13);
        help.setText("Valores que envía el DataPlug y aún no sabemos qué son. Toca uno para ver su histórico. "
                + "Compáralos con lo que marca el coche para identificarlos.");
        help.setTextColor(th.text2);
        help.setPadding(0, dp(4), 0, dp(4));
        unknownBox.addView(help);
        int n = 0;
        for (Map.Entry<Integer, Float> e : new java.util.TreeMap<>(st.values()).entrySet()) {
            int url = e.getKey();
            if (Signals.get(url) != null) continue;
            TextView tv = plain(14);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(14);
            tv.setPadding(0, dp(5), 0, dp(5));
            tv.setText(String.format("0x%08X  =  %s    (%s)", url, Signals.fmt(e.getValue()), f.format(new java.util.Date(st.time(url)))));
            tv.setOnClickListener(v -> startActivity(new Intent(this, ChartActivity.class).putExtra("url", url)));
            unknownBox.addView(tv);
            n++;
        }
        StringBuilder nd = new StringBuilder();
        for (int url : st.noData()) if (Signals.get(url) == null || !st.values().containsKey(url)) nd.append(String.format("0x%08X  ", url));
        if (nd.length() > 0) {
            TextView tv = plain(12);
            tv.setText("Sin datos en tu coche: " + nd.toString().trim());
            tv.setTextColor(th.text2);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(12);
            tv.setPadding(0, dp(6), 0, dp(6));
            unknownBox.addView(tv);
        }
        if (n == 0 && nd.length() == 0) {
            TextView tv = plain(14);
            tv.setText("Todavía no hay datos: aparecerán tras el próximo viaje.");
            unknownBox.addView(tv);
        }
    }

    private TextView valueRow(int url) {
        TextView tv = rows.get(url);
        if (tv != null) return tv;
        tv = Ui.text(this, th.text, 16, false);
        tv.setPadding(dp(4), dp(7), 0, dp(7));
        tv.setOnClickListener(v -> startActivity(new Intent(this, ChartActivity.class).putExtra("url", url)));
        rows.put(url, tv);
        valuesBox.addView(tv);
        return tv;
    }

    @Override public void onStatus() { h.post(this::refreshStatus); }

    @Override
    public void onValue(int url, float v) {
        Signals.Sig s = Signals.get(url);
        if (s == null || Signals.HIDDEN_UI.contains(url)) return;
        h.post(() -> {
            if (!rows.containsKey(url)) { buildValues(); return; }
            rows.get(url).setText(s.name + ":  " + Signals.fmtWithUnit(url, v));
        });
    }

    @Override
    public void onLog(String line) {
        h.post(() -> {
            if (logScroll.getVisibility() != View.VISIBLE) return;
            logView.append(line + "\n");
            logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private String readLog() {
        File f = new File(getFilesDir(), "servicio.log");
        try (FileInputStream in = new FileInputStream(f)) {
            String s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return s.length() > 100_000 ? s.substring(s.length() - 100_000) : s;
        } catch (Exception e) {
            return "";
        }
    }

    private void loadLog() {
        logView.setText(readLog());
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void shareLog() {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, readLog());
        startActivity(Intent.createChooser(i, "Compartir registro"));
    }
}
