package es.rbalaguer.dataplug;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Ayudantes de estilo según el tema. */
public final class Ui {
    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static Drawable card(Context c, ThemeSpec t) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{t.cardFill, t.cardFill2});
        g.setCornerRadius(dp(c, t.cardRadius));
        g.setStroke(Math.max(1, dp(c, 1)), t.cardStroke);
        if (t.cardAccent == 0) return g;
        GradientDrawable top = new GradientDrawable();
        top.setColor(t.cardAccent);
        top.setCornerRadii(new float[]{dp(c, t.cardRadius), dp(c, t.cardRadius), dp(c, t.cardRadius), dp(c, t.cardRadius), 0, 0, 0, 0});
        LayerDrawable ld = new LayerDrawable(new Drawable[]{top, g});
        ld.setLayerInset(1, 0, dp(c, 2), 0, 0);
        ld.setLayerHeight(0, dp(c, 6));
        return ld;
    }

    static void styleButton(Context c, ThemeSpec t, Button b) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(t.btnFill);
        g.setCornerRadius(dp(c, Math.min(t.btnRadius, 28)));
        g.setStroke(Math.max(1, dp(c, 1)), t.btnStroke);
        b.setBackground(g);
        b.setTextColor(t.btnText);
        b.setAllCaps(t.upperLabels);
        b.setLetterSpacing(t.upperLabels ? 0.1f : 0);
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
    }

    static Button button(Context c, ThemeSpec t, String text, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextSize(13);
        if (l != null) b.setOnClickListener(l);
        styleButton(c, t, b);
        return b;
    }

    static TextView text(Context c, int color, float size, boolean bold) {
        TextView tv = new TextView(c);
        tv.setTextColor(color);
        tv.setTextSize(size);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    static TextView label(Context c, ThemeSpec t, String s) {
        TextView tv = text(c, t.text2, t.upperLabels ? 10.5f : 11.5f, false);
        tv.setText(t.label(s));
        tv.setLetterSpacing(t.upperLabels ? 0.12f : 0.02f);
        return tv;
    }

    static TextView section(Context c, ThemeSpec t, String s) {
        TextView tv = label(c, t, s);
        tv.setPadding(dp(c, 4), dp(c, 16), 0, dp(c, 6));
        return tv;
    }

    static void styleField(Context c, ThemeSpec t, EditText e) {
        e.setTextColor(t.text);
        e.setHintTextColor(t.text2);
        e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(t.text2));
    }

    /** Píldora del indicador eco. */
    static TextView chip(Context c, ThemeSpec t) {
        TextView tv = text(c, t.ecoText, 13, t == ThemeSpec.PISTA);
        GradientDrawable g = new GradientDrawable();
        g.setColor(t.ecoFill);
        g.setCornerRadius(dp(c, t == ThemeSpec.PISTA || t == ThemeSpec.COCKPIT ? 4 : 999));
        g.setStroke(Math.max(1, dp(c, 1)), t.ecoStroke);
        tv.setBackground(g);
        tv.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    /** Barra de nivel (combustible). */
    static View bar(Context c, ThemeSpec t, float fraction) {
        LinearLayout track = new LinearLayout(c);
        GradientDrawable tg = new GradientDrawable();
        tg.setColor(t.barTrack);
        tg.setCornerRadius(dp(c, 3));
        track.setBackground(tg);
        View fill = new View(c);
        GradientDrawable fg = t.bar.length > 1
                ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, t.bar)
                : new GradientDrawable();
        if (t.bar.length == 1) fg.setColor(t.bar[0]);
        fg.setCornerRadius(dp(c, 3));
        fill.setBackground(fg);
        track.setWeightSum(1f);
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(c, 5), Math.max(0.001f, Math.min(1f, fraction))));
        return track;
    }

    static void transparent(View v) { v.setBackground(new ColorDrawable(0)); }
}
