package org.example.deadmanswitch;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.InputType;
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
    private static final int PAPER = Color.rgb(255, 248, 245), INK = Color.rgb(53, 41, 60), MUTED = Color.rgb(104, 91, 112), ROSE = Color.rgb(173, 62, 114), BLUSH = Color.rgb(245, 225, 235), LILAC = Color.rgb(216, 208, 235), LINE = Color.rgb(159, 132, 150);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText server, token;
    private TextView status;
    private Button reset;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(PAPER); getWindow().setNavigationBarColor(PAPER); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        var prefs = getSharedPreferences("settings", MODE_PRIVATE);
        var page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(22), dp(18), dp(22), dp(30)); page.setBackgroundColor(PAPER);
        var scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.addView(page);

        var brand = row();
        var mark = text("◷", 23, ROSE, true); mark.setGravity(17); mark.setBackground(round(BLUSH, 13)); brand.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        var title = text("  Deadman  /  check-in", 15, INK, true); brand.addView(title);
        page.addView(brand);
        addGap(page, 48);

        page.addView(text("A SOFTER WAY TO STAY IN TOUCH", 10, ROSE, true)); addGap(page, 11);
        TextView headline = text("Still here.\nStill me.", 38, INK, true); headline.setTypeface(Typeface.create("serif", Typeface.BOLD)); headline.setLineSpacing(0, 0.96f); page.addView(headline);
        addGap(page, 11);
        page.addView(text("A little check-in keeps your timer going\nand your people informed.", 14, MUTED, false));
        addGap(page, 25);

        View ribbon = new View(this); GradientDrawable stripes = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {ROSE, LILAC, ROSE}); stripes.setCornerRadius(dp(3)); ribbon.setBackground(stripes); page.addView(ribbon, new LinearLayout.LayoutParams(dp(68), dp(7)));
        addGap(page, 17);
        var form = new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); form.setPadding(dp(20), dp(20), dp(20), dp(20)); form.setBackground(round(Color.WHITE, 18));
        form.addView(text("QUICK RESET", 10, ROSE, true)); addGap(form, 8);
        TextView formTitle = text("Mark me here.", 24, INK, true); formTitle.setTypeface(Typeface.create("serif", Typeface.BOLD)); form.addView(formTitle); addGap(form, 6);
        form.addView(text("Tap when you’re ready. Your next interval\nstarts right away.", 13, MUTED, false)); addGap(form, 20);
        TextView serverLabel = text("SERVER ADDRESS", 10, MUTED, true); form.addView(serverLabel); addGap(form, 6);
        server = input("https://your-server:8787", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); server.setId(View.generateViewId()); server.setText(prefs.getString("server", "")); serverLabel.setLabelFor(server.getId()); form.addView(server, matchHeight(dp(50))); addGap(form, 14);
        TextView tokenLabel = text("YOUR RESET TOKEN", 10, MUTED, true); form.addView(tokenLabel); addGap(form, 6);
        token = input("Paste your private token", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); token.setId(View.generateViewId()); token.setText(prefs.getString("token", "")); tokenLabel.setLabelFor(token.getId()); form.addView(token, matchHeight(dp(50))); addGap(form, 17);
        reset = new Button(this); reset.setText("I’m here"); reset.setTextColor(Color.WHITE); reset.setTextSize(15); reset.setTypeface(Typeface.DEFAULT, Typeface.BOLD); reset.setAllCaps(false); reset.setMinHeight(dp(52)); StateListDrawable buttonStates = new StateListDrawable(); buttonStates.addState(new int[] {android.R.attr.state_pressed}, round(Color.rgb(135, 49, 88), 10)); buttonStates.addState(new int[] {android.R.attr.state_focused}, round(INK, 10)); buttonStates.addState(new int[] {}, round(ROSE, 10)); reset.setBackground(buttonStates); form.addView(reset, matchHeight(dp(52)));
        addGap(form, 11); status = text("Your token stays on this device.", 12, MUTED, false); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); form.addView(status);
        page.addView(form);
        addGap(page, 15);
        page.addView(text("Your timer, your rules.", 12, MUTED, false));
        setContentView(scroll);
        reset.setOnClickListener(v -> doReset(prefs));
    }

    private void doReset(android.content.SharedPreferences prefs) {
        String base = server.getText().toString().trim(), secret = token.getText().toString().trim();
        if (base.isEmpty() || secret.isEmpty()) { status.setTextColor(ROSE); status.setText("Enter the server address and reset token first."); return; }
        prefs.edit().putString("server", base).putString("token", secret).apply();
        status.setTextColor(MUTED); status.setText("Sending your check-in…"); reset.setEnabled(false);
        worker.execute(() -> {
            int code = -1; String error = "";
            try {
                URL url = new URL(base.replaceAll("/$", "") + "/api/reset");
                HttpURLConnection c = (HttpURLConnection) url.openConnection(); c.setRequestMethod("POST"); c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("Authorization", "Bearer " + secret); code = c.getResponseCode(); c.disconnect();
            } catch (Exception e) { error = e.getMessage() == null ? "Connection failed." : e.getMessage(); }
            final int result = code; final String detail = error;
            runOnUiThread(() -> { reset.setEnabled(true); status.setTextColor(result == 204 ? INK : ROSE); status.setText(result == 204 ? "Timer reset. You’re all set." : "Could not reset (" + result + "). " + detail); });
        });
    }
    private EditText input(String hint, int inputType) { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); e.setTextColor(INK); e.setHintTextColor(MUTED); e.setHint(hint); e.setInputType(inputType); e.setPadding(dp(13), 0, dp(13), 0); GradientDrawable normal = round(PAPER, 9); normal.setStroke(dp(1), LINE); GradientDrawable focused = round(PAPER, 9); focused.setStroke(dp(2), ROSE); StateListDrawable states = new StateListDrawable(); states.addState(new int[] {android.R.attr.state_focused}, focused); states.addState(new int[] {}, normal); e.setBackground(states); return e; }
    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(16); return l; }
    private GradientDrawable round(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private LinearLayout.LayoutParams matchHeight(int height) { return new LinearLayout.LayoutParams(-1, height); }
    private void addGap(LinearLayout layout, int height) { View gap = new View(this); layout.addView(gap, new LinearLayout.LayoutParams(1, dp(height))); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}
