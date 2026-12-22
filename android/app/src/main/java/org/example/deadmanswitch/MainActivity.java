package org.example.deadmanswitch;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText server, token;
    private TextView status;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        var prefs = getSharedPreferences("settings", MODE_PRIVATE);
        var layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); layout.setPadding(24, 32, 24, 24);
        server = field("Server URL (https://host:8787)"); server.setText(prefs.getString("server", ""));
        token = field("Reset token"); token.setInputType(129); token.setText(prefs.getString("token", ""));
        var button = new Button(this); button.setText("Reset switch now");
        status = new TextView(this); status.setTextColor(Color.DKGRAY);
        layout.addView(server); layout.addView(token); layout.addView(button); layout.addView(status);
        setContentView(layout);
        button.setOnClickListener(v -> reset(prefs));
    }
    private EditText field(String hint) { var e = new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)); return e; }
    private void reset(android.content.SharedPreferences prefs) {
        String base = server.getText().toString().trim(), secret = token.getText().toString();
        prefs.edit().putString("server", base).putString("token", secret).apply();
        status.setText("Sending reset…");
        worker.execute(() -> {
            int code = -1; String error = "";
            try {
                URL url = new URL(base.replaceAll("/$", "") + "/reset");
                HttpURLConnection c = (HttpURLConnection) url.openConnection(); c.setRequestMethod("POST"); c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("Authorization", "Bearer " + secret); code = c.getResponseCode(); c.disconnect();
            } catch (Exception e) { error = e.getMessage(); }
            final int result = code; final String detail = error;
            runOnUiThread(() -> status.setText(result == 204 ? "Switch reset." : "Reset failed (" + result + ") " + detail));
        });
    }
    @Override protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}
