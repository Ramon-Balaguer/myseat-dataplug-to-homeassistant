package es.rbalaguer.dataplug;

import android.app.Application;
import android.util.Log;

/** Guarda en el registro de la app cualquier cierre inesperado antes de dejar que Android lo gestione. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                CarService.log(this, "CIERRE INESPERADO en " + t.getName() + ": " + Log.getStackTraceString(e));
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Para Android Auto: registra el error y devuelve un texto corto para mostrarlo en el coche. */
    static String report(android.content.Context c, String where, Throwable e) {
        CarService.log(c, "Error en Android Auto (" + where + "): " + Log.getStackTraceString(e));
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }
}
