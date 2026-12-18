package es.rbalaguer.dataplug;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Histórico y gráfica de un dato. */
public class ChartActivity extends Activity {
    private static final long[] SPANS = {60_000L, 3600_000L, 24 * 3600_000L, 7 * 24 * 3600_000L, 30 * 24 * 3600_000L, 365 * 24 * 3600_000L};
    private int url;
    private int textColor = 0xFFF0EFEC;
    private LineChart chart;
    private LinearLayout table;
    private TextView summary;
    private long range = 24 * 3600_000L;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Los rangos cortos se refrescan en vivo. */
    private final Runnable live = new Runnable() {
        @Override public void run() {
            if (range <= 3600_000L) load();
            h.postDelayed(this, range <= 60_000L ? 1000 : 5000);
        }
    };

    @Override protected void onResume() { super.onResume(); h.postDelayed(live, 1000); }
    @Override protected void onPause() { h.removeCallbacks(live); super.onPause(); }
    private final java.util.List<Button> rangeButtons = new java.util.ArrayList<>();

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        url = getIntent().getIntExtra("url", 0);
        range = getIntent().getLongExtra("range", range);
        Signals.Sig sig = Signals.get(url);
        setTitle(sig == null ? String.format("0x%08X", url) : sig.name);

        ThemeSpec th = ThemeSpec.current(this);
        th.applyBars(this);
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.addView(new BackgroundView(this, th), new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        frame.addView(root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left + dp(12), i.top + dp(8), i.right + dp(12), i.bottom + dp(8));
            return WindowInsets.CONSUMED;
        });

        TextView title = new TextView(this);
        title.setText(sig == null ? String.format("0x%08X", url) : sig.name);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(th.text);
        root.addView(title);

        summary = new TextView(this);
        summary.setTextColor(th.text2);
        summary.setPadding(0, dp(2), 0, dp(6));
        root.addView(summary);

        LinearLayout ranges = new LinearLayout(this);
        long[] spans = SPANS;
        String[] names = {"1 min", "1 h", "24 h", "7 d", "30 d", "1 año"};
        for (int i = 0; i < spans.length; i++) {
            long sp = spans[i];
            Button bt = Ui.button(this, th, names[i], v -> { range = sp; load(); });
            rangeButtons.add(bt);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) blp.leftMargin = dp(6);
            ranges.addView(bt, blp);
        }
        root.addView(ranges);

        chart = new LineChart(this, th);
        LinearLayout chartCard = new LinearLayout(this);
        chartCard.setBackground(Ui.card(this, th));
        chartCard.setPadding(dp(6), dp(10), dp(6), dp(6));
        chartCard.addView(chart, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        LinearLayout.LayoutParams ccp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ccp.topMargin = dp(10);
        root.addView(chartCard, ccp);

        TextView thv = Ui.label(this, th, "Valores registrados (más recientes primero)");
        thv.setPadding(dp(4), dp(14), 0, dp(4));
        root.addView(thv);

        ScrollView sv = new ScrollView(this);
        table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        sv.addView(table);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        textColor = th.text;
        setContentView(frame);
        load();
    }

    private void load() {
        long to = System.currentTimeMillis(), from = to - range;
        long fx = getIntent().getLongExtra("from", 0), tx = getIntent().getLongExtra("to", 0);
        if (BuildConfig.DEBUG && fx > 0 && tx > fx) { from = fx; to = tx; getIntent().removeExtra("from"); }
        Signals.Sig sig = Signals.get(url);
        List<double[]> data = Store.get(this).samples(url, from);
        chart.setData(data, from, to, sig == null ? "" : sig.unit);
        for (int i = 0; i < rangeButtons.size(); i++) {
            rangeButtons.get(i).setTypeface(SPANS[i] == range ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (data.isEmpty()) {
            summary.setText("Sin datos en este periodo");
        } else {
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (double[] p : data) { mn = Math.min(mn, p[1]); mx = Math.max(mx, p[1]); }
            double last = data.get(data.size() - 1)[1];
            summary.setText("Actual " + Signals.fmtWithUnit(url, last) + " · mín " + Signals.fmt(mn) + " · máx " + Signals.fmt(mx));
        }
        table.removeAllViews();
        SimpleDateFormat f = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ROOT);
        int n = 0;
        for (int i = data.size() - 1; i >= 0 && n < 300; i--, n++) {
            double[] p = data.get(i);
            TextView tv = new TextView(this);
            tv.setText(f.format(new Date((long) p[0])) + "    " + Signals.fmtWithUnit(url, p[1]));
            tv.setTextColor(textColor);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(13);
            tv.setPadding(0, dp(3), 0, dp(3));
            table.addView(tv);
        }
    }
}
