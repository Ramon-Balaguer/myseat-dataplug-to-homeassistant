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

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); h.postDelayed(this, 1000); }
    };

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Último minuto");
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(LineChart.SURFACE);
        sv.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left + dp(8), i.top + dp(4), i.right + dp(8), i.bottom + dp(4));
            return WindowInsets.CONSUMED;
        });
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid);
        setContentView(sv);
        build();
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }

    private void build() {
        grid.removeAllViews();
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
            cell.setPadding(dp(6), dp(6), dp(6), dp(10));
            TextView name = new TextView(this);
            name.setText(s.name);
            name.setTextColor(LineChart.TEXT_SECONDARY);
            name.setTextSize(12);
            name.setSingleLine(true);
            TextView value = new TextView(this);
            value.setTextColor(LineChart.TEXT_PRIMARY);
            value.setTextSize(18);
            value.setTypeface(Typeface.DEFAULT_BOLD);
            LineChart chart = new LineChart(this);
            chart.setCompact(true);
            cell.addView(name);
            cell.addView(value);
            cell.addView(chart, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(70)));
            cell.setOnClickListener(v -> startActivity(new Intent(this, ChartActivity.class)
                    .putExtra("url", url).putExtra("range", WINDOW)));
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cells.add(new Object[]{url, value, chart});
            n++;
        }
        // completar la última fila para que las celdas mantengan el ancho
        while (row != null && n % columns != 0) {
            row.addView(new TextView(this), new LinearLayout.LayoutParams(0, 1, 1f));
            n++;
        }
        if (cells.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Todavía no hay datos.");
            tv.setTextColor(LineChart.TEXT_SECONDARY);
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
            ((LineChart) c[2]).setData(st.samples(url, from), from, to, s == null ? "" : s.unit);
        }
    }
}
