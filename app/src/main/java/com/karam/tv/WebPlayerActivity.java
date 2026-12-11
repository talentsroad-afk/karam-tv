package com.karam.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Lecture des chaînes SNRT (Al Aoula, Athaqafia…) avec le lecteur officiel de snrtlive.ma,
 * affiché en plein écran DANS Karam TV. ▲▼ pour zapper entre les chaînes SNRT, Retour pour quitter.
 */
public class WebPlayerActivity extends Activity {

    static final String EXTRA_INDEX = "snrt_index";

    // Agrandit le lecteur vidéo de la page officielle en plein écran et lance la lecture.
    private static final String FOCUS_JS = "(function(){"
            + "var css='position:fixed;top:0;left:0;width:100vw;height:100vh;z-index:2147483647;border:0;background:#000';"
            + "var v=document.querySelector('video');"
            + "if(v){if(!v.dataset.k){v.dataset.k=1;v.style.cssText=css+';object-fit:contain';"
            + "document.documentElement.style.overflow='hidden';document.body.style.overflow='hidden';}"
            + "v.muted=false;if(v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});"
            // clic automatique sur le bouton ▶ du lecteur SNRT s'il est encore en pause
            + "var b=document.querySelector('[aria-label*=\"play\" i],[title*=\"play\" i],[class*=\"play\" i] button,button[class*=\"play\" i],.vjs-big-play-button,.plyr__control--overlaid,[class*=\"bigplay\" i]');"
            + "if(b){b.click();}}return v.paused?'paused':'playing';}"
            + "var f=document.querySelector('iframe[allowfullscreen],iframe[src*=\"player\"],iframe[src*=\"embed\"]');"
            + "if(f){if(!f.dataset.k){f.dataset.k=1;f.style.cssText=css;document.documentElement.style.overflow='hidden';}return 'iframe';}"
            + "return 'none';})()";

    private WebView web;
    private FrameLayout fullscreen;
    private ProgressBar loading;
    private TextView osd;
    private TextView error;
    private int index;
    private int focusTries;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable focusLoop = new Runnable() {
        @Override
        public void run() {
            if (web == null) return;
            web.evaluateJavascript(FOCUS_JS, result -> {
                boolean playing = result != null && result.contains("playing");
                if (playing) {
                    loading.setVisibility(View.GONE);
                    error.setVisibility(View.GONE);
                    return;
                }
                // Pas encore lancé : vrai appui au centre de l'écran (accepté par le lecteur, contrairement à un script)
                boolean paused = result != null && result.contains("paused");
                // Vidéo visible et en pause → on appuie plusieurs fois si besoin.
                // Vidéo dans un sous-cadre (état inconnu) → un seul appui pour ne pas remettre en pause.
                if (paused ? (focusTries == 3 || focusTries == 6 || focusTries == 10 || focusTries == 15) : focusTries == 4) tapCenter();
                if (focusTries == 22) {
                    loading.setVisibility(View.GONE);
                    error.setText("La SNRT ne répond pas pour le moment\nOK pour réessayer · ▲▼ autre chaîne");
                    error.setVisibility(View.VISIBLE);
                }
            });
            if (++focusTries < 25) handler.postDelayed(this, 1200);
        }
    };

    private final Runnable hideOsd = () -> osd.setVisibility(View.GONE);

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        web = new WebView(this);
        fullscreen = new FrameLayout(this);
        fullscreen.setVisibility(View.GONE);
        loading = new ProgressBar(this);
        osd = new TextView(this);
        float d = getResources().getDisplayMetrics().density;
        osd.setTextColor(0xFFFFFFFF);
        osd.setTextSize(22);
        osd.setBackgroundResource(R.drawable.osd_bg);
        osd.setPadding((int) (24 * d), (int) (14 * d), (int) (24 * d), (int) (14 * d));

        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(fullscreen, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams((int) (56 * d), (int) (56 * d));
        lp.gravity = android.view.Gravity.CENTER;
        root.addView(loading, lp);
        FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(-2, -2);
        op.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.START;
        op.setMargins((int) (48 * d), 0, 0, (int) (48 * d));
        root.addView(osd, op);
        error = new TextView(this);
        error.setTextColor(0xFFFFFFFF);
        error.setTextSize(20);
        error.setGravity(android.view.Gravity.CENTER);
        error.setBackgroundResource(R.drawable.osd_bg);
        error.setPadding((int) (24 * d), (int) (18 * d), (int) (24 * d), (int) (18 * d));
        error.setVisibility(View.GONE);
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(-2, -2);
        ep.gravity = android.view.Gravity.CENTER;
        root.addView(error, ep);
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        web.setBackgroundColor(0xFF000000);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                // On reste sur le site officiel (pas de pubs ni de redirections externes)
                String scheme = req.getUrl().getScheme();
                return scheme == null || !(scheme.equals("http") || scheme.equals("https"));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                focusTries = 0;
                handler.removeCallbacks(focusLoop);
                handler.post(focusLoop);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                customView = view;
                customCallback = callback;
                fullscreen.addView(view, new FrameLayout.LayoutParams(-1, -1));
                fullscreen.setVisibility(View.VISIBLE);
            }

            @Override
            public void onHideCustomView() {
                exitCustomView();
            }
        });

        index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        loadChannel();
    }

    private void loadChannel() {
        exitCustomView();
        Official.Item item = Official.item(index);
        loading.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        osd.setText((index + 1) + "   " + item.name + "\n▲ ▼ changer de chaîne SNRT");
        osd.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideOsd);
        handler.postDelayed(hideOsd, 5000);
        web.loadUrl(item.webUrl());
        PlaylistRepo.get(this).addRecent(item.toChannel());
    }

    /** Vrai appui tactile au centre du lecteur (comme un doigt), pour lancer la lecture. */
    private void tapCenter() {
        if (web == null) return;
        View target = customView != null ? customView : web;
        float x = target.getWidth() / 2f, y = target.getHeight() / 2f;
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent down = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        android.view.MotionEvent up = android.view.MotionEvent.obtain(t, t + 60, android.view.MotionEvent.ACTION_UP, x, y, 0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(down);
        target.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    private void exitCustomView() {
        if (customView != null) {
            fullscreen.removeView(customView);
            fullscreen.setVisibility(View.GONE);
            if (customCallback != null) customCallback.onCustomViewHidden();
            customView = null;
            customCallback = null;
        }
    }

    private void zap(int delta) {
        int n = Official.count();
        index = ((index + delta) % n + n) % n;
        loadChannel();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e);
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                zap(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_UP:
                zap(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (error.getVisibility() == View.VISIBLE) {
                    loadChannel();
                    return true;
                }
                tapCenter();
                osd.setVisibility(View.VISIBLE);
                handler.removeCallbacks(hideOsd);
                handler.postDelayed(hideOsd, 4000);
                focusTries = Math.min(focusTries, 20);
                handler.removeCallbacks(focusLoop);
                handler.postDelayed(focusLoop, 800);
                return true;
            case KeyEvent.KEYCODE_BACK:
                finish();
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
