package es.rbalaguer.dataplug;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.List;

/** Android Auto: un dato en vivo, con gráfica de 1 minuto o 1 hora. */
public class DetailScreen extends Screen implements DefaultLifecycleObserver {
    private final int url;
    private long span = 60_000L;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { invalidate(); h.postDelayed(this, 2000); }
    };

    DetailScreen(@NonNull CarContext c, int url) {
        super(c);
        this.url = url;
        getLifecycle().addObserver(this);
    }

    @Override public void onStart(@NonNull LifecycleOwner o) { h.postDelayed(tick, 2000); }
    @Override public void onStop(@NonNull LifecycleOwner o) { h.removeCallbacks(tick); }

    @NonNull
    @Override
    public Template onGetTemplate() {
        try {
            return build();
        } catch (Exception e) {
            return ValuesScreen.errorTemplate(App.report(getCarContext(), "detalle", e));
        }
    }

    private Template build() {
        return template(getCarContext(), url, span, getCarContext().getCarAppApiLevel(),
                sp -> () -> { span = sp; invalidate(); });
    }

    /** Monta el detalle de un dato (también la usa la autoprueba sin coche). */
    static Template template(android.content.Context c, int url, long span, int apiLevel,
                             java.util.function.LongFunction<androidx.car.app.model.OnClickListener> setSpan) {
        Signals.Sig sig = Signals.get(url);
        String name = sig == null ? String.format("0x%08X", url) : sig.name;
        String unit = sig == null ? "" : sig.unit;
        long to = System.currentTimeMillis(), from = to - span;
        List<double[]> data = Store.get(c).samples(url, from);
        Float now = Store.get(c).values().get(url);

        Pane.Builder pane = new Pane.Builder();
        pane.addRow(new Row.Builder().setTitle("Ahora")
                .addText(now == null ? "Sin datos" : Signals.fmtWithUnit(url, now)).build());
        if (!data.isEmpty()) {
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (double[] p : data) { mn = Math.min(mn, p[1]); mx = Math.max(mx, p[1]); }
            pane.addRow(new Row.Builder().setTitle(span <= 60_000L ? "Último minuto" : "Última hora")
                    .addText("mín " + Signals.fmt(mn) + " · máx " + Signals.fmt(mx) + (unit.isEmpty() ? "" : " " + unit))
                    .build());
        }
        if (apiLevel >= 4) {
            pane.setImage(new CarIcon.Builder(IconCompat.createWithBitmap(
                    LineChart.render(c, ThemeSpec.current(c), data, from, to, unit, 720, 400, false))).build());
        }
        pane.addAction(rangeAction("1 minuto", 60_000L, span, setSpan));
        pane.addAction(rangeAction("1 hora", 3600_000L, span, setSpan));
        return new PaneTemplate.Builder(pane.build())
                .setTitle(name)
                .setHeaderAction(Action.BACK)
                .build();
    }

    private static Action rangeAction(String title, long s, long current,
                                      java.util.function.LongFunction<androidx.car.app.model.OnClickListener> setSpan) {
        Action.Builder b = new Action.Builder().setTitle(title).setOnClickListener(setSpan.apply(s));
        if (current == s) b.setFlags(Action.FLAG_PRIMARY);
        return b.build();
    }
}
