package uk.home.kitchenhub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

public class MainActivity extends Activity {
  private static final String DESKTOP_UA =
      "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
  private WebView web, spot;
  private LinearLayout spotPage;
  private ValueCallback<Uri[]> pick;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);

    // Main hub page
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
        try { startActivityForResult(fp.createIntent(), 7); } catch (Exception e) { pick = null; return false; }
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

    // Spotify page, built in: it stays loaded in the background so music keeps playing
    spot = new WebView(this);
    WebSettings p = spot.getSettings();
    p.setJavaScriptEnabled(true);
    p.setDomStorageEnabled(true);
    p.setDatabaseEnabled(true);
    p.setMediaPlaybackRequiresUserGesture(false);
    p.setUserAgentString(DESKTOP_UA); // full web player instead of "open the app"
    p.setUseWideViewPort(true);
    p.setLoadWithOverviewMode(true);
    CookieManager.getInstance().setAcceptCookie(true);
    CookieManager.getInstance().setAcceptThirdPartyCookies(spot, true); // stay signed in
    spot.setWebChromeClient(new WebChromeClient() {
      @Override public void onPermissionRequest(PermissionRequest req) {
        req.grant(new String[]{PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID}); // needed to play Spotify songs
      }
    });
    spot.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        String sc = r.getUrl().getScheme();
        return !("http".equals(sc) || "https".equals(sc)); // stay inside the app; ignore "open in Spotify app" links
      }
    });

    Button back = new Button(this);
    back.setText("⬅  Back to Kitchen Hub");
    back.setTextSize(22);
    back.setAllCaps(false);
    back.setTextColor(Color.WHITE);
    back.setBackgroundColor(Color.parseColor("#1f2a24"));
    back.setOnClickListener(v -> showSpotify(false));

    spotPage = new LinearLayout(this);
    spotPage.setOrientation(LinearLayout.VERTICAL);
    spotPage.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
    spotPage.addView(spot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    spotPage.setVisibility(View.GONE);

    FrameLayout root = new FrameLayout(this);
    root.addView(web);
    root.addView(spotPage);
    setContentView(root);
    web.loadUrl("file:///android_asset/index.html");
  }

  private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

  private void showSpotify(boolean on) {
    if (on && spot.getUrl() == null) spot.loadUrl("https://open.spotify.com/");
    spotPage.setVisibility(on ? View.VISIBLE : View.GONE);
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req == 7 && pick != null) { pick.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data)); pick = null; }
    else super.onActivityResult(req, res, data);
  }

  @JavascriptInterface public void keepOn(boolean on) { // the "Screen on" button at the top
    runOnUiThread(() -> {
      if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    });
  }

  @JavascriptInterface public void openSpotify() { runOnUiThread(() -> showSpotify(true)); }

  @Override public void onBackPressed() {
    if (spotPage.getVisibility() == View.VISIBLE) {
      if (spot.canGoBack()) spot.goBack(); else showSpotify(false);
      return;
    }
    web.evaluateJavascript("(function(){var h=document.getElementById('home');if(h.classList.contains('on'))return 'home';show('home');return 'back'})()",
      r -> { if (r != null && r.contains("home")) finish(); });
  }
}
