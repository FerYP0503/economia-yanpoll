package pe.yanpoll.finanzas;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/** Widget chico: dato principal y el segundo dato elegido (por defecto, líquido y disponible hoy). */
public class FinanzasWidgetSmall extends AppWidgetProvider {
    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) { FinanzasWidget.refresh(ctx); }
}
