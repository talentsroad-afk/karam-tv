package com.karam.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.ui.PlayerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity implements Player.Listener {

    static final String EXTRA_INDEX = "index";
    private static final String DEFAULT_UA = "VLC/3.0.20 LibVLC/3.0.20";

    private ExoPlayer player;
    private PlayerView playerView;
    private View osd;
    private ImageView osdLogo;
    private TextView osdInitials, osdNumber, osdName, osdGroup;
    private TextView error;
    private ProgressBar loading;
    private List<Channel> channels;
    private int index;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideOsd = () -> osd.animate().alpha(0f).setDuration(300)
            .withEndAction(() -> osd.setVisibility(View.GONE)).start();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);

        playerView = findViewById(R.id.player_view);
        osd = findViewById(R.id.osd);
        osdLogo = findViewById(R.id.osd_logo);
        osdInitials = findViewById(R.id.osd_initials);
        osdNumber = findViewById(R.id.osd_number);
        osdName = findViewById(R.id.osd_name);
        osdGroup = findViewById(R.id.osd_group);
        error = findViewById(R.id.error);
        loading = findViewById(R.id.loading);
        osdLogo.setClipToOutline(true);

        channels = PlaylistRepo.nowPlaying;
        if (channels == null || channels.isEmpty()) {
            finish();
            return;
        }
        index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (savedInstanceState != null) index = savedInstanceState.getInt(EXTRA_INDEX, index);
        index = Math.max(0, Math.min(index, channels.size() - 1));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (channels == null || channels.isEmpty()) return;
        // Toujours la meilleure qualité disponible (pas d'adaptation vers le bas).
        DefaultTrackSelector selector = new DefaultTrackSelector(this);
        selector.setParameters(selector.buildUponParameters()
                .setForceHighestSupportedBitrate(true)
                .setMaxVideoSize(Integer.MAX_VALUE, Integer.MAX_VALUE));
        player = new ExoPlayer.Builder(this).setTrackSelector(selector).build();
        player.addListener(this);
        playerView.setPlayer(player);
        playCurrent();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(EXTRA_INDEX, index);
    }

    private void playCurrent() {
        if (player == null) return;
        Channel c = channels.get(index);
        error.setVisibility(View.GONE);
        loading.setVisibility(View.VISIBLE);
        showOsd(c, true);

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000)
                .setUserAgent(c.userAgent.isEmpty() ? DEFAULT_UA : c.userAgent);
        if (!c.referrer.isEmpty()) {
            Map<String, String> headers = new HashMap<>();
            headers.put("Referer", c.referrer);
            http.setDefaultRequestProperties(headers);
        }

        MediaItem.Builder item = new MediaItem.Builder().setUri(c.url);
        if (c.url.toLowerCase().contains(".m3u8")) item.setMimeType(MimeTypes.APPLICATION_M3U8);

        MediaSource source = new DefaultMediaSourceFactory(http).createMediaSource(item.build());
        player.setMediaSource(source);
        player.prepare();
        player.setPlayWhenReady(true);
    }

    private void zap(int delta) {
        int n = channels.size();
        index = ((index + delta) % n + n) % n;
        playCurrent();
    }

    private void showOsd(Channel c, boolean autoHide) {
        osdNumber.setText(String.valueOf(index + 1));
        osdName.setText(c.name);
        osdGroup.setText(c.group);
        osdGroup.setVisibility(c.group.isEmpty() ? View.GONE : View.VISIBLE);
        osdInitials.setText(Bubbles.initials(c.name));
        osdInitials.setVisibility(View.VISIBLE);
        osdLogo.setBackground(Bubbles.colorful(c.name));
        LogoLoader.get().load(c.logo, osdLogo, ok -> {
            if (ok) {
                osdInitials.setVisibility(View.GONE);
                osdLogo.setBackground(Bubbles.light());
            }
        });
        osd.animate().cancel();
        osd.setAlpha(1f);
        osd.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideOsd);
        if (autoHide) handler.postDelayed(hideOsd, 4000);
    }

    @Override
    public void onPlaybackStateChanged(int state) {
        loading.setVisibility(state == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onPlayerError(PlaybackException e) {
        loading.setVisibility(View.GONE);
        error.setText("Chaîne indisponible pour le moment\n▲ ▼  pour changer de chaîne");
        error.setVisibility(View.VISIBLE);
        showOsd(channels.get(index), false);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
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
            case KeyEvent.KEYCODE_INFO:
                showOsd(channels.get(index), true);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
