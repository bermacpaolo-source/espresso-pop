package com.espressopop.game;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Apre il gioco (assets/index.html) a schermo intero e gli da' un "ponte" (EPAndroid) per:
 * vibrazione, video con premio (AdMob), acquisto "togli pubblicita'" (Google Play) e privacy.
 */
public class MainActivity extends Activity {
    /** Informativa sulla privacy pubblicata online. */
    static final String PRIVACY_URL = "https://claude.ai/artifact/CGKC8k9D2xVBn2J79dd85S";

    private WebView web;
    private Annunci annunci;
    private Acquisti acquisti;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF2A1810);
        web = new WebView(this);
        web.setBackgroundColor(0xFF2A1810);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Ponte(), "EPAndroid");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        schermoIntero(root);

        acquisti = new Acquisti(this, this::avvisaGioco);
        annunci = new Annunci(this, BuildConfig.REWARDED_ID, this::avvisaGioco, this::premio);
        annunci.avvia(acquisti.senzaPubblicita());

        web.loadUrl("file:///android_asset/index.html");
    }

    /** Nasconde le barre di sistema (si riaprono scorrendo) e lascia libero lo spazio della fotocamera. */
    private void schermoIntero(View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
            root.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.systemBars());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && Build.VERSION.SDK_INT < 30 && web != null) {
            ((View) web.getParent()).setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    /** Dice al gioco che qualcosa e' cambiato (video pronto, acquisto fatto...). */
    void avvisaGioco() {
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript("window.EPNative&&EPNative.onState&&EPNative.onState()", null);
        });
    }

    /** Consegna (o no) il premio del video al gioco. */
    void premio(String tag, boolean ok) {
        runOnUiThread(() -> {
            if (web == null) return;
            String t = tag == null ? "" : tag.replaceAll("[^a-zA-Z0-9_-]", "");
            web.evaluateJavascript("window.EPNative&&EPNative.onReward&&EPNative.onReward('" + t + "'," + ok + ")", null);
        });
    }

    /** Metodi chiamati dal gioco (JavaScript). Arrivano su un altro thread: il lavoro vero va sul thread principale. */
    private class Ponte {
        @JavascriptInterface public boolean isStore() { return BuildConfig.NEGOZIO; }
        @JavascriptInterface public String version() { return BuildConfig.VERSION_NAME; }

        /** Vibrazione: "30" oppure "30,40,30" (vibra, pausa, vibra...). */
        @JavascriptInterface
        public void vibrate(String pattern) {
            try {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                String[] parts = pattern.split(",");
                if (parts.length == 1) {
                    long ms = Long.parseLong(parts[0].trim());
                    if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                    else v.vibrate(ms);
                } else {
                    long[] t = new long[parts.length + 1];
                    t[0] = 0;
                    for (int i = 0; i < parts.length; i++) t[i + 1] = Long.parseLong(parts[i].trim());
                    if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(t, -1));
                    else v.vibrate(t, -1);
                }
            } catch (Exception e) { /* niente vibrazione */ }
        }

        // --- video con premio ---
        @JavascriptInterface public boolean adReady() { return acquisti.senzaPubblicita() || annunci.pronto(); }
        @JavascriptInterface
        public void showReward(String tag) {
            if (acquisti.senzaPubblicita()) { premio(tag, true); return; }   // chi ha pagato riceve il premio senza video
            runOnUiThread(() -> annunci.mostra(tag));
        }

        // --- togli pubblicita' ---
        @JavascriptInterface public boolean noAds() { return acquisti.senzaPubblicita(); }
        @JavascriptInterface public String noAdsPrice() { return acquisti.prezzo(); }
        @JavascriptInterface public boolean noAdsPending() { return acquisti.inAttesa(); }
        @JavascriptInterface public void buyNoAds() { runOnUiThread(() -> acquisti.compra()); }

        // --- privacy ---
        @JavascriptInterface public boolean privacyOptionsRequired() { return annunci.opzioniPrivacyRichieste(); }
        @JavascriptInterface public void privacyOptions() { runOnUiThread(() -> annunci.opzioniPrivacy()); }
        @JavascriptInterface
        public void openPrivacy() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))); } catch (Exception e) { /* nessun browser */ }
            });
        }
    }

    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (acquisti != null) acquisti.controlla();
    }
    @Override protected void onDestroy() {
        if (acquisti != null) acquisti.chiudi();
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
