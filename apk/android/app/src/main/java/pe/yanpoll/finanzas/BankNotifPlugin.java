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
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import com.getcapacitor.PermissionState;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import com.getcapacitor.annotation.ActivityCallback;
import androidx.activity.result.ActivityResult;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.os.Build;
import android.os.Bundle;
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

@CapacitorPlugin(name = "BankNotif", permissions = { @Permission(alias = "mic", strings = { android.Manifest.permission.RECORD_AUDIO }) })
public class BankNotifPlugin extends Plugin {

    @Override
    protected Bundle saveInstanceState() { return null; }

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
    // 1) ventana de dictado de Google; 2) si no existe o falla, reconocedor dentro de la app (pide micrófono).
    private Intent speechIntent(String prompt) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PE");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-PE");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        if (prompt != null) i.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt);
        return i;
    }

    private long listenAt = 0;

    @PluginMethod
    public void listen(PluginCall call) {
        Intent i = speechIntent(call.getString("prompt", "Di tu movimiento"));
        boolean hasUi = i.resolveActivity(getContext().getPackageManager()) != null;
        if (hasUi) {
            try { listenAt = System.currentTimeMillis(); startActivityForResult(call, i, "onListen"); return; } catch (Exception ignored) { }
        }
        listenInApp(call);
    }

    @ActivityCallback
    private void onListen(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
            ArrayList<String> r = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) { resolveTexts(call, r); return; }
        }
        boolean quick = System.currentTimeMillis() - listenAt < 1500; // se cerró solo: el dictado de Google no funciona aquí
        if (result.getResultCode() == Activity.RESULT_CANCELED && result.getData() == null && !quick) { call.reject("cancelado"); return; }
        listenInApp(call);
    }

    private void resolveTexts(PluginCall call, java.util.List<String> r) {
        JSObject ret = new JSObject();
        ret.put("text", r.get(0));
        ret.put("texts", new JSArray(r));
        call.resolve(ret);
    }

    private void listenInApp(PluginCall call) {
        if (!SpeechRecognizer.isRecognitionAvailable(getContext())) {
            call.reject("Tu celular no tiene reconocimiento de voz. Instala o actualiza la app de Google y en Ajustes → Google → Voz descarga Español.");
            return;
        }
        if (getPermissionState("mic") != PermissionState.GRANTED) { requestPermissionForAlias("mic", call, "micGranted"); return; }
        startRecognizer(call);
    }

    @PermissionCallback
    private void micGranted(PluginCall call) {
        if (getPermissionState("mic") == PermissionState.GRANTED) startRecognizer(call);
        else call.reject("Necesito permiso de micrófono para escucharte");
    }

    private void startRecognizer(final PluginCall call) {
        final Activity act = getActivity();
        if (act == null) { call.reject("Sin pantalla"); return; }
        act.runOnUiThread(() -> {
            try {
                final SpeechRecognizer sr = SpeechRecognizer.createSpeechRecognizer(act);
                final boolean[] done = {false};
                sr.setRecognitionListener(new RecognitionListener() {
                    @Override public void onResults(Bundle b) {
                        if (done[0]) return; done[0] = true;
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        sr.destroy();
                        if (r == null || r.isEmpty()) call.reject("No te escuché"); else resolveTexts(call, r);
                    }
                    @Override public void onError(int e) {
                        if (done[0]) return; done[0] = true;
                        sr.destroy();
                        String m = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ? "No te escuché, intenta de nuevo"
                            : e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ? "Sin internet: descarga Español en Ajustes → Google → Voz → Reconocimiento sin conexión"
                            : e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "Falta permiso de micrófono"
                            : "Error de voz (" + e + ")";
                        call.reject(m);
                    }
                    @Override public void onReadyForSpeech(Bundle b) { }
                    @Override public void onBeginningOfSpeech() { }
                    @Override public void onRmsChanged(float v) { }
                    @Override public void onBufferReceived(byte[] b) { }
                    @Override public void onEndOfSpeech() { }
                    @Override public void onPartialResults(Bundle b) { }
                    @Override public void onEvent(int t, Bundle b) { }
                });
                sr.startListening(speechIntent(null));
            } catch (Exception ex) { call.reject("Error de voz: " + ex.getMessage()); }
        });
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

    /* ---------- respaldo en Google Drive (selector de documentos de Android, sin contraseñas) ---------- */
    private SharedPreferences dprefs() { return getContext().getSharedPreferences("drive", Context.MODE_PRIVATE); }

    private String displayName(Uri uri) {
        try (Cursor c = getContext().getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) { }
        return "finanzas-respaldo.json";
    }

    private String providerName(Uri uri) {
        String a = uri.getAuthority() == null ? "" : uri.getAuthority();
        if (a.contains("google.android.apps.docs")) return "Google Drive";
        if (a.contains("onedrive")) return "OneDrive";
        if (a.contains("dropbox")) return "Dropbox";
        if (a.contains("externalstorage") || a.contains("downloads") || a.contains("media")) return "este celular";
        return a;
    }

    @PluginMethod
    public void driveStatus(PluginCall call) {
        String u = dprefs().getString("uri", null);
        JSObject ret = new JSObject();
        ret.put("linked", u != null);
        if (u != null) { Uri uri = Uri.parse(u); ret.put("name", dprefs().getString("name", "")); ret.put("where", providerName(uri)); }
        ret.put("lastOk", dprefs().getLong("lastOk", 0));
        ret.put("err", dprefs().getString("err", ""));
        ret.put("hours", dprefs().getInt("hours", 24));
        call.resolve(ret);
    }

    @PluginMethod
    public void driveLink(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, call.getString("name", "finanzas-respaldo.json"));
        try { startActivityForResult(call, i, "onDriveLink"); } catch (Exception e) { call.reject("No pude abrir el selector de archivos"); }
    }

    @ActivityCallback
    private void onDriveLink(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) { call.reject("cancelado"); return; }
        Uri uri = result.getData().getData();
        try {
            getContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) { }
        String name = displayName(uri);
        dprefs().edit().putString("uri", uri.toString()).putString("name", name).apply();
        try { DriveWorker.schedule(getContext(), dprefs().getInt("hours", 24)); } catch (Exception ignored) { }
        final JSObject ret = new JSObject();
        ret.put("name", name);
        ret.put("where", providerName(uri));
        new Thread(() -> {
            // sube el respaldo que la app dejó listo con driveCache (no viaja en la llamada: era muy grande)
            String err = DriveWorker.upload(getContext(), true);
            ret.put("written", err == null);
            if (err != null) ret.put("error", err);
            call.resolve(ret);
        }).start();
    }

    private void writeUri(Uri uri, String text) throws Exception {
        try (OutputStream os = getContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (os == null) throw new Exception("No se pudo abrir el archivo");
            os.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void saveCache(String text) throws Exception {
        try (FileOutputStream os = new FileOutputStream(DriveWorker.cache(getContext()))) { os.write(text.getBytes(StandardCharsets.UTF_8)); }
    }

    /** Guarda el respaldo más reciente; el trabajo en segundo plano lo sube cuando haya internet. */
    @PluginMethod
    public void driveCache(PluginCall call) {
        try { saveCache(call.getString("text", "")); call.resolve(); } catch (Exception e) { call.reject(e.getMessage()); }
    }

    @PluginMethod
    public void driveWrite(PluginCall call) {
        String text = call.getString("text", null);
        new Thread(() -> {
            try { if (text != null) saveCache(text); } catch (Exception ignored) { }
            String err = DriveWorker.upload(getContext(), true);
            if (err == null) call.resolve(); else call.reject(err);
        }).start();
    }

    @PluginMethod
    public void driveSchedule(PluginCall call) {
        int h = call.getInt("hours", 24);
        dprefs().edit().putInt("hours", h).apply();
        try { DriveWorker.schedule(getContext(), dprefs().getString("uri", null) == null ? 0 : h); call.resolve(); } catch (Exception e) { call.reject(e.getMessage()); }
    }

    @PluginMethod
    public void driveUnlink(PluginCall call) {
        String u = dprefs().getString("uri", null);
        if (u != null) {
            try { getContext().getContentResolver().releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) { }
        }
        dprefs().edit().clear().apply();
        try { DriveWorker.schedule(getContext(), 0); } catch (Exception ignored) { }
        call.resolve();
    }

    @PluginMethod
    public void driveRestore(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
        try { startActivityForResult(call, i, "onDriveRestore"); } catch (Exception e) { call.reject("No pude abrir el selector de archivos"); }
    }

    @ActivityCallback
    private void onDriveRestore(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) { call.reject("cancelado"); return; }
        Uri uri = result.getData().getData();
        try (java.io.InputStream is = getContext().getContentResolver().openInputStream(uri)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536]; int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            JSObject ret = new JSObject();
            ret.put("text", new String(bo.toByteArray(), StandardCharsets.UTF_8));
            ret.put("name", displayName(uri));
            call.resolve(ret);
        } catch (Exception e) { call.reject("No pude leer el archivo: " + e.getMessage()); }
    }
}
