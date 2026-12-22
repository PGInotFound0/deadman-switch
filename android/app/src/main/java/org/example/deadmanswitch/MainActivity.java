package org.example.deadmanswitch;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int PAPER = Color.rgb(255, 248, 245), INK = Color.rgb(53, 41, 60), MUTED = Color.rgb(104, 91, 112), ROSE = Color.rgb(173, 62, 114), BLUSH = Color.rgb(245, 225, 235), LINE = Color.rgb(159, 132, 150);
    static final String PREFS = "settings";
    private static final int NOTIFICATION_PERMISSION = 18, MAX_REMINDER_HOURS = 168;
    private LinearLayout root;
    private EditText server;
    private WebView web;
    private SeekBar reminder;
    private Button battery;
    private TextView reminderValue;
    private String origin;
    private long lastReset, dueAt;
    private boolean timerSent;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(PAPER); getWindow().setNavigationBarColor(PAPER); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(PAPER); setContentView(root);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
        ReminderReceiver.createChannel(this);
        String savedServer = prefs().getString("server", "");
        if (savedServer.isEmpty()) showConnect(); else showWeb(savedServer);
    }

    private void showConnect() {
        root.removeAllViews();
        var page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(24), dp(28), dp(24), dp(32)); page.setBackgroundColor(PAPER); root.addView(page, new LinearLayout.LayoutParams(-1, -1));
        var brand = row();
        var mark = text("◷", 23, ROSE, true); mark.setGravity(17); mark.setBackground(round(BLUSH, 13)); brand.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        brand.addView(text("  Deadman  /  check-in", 15, INK, true)); page.addView(brand);
        addGap(page, 54);
        page.addView(text("A SOFTER WAY TO STAY IN TOUCH", 10, ROSE, true)); addGap(page, 11);
        TextView headline = text("Still here.\nStill me.", 38, INK, true); headline.setTypeface(Typeface.create("serif", Typeface.BOLD)); headline.setLineSpacing(0, .96f); page.addView(headline);
        addGap(page, 12); page.addView(text("Connect to your switch to create an owner account, check in, and manage your message and timing.", 14, MUTED, false));
        addGap(page, 22);
        GradientDrawable stripe = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {ROSE, BLUSH, Color.rgb(216, 208, 235), ROSE}); stripe.setCornerRadius(dp(3)); View ribbon = new View(this); ribbon.setBackground(stripe); page.addView(ribbon, new LinearLayout.LayoutParams(dp(68), dp(7)));
        addGap(page, 26);
        var card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(20), dp(20), dp(20), dp(20)); card.setBackground(round(Color.WHITE, 18)); page.addView(card);
        card.addView(text("YOUR SWITCH", 10, ROSE, true)); addGap(card, 8);
        TextView title = text("Connect to your server.", 24, INK, true); title.setTypeface(Typeface.create("serif", Typeface.BOLD)); card.addView(title); addGap(card, 18);
        TextView label = text("SECURE SERVER ADDRESS", 10, MUTED, true); card.addView(label); addGap(card, 6);
        server = input("https://your-server.example", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); server.setId(View.generateViewId()); server.setText(prefs().getString("server", "")); label.setLabelFor(server.getId()); card.addView(server, matchHeight(dp(50))); addGap(card, 13);
        Button open = new Button(this); open.setText("Open my switch"); open.setTextColor(Color.WHITE); open.setTextSize(15); open.setTypeface(Typeface.DEFAULT, Typeface.BOLD); open.setAllCaps(false); open.setMinHeight(dp(52)); open.setBackground(round(ROSE, 10)); card.addView(open, matchHeight(dp(52)));
        addGap(card, 10); card.addView(text("Use HTTPS through your trusted proxy or VPN.", 12, MUTED, false));
        open.setOnClickListener(v -> connect());
    }

    private void connect() {
        String address = server.getText().toString().trim().replaceAll("/$", "");
        Uri uri = Uri.parse(address);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath())) || uri.getQuery() != null || uri.getFragment() != null) {
            Toast.makeText(this, "Enter a valid HTTPS server address.", Toast.LENGTH_LONG).show(); return;
        }
        if (!address.equals(prefs().getString("server", ""))) {
            lastReset = 0; dueAt = 0; timerSent = false;
            ReminderReceiver.update(this, lastReset, dueAt, prefs().getInt("reminder_hours", 24), timerSent);
        }
        prefs().edit().putString("server", address).apply();
        showWeb(address);
    }

    private void showWeb(String address) {
        root.removeAllViews();
        var bar = row(); bar.setPadding(dp(14), dp(9), dp(14), dp(9)); bar.setBackgroundColor(PAPER);
        Button back = new Button(this); back.setText("‹  Server"); back.setTextColor(ROSE); back.setTextSize(14); back.setAllCaps(false); back.setBackgroundColor(Color.TRANSPARENT); bar.addView(back, new LinearLayout.LayoutParams(-2, dp(40)));
        TextView host = text(Uri.parse(address).getHost(), 13, MUTED, true); host.setGravity(17); bar.addView(host, new LinearLayout.LayoutParams(0, dp(40), 1)); root.addView(bar);
        root.addView(reminderControl());
        web = new WebView(this);
        WebSettings settings = web.getSettings(); settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true); settings.setAllowFileAccess(false); settings.setAllowContentAccess(false); settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new ReminderBridge(), "AndroidReminders");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return !origin.equals(request.getUrl().getScheme() + "://" + request.getUrl().getAuthority()); }
        });
        Uri uri = Uri.parse(address); origin = uri.getScheme() + "://" + uri.getAuthority();
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        web.loadUrl(address + "/");
        back.setOnClickListener(v -> showConnect());
    }

    private LinearLayout reminderControl() {
        var panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(18), dp(2), dp(18), dp(3)); panel.setBackgroundColor(PAPER);
        var labels = row(); labels.addView(text("CHECK-IN REMINDER", 10, MUTED, true));
        View spacer = new View(this); labels.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        reminderValue = text("", 12, ROSE, true); reminderValue.setGravity(17); labels.addView(reminderValue, new LinearLayout.LayoutParams(-2, dp(28))); panel.addView(labels);
        reminder = new SeekBar(this); reminder.setMax(MAX_REMINDER_HOURS); reminder.setContentDescription("Reminder frequency"); reminder.setProgressTintList(android.content.res.ColorStateList.valueOf(ROSE)); reminder.setThumbTintList(android.content.res.ColorStateList.valueOf(ROSE));
        int hours = prefs().getInt("reminder_hours", 24); reminder.setProgress(Math.min(MAX_REMINDER_HOURS, Math.max(0, hours)));
        updateReminderLabel(reminder.getProgress());
        reminder.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateReminderLabel(progress);
                if (fromUser) {
                    ReminderReceiver.update(MainActivity.this, lastReset, dueAt, progress, timerSent);
                    prefs().edit().putInt("reminder_hours", progress).apply();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        panel.addView(reminder, new LinearLayout.LayoutParams(-1, dp(32)));
        battery = new Button(this); battery.setTextColor(ROSE); battery.setTextSize(12); battery.setAllCaps(false); battery.setBackgroundColor(Color.TRANSPARENT); panel.addView(battery, new LinearLayout.LayoutParams(-1, dp(38)));
        updateBatteryStatus();
        battery.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23) startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        });
        battery.setContentDescription("Allow background reminders to bypass battery optimization");
        return panel;
    }

    private void updateBatteryStatus() {
        if (battery == null) return;
        boolean exempt = Build.VERSION.SDK_INT < 23 || ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName());
        battery.setText(exempt ? "Background reminders: unrestricted" : "Allow background reminders to run reliably");
        battery.setEnabled(!exempt);
    }

    private void updateReminderLabel(int hours) {
        if (reminderValue == null) return;
        String value = hours == 0 ? "Off" : hours < 24 ? "Every " + hours + (hours == 1 ? " hour" : " hours") : "Every " + (hours / 24) + (hours == 24 ? " day" : " days") + (hours % 24 == 0 ? "" : " " + hours % 24 + "h");
        reminderValue.setText(value);
    }

    private void syncReminder(long reset, long due, boolean sent) {
        lastReset = reset; dueAt = due; timerSent = sent;
        ReminderReceiver.update(this, lastReset, dueAt, prefs().getInt("reminder_hours", 24), sent);
    }

    private final class ReminderBridge {
        @JavascriptInterface public void update(long reset, long due, boolean sent) {
            runOnUiThread(() -> syncReminder(reset, due, sent));
        }
    }

    private EditText input(String hint, int inputType) { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); e.setTextColor(INK); e.setHintTextColor(MUTED); e.setHint(hint); e.setInputType(inputType); e.setPadding(dp(13), 0, dp(13), 0); GradientDrawable normal = round(PAPER, 9); normal.setStroke(dp(1), LINE); GradientDrawable focused = round(PAPER, 9); focused.setStroke(dp(2), ROSE); android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable(); states.addState(new int[] {android.R.attr.state_focused}, focused); states.addState(new int[] {}, normal); e.setBackground(states); return e; }
    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(16); return l; }
    private GradientDrawable round(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private LinearLayout.LayoutParams matchHeight(int height) { return new LinearLayout.LayoutParams(-1, height); }
    private void addGap(LinearLayout layout, int height) { View gap = new View(this); layout.addView(gap, new LinearLayout.LayoutParams(1, dp(height))); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private android.content.SharedPreferences prefs() { return getSharedPreferences(PREFS, MODE_PRIVATE); }
    @Override public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else showConnect(); }
    @Override protected void onResume() { super.onResume(); updateBatteryStatus(); }
    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }
}
