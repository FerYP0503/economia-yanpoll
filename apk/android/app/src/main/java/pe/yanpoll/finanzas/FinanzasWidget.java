package pe.yanpoll.finanzas;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget grande: dato principal, barra del presupuesto, filas elegidas en la app y botones rápidos. */
public class FinanzasWidget extends AppWidgetProvider {
    static final String PREFS = "widget";
    static final String TOGGLE = "pe.yanpoll.finanzas.WIDGET_TOGGLE_PRIV";
    static final int[][] ROWS = {
        {R.id.w_r0, R.id.w_r0l, R.id.w_r0v}, {R.id.w_r1, R.id.w_r1l, R.id.w_r1v}, {R.id.w_r2, R.id.w_r2l, R.id.w_r2v},
        {R.id.w_r3, R.id.w_r3l, R.id.w_r3v}, {R.id.w_r4, R.id.w_r4l, R.id.w_r4v}};
    static final int[] COLORS = {0xFFFFFFFF, 0xFFFFE08A, 0xFFFFB4A8};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) { refresh(ctx); }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (TOGGLE.equals(intent.getAction())) {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putBoolean("hide", !sp.getBoolean("hide", false)).apply();
            refresh(ctx);
            return;
        }
        super.onReceive(ctx, intent);
    }

    static PendingIntent open(Context ctx, String action, int code) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setAction("pe.yanpoll.finanzas.ACTION_" + action);
        i.putExtra("finAction", action);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent toggle(Context ctx) {
        Intent i = new Intent(ctx, FinanzasWidget.class);
        i.setAction(TOGGLE);
        return PendingIntent.getBroadcast(ctx, 49, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static String mask(String s, boolean hide) {
        if (!hide || s == null) return s;
        return s.replaceAll("(S/|US\\$)\\s?[−-]?[\\d.,]+", "$1 •••");
    }

    static RemoteViews build(Context ctx, boolean small) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean hide = sp.getBoolean("hide", false);
        RemoteViews v = new RemoteViews(ctx.getPackageName(), small ? R.layout.widget_small : R.layout.widget);
        v.setTextViewText(R.id.w_mainl, sp.getString("mainL", "LÍQUIDO"));
        v.setTextViewText(R.id.w_mainv, mask(sp.getString("mainV", "Abre la app"), hide));
        v.setTextViewText(R.id.w_eye, hide ? "🙈" : "👁");
        v.setOnClickPendingIntent(R.id.w_eye, toggle(ctx));
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "open", 40));
        JSONArray rows;
        try { rows = new JSONArray(sp.getString("rows", "[]")); } catch (Exception e) { rows = new JSONArray(); }
        int max = small ? 1 : ROWS.length;
        for (int k = 0; k < max; k++) {
            JSONObject r = rows.optJSONObject(k);
            if (r == null) { v.setViewVisibility(ROWS[k][0], View.GONE); continue; }
            v.setViewVisibility(ROWS[k][0], View.VISIBLE);
            v.setTextViewText(ROWS[k][1], r.optString("l"));
            v.setTextViewText(ROWS[k][2], mask(r.optString("v"), hide));
            v.setTextColor(ROWS[k][2], COLORS[Math.max(0, Math.min(2, r.optInt("c", 0)))]);
        }
        if (!small) {
            boolean bar = sp.getBoolean("bar", false);
            int level = sp.getInt("level", 0), pct = sp.getInt("pct", 0);
            int[] bars = {R.id.w_bar_green, R.id.w_bar_amber, R.id.w_bar_red};
            for (int k = 0; k < 3; k++) {
                v.setViewVisibility(bars[k], bar && k == level ? View.VISIBLE : View.GONE);
                v.setProgressBar(bars[k], 100, pct, false);
            }
            v.setViewVisibility(R.id.w_btns, sp.getBoolean("buttons", true) ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.w_add, open(ctx, "add", 41));
            v.setOnClickPendingIntent(R.id.w_inc, open(ctx, "income", 44));
            v.setOnClickPendingIntent(R.id.w_voice, open(ctx, "voice", 42));
        }
        return v;
    }

    static void refresh(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        for (int id : mgr.getAppWidgetIds(new ComponentName(ctx, FinanzasWidget.class))) mgr.updateAppWidget(id, build(ctx, false));
        for (int id : mgr.getAppWidgetIds(new ComponentName(ctx, FinanzasWidgetSmall.class))) mgr.updateAppWidget(id, build(ctx, true));
    }
}
