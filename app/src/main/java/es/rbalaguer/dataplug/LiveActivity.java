package es.rbalaguer.dataplug;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Pantalla «En vivo»: los valores en tiempo real a pantalla completa, sin apagarse. */
public class LiveActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private DashboardView dash;
    private BackgroundView bg;
    private TextView status;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            dash.update();
            Float s = dash.speed();
            bg.setSpeed(s == null ? 0 : s);
            status.setText(Store.isDemo() ? Demo.status() : "●  " + (CarService.instance != null ? CarService.plugStatus : "Sin conexión con el coche"));
            h.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ThemeSpec t = ThemeSpec.current(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView();
        WindowInsetsController wc = getWindow().getInsetsController();
        if (wc != null) {
            wc.hide(WindowInsets.Type.systemBars());
            wc.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
        t.applyBars(this);
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

        FrameLayout root = new FrameLayout(this);
        bg = new BackgroundView(this, t);
        root.addView(bg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 18);
        c.setPadding(pad, pad, pad, pad);
        status = Ui.text(this, t.text2, 13, false);
        status.setGravity(Gravity.CENTER);
        c.addView(status);
        dash = new DashboardView(this, t, landscape, true);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.topMargin = Ui.dp(this, 10);
        c.addView(dash, dp);
        TextView hint = Ui.text(this, t.text2, 11, false);
        hint.setText("Pantalla siempre encendida · toca la gráfica de velocidad para ampliarla");
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(this, 10), 0, 0);
        c.addView(hint);
        sv.addView(c);
        root.addView(sv);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }
}
