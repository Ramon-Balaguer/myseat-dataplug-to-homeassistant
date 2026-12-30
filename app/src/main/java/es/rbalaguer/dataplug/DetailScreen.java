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

        boolean minute = span <= 60_000L;
        if (apiLevel >= 8) {
            // Una única casilla «extra grande» con la gráfica: lo más grande que permite Android Auto
            // la gráfica partida en 4 casillas seguidas; el texto de cada una hace de eje de tiempo
            int parts = 4;
            android.graphics.Bitmap[] slices = DetailChart.renderStrip(ThemeSpec.current(c), url, data, from, to, 640, 640, parts);
            androidx.car.app.model.GridSection.Builder sec = new androidx.car.app.model.GridSection.Builder()
                    .setItemSize(androidx.car.app.model.GridSection.ITEM_SIZE_EXTRA_LARGE);
            for (int i = 0; i < parts; i++) {
                long ago = span - span * i / parts;
                String label = minute ? "−" + (ago / 1000) + " s" : "−" + (ago / 60_000) + " min";
                androidx.car.app.model.GridItem.Builder gi = new androidx.car.app.model.GridItem.Builder()
                        .setTitle(i == 0 && now != null ? Signals.fmtWithUnit(url, now) : label)
                        .setImage(new CarIcon.Builder(IconCompat.createWithBitmap(slices[i])).build(),
                                androidx.car.app.model.GridItem.IMAGE_TYPE_LARGE);
                if (i == 0) gi.setText(label);
                sec.addItem(gi.build());
            }
            androidx.car.app.model.GridSection section = sec.build();
            Action toggle = new Action.Builder()
                    .setIcon(new CarIcon.Builder(IconCompat.createWithResource(c, R.drawable.ic_time)).build())
                    .setTitle(minute ? "1 h" : "1 min")
                    .setOnClickListener(setSpan.apply(minute ? 3600_000L : 60_000L))
                    .build();
            androidx.car.app.model.Header header = new androidx.car.app.model.Header.Builder()
                    .setTitle(name)
                    .setStartHeaderAction(Action.BACK)
                    .addEndHeaderAction(toggle)
                    .build();
            return new androidx.car.app.model.SectionedItemTemplate.Builder()
                    .setHeader(header)
                    .addSection(section)
                    .build();
        }

        Pane.Builder pane = new Pane.Builder();
        pane.addRow(new Row.Builder().setTitle(span <= 60_000L ? "Último minuto" : "Última hora")
                .addText(now == null ? "Sin datos" : "Ahora " + Signals.fmtWithUnit(url, now)).build());
        if (apiLevel >= 4) {
            pane.setImage(new CarIcon.Builder(IconCompat.createWithBitmap(
                    DetailChart.render(ThemeSpec.current(c), url, data, from, to, 1280, 880))).build());
        }
        // un único botón pequeño arriba a la derecha que alterna el periodo
        Action toggle = new Action.Builder()
                .setTitle(minute ? "1 h" : "1 min")
                .setOnClickListener(setSpan.apply(minute ? 3600_000L : 60_000L))
                .build();
        return new PaneTemplate.Builder(pane.build())
                .setTitle(name)
                .setHeaderAction(Action.BACK)
                .setActionStrip(new androidx.car.app.model.ActionStrip.Builder().addAction(toggle).build())
                .build();
    }

    private static Action rangeAction(String title, long s, long current,
                                      java.util.function.LongFunction<androidx.car.app.model.OnClickListener> setSpan) {
        Action.Builder b = new Action.Builder().setTitle(title).setOnClickListener(setSpan.apply(s));
        if (current == s) b.setFlags(Action.FLAG_PRIMARY);
        return b.build();
    }
}
