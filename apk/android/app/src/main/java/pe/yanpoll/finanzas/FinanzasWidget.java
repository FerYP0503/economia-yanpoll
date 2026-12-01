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

/** Widget de la pantalla de inicio: saldo, presupuesto del mes y registro rápido. */
public class FinanzasWidget extends AppWidgetProvider {
    static final String PREFS = "widget";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, build(ctx));
    }

    static PendingIntent open(Context ctx, String action, int code) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.setAction("pe.yanpoll.finanzas.ACTION_" + action);
        i.putExtra("finAction", action);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static RemoteViews build(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean priv = sp.getBoolean("priv", false);
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_da, priv ? "S/ •••••" : sp.getString("da", "Abre la app"));
        v.setTextViewText(R.id.w_left, priv ? "Presupuesto oculto" : sp.getString("left", ""));
        v.setProgressBar(R.id.w_bar, 100, sp.getInt("pct", 0), false);
        String g = sp.getString("gustos", "");
        String n = sp.getString("next", "");
        String extra = priv ? "" : (g + (n.isEmpty() ? "" : "  ·  Próximo: " + n));
        v.setTextViewText(R.id.w_extra, extra);
        v.setViewVisibility(R.id.w_extra, extra.isEmpty() ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "open", 40));
        v.setOnClickPendingIntent(R.id.w_add, open(ctx, "add", 41));
        v.setOnClickPendingIntent(R.id.w_voice, open(ctx, "voice", 42));
        v.setOnClickPendingIntent(R.id.w_scan, open(ctx, "scan", 43));
        return v;
    }

    static void refresh(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, FinanzasWidget.class));
        for (int id : ids) mgr.updateAppWidget(id, build(ctx));
    }
}
