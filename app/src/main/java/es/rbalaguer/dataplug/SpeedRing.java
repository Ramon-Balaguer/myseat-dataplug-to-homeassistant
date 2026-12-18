package es.rbalaguer.dataplug;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;

/** Anillo con la velocidad en grande y las revoluciones como arco. */
public class SpeedRing extends View {
    private static final float MAX_RPM = 6500f;
    private final ThemeSpec t;
    private final float d;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG), big = new Paint(Paint.ANTI_ALIAS_FLAG),
            small = new Paint(Paint.ANTI_ALIAS_FLAG), disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String speedText = "—", rpmText = "";
    private float fraction, shown;  // fracción de revoluciones (animada)
    private float breath = 0.6f;
    private ValueAnimator breathing;

    public SpeedRing(Context c, ThemeSpec t) {
        super(c);
        this.t = t;
        d = getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // para el brillo difuminado
        track.setStyle(Paint.Style.STROKE);
        track.setColor(t.ringTrack);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        big.setTextAlign(Paint.Align.CENTER);
        big.setColor(t.text);
        big.setTypeface(t.numberFace());
        if (t.bigShadow != 0) big.setShadowLayer(14 * d, 0, 0, t.bigShadow);
        small.setTextAlign(Paint.Align.CENTER);
        small.setColor(t.text2);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (t.breathing) {
            breathing = ValueAnimator.ofFloat(0.35f, 1f);
            breathing.setDuration(2600);
            breathing.setRepeatMode(ValueAnimator.REVERSE);
            breathing.setRepeatCount(ValueAnimator.INFINITE);
            breathing.addUpdateListener(a -> { breath = (float) a.getAnimatedValue(); invalidate(); });
            breathing.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (breathing != null) breathing.cancel();
        super.onDetachedFromWindow();
    }

    public void set(Float kmh, Float rpm) {
        speedText = kmh == null ? "—" : String.valueOf(Math.round(kmh));
        rpmText = rpm == null ? "" : String.format(java.util.Locale.ROOT, "%,d rpm", Math.round(rpm)).replace(',', '.');
        fraction = rpm == null ? 0 : Math.max(0, Math.min(1, rpm / MAX_RPM));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), size = Math.min(w, h);
        float stroke = (t == ThemeSpec.PISTA ? 7 : 12) * d;
        float r = size / 2 - stroke - 10 * d, cx = w / 2, cy = h / 2;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        shown += (fraction - shown) * 0.25f;
        if (Math.abs(fraction - shown) > 0.002f) postInvalidateOnAnimation();

        if (t.ringInnerDisc) {
            float ir = r - stroke - 6 * d;
            int a = t == ThemeSpec.COCKPIT ? 0xFF232323 : 0x22FFFFFF;
            int b = t == ThemeSpec.COCKPIT ? 0xFF111111 : 0x08FFFFFF;
            disc.setShader(new RadialGradient(cx, cy - ir * 0.3f, ir * 1.3f, a, b, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, ir, disc);
        }
        track.setStrokeWidth(stroke);
        if (t.ringTicks) {
            track.setPathEffect(new android.graphics.DashPathEffect(new float[]{2 * d, 4 * d}, 0));
        }
        c.drawCircle(cx, cy, r, track);

        float sweep = Math.max(0.5f, 360 * shown);
        if (t.ring.length > 1) {
            int[] cols = new int[t.ring.length + 1];
            System.arraycopy(t.ring, 0, cols, 0, t.ring.length);
            cols[t.ring.length] = t.ring[0];
            SweepGradient sg = new SweepGradient(cx, cy, cols, null);
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(-90, cx, cy);
            sg.setLocalMatrix(m);
            arc.setShader(sg);
        } else {
            arc.setColor(t.ring[0]);
        }
        arc.setStrokeWidth(stroke);
        if (t.glow != 0 || t.bigShadow != 0) {
            int gc = t.glow != 0 ? t.glow : t.ring[0];
            glow.setColor(gc);
            glow.setAlpha((int) (255 * (t.breathing ? breath : 0.8f)));
            glow.setStrokeWidth(stroke * 1.6f);
            glow.setMaskFilter(new BlurMaskFilter(14 * d, BlurMaskFilter.Blur.NORMAL));
            c.drawArc(oval, -90, sweep, false, glow);
        }
        c.drawArc(oval, -90, sweep, false, arc);

        big.setTextSize(r * 0.62f);
        c.drawText(speedText, cx, cy + r * 0.12f, big);
        small.setTextSize(15 * d);
        small.setColor(t.ring.length == 1 && t != ThemeSpec.PISTA ? t.ring[0] : t.text2);
        c.drawText("km/h", cx, cy + r * 0.34f, small);
        small.setColor(t.text2);
        small.setTextSize(13 * d);
        small.setTypeface(t.monoNumbers ? android.graphics.Typeface.MONOSPACE : android.graphics.Typeface.DEFAULT);
        c.drawText(rpmText, cx, cy + r * 0.56f, small);
    }
}
