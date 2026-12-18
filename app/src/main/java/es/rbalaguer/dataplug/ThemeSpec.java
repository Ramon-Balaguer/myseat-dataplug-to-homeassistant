package es.rbalaguer.dataplug;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.view.WindowInsetsController;

/** Los temas visuales de la app. Se elige en Ajustes → Tema. */
public final class ThemeSpec {
    public enum Deco { AURORA, NEON, CARBON, NONE, WAVES }

    public final String id, name;
    public final int[] bg;                 // degradado vertical del fondo
    public final Deco deco;
    public final int[] decoColors;
    public final int cardFill, cardFill2, cardStroke, cardRadius, cardAccent; // cardAccent: filo superior (0 = sin)
    public final int text, text2, grid;
    public final int[] ring;               // colores del arco (1 = sólido)
    public final int ringTrack, glow;      // glow 0 = sin brillo
    public final boolean ringInnerDisc, ringTicks, breathing;
    public final int series, seriesEnd, seriesFill;
    public final int ecoFill, ecoStroke, ecoText;
    public final int btnFill, btnStroke, btnText, btnRadius;
    public final int[] bar; public final int barTrack; public final boolean barSegmented;
    public final boolean upperLabels, monoNumbers, italicBig, lightBars;
    public final int bigShadow;            // halo del número grande (0 = sin)

    private ThemeSpec(Builder b) {
        id = b.id; name = b.name; bg = b.bg; deco = b.deco; decoColors = b.decoColors;
        cardFill = b.cardFill; cardFill2 = b.cardFill2; cardStroke = b.cardStroke; cardRadius = b.cardRadius; cardAccent = b.cardAccent;
        text = b.text; text2 = b.text2; grid = b.grid; ring = b.ring; ringTrack = b.ringTrack; glow = b.glow;
        ringInnerDisc = b.ringInnerDisc; ringTicks = b.ringTicks; breathing = b.breathing;
        series = b.series; seriesEnd = b.seriesEnd; seriesFill = b.seriesFill;
        ecoFill = b.ecoFill; ecoStroke = b.ecoStroke; ecoText = b.ecoText;
        btnFill = b.btnFill; btnStroke = b.btnStroke; btnText = b.btnText; btnRadius = b.btnRadius;
        bar = b.bar; barTrack = b.barTrack; barSegmented = b.barSegmented;
        upperLabels = b.upperLabels; monoNumbers = b.monoNumbers; italicBig = b.italicBig; lightBars = b.lightBars;
        bigShadow = b.bigShadow;
    }

    public Typeface numberFace() {
        if (monoNumbers) return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        return Typeface.create("sans-serif", italicBig ? Typeface.BOLD_ITALIC : Typeface.BOLD);
    }

    public String label(String s) { return upperLabels ? s.toUpperCase(java.util.Locale.ROOT) : s; }

    // ------------------------------------------------------------------ catálogo

    public static final ThemeSpec AURORA = new Builder("aurora", "Aurora Glass")
            .bg(0xFF1B1350, 0xFF2A1670, 0xFF4A1A7A).deco(Deco.AURORA, 0xFF5B3FD1, 0xFF9B3FC7, 0x997DE2D1, 0x99C9A7FF, 0x66F5DFA0)
            .card(0x1CFFFFFF, 0x10FFFFFF, 0x3DFFFFFF, 18, 0).text(0xEBFFFFFF, 0xA8FFFFFF, 0x1FFFFFFF)
            .ring(0x24FFFFFF, 0xFFBEA0FF, true, false, true, 0xFF9FF5D8, 0xFFC9A7FF, 0xFFF5DFA0)
            .series(0xFFD9C6FF, 0xFFFFF3C4, 0x40C9A7FF).eco(0x299FF5D8, 0x669FF5D8, 0xFFC9FFF0)
            .btn(0x1FFFFFFF, 0x40FFFFFF, 0xFFFFFFFF, 14).bar(0x26FFFFFF, false, 0xFFC9A7FF, 0xFF9FF5D8).build();

    public static final ThemeSpec NEON = new Builder("neon", "Neón Velocidad")
            .bg(0xFF05060D, 0xFF0B0820, 0xFF160A2B).deco(Deco.NEON, 0x1400F0FF)
            .card(0xD90A0E23, 0xD90A0E23, 0xFF20305A, 6, 0).text(0xFFE8F7FF, 0xFF7F93B5, 0xFF1B2140)
            .ring(0xFF1B2140, 0xFFFF2BD6, false, false, false, 0xFFFF2BD6)
            .series(0xFF00F0FF, 0xFFFF2BD6, 0x1F00F0FF).eco(0x00000000, 0xFF39FF88, 0xFF39FF88)
            .btn(0x00000000, 0xFF00F0FF, 0xFF00F0FF, 4).bar(0xFF1B2140, false, 0xFF00F0FF, 0xFFFF2BD6)
            .flags(true, false, true, false).bigShadow(0xFF00F0FF).build();

    public static final ThemeSpec COCKPIT = new Builder("cockpit", "Cockpit Carbono")
            .bg(0xFF151515, 0xFF151515).deco(Deco.CARBON, 0xFF1C1C1C)
            .card(0xFF232323, 0xFF1A1A1A, 0xFF333333, 8, 0xFFFF3B1F).text(0xFFF2F2F2, 0xFF9A9A9A, 0xFF2C2C2C)
            .ring(0xFF2A2A2A, 0, true, true, false, 0xFFFF3B1F)
            .series(0xFFFF3B1F, 0xFFFFFFFF, 0x1FFF3B1F).eco(0xFF1F2A1A, 0xFF3C5A2A, 0xFF9BE36A)
            .btn(0xFF222222, 0xFF3A3A3A, 0xFFEEEEEE, 6).bar(0xFF2C2C2C, true, 0xFFFF3B1F)
            .flags(true, true, false, false).build();

    public static final ThemeSpec PISTA = new Builder("pista", "Pista Minimal")
            .bg(0xFFF4F3EF, 0xFFF4F3EF).deco(Deco.NONE)
            .card(0xFFFFFFFF, 0xFFFFFFFF, 0xFFE4E2DC, 6, 0).text(0xFF111111, 0xFF777777, 0xFFE9E7E1)
            .ring(0xFFE2E0DA, 0, false, false, false, 0xFF111111)
            .series(0xFF111111, 0xFFFFD400, 0x00000000).eco(0xFFFFD400, 0xFFFFD400, 0xFF111111)
            .btn(0xFF111111, 0xFF111111, 0xFFFFFFFF, 6).bar(0xFFECEAE4, false, 0xFF111111)
            .flags(false, false, false, true).build();

    public static final ThemeSpec OCEANO = new Builder("oceano", "Océano Fluido")
            .bg(0xFF04364A, 0xFF06526E, 0xFF0A7D8C, 0xFF13A3A0).deco(Deco.WAVES, 0x407FF0E0, 0x26B8FFF3)
            .card(0x73032837, 0x5A032837, 0x38B8FFF3, 24, 0).text(0xFFF0FFFD, 0xFFA7DCD5, 0x2EFFFFFF)
            .ring(0x2EFFFFFF, 0, true, false, false, 0xFFB8FFF3)
            .series(0xFFE8FFFB, 0xFFFFE9A8, 0x2EB8FFF3).eco(0x33B8FFF3, 0x33B8FFF3, 0xFFE8FFFB)
            .btn(0x24FFFFFF, 0x24FFFFFF, 0xFFFFFFFF, 999).bar(0x26FFFFFF, false, 0xFFB8FFF3).build();

    /** Paleta fija para las imágenes de Android Auto (siempre oscura). */
    public static final ThemeSpec CAR = new Builder("car", "Android Auto")
            .bg(0xFF1A1A19, 0xFF1A1A19).deco(Deco.NONE)
            .card(0xFF1A1A19, 0xFF1A1A19, 0xFF2E2E2C, 0, 0).text(0xFFF0EFEC, 0xFFC3C2B7, 0xFF2E2E2C)
            .ring(0xFF2E2E2C, 0, false, false, false, 0xFF3987E5)
            .series(0xFF3987E5, 0xFF3987E5, 0x00000000).eco(0, 0, 0xFFF0EFEC)
            .btn(0, 0, 0xFFF0EFEC, 6).bar(0xFF2E2E2C, false, 0xFF3987E5).build();

    public static final ThemeSpec[] ALL = {NEON, AURORA, COCKPIT, PISTA, OCEANO};

    public static ThemeSpec current(Context c) {
        String id = Config.p(c).getString("theme", NEON.id);
        for (ThemeSpec t : ALL) if (t.id.equals(id)) return t;
        return NEON;
    }

    /** Iconos de la barra de estado/navegación claros u oscuros según el tema. */
    public void applyBars(Activity a) {
        a.getWindow().getDecorView();   // crea la ventana si aún no existe (si no, getInsetsController falla)
        WindowInsetsController wc = a.getWindow().getInsetsController();
        if (wc == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        wc.setSystemBarsAppearance(lightBars ? mask : 0, mask);
    }

    // ------------------------------------------------------------------ constructor

    private static final class Builder {
        String id, name; int[] bg; Deco deco = Deco.NONE; int[] decoColors = {};
        int cardFill, cardFill2, cardStroke, cardRadius, cardAccent, text, text2, grid;
        int[] ring; int ringTrack, glow; boolean ringInnerDisc, ringTicks, breathing;
        int series, seriesEnd, seriesFill, ecoFill, ecoStroke, ecoText, btnFill, btnStroke, btnText, btnRadius;
        int[] bar; int barTrack; boolean barSegmented, upperLabels, monoNumbers, italicBig, lightBars; int bigShadow;

        Builder(String id, String name) { this.id = id; this.name = name; }
        Builder bg(int... c) { bg = c; return this; }
        Builder deco(Deco d, int... c) { deco = d; decoColors = c; return this; }
        Builder card(int f, int f2, int s, int r, int acc) { cardFill = f; cardFill2 = f2; cardStroke = s; cardRadius = r; cardAccent = acc; return this; }
        Builder text(int t, int t2, int g) { text = t; text2 = t2; grid = g; return this; }
        Builder ring(int track, int glow, boolean disc, boolean ticks, boolean breathing, int... colors) {
            ringTrack = track; this.glow = glow; ringInnerDisc = disc; ringTicks = ticks; this.breathing = breathing; ring = colors; return this;
        }
        Builder series(int s, int end, int fill) { series = s; seriesEnd = end; seriesFill = fill; return this; }
        Builder eco(int f, int s, int t) { ecoFill = f; ecoStroke = s; ecoText = t; return this; }
        Builder btn(int f, int s, int t, int r) { btnFill = f; btnStroke = s; btnText = t; btnRadius = r; return this; }
        Builder bar(int track, boolean seg, int... c) { barTrack = track; barSegmented = seg; bar = c; return this; }
        Builder flags(boolean upper, boolean mono, boolean italic, boolean light) { upperLabels = upper; monoNumbers = mono; italicBig = italic; lightBars = light; return this; }
        Builder bigShadow(int c) { bigShadow = c; return this; }
        ThemeSpec build() { return new ThemeSpec(this); }
    }
}
