package pe.yanpoll.finanzas;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;

@CapacitorPlugin(name = "BankNotif")
public class BankNotifPlugin extends Plugin {

    @PluginMethod
    public void getPending(PluginCall call) {
        try {
            SharedPreferences sp = getContext().getSharedPreferences(BankListener.PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString("items", "[]"));
            sp.edit().putString("items", "[]").apply();
            JSObject ret = new JSObject();
            ret.put("items", JSArray.from(toList(arr)));
            call.resolve(ret);
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    private java.util.List<Object> toList(JSONArray a) throws Exception {
        java.util.List<Object> l = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(JSObject.fromJSONObject(a.getJSONObject(i)));
        return l;
    }

    @PluginMethod
    public void notify(PluginCall call) {
        Alerts.notify(getContext(), call.getString("title", "Finanzas"), call.getString("body", ""));
        call.resolve();
    }

    @PluginMethod
    public void setBudget(PluginCall call) {
        SharedPreferences sp = getContext().getSharedPreferences("budget", Context.MODE_PRIVATE);
        String month = call.getString("month", "");
        SharedPreferences.Editor e = sp.edit();
        if (!month.equals(sp.getString("month", ""))) e.putString("notified", "");
        e.putString("month", month)
         .putFloat("budget", call.getFloat("budget", 0f))
         .putFloat("spent", call.getFloat("spent", 0f))
         .putFloat("threshold", call.getFloat("threshold", 85f)).apply();
        call.resolve();
    }

    @PluginMethod
    public void requestNotif(PluginCall call) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && getActivity() != null) {
            androidx.core.app.ActivityCompat.requestPermissions(getActivity(), new String[]{"android.permission.POST_NOTIFICATIONS"}, 7101);
        }
        call.resolve();
    }

    @PluginMethod
    public void isEnabled(PluginCall call) {
        String flat = Settings.Secure.getString(getContext().getContentResolver(), "enabled_notification_listeners");
        ComponentName cn = new ComponentName(getContext(), BankListener.class);
        JSObject ret = new JSObject();
        ret.put("enabled", flat != null && flat.contains(cn.flattenToString()));
        call.resolve(ret);
    }

    @PluginMethod
    public void openSettings(PluginCall call) {
        Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
        call.resolve();
    }

    @PluginMethod
    public void shareFile(PluginCall call) {
        try {
            String name = call.getString("name", "respaldo.json");
            String text = call.getString("text", "");
            String mime = call.getString("mime", "application/json");
            File dir = new File(getContext().getCacheDir(), "export");
            dir.mkdirs();
            File f = new File(dir, name);
            try (FileOutputStream os = new FileOutputStream(f)) { os.write(text.getBytes(StandardCharsets.UTF_8)); }
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, name);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, "Guardar respaldo");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().startActivity(chooser);
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
    }
}
