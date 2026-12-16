package uk.home.kitchenhub;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
  private static final String SPOTIFY = "com.spotify.music";
  private static final int REQ_PHOTO = 7, REQ_BIND = 8, REQ_CONF = 9;
  private WebView web;
  private FrameLayout root;
  private ValueCallback<Uri[]> pick;
  // Spotify's own home-screen widget, hosted inside this app
  private AppWidgetHost host;
  private AppWidgetManager awm;
  private AppWidgetHostView spotView;
  private boolean spotAsked = false;
  private int lx, ly, lw, lh;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    awm = AppWidgetManager.getInstance(this);
    host = new AppWidgetHost(this, 1024);

    web = new WebView(this);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true); // saves lists, recipes and notes
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(true);
    web.addJavascriptInterface(this, "Hub");
    web.setBackgroundColor(Color.BLACK);
    web.setWebChromeClient(new WebChromeClient() { // lets "Use a photo" open the gallery
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams fp) {
        if (pick != null) pick.onReceiveValue(null);
        pick = cb;
        try { startActivityForResult(fp.createIntent(), REQ_PHOTO); } catch (Exception e) { pick = null; return false; }
        return true;
      }
    });
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if ("file".equals(u.getScheme())) return false;
        startActivity(new Intent(Intent.ACTION_VIEW, u)); // other web links open in the normal browser
        return true;
      }
    });

    root = new FrameLayout(this);
    root.addView(web);
    setContentView(root);
    web.loadUrl("file:///android_asset/index.html");
  }

  @Override protected void onStart() { super.onStart(); try { host.startListening(); } catch (Exception ignored) {} }
  @Override protected void onStop() { super.onStop(); try { host.stopListening(); } catch (Exception ignored) {} }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req == REQ_PHOTO && pick != null) { pick.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data)); pick = null; return; }
    if (req == REQ_BIND || req == REQ_CONF) {
      int id = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : prefs().getInt("pendingId", -1);
      if (id == -1) id = prefs().getInt("pendingId", -1);
      if (res == RESULT_OK && id != -1) { if (req == REQ_BIND) configureOrAttach(id); else attach(id); }
      else if (id != -1) host.deleteAppWidgetId(id);
      return;
    }
    super.onActivityResult(req, res, data);
  }

  private SharedPreferences prefs() { return getSharedPreferences("hub", MODE_PRIVATE); }

  /* ---- Spotify widget ---- */
  private void ensureSpotify() {
    if (spotView != null) return;
    int saved = prefs().getInt("spotId", -1);
    if (saved != -1 && awm.getAppWidgetInfo(saved) != null) { attach(saved); return; }
    if (spotAsked) return;
    spotAsked = true;
    AppWidgetProviderInfo found = null;
    for (AppWidgetProviderInfo p : awm.getInstalledProviders())
      if (SPOTIFY.equals(p.provider.getPackageName())) { found = p; break; }
    if (found == null) return; // Spotify not installed or has no widget: the tile opens the app instead
    int id = host.allocateAppWidgetId();
    prefs().edit().putInt("pendingId", id).apply();
    if (awm.bindAppWidgetIdIfAllowed(id, found.provider)) { configureOrAttach(id); return; }
    Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND); // Android asks once: "Allow Kitchen Hub to create widgets?"
    i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
    i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, found.provider);
    startActivityForResult(i, REQ_BIND);
  }

  private void configureOrAttach(int id) {
    AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
    if (info != null && info.configure != null) {
      try {
        Intent c = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE);
        c.setComponent(info.configure);
        c.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        startActivityForResult(c, REQ_CONF);
        return;
      } catch (Exception ignored) {}
    }
    attach(id);
  }

  private void attach(int id) {
    AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
    if (info == null) return;
    prefs().edit().putInt("spotId", id).apply();
    spotView = host.createView(getApplicationContext(), id, info);
    spotView.setVisibility(View.GONE);
    root.addView(spotView, new FrameLayout.LayoutParams(1, 1));
    lw = lh = -1;
    web.evaluateJavascript("placeSpot()", null);
  }

  @JavascriptInterface public void placeSpotify(int x, int y, int w, int h) {
    runOnUiThread(() -> {
      if (w <= 0 || h <= 0) { if (spotView != null) spotView.setVisibility(View.GONE); return; }
      ensureSpotify();
      if (spotView == null) return;
      spotView.setVisibility(View.VISIBLE);
      if (x == lx && y == ly && w == lw && h == lh) return;
      lx = x; ly = y; lw = w; lh = h;
      FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
      lp.leftMargin = x; lp.topMargin = y;
      spotView.setLayoutParams(lp);
      float d = getResources().getDisplayMetrics().density;
      try { spotView.updateAppWidgetSize(null, (int) (w / d), (int) (h / d), (int) (w / d), (int) (h / d)); } catch (Exception ignored) {}
    });
  }

  @JavascriptInterface public void openSpotify() {
    runOnUiThread(() -> {
      Intent i = getPackageManager().getLaunchIntentForPackage(SPOTIFY);
      if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + SPOTIFY));
      try { startActivity(i); } catch (Exception ignored) {}
    });
  }

  @JavascriptInterface public void keepOn(boolean on) { // the "Screen on" button at the top
    runOnUiThread(() -> {
      if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    });
  }

  @Override public void onBackPressed() {
    web.evaluateJavascript("(function(){var h=document.getElementById('home');if(h.classList.contains('on'))return 'home';show('home');return 'back'})()",
      r -> { if (r != null && r.contains("home")) finish(); });
  }
}
