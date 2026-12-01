package pe.yanpoll.finanzas;

import android.content.Intent;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(BankNotifPlugin.class);
        super.onCreate(savedInstanceState);
        handleShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleShare(intent);
    }

    /** Texto compartido desde Yape, el banco o un SMS: se deja en cola para que la app lo lea. */
    private void handleShare(Intent intent) {
        try {
            if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
                String text = intent.getStringExtra(Intent.EXTRA_TEXT);
                if (text != null && !text.isEmpty()) BankListener.save(this, "compartido", "", text, System.currentTimeMillis());
            }
        } catch (Exception ignored) { }
    }
}
