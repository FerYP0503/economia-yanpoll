package pe.yanpoll.finanzas;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/** Sube el último respaldo a Drive en segundo plano, solo cuando hay internet, aunque la app esté cerrada. */
public class DriveWorker extends Worker {
    static final String NAME = "drive-backup";

    public DriveWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    static File cache(Context ctx) { return new File(ctx.getFilesDir(), "respaldo-pendiente.json"); }

    static void schedule(Context ctx, int hours) {
        WorkManager wm = WorkManager.getInstance(ctx);
        if (hours <= 0) { wm.cancelUniqueWork(NAME); return; }
        Constraints c = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        PeriodicWorkRequest r = new PeriodicWorkRequest.Builder(DriveWorker.class, hours, TimeUnit.HOURS).setConstraints(c).build();
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, r);
    }

    /** Sube si hay algo nuevo. Devuelve null si salió bien, o el mensaje de error. */
    static String upload(Context ctx, boolean force) {
        SharedPreferences sp = ctx.getSharedPreferences("drive", Context.MODE_PRIVATE);
        String u = sp.getString("uri", null);
        File f = cache(ctx);
        if (u == null) return "Sin vincular";
        if (!f.exists()) return null;
        if (!force && f.lastModified() <= sp.getLong("lastOk", 0)) return null;
        try (FileInputStream in = new FileInputStream(f); OutputStream os = ctx.getContentResolver().openOutputStream(Uri.parse(u), "wt")) {
            if (os == null) throw new Exception("No se pudo abrir el archivo en Drive");
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            sp.edit().putLong("lastOk", System.currentTimeMillis()).putString("err", "").apply();
            return null;
        } catch (SecurityException e) {
            sp.edit().putString("err", "Se perdió el permiso: vuelve a vincular").apply();
            return "Se perdió el permiso: vuelve a vincular";
        } catch (Exception e) {
            String m = e.getMessage() == null ? "Error al subir" : e.getMessage();
            sp.edit().putString("err", m).apply();
            return m;
        }
    }

    @NonNull
    @Override
    public Result doWork() {
        String err = upload(getApplicationContext(), false);
        if (err == null) return Result.success();
        if (err.contains("vincular")) return Result.failure();
        return Result.retry();
    }
}
