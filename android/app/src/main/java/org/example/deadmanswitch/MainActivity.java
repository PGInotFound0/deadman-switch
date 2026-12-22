package org.example.deadmanswitch;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 17, 20), PANEL = Color.rgb(27, 28, 33), MUTED = Color.rgb(151, 152, 163), LIME = Color.rgb(200, 241, 105);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText server, token;
    private TextView status;
    private Button reset;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        var prefs = getSharedPreferences("settings", MODE_PRIVATE);
        var page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(22), dp(18), dp(22), dp(30)); page.setBackgroundColor(BG);
        var scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.addView(page);
        var brand = row();
        var mark = text("◷", 24, LIME, true); mark.setGravity(17); mark.setBackground(round(PANEL, 15)); brand.addView(mark, new LinearLayout.LayoutParams(dp(46), dp(46)));
        var title = text("  Deadman  /  check-in", 16, Color.WHITE, true); brand.addView(title);
        var pill = text("●  PRIVATE", 10, LIME, true); pill.setGravity(17); pill.setPadding(dp(12), dp(8), dp(12), dp(8)); pill.setBackground(round(Color.rgb(36, 42, 27), 40));
        brand.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(-1, -2); brandParams.bottomMargin = dp(50); page.addView(brand, brandParams);

        page.addView(text("PERSONAL CHECK-IN", 11, LIME, true));
        addGap(page, 10);
        page.addView(text("Stay in the loop.\nOn your terms.", 34, Color.WHITE, true));
        addGap(page, 10);
        page.addView(text("A quick check-in keeps your timer fresh and\nyour people in the know.", 14, MUTED, false));
        addGap(page, 30);

        var card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(20), dp(22), dp(20), dp(20)); card.setBackground(round(PANEL, 22));
        card.addView(text("QUICK RESET", 11, LIME, true)); addGap(card, 9);
        card.addView(text("All good? Check in.", 22, Color.WHITE, true)); addGap(card, 5);
        card.addView(text("Reset your switch now. Your next interval\nstarts immediately.", 13, MUTED, false)); addGap(card, 24);
        card.addView(text("SERVER ADDRESS", 10, MUTED, true)); addGap(card, 6);
        server = input("https://your-server:8787"); server.setText(prefs.getString("server", "")); card.addView(server, matchHeight(dp(50))); addGap(card, 16);
        card.addView(text("RESET TOKEN", 10, MUTED, true)); addGap(card, 6);
        token = input("Your private token"); token.setInputType(129); token.setText(prefs.getString("token", "")); card.addView(token, matchHeight(dp(50))); addGap(card, 18);
        reset = new Button(this); reset.setText("Reset my switch     ↗"); reset.setTextColor(Color.rgb(23, 26, 16)); reset.setTextSize(14); reset.setTypeface(Typeface.DEFAULT, Typeface.BOLD); reset.setAllCaps(false); reset.setBackground(round(LIME, 13)); card.addView(reset, matchHeight(dp(52)));
        addGap(card, 12); status = text("Your token stays on this device.", 12, MUTED, false); card.addView(status);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2); page.addView(card, cardParams);
        addGap(page, 18);
        var foot = new LinearLayout(this); foot.setOrientation(LinearLayout.VERTICAL); foot.setPadding(dp(16), dp(15), dp(16), dp(15)); foot.setBackground(round(Color.rgb(24, 25, 29), 16));
        foot.addView(text("⌁  YOUR SERVER, YOUR SETTINGS", 11, Color.WHITE, true)); addGap(foot, 5);
        foot.addView(text("Use HTTPS or connect through your private VPN.", 12, MUTED, false)); page.addView(foot);
        setContentView(scroll);
        reset.setOnClickListener(v -> doReset(prefs));
    }

    private void doReset(android.content.SharedPreferences prefs) {
        String base = server.getText().toString().trim(), secret = token.getText().toString().trim();
        if (base.isEmpty() || secret.isEmpty()) { status.setTextColor(Color.rgb(255, 127, 135)); status.setText("Enter the server address and reset token first."); return; }
        prefs.edit().putString("server", base).putString("token", secret).apply();
        status.setTextColor(MUTED); status.setText("Sending your check-in…"); reset.setEnabled(false);
        worker.execute(() -> {
            int code = -1; String error = "";
            try {
                URL url = new URL(base.replaceAll("/$", "") + "/api/reset");
                HttpURLConnection c = (HttpURLConnection) url.openConnection(); c.setRequestMethod("POST"); c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("Authorization", "Bearer " + secret); code = c.getResponseCode(); c.disconnect();
            } catch (Exception e) { error = e.getMessage() == null ? "Connection failed." : e.getMessage(); }
            final int result = code; final String detail = error;
            runOnUiThread(() -> { reset.setEnabled(true); status.setTextColor(result == 204 ? LIME : Color.rgb(255, 127, 135)); status.setText(result == 204 ? "✓  Timer reset. You’re all set." : "Could not reset (" + result + "). " + detail); });
        });
    }
    private EditText input(String hint) { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); e.setTextColor(Color.WHITE); e.setHintTextColor(MUTED); e.setHint(hint); e.setPadding(dp(13), 0, dp(13), 0); e.setBackground(round(Color.rgb(17, 18, 22), 11)); return e; }
    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(16); return l; }
    private GradientDrawable round(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private LinearLayout.LayoutParams matchHeight(int height) { return new LinearLayout.LayoutParams(-1, height); }
    private void addGap(LinearLayout layout, int height) { View gap = new View(this); layout.addView(gap, new LinearLayout.LayoutParams(1, dp(height))); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}
