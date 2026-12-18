package es.rbalaguer.dataplug;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Envía a MQTT lo que quedó pendiente en cuanto haya red. */
public class FlushJob extends JobService {
    static final long RETRY_MS = 10 * 60_000L;

    /**
     * Programa el reenvío. Con «delayed», el primer intento espera 10 min (acabamos de
     * fallar); los siguientes, 10 min más cada vez (10, 20, 30…, máx. 5 h).
     */
    static void schedule(Context c, boolean delayed) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo.Builder b = new JobInfo.Builder(1, new ComponentName(c, FlushJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(RETRY_MS, JobInfo.BACKOFF_POLICY_LINEAR)
                .setPersisted(true);
        if (delayed) b.setMinimumLatency(RETRY_MS);
        js.schedule(b.build());
        Config.p(c).edit().putLong("mqtt_retry_at", System.currentTimeMillis() + (delayed ? RETRY_MS : 0)).apply();
        CarService.log(c, "Reenvío MQTT programado" + (delayed ? " dentro de 10 min" : "") + ".");
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(1);
        Config.p(c).edit().remove("mqtt_retry_at").apply();
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            boolean ok = !Store.get(this).dirty() || Sync.flushOnce(this);
            if (ok) Config.p(this).edit().remove("mqtt_retry_at").apply();
            else Config.p(this).edit().putLong("mqtt_retry_at", System.currentTimeMillis() + RETRY_MS).apply();
            jobFinished(params, !ok);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return true; }
}
