package es.rbalaguer.dataplug;

import android.content.Context;
import android.content.Intent;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;

/** Panel principal en vivo: anillo de velocidad, indicador eco, tarjetas y minigráfica. */
public class DashboardView extends LinearLayout {
    private final ThemeSpec t;
    private final SpeedRing ring;
    private final TextView eco;
    private final TextView vConsumo, vFuel, vRange, vCoolant, vBattery, vOdo, kConsumo;
    private final FrameLayout fuelBarHolder;
    private final LineChart spark;
    private final boolean big;

    public DashboardView(Context c, ThemeSpec t, boolean landscape, boolean big) {
        super(c);
        this.t = t;
        this.big = big;
        setOrientation(landscape ? HORIZONTAL : VERTICAL);

        LinearLayout hero = new LinearLayout(c);
        hero.setOrientation(VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        ring = new SpeedRing(c, t);
        int ringSize = Ui.dp(c, big ? 300 : 240);
        hero.addView(ring, new LayoutParams(ringSize, ringSize));
        eco = Ui.chip(c, t);
        LayoutParams ep = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.topMargin = Ui.dp(c, 6);
        ep.bottomMargin = Ui.dp(c, 16);
        hero.addView(eco, ep);

        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(VERTICAL);

        TextView[] k = new TextView[1];
        LinearLayout r1 = row(c);
        vConsumo = card(c, r1, "Consumo ahora", k);
        kConsumo = k[0];
        LinearLayout fuelCard = cardBox(c, r1, "Combustible");
        vFuel = value(c);
        fuelCard.addView(vFuel);
        fuelBarHolder = new FrameLayout(c);
        LayoutParams bp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(c, 8);
        fuelCard.addView(fuelBarHolder, bp);
        grid.addView(r1);

        LinearLayout r2 = row(c);
        vRange = card(c, r2, "Autonomía", null);
        vCoolant = card(c, r2, "Refrigerante", null);
        grid.addView(r2);

        LinearLayout wide = cardBox(c, null, "Velocidad · último minuto");
        spark = new LineChart(c, t);
        spark.setCompact(true);
        wide.addView(spark, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, big ? 90 : 70)));
        wide.setOnClickListener(v -> c.startActivity(new Intent(c, ChartActivity.class).putExtra("url", Signals.URL_SPEED).putExtra("range", 60_000L)));
        LayoutParams wp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wp.bottomMargin = Ui.dp(c, 12);
        grid.addView(wide, wp);

        LinearLayout r3 = row(c);
        vBattery = card(c, r3, "Batería", null);
        vOdo = card(c, r3, "Cuentakilómetros", null);
        grid.addView(r3);

        if (landscape) {
            addView(hero, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            hero.setGravity(Gravity.CENTER);
            addView(grid, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        } else {
            addView(hero, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            addView(grid, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        update();
    }

    private LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(c, 12);
        r.setLayoutParams(lp);
        return r;
    }

    private LinearLayout cardBox(Context c, LinearLayout row, String label) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.card(c, t));
        card.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        card.addView(Ui.label(c, t, label));
        if (row != null) {
            LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (row.getChildCount() > 0) lp.leftMargin = Ui.dp(c, 12);
            row.addView(card, lp);
        }
        return card;
    }

    private TextView value(Context c) {
        TextView v = Ui.text(c, t.text, big ? 30 : 26, true);
        v.setTypeface(t.numberFace());
        v.setText("—");
        return v;
    }

    private TextView card(Context c, LinearLayout row, String label, TextView[] labelOut) {
        LinearLayout card = cardBox(c, row, label);
        if (labelOut != null) labelOut[0] = (TextView) card.getChildAt(0);
        TextView v = value(c);
        card.addView(v);
        return v;
    }

    private static CharSequence num(String n, String unit) {
        SpannableString s = new SpannableString(n + (unit.isEmpty() ? "" : " " + unit));
        if (!unit.isEmpty()) s.setSpan(new RelativeSizeSpan(0.48f), n.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private static String f(Float v, int decimals) {
        if (v == null) return "—";
        return String.format(java.util.Locale.GERMANY, "%,." + decimals + "f", v);
    }

    /** Relee el almacén y refresca todo. Llamar cada segundo. */
    public void update() {
        Store st = Store.get(getContext());
        Map<Integer, Float> v = st.values();
        Float speed = v.get(Signals.URL_SPEED), rpm = v.get(0x00040000);
        ring.set(speed, rpm);

        boolean moving = speed != null && speed > 3;
        Float l100 = v.get(Signals.CALC_L100), lh = v.get(Signals.CALC_LH);
        if (moving && l100 != null) vConsumo.setText(num(f(l100, 1), "L/100"));
        else vConsumo.setText(num(f(lh, 1), "L/h"));
        kConsumo.setText(t.label("Consumo ahora"));

        Float liters = v.get(0x00020002), pct = v.get(0x00020001);
        vFuel.setText(num(f(liters, 0), pct == null ? "L" : "L · " + Math.round(pct) + " %"));
        fuelBarHolder.removeAllViews();
        if (pct != null) fuelBarHolder.addView(Ui.bar(getContext(), t, pct / 100f));

        vRange.setText(num(f(v.get(0x00020005), 0), "km"));
        vCoolant.setText(num(f(v.get(0x00040001), 0), "°C"));
        vBattery.setText(num(f(v.get(0x00050001), 1), "V"));
        vOdo.setText(num(f(v.get(0x00020004), 0), "km"));

        long to = System.currentTimeMillis();
        spark.setData(st.samples(Signals.URL_SPEED, to - 60_000L), to - 60_000L, to, "km/h");

        eco.setText("●  " + ecoText(v));
    }

    private static String ecoText(Map<Integer, Float> v) {
        boolean live = CarService.instance != null && CarService.plugStatus.contains("Conectado");
        if (live) {
            Float s = v.get(Signals.URL_SPEED), r = v.get(0x00040000), a = v.get(0x00040027);
            float sp = s == null ? 0 : s, rp = r == null ? 0 : r, ac = a == null ? 0 : a;
            if (sp < 3) return "Parado";
            if (rp > 3200 || ac > 60) return "Conducción agresiva";
            if (rp <= 2300 && ac <= 35) return "Conducción eco";
            return "Conducción normal";
        }
        Float avg = v.get(0x0002001a);
        if (avg == null) return "Sin datos";
        String a = String.format(java.util.Locale.GERMANY, "%.1f", avg);
        if (avg <= 8.0) return "Consumo medio " + a + " · eco";
        if (avg <= 9.5) return "Consumo medio " + a + " · normal";
        return "Consumo medio " + a + " · alto";
    }

    public Float speed() { return Store.get(getContext()).values().get(Signals.URL_SPEED); }
}
