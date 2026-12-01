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
import com.getcapacitor.annotation.ActivityCallback;
import androidx.activity.result.ActivityResult;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.OutputStream;
import java.util.ArrayList;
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

    private boolean notifOn() {
        return androidx.core.app.NotificationManagerCompat.from(getContext()).areNotificationsEnabled();
    }

    private boolean listenerOn() {
        String flat = Settings.Secure.getString(getContext().getContentResolver(), "enabled_notification_listeners");
        ComponentName cn = new ComponentName(getContext(), BankListener.class);
        return flat != null && flat.contains(cn.flattenToString());
    }

    private void start(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(i);
    }

    private void openAppNotifSettings() {
        try {
            Intent i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS");
            i.putExtra("android.provider.extra.APP_PACKAGE", getContext().getPackageName());
            i.putExtra("app_package", getContext().getPackageName());
            i.putExtra("app_uid", getContext().getApplicationInfo().uid);
            start(i);
        } catch (Exception e) { openDetails(); }
    }

    private void openDetails() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getContext().getPackageName()));
        start(i);
    }

    @PluginMethod
    public void requestNotif(PluginCall call) {
        JSObject ret = new JSObject();
        if (notifOn()) { ret.put("granted", true); call.resolve(ret); return; }
        SharedPreferences sp = getContext().getSharedPreferences("perm", Context.MODE_PRIVATE);
        boolean asked = sp.getBoolean("asked", false);
        if (android.os.Build.VERSION.SDK_INT >= 33 && getActivity() != null && !asked) {
            sp.edit().putBoolean("asked", true).apply();
            androidx.core.app.ActivityCompat.requestPermissions(getActivity(), new String[]{"android.permission.POST_NOTIFICATIONS"}, 7101);
            ret.put("granted", false); ret.put("prompted", true);
        } else {
            openAppNotifSettings();
            ret.put("granted", false); ret.put("settings", true);
        }
        call.resolve(ret);
    }

    @PluginMethod
    public void status(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("listener", listenerOn());
        ret.put("notif", notifOn());
        ret.put("sdk", android.os.Build.VERSION.SDK_INT);
        call.resolve(ret);
    }

    @PluginMethod
    public void openAppDetails(PluginCall call) {
        try { openDetails(); call.resolve(); } catch (Exception e) { call.reject(e.getMessage()); }
    }

    @PluginMethod
    public void isEnabled(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("enabled", listenerOn());
        call.resolve(ret);
    }

    @PluginMethod
    public void openSettings(PluginCall call) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    Intent d = new Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS");
                    d.putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", new ComponentName(getContext(), BankListener.class).flattenToString());
                    start(d);
                    call.resolve();
                    return;
                } catch (Exception ignored) { }
            }
            try { start(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e2) { openDetails(); }
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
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
            String b64 = call.getString("base64", null);
            byte[] bytes = b64 != null ? android.util.Base64.decode(b64, android.util.Base64.DEFAULT) : text.getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream os = new FileOutputStream(f)) { os.write(bytes); }
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, name);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, mime.equals("application/pdf") ? "Guardar o enviar reporte" : "Guardar respaldo");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().startActivity(chooser);
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    /* ---------- respaldo automático en Descargas/FinanzasYanPoll ---------- */
    @PluginMethod
    public void autoBackup(PluginCall call) {
        String name = call.getString("name", "finanzas-respaldo.json");
        String text = call.getString("text", "");
        try {
            byte[] data = text.getBytes(StandardCharsets.UTF_8);
            String path;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = getContext().getContentResolver();
                Uri coll = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                String rel = Environment.DIRECTORY_DOWNLOADS + "/FinanzasYanPoll/";
                Uri target = null;
                try (Cursor c = cr.query(coll, new String[]{MediaStore.MediaColumns._ID}, MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?", new String[]{rel, name}, null)) {
                    if (c != null && c.moveToFirst()) target = android.content.ContentUris.withAppendedId(coll, c.getLong(0));
                }
                if (target == null) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
                    target = cr.insert(coll, v);
                }
                try (OutputStream os = cr.openOutputStream(target, "wt")) { os.write(data); }
                path = rel + name;
            } else {
                File dir = new File(getContext().getExternalFilesDir(null), "respaldos");
                dir.mkdirs();
                File f = new File(dir, name);
                try (FileOutputStream os = new FileOutputStream(f)) { os.write(data); }
                path = f.getAbsolutePath();
            }
            JSObject ret = new JSObject();
            ret.put("path", path);
            call.resolve(ret);
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    /* ---------- widget ---------- */
    @PluginMethod
    public void setWidget(PluginCall call) {
        getContext().getSharedPreferences(FinanzasWidget.PREFS, Context.MODE_PRIVATE).edit()
            .putString("mainL", call.getString("mainL", "LÍQUIDO"))
            .putString("mainV", call.getString("mainV", ""))
            .putString("rows", call.getString("rows", "[]"))
            .putBoolean("bar", Boolean.TRUE.equals(call.getBoolean("bar", false)))
            .putInt("pct", call.getInt("pct", 0))
            .putInt("level", call.getInt("level", 0))
            .putBoolean("buttons", !Boolean.FALSE.equals(call.getBoolean("buttons", true)))
            .apply();
        try { FinanzasWidget.refresh(getContext()); } catch (Exception ignored) { }
        call.resolve();
    }

    @PluginMethod
    public void getLaunchAction(PluginCall call) {
        SharedPreferences sp = getContext().getSharedPreferences("launch", Context.MODE_PRIVATE);
        String a = sp.getString("action", null);
        sp.edit().remove("action").apply();
        JSObject ret = new JSObject();
        ret.put("action", a);
        call.resolve(ret);
    }

    /* ---------- recordatorios ---------- */
    @PluginMethod
    public void scheduleReminders(PluginCall call) {
        try {
            JSArray items = call.getArray("items", new JSArray());
            ReminderReceiver.schedule(getContext(), items);
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    /* ---------- huella ---------- */
    @PluginMethod
    public void authenticate(PluginCall call) {
        final FragmentActivity act = getActivity();
        if (act == null) { call.reject("Sin pantalla"); return; }
        final int auth = Build.VERSION.SDK_INT >= 30
            ? BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL
            : BiometricManager.Authenticators.BIOMETRIC_WEAK;
        int can = BiometricManager.from(getContext()).canAuthenticate(auth);
        if (can != BiometricManager.BIOMETRIC_SUCCESS) { call.reject("No hay huella ni PIN configurado (none_enrolled)"); return; }
        act.runOnUiThread(() -> {
            try {
                BiometricPrompt bp = new BiometricPrompt(act, ContextCompat.getMainExecutor(getContext()), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { call.resolve(); }
                    @Override public void onAuthenticationError(int code, CharSequence msg) { call.reject(String.valueOf(msg)); }
                });
                BiometricPrompt.PromptInfo.Builder b = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(call.getString("title", "Desbloquear"))
                    .setSubtitle("Finanzas Yan Poll")
                    .setAllowedAuthenticators(auth);
                if (Build.VERSION.SDK_INT < 30) b.setNegativeButtonText("Cancelar");
                bp.authenticate(b.build());
            } catch (Exception e) { call.reject(e.getMessage()); }
        });
    }

    /* ---------- voz ---------- */
    @PluginMethod
    public void listen(PluginCall call) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PE");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, call.getString("prompt", "Di tu gasto"));
        try { startActivityForResult(call, i, "onListen"); }
        catch (Exception e) { call.reject("Tu celular no tiene dictado por voz instalado"); }
    }

    @ActivityCallback
    private void onListen(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) { call.reject("cancelado"); return; }
        ArrayList<String> r = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        JSObject ret = new JSObject();
        ret.put("text", r != null && !r.isEmpty() ? r.get(0) : "");
        call.resolve(ret);
    }

    /* ---------- foto del voucher + lectura de texto sin internet ---------- */
    private Uri photoUri;

    @PluginMethod
    public void scanImage(PluginCall call) {
        try {
            Intent i;
            if ("camera".equals(call.getString("source", "camera"))) {
                File dir = new File(getContext().getCacheDir(), "scan");
                dir.mkdirs();
                File f = new File(dir, "voucher.jpg");
                photoUri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
                i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                i.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                photoUri = null;
                i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
            }
            startActivityForResult(call, i, "onScan");
        } catch (Exception e) { call.reject("No pude abrir la cámara: " + e.getMessage()); }
    }

    @ActivityCallback
    private void onScan(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK) { call.reject("cancelado"); return; }
        Uri uri = photoUri != null ? photoUri : (result.getData() != null ? result.getData().getData() : null);
        if (uri == null) { call.reject("cancelado"); return; }
        try {
            InputImage img = InputImage.fromFilePath(getContext(), uri);
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(img)
                .addOnSuccessListener(t -> {
                    StringBuilder sb = new StringBuilder();
                    for (Text.TextBlock b : t.getTextBlocks()) for (Text.Line l : b.getLines()) sb.append(l.getText()).append('\n');
                    JSObject ret = new JSObject();
                    ret.put("text", sb.toString());
                    call.resolve(ret);
                })
                .addOnFailureListener(e -> call.reject(e.getMessage()));
        } catch (Exception e) { call.reject(e.getMessage()); }
    }
}
