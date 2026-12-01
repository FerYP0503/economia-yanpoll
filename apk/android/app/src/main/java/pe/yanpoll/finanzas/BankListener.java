package pe.yanpoll.finanzas;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Guarda las notificaciones que parecen pagos o abonos (Yape, bancos, SMS). Nada sale del teléfono. */
public class BankListener extends NotificationListenerService {
    static final String PREFS = "bank_notifs";
    static final Pattern MONEY = Pattern.compile("(S/\\.?|PEN|US\\$|USD)\\s?\\d", Pattern.CASE_INSENSITIVE);
    static final Pattern WORDS = Pattern.compile("yape|plin|pag|compra|consumo|transf|abono|recib|envi|dep[oó]sito|retiro|cargo|cobro|monto|operaci", Pattern.CASE_INSENSITIVE);

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null) return;
            Bundle ex = n.extras;
            CharSequence t = ex.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence txt = big != null ? big : ex.getCharSequence(Notification.EXTRA_TEXT);
            String title = t == null ? "" : t.toString();
            String text = txt == null ? "" : txt.toString();
            String all = title + " " + text;
            if (!MONEY.matcher(all).find() || !WORDS.matcher(all).find()) return;
            save(this, sbn.getPackageName(), title, text, sbn.getPostTime());
            Alerts.onPayment(this, all);
        } catch (Exception ignored) { }
    }

    static synchronized void save(Context ctx, String app, String title, String text, long time) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray arr = new JSONArray(sp.getString("items", "[]"));
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            if (o.optString("text").equals(text) && o.optString("title").equals(title)) return; // repetida
        }
        JSONObject o = new JSONObject();
        o.put("app", app); o.put("title", title); o.put("text", text); o.put("time", time);
        arr.put(o);
        while (arr.length() > 300) arr.remove(0);
        sp.edit().putString("items", arr.toString()).apply();
    }
}
