package es.rbalaguer.dataplug;

import android.content.Context;

/**
 * Modo demostración: simula un viaje (arrancadas, paradas, motor calentándose…) con datos
 * que solo viven en memoria. No necesita DataPlug ni permisos, no se guarda en el histórico
 * y no se envía a MQTT. Sirve para probar la app y para la revisión de Google Play.
 */
final class Demo {
    private static Thread thread;

    private Demo() { }

    static boolean running() { return Store.isDemo(); }

    static synchronized void start(Context ctx) {
        Context c = ctx.getApplicationContext();
        if (thread != null && thread.isAlive()) return;
        CarService s = CarService.instance;
        if (s != null) CarService.start(c, CarService.ACTION_STOP);   // suelta el DataPlug real
        Store.get(c).setDemo(true);
        CarService.log(c, "Modo demostración iniciado.");
        thread = new Thread(() -> loop(c), "demo");
        thread.setDaemon(true);
        thread.start();
    }

    static synchronized void stop(Context ctx) {
        if (!Store.isDemo()) return;
        Thread t = thread;
        thread = null;
        if (t != null) t.interrupt();
        Store.get(ctx).setDemo(false);
        CarService.log(ctx, "Modo demostración terminado.");
    }

    static String status() { return "● Modo demostración (datos simulados)"; }

    private static void loop(Context c) {
        Store st = Store.get(c);
        long start = System.currentTimeMillis();
        double odo = 45210, fuel = 44.0, coolant = 38, oil = 30, cat = 120, lastSpeed = 0;
        while (Store.isDemo() && thread == Thread.currentThread()) {
            long now = System.currentTimeMillis();
            double t = (now - start) / 1000.0;
            double phase = t % 90;   // ciclo de 90 s: 12 s parado y el resto circulando
            double target = phase < 12 ? 0 : Math.max(0, 62 + 22 * Math.sin(t / 17) + 9 * Math.sin(t / 5.3));
            double speed = lastSpeed + (target - lastSpeed) * 0.25;
            if (speed < 0.5) speed = 0;
            double accel = speed - lastSpeed;
            lastSpeed = speed;
            double throttle = speed < 1 ? 0 : Math.max(4, Math.min(85, 18 + accel * 9 + speed * 0.12));
            double rpm = speed < 1 ? 780 + 20 * Math.sin(t) : Math.min(5200, 1100 + speed * 24 + accel * 90 + 60 * Math.sin(t * 1.7));
            double maf = rpm / 1000.0 * 2.2 + throttle * 0.22;
            coolant = Math.min(91, coolant + 0.35);
            oil = Math.min(98, oil + 0.22);
            cat = Math.max(120, Math.min(480, cat + (speed > 1 ? 4.5 : -1.5)));
            odo += speed / 3600.0;
            fuel = Math.max(5, fuel - maf / 14.7 / 745);
            st.put(0x00020000, (float) speed, now);
            st.put(0x00040000, (float) rpm, now);
            st.put(0x00040026, (float) (throttle * 0.9 + 12), now);
            st.put(0x00040027, (float) throttle, now);
            st.put(0x0004000e, (float) maf, now);
            st.put(0x00040001, (float) Math.round(coolant), now);
            st.put(0x00020030, (float) Math.round(oil), now);
            st.put(0x00040029, (float) cat, now);
            st.put(0x0004000d, 24f, now);
            st.put(0x0004000c, (float) (35 + throttle * 1.1), now);
            st.put(0x00040016, (float) (100 + throttle * 0.6), now);
            st.put(0x00050001, (float) (speed > 1 ? 14.1 + 0.05 * Math.sin(t / 3) : 13.9), now);
            st.put(0x00020002, (float) (Math.round(fuel * 10) / 10.0), now);
            st.put(0x00020001, (float) (fuel / 60.0 * 100), now);
            st.put(0x00020005, (float) Math.round(fuel / 7.6 * 100), now);
            st.put(0x0002001a, 7.6f, now);
            st.put(0x00020004, (float) Math.floor(odo), now);
            st.put(0x00070009, 120f, now);
            st.put(0x00070012, 6400f, now);
            Consumption.compute(c, st, now);
            try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
        }
    }
}
