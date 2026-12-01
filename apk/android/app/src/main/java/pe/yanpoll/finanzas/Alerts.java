package pe.yanpoll.finanzas;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Notificaciones del teléfono cuando te sales del presupuesto, incluso con la app cerrada. */
public class Alerts {
    static final String CH = "presupuesto";
    static final Pattern AMT = Pattern.compile("(?:S/\\.?|PEN)\\s?(\\d{1,3}(?:[.,]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)", Pattern.CASE_INSENSITIVE);
    static final Pattern INCOME = Pattern.compile("recibiste|te yape|te envi|te transf|te deposit|abono|dep[oó]sito|reembolso|devoluci", Pattern.CASE_INSENSITIVE);
    static final Pattern NOPLAN = Pattern.compile("pr[eé]stamo|inversi", Pattern.CASE_INSENSITIVE);

    static void notify(Context ctx, String title, String body) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                NotificationChannel c = new NotificationChannel(CH, "Alertas de presupuesto", NotificationManager.IMPORTANCE_HIGH);
                c.setDescription("Avisos cuando te acercas o pasas tu presupuesto del mes");
                nm.createNotificationChannel(c);
            }
            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CH)
                .setSmallIcon(R.drawable.ic_stat_alert)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true);
            NotificationManagerCompat.from(ctx).notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (SecurityException ignored) { }
    }

    static String month() { return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date()); }

    /** Llamado por BankListener con cada pago detectado. */
    static void onPayment(Context ctx, String all) {
        if (INCOME.matcher(all).find() || NOPLAN.matcher(all).find()) return;
        Matcher m = AMT.matcher(all);
        if (!m.find()) return;
        String n = m.group(1);
        if (n.matches(".*[.,]\\d{1,2}$")) {
            int i = Math.max(n.lastIndexOf('.'), n.lastIndexOf(','));
            n = n.substring(0, i).replaceAll("[.,]", "") + "." + n.substring(i + 1);
        } else n = n.replaceAll("[.,]", "");
        double amt;
        try { amt = Double.parseDouble(n); } catch (Exception e) { return; }
        SharedPreferences sp = ctx.getSharedPreferences("budget", Context.MODE_PRIVATE);
        if (!month().equals(sp.getString("month", ""))) return; // la app aún no sincronizó este mes
        double budget = sp.getFloat("budget", 0), spent = sp.getFloat("spent", 0) + amt;
        float thr = sp.getFloat("threshold", 85) / 100f;
        sp.edit().putFloat("spent", (float) spent).apply();
        if (budget <= 0) return;
        double p = spent / budget;
        Calendar c = Calendar.getInstance();
        int day = c.get(Calendar.DAY_OF_MONTH), dim = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        double pace = spent / ((double) day / dim);
        String level = p >= 1 ? "100" : p >= thr ? "thr" : (day >= 5 && pace > budget * 1.15) ? "pace" : null;
        if (level == null) return;
        String done = sp.getString("notified", "");
        if (done.contains("|" + level + "|")) return;
        sp.edit().putString("notified", done + "|" + level + "|").apply();
        String body;
        String title;
        if (level.equals("100")) { title = "⚠ Te pasaste del presupuesto del mes"; body = String.format(Locale.US, "Gasto aprox.: S/ %.0f de S/ %.0f. Este último: S/ %.2f.", spent, budget, amt); }
        else if (level.equals("thr")) { title = String.format(Locale.US, "⚠ Usaste %d%% de tu presupuesto", Math.round(p * 100)); body = String.format(Locale.US, "Te quedan S/ %.0f para %d días (S/ %.0f por día).", budget - spent, dim - day + 1, (budget - spent) / (dim - day + 1)); }
        else { title = "⚠ Estás gastando muy rápido"; body = String.format(Locale.US, "A este ritmo terminarías el mes en S/ %.0f (presupuesto S/ %.0f).", pace, budget); }
        notify(ctx, title, body);
    }
}
