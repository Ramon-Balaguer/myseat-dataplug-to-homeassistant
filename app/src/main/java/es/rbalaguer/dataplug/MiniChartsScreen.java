package es.rbalaguer.dataplug;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.GridItem;
import androidx.car.app.model.GridTemplate;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.Template;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.Map;

/** Android Auto: minigráficas del último minuto de todos los valores. */
public class MiniChartsScreen extends Screen implements DefaultLifecycleObserver {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { invalidate(); h.postDelayed(this, 3000); }
    };

    MiniChartsScreen(@NonNull CarContext c) {
        super(c);
        getLifecycle().addObserver(this);
    }

    @Override public void onStart(@NonNull LifecycleOwner o) { h.postDelayed(tick, 3000); }
    @Override public void onStop(@NonNull LifecycleOwner o) { h.removeCallbacks(tick); }

    @NonNull
    @Override
    public Template onGetTemplate() {
        try {
            return build();
        } catch (Exception e) {
            return ValuesScreen.errorTemplate(App.report(getCarContext(), "minigráficas", e));
        }
    }

    private Template build() {
        CarContext c = getCarContext();
        int max = 12;
        try {
            max = c.getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID);
        } catch (Exception ignored) { }
        return template(c, max, c.getCarAppApiLevel(), url -> () -> getScreenManager().push(new DetailScreen(c, url)));
    }

    /** Monta la cuadrícula de minigráficas (también la usa la autoprueba sin coche). */
    static Template template(android.content.Context c, int max, int apiLevel,
                             java.util.function.IntFunction<androidx.car.app.model.OnClickListener> open) {
        Store st = Store.get(c);
        Map<Integer, Float> vals = st.values();
        long to = System.currentTimeMillis(), from = to - 60_000L;
        ThemeSpec theme = ThemeSpec.current(c);
        ItemList.Builder list = new ItemList.Builder();
        int n = 0;
        for (int url : ValuesScreen.ORDER_ALL) {
            if (n >= max) break;
            Float v = vals.get(url);
            Signals.Sig s = Signals.get(url);
            if (v == null || s == null) continue;
            CarIcon img = new CarIcon.Builder(IconCompat.createWithBitmap(
                    MiniGauge.render(c, theme, url, st.samples(url, from), from, to, 480, 240))).build();
            list.addItem(new GridItem.Builder()
                    .setTitle(s.name)
                    .setText(Signals.fmtWithUnit(url, v))
                    .setImage(img, GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(open.apply(url))
                    .build());
            n++;
        }
        if (apiLevel >= 8 && n > 0) {
            // casillas grandes (nivel 8 de la API de coches)
            androidx.car.app.model.GridSection.Builder sec = new androidx.car.app.model.GridSection.Builder()
                    .setItemSize(androidx.car.app.model.GridSection.ITEM_SIZE_LARGE);
            for (androidx.car.app.model.Item it : list.build().getItems()) sec.addItem((GridItem) it);
            return new androidx.car.app.model.SectionedItemTemplate.Builder()
                    .setHeader(new androidx.car.app.model.Header.Builder().setTitle("Último minuto").setStartHeaderAction(Action.BACK).build())
                    .addSection(sec.build())
                    .build();
        }
        if (n == 0) list.setNoItemsMessage("Todavía no hay datos");
        return new GridTemplate.Builder()
                .setSingleList(list.build())
                .setTitle("Último minuto")
                .setHeaderAction(Action.BACK)
                .build();
    }
}
