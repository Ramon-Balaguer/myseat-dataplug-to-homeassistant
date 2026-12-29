package es.rbalaguer.dataplug;

import android.content.Context;

/** Consumo instantáneo calculado a partir del caudal de aire y la velocidad. */
final class Consumption {
    private Consumption() { }

    /** Guarda L/h y L/100 km en el almacén. Devuelve {L/h, L/100 km o NaN}, o null si falta el caudal. */
    static float[] compute(Context c, Store st, long now) {
        Float maf = st.values().get(Signals.URL_MAF);
        if (maf == null) return null;
        boolean diesel = "diesel".equals(Config.fuel(c));
        // relación aire/combustible y densidad (g/L); en diésel es solo orientativo
        double afr = diesel ? 22.0 : 14.7, density = diesel ? 832 : 745;
        float lh = (float) (maf * 3600.0 / (afr * density));
        st.put(Signals.CALC_LH, lh, now);
        Float speed = st.values().get(Signals.URL_SPEED);
        float l100 = Float.NaN;
        if (speed != null) {
            // parado (≤ 3 km/h): el consumo por 100 km no tiene sentido y se publica 0
            l100 = speed > 3 ? Math.min(99.9f, lh / speed * 100f) : 0f;
            st.put(Signals.CALC_L100, l100, now);
        }
        return new float[]{lh, l100};
    }
}
