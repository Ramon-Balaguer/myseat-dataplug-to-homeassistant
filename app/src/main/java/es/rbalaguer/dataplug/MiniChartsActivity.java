package es.rbalaguer.dataplug;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Minigráficas del último minuto de todos los valores, en vivo. */
public class MiniChartsActivity extends Activity {
    private static final long WINDOW = 60_000L;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<Object[]> cells = new ArrayList<>(); // {url, valueView, chart}
    private LinearLayout grid;
    private ThemeSpec th;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); h.postDelayed(this, 1000); }
    };

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Último minuto");
        th = ThemeSpec.current(this);
        th.applyBars(this);
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.addView(new BackgroundView(this, th), new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView sv = new ScrollView(this);
        frame.addView(sv);
        sv.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left + dp(8), i.top + dp(4), i.right + dp(8), i.bottom + dp(4));
            return WindowInsets.CONSUMED;
        });
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid);
        TextView title = Ui.text(this, th.text, 20, true);
        title.setText("Último minuto");
        title.setPadding(dp(6), dp(6), 0, dp(10));
        grid.addView(title);
        setContentView(frame);
        build();
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }

    private void build() {
        while (grid.getChildCount() > 1) grid.removeViewAt(1);
        cells.clear();
        Map<Integer, Float> vals = Store.get(this).values();
        int columns = getResources().getDisplayMetrics().widthPixels > dp(700) ? 3 : 2;
        LinearLayout row = null;
        int n = 0;
        for (int url : ValuesScreen.ORDER_ALL) {
            Signals.Sig s = Signals.get(url);
            if (s == null || !vals.containsKey(url)) continue;
            if (n % columns == 0) {
                row = new LinearLayout(this);
                grid.addView(row);
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setBackground(Ui.card(this, th));
            cell.setPadding(dp(12), dp(10), dp(12), dp(8));
            TextView name = Ui.label(this, th, s.name);
            name.setSingleLine(true);
            TextView value = Ui.text(this, th.text, 18, true);
            value.setTypeface(th.numberFace());
            MiniGauge chart = new MiniGauge(this, th);
            cell.addView(name);
            cell.addView(value);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
            glp.topMargin = dp(4);
            cell.addView(chart, glp);
            cell.setOnClickListener(v -> startActivity(new Intent(this, ChartActivity.class)
                    .putExtra("url", url).putExtra("range", WINDOW)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(cell, clp);
            cells.add(new Object[]{url, value, chart});
            n++;
        }
        // completar la última fila para que las celdas mantengan el ancho
        while (row != null && n % columns != 0) {
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, 1, 1f);
            flp.setMargins(dp(4), 0, dp(4), 0);
            row.addView(new TextView(this), flp);
            n++;
        }
        if (cells.isEmpty()) {
            TextView tv = Ui.text(this, th.text2, 14, false);
            tv.setText("Todavía no hay datos.");
            grid.addView(tv);
        }
        refresh();
    }

    private void refresh() {
        Store st = Store.get(this);
        Map<Integer, Float> vals = st.values();
        long to = System.currentTimeMillis(), from = to - WINDOW;
        for (Object[] c : cells) {
            int url = (Integer) c[0];
            Float v = vals.get(url);
            ((TextView) c[1]).setText(v == null ? "—" : Signals.fmtWithUnit(url, v));
            Signals.Sig s = Signals.get(url);
            ((MiniGauge) c[2]).setData(url, st.samples(url, from), from, to);
        }
    }
}
