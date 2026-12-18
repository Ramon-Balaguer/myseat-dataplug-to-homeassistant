package es.rbalaguer.dataplug;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Fondo del tema: degradado y adornos (auroras, líneas de velocidad, carbono, ondas) con un leve movimiento. */
public class BackgroundView extends View {
    private final ThemeSpec t;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float speed;           // km/h: acelera las líneas del tema neón
    private float neonOffset;
    private long lastFrame;
    private boolean animating;

    public BackgroundView(Context c, ThemeSpec t) {
        super(c);
        this.t = t;
    }

    public void setSpeed(float kmh) { speed = kmh; }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); animating = t.deco == ThemeSpec.Deco.AURORA || t.deco == ThemeSpec.Deco.NEON || t.deco == ThemeSpec.Deco.WAVES; postInvalidateOnAnimation(); }
    @Override protected void onDetachedFromWindow() { animating = false; super.onDetachedFromWindow(); }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(100, now - lastFrame) / 1000f;
        lastFrame = now;
        float time = now / 1000f;

        p.setShader(t.bg.length > 1 ? new LinearGradient(0, 0, w * 0.25f, h, t.bg, null, Shader.TileMode.CLAMP) : null);
        if (t.bg.length == 1) p.setColor(t.bg[0]);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        switch (t.deco) {
            case AURORA: {
                // manchas de luz que se desplazan despacio («aurora»)
                float[][] blobs = {{0.2f, 0.10f, 0.75f}, {0.92f, 0.38f, 0.6f}, {0.1f, 0.48f, 0.55f}, {0.85f, 0.12f, 0.45f}, {0.45f, 0.86f, 0.5f}};
                for (int i = 0; i < blobs.length && i < t.decoColors.length; i++) {
                    float cx = (blobs[i][0] + 0.04f * (float) Math.sin(time * 0.25 + i * 1.7)) * w;
                    float cy = (blobs[i][1] + 0.03f * (float) Math.cos(time * 0.2 + i)) * h;
                    float r = blobs[i][2] * w;
                    int col = t.decoColors[i];
                    p.setShader(new RadialGradient(cx, cy, r, col, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
                    c.drawCircle(cx, cy, r, p);
                }
                p.setShader(null);
                break;
            }
            case NEON: {
                // líneas diagonales que corren más deprisa cuanto mayor es la velocidad
                neonOffset = (neonOffset + dt * (20 + speed * 6)) % 48;
                p.setColor(t.decoColors[0] | 0xFF000000);
                p.setAlpha(Math.max(18, Math.min(60, (int) (18 + speed / 3))));
                p.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
                float step = 48 * getResources().getDisplayMetrics().density / 2;
                for (float x = -h + neonOffset * 2; x < w + h; x += step) {
                    c.drawLine(x, h, x + h * 0.18f, 0, p);
                }
                p.setAlpha(255);
                break;
            }
            case CARBON: {
                Bitmap tile = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
                Canvas tc = new Canvas(tile);
                Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(t.decoColors[0]);
                tp.setStrokeWidth(6);
                tc.drawLine(-6, 6, 6, -6, tp);
                tc.drawLine(0, 12, 12, 0, tp);
                tc.drawLine(6, 18, 18, 6, tp);
                p.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
                break;
            }
            case WAVES: {
                for (int i = 0; i < t.decoColors.length; i++) {
                    c.save();
                    float bob = 10 * (float) Math.sin(time * 0.6 + i * 2);
                    c.rotate(i == 0 ? -6 : 4, w / 2, h * 0.65f);
                    p.setColor(t.decoColors[i]);
                    c.drawOval(new RectF(-0.2f * w, h * (0.58f + i * 0.09f) + bob, 1.2f * w, h * (0.86f + i * 0.09f) + bob), p);
                    c.restore();
                }
                break;
            }
            default:
                break;
        }
        if (animating) postOnAnimationDelayed(this::invalidate, 40);   // ~25 fps
    }
}
