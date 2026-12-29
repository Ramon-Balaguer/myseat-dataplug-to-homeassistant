package es.rbalaguer.dataplug;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.MessageTemplate;
import androidx.core.graphics.drawable.IconCompat;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Pantalla de Android Auto: estado y valores principales, refrescados cada pocos segundos. */
public class ValuesScreen extends Screen implements DefaultLifecycleObserver {

    /** Orden de prioridad (la pantalla del coche limita el número de filas). */
    private static final int[] ORDER = {
            Signals.CALC_L100, 0x0002001a, 0x00020002, 0x00020005, 0x00020001,
            0x00040001, 0x00050001, 0x00020004, 0x00040029, 0x00020000, 0x00040000};

    /** Todos los datos con nombre, en orden de interés (para las minigráficas). */
    static final int[] ORDER_ALL = {
            0x00020000, 0x00040000, Signals.CALC_L100, 0x00040026, 0x0004000e,
            0x00040001, 0x00020030, 0x00040029, 0x0004000d, 0x0004000c, 0x00040016,
            0x00050001, 0x00020002, 0x00020001, 0x00020005, 0x0002001a, 0x00020004,
            0x00040027, 0x00040005, 0x0004000f, 0x00020006, 0x00140001,
            0x00070009, 0x00070012};

    /** Barra de acciones: Android Auto admite un solo botón con texto; minigráficas va como icono. */
    static ActionStrip actionStrip(android.content.Context c, androidx.car.app.model.OnClickListener openMinis, Action connect) {
        Action minis = new Action.Builder()
                .setIcon(new CarIcon.Builder(IconCompat.createWithResource(c, R.drawable.ic_chart)).build())
                .setOnClickListener(openMinis)
                .build();
        return new ActionStrip.Builder().addAction(minis).addAction(connect).build();
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            h.postDelayed(this, 3000);
        }
    };

    ValuesScreen(@NonNull CarContext c) {
        super(c);
        getLifecycle().addObserver(this);
    }

    @Override public void onStart(@NonNull LifecycleOwner owner) { h.postDelayed(tick, 3000); }
    @Override public void onStop(@NonNull LifecycleOwner owner) { h.removeCallbacks(tick); }

    @NonNull
    @Override
    public Template onGetTemplate() {
        try {
            return build();
        } catch (Exception e) {
            return errorTemplate(App.report(getCarContext(), "lista", e));
        }
    }

    static Template errorTemplate(String msg) {
        return new MessageTemplate.Builder("No se pudo mostrar esta pantalla.\n" + msg)
                .setTitle("DataPlug Bridge")
                .setHeaderAction(Action.APP_ICON)
                .build();
    }

    private Template build() {
        CarContext c = getCarContext();
        int max = 6;
        try {
            max = c.getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
        } catch (Exception ignored) { }
        return template(c, max,
                () -> getScreenManager().push(new MiniChartsScreen(c)),
                () -> {
                    if (Store.isDemo()) Demo.stop(c);
                    else if (Config.pin(c).isEmpty()) Demo.start(c);
                    else CarService.start(c, CarService.instance != null ? CarService.ACTION_STOP : CarService.ACTION_MANUAL);
                    h.postDelayed(this::invalidate, 1200);
                },
                u -> () -> getScreenManager().push(new DetailScreen(c, u)));
    }

    /** Monta la lista principal (también la usa la autoprueba sin coche). */
    @SuppressWarnings("deprecation")
    static Template template(android.content.Context c, int max, androidx.car.app.model.OnClickListener openMinis,
                             androidx.car.app.model.OnClickListener toggleConnect,
                             java.util.function.IntFunction<androidx.car.app.model.OnClickListener> openDetail) {
        Store st = Store.get(c);
        Map<Integer, Float> vals = st.values();
        ItemList.Builder list = new ItemList.Builder();
        String status = Store.isDemo() ? Demo.status()
                : CarService.instance != null ? CarService.plugStatus
                : Config.pin(c).isEmpty() ? "Sin DataPlug configurado · pulsa «Demo» para probar" : "Esperando al coche";
        long last = st.lastUpdate();
        list.addItem(new Row.Builder().setTitle(status)
                .addText(last > 0 ? "Última lectura " + new SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(new Date(last)) : "Sin datos todavía")
                .build());
        int n = 1;
        for (int url : ORDER) {
            if (n >= max) break;
            Float v = vals.get(url);
            Signals.Sig s = Signals.get(url);
            if (v == null || s == null) continue;
            list.addItem(new Row.Builder().setTitle(s.name).addText(Signals.fmtWithUnit(url, v))
                    .setOnClickListener(openDetail.apply(url))
                    .build());
            n++;
        }
        String label = Store.isDemo() ? "Salir demo"
                : Config.pin(c).isEmpty() ? "Demo"
                : CarService.instance != null ? "Desconectar" : "Conectar";
        Action connect = new Action.Builder()
                .setTitle(label)
                .setOnClickListener(toggleConnect)
                .build();
        return new ListTemplate.Builder()
                .setSingleList(list.build())
                .setTitle("DataPlug Bridge")
                .setHeaderAction(Action.APP_ICON)
                .setActionStrip(actionStrip(c, openMinis, connect))
                .build();
    }
}
