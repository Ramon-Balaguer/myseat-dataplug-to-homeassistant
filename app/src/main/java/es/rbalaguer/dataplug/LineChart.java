package es.rbalaguer.dataplug;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Gráfica de una sola serie (sin leyenda: el título de la pantalla la nombra).
 * Línea escalonada de 2 px (el valor se mantiene hasta que cambia), cuadrícula de 1 px
 * discreta, valor actual al final de la línea y guía vertical con lectura al tocar.
 */
public class LineChart extends View {
    // Paleta de referencia (modo oscuro)
    static final int SURFACE = 0xFF1A1A19, TEXT_PRIMARY = 0xFFF0EFEC, TEXT_SECONDARY = 0xFFC3C2B7,
            GRID = 0xFF2E2E2C, SERIES = 0xFF3987E5;

    private List<double[]> data = new ArrayList<>();
    private long from, to;
    private String unit = "";
    private float touchX = -1;
    private boolean compact;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strong = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tipBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    private final ThemeSpec t;
    private final Paint area = new Paint(Paint.ANTI_ALIAS_FLAG);

    public LineChart(Context c) { this(c, ThemeSpec.current(c)); }

    public LineChart(Context c, ThemeSpec t) {
        super(c);
        this.t = t;
        d = getResources().getDisplayMetrics().density;
        line.setColor(t.series);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * d);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        grid.setColor(t.grid);
        grid.setStrokeWidth(1);
        label.setColor(t.text2);
        label.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
        strong.setColor(t.text);
        strong.setTextSize(13 * getResources().getDisplayMetrics().scaledDensity);
        strong.setTypeface(Typeface.DEFAULT_BOLD);
        tipBg.setColor((t.cardFill | 0xFF000000) == 0xFFFFFFFF ? 0xF0FFFFFF : 0xF0201E2A);
        dot.setColor(t.seriesEnd);
        area.setStyle(Paint.Style.FILL);
        setBackgroundColor(t == ThemeSpec.CAR ? SURFACE : 0);
        setContentDescription("Gráfica");
    }

    /** Modo minigráfica: sin ejes ni etiquetas, solo la línea y el punto final. */
    public void setCompact(boolean c) { compact = c; invalidate(); }

    /** Dibuja la gráfica en un bitmap (para Android Auto, que no admite vistas propias). */
    public static android.graphics.Bitmap render(Context c, List<double[]> data, long from, long to,
                                                 String unit, int w, int h, boolean compact) {
        return render(c, ThemeSpec.CAR, data, from, to, unit, w, h, compact);
    }

    /** Igual, con los colores y el fondo del tema (Android Auto). */
    public static android.graphics.Bitmap render(Context c, ThemeSpec t, List<double[]> data, long from, long to,
                                                 String unit, int w, int h, boolean compact) {
        LineChart v = new LineChart(c, t);
        v.setCompact(compact);
        v.setData(data, from, to, unit);
        v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        if (t != ThemeSpec.CAR) MiniGauge.paintTile(cv, t, w, h, w / 360f);
        v.draw(cv);
        return b;
    }

    public void setData(List<double[]> data, long from, long to, String unit) {
        this.data = data;
        this.from = from;
        this.to = to;
        this.unit = unit == null ? "" : unit;
        touchX = -1;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                touchX = e.getX();
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchX = -1;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    /** Escala «bonita» para el eje Y. Devuelve {min, max, paso}. */
    private static double[] niceScale(double lo, double hi) {
        if (hi - lo < 1e-9) { double pad = Math.max(1, Math.abs(hi) * 0.05); lo -= pad; hi += pad; }
        double raw = (hi - lo) / 4;
        double mag = Math.pow(10, Math.floor(Math.log10(raw)));
        double n = raw / mag;
        double step = (n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10) * mag;
        return new double[]{Math.floor(lo / step) * step, Math.ceil(hi / step) * step, step};
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float left = 8 * d, right = w - 56 * d, top = 12 * d, bottom = h - 24 * d;
        if (compact) { left = 6 * d; right = w - 10 * d; top = 8 * d; bottom = h - 8 * d; }
        if (data.isEmpty() || to <= from) {
            label.setTextAlign(Paint.Align.CENTER);
            c.drawText(compact ? "—" : "Sin datos en este periodo", w / 2, h / 2, label);
            return;
        }
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double[] p : data) { lo = Math.min(lo, p[1]); hi = Math.max(hi, p[1]); }
        double[] sc = niceScale(lo, hi);
        double ymin = sc[0], ymax = sc[1];

        long span = to - from;
        if (!compact) {
            // cuadrícula horizontal y etiquetas del eje Y (a la derecha)
            label.setTextAlign(Paint.Align.LEFT);
            for (double v = ymin; v <= ymax + sc[2] / 2; v += sc[2]) {
                float y = (float) (bottom - (v - ymin) / (ymax - ymin) * (bottom - top));
                c.drawLine(left, y, right, y, grid);
                c.drawText(Signals.fmt(v), right + 6 * d, y + 4 * d, label);
            }
            // eje X: 4 marcas de tiempo
            SimpleDateFormat tf = new SimpleDateFormat(span <= 2 * 3600_000L ? "HH:mm:ss" : span <= 36 * 3600_000L ? "HH:mm" : "dd/MM", Locale.ROOT);
            for (int i = 0; i <= 3; i++) {
                long t = from + span * i / 3;
                float x = left + (right - left) * i / 3f;
                label.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 3 ? Paint.Align.RIGHT : Paint.Align.CENTER);
                c.drawText(tf.format(new Date(t)), x, h - 6 * d, label);
            }
        } else {
            c.drawLine(left, bottom, right, bottom, grid);
        }

        // línea escalonada
        Path path = new Path();
        float lastX = 0, lastY = 0;
        for (int i = 0; i < data.size(); i++) {
            double[] p = data.get(i);
            float x = (float) (left + (p[0] - from) / span * (right - left));
            float y = (float) (bottom - (p[1] - ymin) / (ymax - ymin) * (bottom - top));
            if (i == 0) path.moveTo(x, y);
            else { path.lineTo(x, lastY); path.lineTo(x, y); }
            lastX = x;
            lastY = y;
        }
        float endX = Math.min(right, (float) (left + (Math.min(System.currentTimeMillis(), to) - from) / (double) span * (right - left)));
        if (endX > lastX) path.lineTo(endX, lastY);
        if (Color.alpha(t.seriesFill) > 0 && !data.isEmpty()) {
            Path a = new Path(path);
            float firstX = (float) (left + (data.get(0)[0] - from) / span * (right - left));
            a.lineTo(Math.max(endX, lastX), bottom);
            a.lineTo(firstX, bottom);
            a.close();
            area.setShader(new android.graphics.LinearGradient(0, top, 0, bottom, t.seriesFill, t.seriesFill & 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            c.drawPath(a, area);
        }
        c.drawPath(path, line);
        c.drawCircle(Math.max(endX, lastX), lastY, 4 * d, dot);

        // lectura al tocar
        if (!compact && touchX >= left && touchX <= right) {
            long t = (long) (from + (touchX - left) / (right - left) * span);
            double[] cur = null;
            for (double[] p : data) { if (p[0] <= t) cur = p; else break; }
            c.drawLine(touchX, top, touchX, bottom, label);
            if (cur != null) {
                float y = (float) (bottom - (cur[1] - ymin) / (ymax - ymin) * (bottom - top));
                c.drawCircle(touchX, y, 5 * d, dot);
                String v = Signals.fmt(cur[1]) + (unit.isEmpty() ? "" : " " + unit);
                String ts = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(new Date(t));
                float tw = Math.max(strong.measureText(v), label.measureText(ts)) + 16 * d;
                float tx = Math.min(Math.max(touchX - tw / 2, 0), w - tw);
                RectF r = new RectF(tx, top, tx + tw, top + 40 * d);
                c.drawRoundRect(r, 6 * d, 6 * d, tipBg);
                strong.setTextAlign(Paint.Align.LEFT);
                label.setTextAlign(Paint.Align.LEFT);
                c.drawText(v, tx + 8 * d, top + 17 * d, strong);
                c.drawText(ts, tx + 8 * d, top + 33 * d, label);
            }
        }
    }
}
