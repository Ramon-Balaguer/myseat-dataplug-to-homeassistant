package es.rbalaguer.dataplug;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;

import java.util.List;

/**
 * Minigráfica «anillo + tendencia» (diseño 4): anillo con el nivel del valor en su rango,
 * flecha ▲▼ con el cambio de los últimos 10 s y un pequeño rastro del último minuto.
 */
public class MiniGauge extends View {
    private final ThemeSpec t;
    private int url;
    private List<double[]> data;
    private long from, to;

    public MiniGauge(Context c, ThemeSpec t) {
        super(c);
        this.t = t;
    }

    public void setData(int url, List<double[]> data, long from, long to) {
        this.url = url;
        this.data = data;
        this.from = from;
        this.to = to;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        draw(c, getWidth(), getHeight(), t, url, data, from, to, getResources().getDisplayMetrics().density);
    }

    /** Imagen para Android Auto, con el fondo del tema y esquinas redondeadas. */
    public static Bitmap render(Context ctx, ThemeSpec t, int url, List<double[]> data, long from, long to, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float d = w / 240f;
        paintTile(c, t, w, h, d);
        c.save();
        c.translate(12 * d, 10 * d);
        draw(c, w - 24 * d, h - 20 * d, t, url, data, from, to, d * 1.6f);
        c.restore();
        return b;
    }

    /** Fondo de baldosa con los colores del tema (para las imágenes de Android Auto). */
    static void paintTile(Canvas c, ThemeSpec t, float w, float h, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = new RectF(0, 0, w, h);
        float rad = Math.min(16 * d, h / 4);
        p.setShader(t.bg.length > 1 ? new LinearGradient(0, 0, w * 0.3f, h, t.bg, null, Shader.TileMode.CLAMP) : null);
        if (t.bg.length == 1) p.setColor(t.bg[0]);
        c.drawRoundRect(r, rad, rad, p);
        p.setShader(new LinearGradient(0, 0, 0, h, t.cardFill, t.cardFill2, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, d));
        p.setColor(t.cardStroke);
        c.drawRoundRect(new RectF(d / 2, d / 2, w - d / 2, h - d / 2), rad, rad, p);
    }

    static boolean isLight(ThemeSpec t) {
        int c = t.bg[t.bg.length - 1];
        return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 150;
    }

    static void draw(Canvas c, float w, float h, ThemeSpec t, int url, List<double[]> data, long from, long to, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (data == null || data.isEmpty()) {
            p.setColor(t.text2);
            p.setTextSize(14 * d);
            c.drawText("—", w / 2, h / 2, p);
            return;
        }
        double now = data.get(data.size() - 1)[1];
        double lo, hi;
        float[] rg = Signals.range(url);
        if (rg != null) { lo = rg[0]; hi = rg[1]; }
        else {
            lo = Double.MAX_VALUE; hi = -Double.MAX_VALUE;
            for (double[] q : data) { lo = Math.min(lo, q[1]); hi = Math.max(hi, q[1]); }
            if (hi - lo < 1e-9) { lo -= 1; hi += 1; }
        }
        float frac = (float) Math.max(0.02, Math.min(1, (now - lo) / (hi - lo)));

        // anillo
        float stroke = Math.max(4 * d, h * 0.11f);
        float r = Math.min(h, w * 0.42f) / 2 - stroke / 2 - 1;
        float cx = r + stroke / 2 + 1, cy = h / 2;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setColor(t.ringTrack);
        c.drawCircle(cx, cy, r, p);
        p.setStrokeCap(Paint.Cap.ROUND);
        if (t.ring.length > 1) {
            int[] cols = new int[t.ring.length + 1];
            System.arraycopy(t.ring, 0, cols, 0, t.ring.length);
            cols[t.ring.length] = t.ring[0];
            SweepGradient sg = new SweepGradient(cx, cy, cols, null);
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(-90, cx, cy);
            sg.setLocalMatrix(m);
            p.setShader(sg);
        } else {
            p.setColor(t.ring[0]);
        }
        c.drawArc(oval, -90, 360 * frac, false, p);
        p.setShader(null);

        // tendencia: cambio respecto a hace ~10 s
        double before = data.get(0)[1];
        long ref = to - 10_000L;
        for (double[] q : data) { if (q[0] <= ref) before = q[1]; else break; }
        double delta = now - before;
        boolean light = isLight(t);
        int up = light ? 0xFF1E9E4A : 0xFF9FF5D8, down = light ? 0xFFD9342B : 0xFFFF9DB0;
        float tx = cx + r + stroke / 2 + 8 * d;
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Math.max(11 * d, h * 0.22f));
        String arrow = Math.abs(delta) < 1e-6 ? "■ " : delta > 0 ? "▲ " : "▼ ";
        p.setColor(Math.abs(delta) < 1e-6 ? t.text2 : delta > 0 ? up : down);
        c.drawText(arrow + Signals.fmt(Math.round(Math.abs(delta) * 10) / 10.0), tx, h * 0.38f, p);

        // rastro del último minuto
        float sx0 = tx, sx1 = w - 2 * d, sy0 = h * 0.55f, sy1 = h - 4 * d;
        double slo = Double.MAX_VALUE, shi = -Double.MAX_VALUE;
        for (double[] q : data) { slo = Math.min(slo, q[1]); shi = Math.max(shi, q[1]); }
        if (shi - slo < 1e-9) { slo -= 1; shi += 1; }
        Path path = new Path();
        long span = Math.max(1, to - from);
        float lastY = 0;
        for (int i = 0; i < data.size(); i++) {
            double[] q = data.get(i);
            float x = (float) (sx0 + (q[0] - from) / span * (sx1 - sx0));
            float y = (float) (sy1 - (q[1] - slo) / (shi - slo) * (sy1 - sy0));
            if (i == 0) path.moveTo(x, y); else { path.lineTo(x, lastY); path.lineTo(x, y); }
            lastY = y;
        }
        path.lineTo(sx1, lastY);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.4f, 1.6f * d / 1.6f));
        p.setColor(t.text2);
        c.drawPath(path, p);
    }
}
