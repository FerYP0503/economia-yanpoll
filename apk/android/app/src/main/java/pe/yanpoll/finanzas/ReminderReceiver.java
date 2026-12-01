package pe.yanpoll.finanzas;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Recordatorios de pagos fijos: suenan aunque la app esté cerrada y se reprograman al reiniciar el celular. */
public class ReminderReceiver extends BroadcastReceiver {
    static final String PREFS = "reminders";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) || "android.intent.action.MY_PACKAGE_REPLACED".equals(intent.getAction())) {
            try { schedule(ctx, new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", "[]"))); } catch (Exception ignored) { }
            return;
        }
        Alerts.notify(ctx, intent.getStringExtra("title"), intent.getStringExtra("body"));
    }

    static PendingIntent pi(Context ctx, String id, String title, String body) {
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.setAction("pe.yanpoll.finanzas.REMINDER." + id);
        if (title != null) { i.putExtra("title", title); i.putExtra("body", body); }
        return PendingIntent.getBroadcast(ctx, id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void schedule(Context ctx, JSONArray items) throws Exception {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = new JSONArray(sp.getString("items", "[]"));
        for (int k = 0; k < old.length(); k++) am.cancel(pi(ctx, old.getJSONObject(k).getString("id"), null, null));
        long now = System.currentTimeMillis();
        JSONArray keep = new JSONArray();
        for (int k = 0; k < items.length(); k++) {
            JSONObject o = items.getJSONObject(k);
            long at = o.getLong("at");
            if (at <= now) continue;
            PendingIntent p = pi(ctx, o.getString("id"), o.optString("title"), o.optString("body"));
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            else am.set(AlarmManager.RTC_WAKEUP, at, p);
            keep.put(o);
        }
        sp.edit().putString("items", keep.toString()).apply();
    }
}
