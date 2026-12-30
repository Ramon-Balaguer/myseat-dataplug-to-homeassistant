package es.rbalaguer.dataplug;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.List;

/**
 * Gráfica grande para Android Auto: ocupa toda la imagen, con el valor actual en grande
 * en la esquina superior izquierda y el mínimo/máximo en la derecha.
 */
public final class DetailChart {
    private DetailChart() { }

    public static Bitmap render(ThemeSpec t, int url, List<double[]> data, long from, long to, int w, int h) {
        return render(t, url, data, from, to, w, h, false);
    }

    /**
     * Gráfica partida en {@code n} trozos para ponerlos en casillas seguidas de Android Auto:
     * se dibuja a lo ancho y se corta en vertical. El número va en el primer trozo y mín/máx en el último.
     */
    public static Bitmap[] renderStrip(ThemeSpec t, int url, List<double[]> data, long from, long to, int sliceW, int h, int n) {
        Bitmap full = render(t, url, data, from, to, sliceW * n, h, true, sliceW);
        Bitmap[] out = new Bitmap[n];
        for (int i = 0; i < n; i++) out[i] = Bitmap.createBitmap(full, i * sliceW, 0, sliceW, h);
        return out;
    }

    public static Bitmap render(ThemeSpec t, int url, List<double[]> data, long from, long to, int w, int h, boolean tile) {
        return render(t, url, data, from, to, w, h, tile, w);
    }

    /**
     * @param tile imagen pensada para la casilla pequeña de Android Auto: número muy grande,
     *             línea gruesa y sin etiquetas de tiempo (no se leerían).
     */
    private static Bitmap render(ThemeSpec t, int url, List<double[]> data, long from, long to, int w, int h, boolean tile, int unitW) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float d = unitW / 820f;                   // escala respecto a la maqueta (por casilla)
        if (unitW == w) MiniGauge.paintTile(c, t, w, h, d * 1.2f);
        else for (int i = 0; i * unitW < w; i++) {      // una baldosa por casilla
            c.save();
            c.translate(i * unitW, 0);
            MiniGauge.paintTile(c, t, unitW, h, d * 1.2f);
            c.restore();
        }

        Signals.Sig sig = Signals.get(url);
        String unit = sig == null ? "" : sig.unit;
        float big = tile ? h * 0.30f : 96 * d;
        float pl = 24 * d, pr = 24 * d, pt = tile ? big * 1.35f + 18 * d : big * 1.9f + 20 * d, pb = tile ? 22 * d : 44 * d;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);

        if (data == null || data.isEmpty()) {
            txt.setColor(t.text2);
            txt.setTextSize(34 * d);
            txt.setTextAlign(Paint.Align.CENTER);
            c.drawText("Sin datos en este periodo", w / 2f, h / 2f, txt);
            return b;
        }
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double[] q : data) { lo = Math.min(lo, q[1]); hi = Math.max(hi, q[1]); }
        double vmin = lo, vmax = hi;
        double pad = Math.max((hi - lo) * 0.1, Math.abs(hi) * 0.02 + 1e-3);
        lo -= pad; hi += pad;

        // cuadrícula
        p.setColor(t.grid);
        p.setStrokeWidth(Math.max(1, d));
        for (int k = 0; k <= 3; k++) {
            float y = pt + (h - pt - pb) * k / 3f;
            c.drawLine(pl, y, w - pr, y, p);
        }

        // línea escalonada (el valor se mantiene hasta que cambia)
        long span = Math.max(1, to - from);
        Path line = new Path();
        float lastX = pl, lastY = 0;
        for (int i = 0; i < data.size(); i++) {
            double[] q = data.get(i);
            float x = (float) (pl + Math.max(0, q[0] - from) / span * (w - pl - pr));
            float y = (float) (h - pb - (q[1] - lo) / (hi - lo) * (h - pt - pb));
            if (i == 0) line.moveTo(x, y); else { line.lineTo(x, lastY); line.lineTo(x, y); }
            lastX = x;
            lastY = y;
        }
        float endX = w - pr;
        line.lineTo(endX, lastY);

        Path area = new Path(line);
        area.lineTo(endX, h - pb);
        area.lineTo(pl, h - pb);
        area.close();
        int fill = (t.series & 0x00FFFFFF) | 0x5A000000;
        p.setShader(new LinearGradient(0, pt, 0, h - pb, fill, fill & 0x00FFFFFF, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        c.drawPath(area, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        if (t.bigShadow != 0 || t.glow != 0) {        // brillo del tema
            p.setColor(t.series);
            p.setAlpha(150);
            p.setStrokeWidth(9 * d);
            p.setMaskFilter(new BlurMaskFilter(8 * d, BlurMaskFilter.Blur.NORMAL));
            c.drawPath(line, p);
            p.setMaskFilter(null);
            p.setAlpha(255);
        }
        p.setColor(t.series);
        p.setStrokeWidth((tile ? 9 : 4) * d);
        c.drawPath(line, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(t.seriesEnd);
        c.drawCircle(endX, lastY, (tile ? 16 : 9) * d, p);

        // valor actual en grande (esquina superior izquierda)
        double now = data.get(data.size() - 1)[1];
        String num = Signals.fmtEs(url, now);
        txt.setTypeface(t.numberFace());
        txt.setTextSize(big);
        txt.setColor(t.text);
        if (t.bigShadow != 0) txt.setShadowLayer(14 * d, 0, 0, t.bigShadow);
        float baseline = big + 14 * d;
        c.drawText(num, pl, baseline, txt);
        float nw = txt.measureText(num);
        txt.clearShadowLayer();
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextSize(big * 0.38f);
        txt.setColor(t.ring.length == 1 && !MiniGauge.isLight(t) ? t.ring[0] : t.text2);
        if (!unit.isEmpty()) c.drawText(" " + unit, pl + nw, baseline, txt);

        // mín / máx (esquina superior derecha)
        txt.setTypeface(Typeface.DEFAULT);
        txt.setColor(t.text2);
        txt.setTextSize(big * (tile ? 0.36f : 0.3f));
        txt.setTextAlign(Paint.Align.RIGHT);
        c.drawText("máx " + Signals.fmtEs(url, vmax), w - pr, big * (tile ? 0.5f : 0.55f), txt);
        c.drawText("mín " + Signals.fmtEs(url, vmin), w - pr, big * (tile ? 0.98f : 0.95f), txt);
        if (tile) return b;

        // eje de tiempo
        txt.setTextSize(20 * d);
        c.drawText("ahora", w - pr, h - 14 * d, txt);
        txt.setTextAlign(Paint.Align.LEFT);
        c.drawText(span <= 90_000L ? "hace 1 min" : "hace 1 h", pl, h - 14 * d, txt);
        return b;
    }
}
