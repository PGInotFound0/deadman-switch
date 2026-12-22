package org.example.deadmanswitch;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int PAPER = Color.rgb(255, 248, 245), INK = Color.rgb(53, 41, 60), MUTED = Color.rgb(104, 91, 112), ROSE = Color.rgb(173, 62, 114), BLUSH = Color.rgb(245, 225, 235), LINE = Color.rgb(159, 132, 150);
    private LinearLayout root;
    private EditText server;
    private WebView web;
    private String origin;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(PAPER); getWindow().setNavigationBarColor(PAPER); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(PAPER); setContentView(root);
        String savedServer = getPreferences(MODE_PRIVATE).getString("server", "");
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
        server = input("https://your-server.example", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); server.setId(View.generateViewId()); server.setText(getPreferences(MODE_PRIVATE).getString("server", "")); label.setLabelFor(server.getId()); card.addView(server, matchHeight(dp(50))); addGap(card, 13);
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
        getPreferences(MODE_PRIVATE).edit().putString("server", address).apply();
        showWeb(address);
    }

    private void showWeb(String address) {
        root.removeAllViews();
        var bar = row(); bar.setPadding(dp(14), dp(9), dp(14), dp(9)); bar.setBackgroundColor(PAPER);
        Button back = new Button(this); back.setText("‹  Server"); back.setTextColor(ROSE); back.setTextSize(14); back.setAllCaps(false); back.setBackgroundColor(Color.TRANSPARENT); bar.addView(back, new LinearLayout.LayoutParams(-2, dp(40)));
        TextView host = text(Uri.parse(address).getHost(), 13, MUTED, true); host.setGravity(17); bar.addView(host, new LinearLayout.LayoutParams(0, dp(40), 1)); root.addView(bar);
        web = new WebView(this);
        WebSettings settings = web.getSettings(); settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true); settings.setAllowFileAccess(false); settings.setAllowContentAccess(false); settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return !origin.equals(request.getUrl().getScheme() + "://" + request.getUrl().getAuthority()); }
        });
        Uri uri = Uri.parse(address); origin = uri.getScheme() + "://" + uri.getAuthority();
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        web.loadUrl(address + "/");
        back.setOnClickListener(v -> showConnect());
    }

    private EditText input(String hint, int inputType) { EditText e = new EditText(this); e.setSingleLine(true); e.setTextSize(14); e.setTextColor(INK); e.setHintTextColor(MUTED); e.setHint(hint); e.setInputType(inputType); e.setPadding(dp(13), 0, dp(13), 0); GradientDrawable normal = round(PAPER, 9); normal.setStroke(dp(1), LINE); GradientDrawable focused = round(PAPER, 9); focused.setStroke(dp(2), ROSE); android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable(); states.addState(new int[] {android.R.attr.state_focused}, focused); states.addState(new int[] {}, normal); e.setBackground(states); return e; }
    private TextView text(String value, int size, int color, boolean bold) { TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(16); return l; }
    private GradientDrawable round(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private LinearLayout.LayoutParams matchHeight(int height) { return new LinearLayout.LayoutParams(-1, height); }
    private void addGap(LinearLayout layout, int height) { View gap = new View(this); layout.addView(gap, new LinearLayout.LayoutParams(1, dp(height))); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else showConnect(); }
    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }
}
