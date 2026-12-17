package es.rbalaguer.dataplug;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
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
            Signals.CALC_L100, Signals.CALC_LH, 0x00020002, 0x00020005, 0x0002001a,
            0x00040001, 0x00050001, 0x00020004, 0x00040029, 0x00020000, 0x00040000};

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
    @SuppressWarnings("deprecation")
    public Template onGetTemplate() {
        CarContext c = getCarContext();
        Store st = Store.get(c);
        Map<Integer, Float> vals = st.values();
        int max = 6;
        try {
            max = c.getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
        } catch (Exception ignored) { }

        ItemList.Builder list = new ItemList.Builder();
        String status = CarService.instance != null ? CarService.plugStatus : "Esperando al coche";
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
            list.addItem(new Row.Builder().setTitle(s.name).addText(Signals.fmtWithUnit(url, v)).build());
            n++;
        }
        Action connect = new Action.Builder()
                .setTitle(CarService.instance != null ? "Desconectar" : "Conectar")
                .setOnClickListener(() -> {
                    CarService.start(c, CarService.instance != null ? CarService.ACTION_STOP : CarService.ACTION_MANUAL);
                    h.postDelayed(this::invalidate, 1500);
                })
                .build();
        return new ListTemplate.Builder()
                .setSingleList(list.build())
                .setTitle("DataPlug Bridge")
                .setHeaderAction(Action.APP_ICON)
                .setActionStrip(new ActionStrip.Builder().addAction(connect).build())
                .build();
    }
}
