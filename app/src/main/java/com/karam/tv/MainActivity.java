package com.karam.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int DIALOG_THEME = android.R.style.Theme_Material_Dialog_Alert;
    private static final int AUTO_CHECK_MAX = 1500;

    private RecyclerView grid;
    private GridLayoutManager layoutManager;
    private ChannelGridAdapter adapter;
    private LinearLayout chips;
    private View chipScroll;
    private EditText search;
    private TextView status, empty, updateBanner, categoryTitle, viewToggle;
    private ProgressBar progress;
    private PlaylistRepo repo;
    private Health health;
    private SharedPreferences prefs;

    private final List<TextView> chipViews = new ArrayList<>();
    private List<Channel> loaded = new ArrayList<>();
    private int current = -1;
    private String statusSuffix = "";
    private String checkStatus = "";
    private boolean chipsVisible = true;
    private long lastUpdateCheck = 0;
    private int gridSpan = 4;
    private int cardWidth = 0;
    private View preview;
    private android.widget.ImageView previewLogo;
    private TextView previewInitials, previewName, previewNumber, previewQuality, previewFav, previewGroup;
    private final android.graphics.drawable.GradientDrawable backdrop =
            new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF0A2A5E, 0xFF05070B, 0xFF05070B});
    private int backdropColor = 0xFF0A2A5E;
    private android.animation.ValueAnimator backdropAnim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        repo = PlaylistRepo.get(this);
        health = Health.get(this);
        prefs = repo.prefs();

        grid = findViewById(R.id.grid);
        chips = findViewById(R.id.chips);
        chipScroll = findViewById(R.id.chip_scroll);
        search = findViewById(R.id.search);
        status = findViewById(R.id.status);
        empty = findViewById(R.id.empty);
        progress = findViewById(R.id.progress);
        updateBanner = findViewById(R.id.update_banner);
        categoryTitle = findViewById(R.id.category_title);
        viewToggle = findViewById(R.id.view_toggle);
        TextView version = findViewById(R.id.version);
        version.setText("v" + BuildConfig.VERSION_NAME);

        // Grille Apple TV : tuiles 16:9, 4 colonnes sur une TV 1080p.
        DisplayMetrics m = getResources().getDisplayMetrics();
        float availDp = m.widthPixels / m.density - 96;
        gridSpan = Math.max(3, (int) (availDp / 220));
        cardWidth = (int) ((availDp / gridSpan - 34) * m.density);

        findViewById(R.id.backdrop).setBackground(backdrop);
        preview = findViewById(R.id.preview);
        previewLogo = findViewById(R.id.preview_logo);
        previewInitials = findViewById(R.id.preview_initials);
        previewName = findViewById(R.id.preview_name);
        previewNumber = findViewById(R.id.preview_number);
        previewQuality = findViewById(R.id.preview_quality);
        previewFav = findViewById(R.id.preview_fav);
        previewGroup = findViewById(R.id.preview_group);
        previewLogo.setClipToOutline(true);

        layoutManager = new GridLayoutManager(this, gridSpan);
        grid.setLayoutManager(layoutManager);
        grid.setItemAnimator(null);
        adapter = new ChannelGridAdapter(this, new ChannelGridAdapter.Listener() {
            @Override public void onClick(int position) { play(position); }
            @Override public void onLongClick(int position) { showChannelMenu(position); }
            @Override public void onFocused(int position) { onChannelFocused(position); }
        });
        grid.setAdapter(adapter);
        applyViewMode();

        // Les catégories se cachent quand on descend, reviennent en haut.
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                int first = layoutManager.findFirstVisibleItemPosition();
                if (first == 0) setChipsVisible(true);
                else if (first >= layoutManager.getSpanCount() * 2) setChipsVisible(false);
            }
        });

        buildChips();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { applyFilter(false); }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard();
            focusFirst();
            return true;
        });

        viewToggle.setOnClickListener(v -> toggleViewMode());
        findViewById(R.id.settings).setOnClickListener(v -> showSettings());
        updateBanner.setOnClickListener(v -> Updater.install(this));

        playSplash(savedInstanceState == null);
        animateHeaderLogo();

        int last = Category.indexOf(prefs.getString("lastCategory", "nilesat"));
        openCategory(last < 0 ? 2 : last, true);

        // Reprendre la dernière chaîne au démarrage (option).
        if (savedInstanceState == null && prefs.getBoolean("resumeLast", false)) {
            List<Channel> recents = repo.recents();
            if (!recents.isEmpty()) {
                PlaylistRepo.nowPlaying = recents;
                startActivity(new Intent(this, PlayerActivity.class).putExtra(PlayerActivity.EXTRA_INDEX, 0));
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (current >= 0) {
            String id = Category.ALL[current].id;
            if (Category.RECENTS.equals(id)) loaded = repo.recents();
            if (Category.RECENTS.equals(id) || Category.FAVORITES.equals(id)) applyFilter(false);
        }
        adapter.notifyDataSetChanged(); // rafraîchit ★ et chaînes HS
        long now = System.currentTimeMillis();
        if (now - lastUpdateCheck > 10 * 60 * 1000L) {
            lastUpdateCheck = now;
            Updater.check(this, versionName -> {
                updateBanner.setText("✨  Nouvelle version " + versionName + " disponible — OK pour mettre à jour");
                updateBanner.setVisibility(View.VISIBLE);
                setChipsVisible(true);
                updateBanner.requestFocus();
            }, null);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        health.cancel();
    }

    // ---------- Écran d'ouverture animé ----------

    private void playSplash(boolean animate) {
        View splash = findViewById(R.id.splash);
        if (!animate) {
            splash.setVisibility(View.GONE);
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        View logo = findViewById(R.id.splash_logo);
        View glow = findViewById(R.id.splash_glow);
        View title = findViewById(R.id.splash_title);
        View sub = findViewById(R.id.splash_sub);
        playIntroSound();

        logo.setScaleX(0.4f); logo.setScaleY(0.4f); logo.setAlpha(0f); logo.setRotation(-12f);
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setDuration(700)
                .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();

        glow.setAlpha(0f); glow.setScaleX(0.5f); glow.setScaleY(0.5f);
        glow.animate().alpha(1f).scaleX(1.1f).scaleY(1.1f).setStartDelay(150).setDuration(800)
                .withEndAction(() -> {
                    android.animation.ObjectAnimator pulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(glow,
                            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1.1f, 1.35f),
                            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.1f, 1.35f),
                            android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.55f));
                    pulse.setDuration(600);
                    pulse.setRepeatCount(1);
                    pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                    pulse.start();
                }).start();

        title.setAlpha(0f); title.setTranslationY(28 * d);
        title.animate().alpha(1f).translationY(0f).setStartDelay(380).setDuration(550)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        sub.setAlpha(0f); sub.setTranslationY(18 * d);
        sub.animate().alpha(1f).translationY(0f).setStartDelay(600).setDuration(500)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();

        splash.animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setStartDelay(2000).setDuration(450)
                .withEndAction(() -> splash.setVisibility(View.GONE)).start();
    }

    /** « ta-doum » + phrase d'oud, joué à l'ouverture (désactivable dans ⚙). */
    private void playIntroSound() {
        if (!prefs.getBoolean("introSound", true)) return;
        try {
            android.media.MediaPlayer mp = android.media.MediaPlayer.create(this, R.raw.intro);
            if (mp == null) return;
            mp.setOnCompletionListener(android.media.MediaPlayer::release);
            mp.start();
        } catch (Exception ignored) {
            // pas de son, tant pis
        }
    }

    /** Logo d'en-tête vivant : ondes « en direct » qui pulsent + petit battement régulier. */
    private void animateHeaderLogo() {
        View w1 = findViewById(R.id.header_wave1);
        View w2 = findViewById(R.id.header_wave2);
        View logo = findViewById(R.id.header_logo);
        for (int i = 0; i < 2; i++) {
            android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(i == 0 ? w1 : w2, View.ALPHA, 0.2f, 1f);
            a.setDuration(1200);
            a.setStartDelay(i * 350L);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            a.start();
        }
        android.animation.ObjectAnimator beat = android.animation.ObjectAnimator.ofPropertyValuesHolder(logo,
                android.animation.PropertyValuesHolder.ofKeyframe(View.SCALE_X,
                        android.animation.Keyframe.ofFloat(0f, 1f), android.animation.Keyframe.ofFloat(0.8f, 1f),
                        android.animation.Keyframe.ofFloat(0.87f, 1.12f), android.animation.Keyframe.ofFloat(0.94f, 0.97f),
                        android.animation.Keyframe.ofFloat(1f, 1f)),
                android.animation.PropertyValuesHolder.ofKeyframe(View.SCALE_Y,
                        android.animation.Keyframe.ofFloat(0f, 1f), android.animation.Keyframe.ofFloat(0.8f, 1f),
                        android.animation.Keyframe.ofFloat(0.87f, 1.12f), android.animation.Keyframe.ofFloat(0.94f, 0.97f),
                        android.animation.Keyframe.ofFloat(1f, 1f)));
        beat.setDuration(6000);
        beat.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        beat.start();
    }

    // ---------- Affichage grille / liste ----------

    private int viewMode() {
        return prefs.getInt("viewMode", ChannelGridAdapter.MODE_GRID);
    }

    private void toggleViewMode() {
        int next = viewMode() == ChannelGridAdapter.MODE_LIST
                ? ChannelGridAdapter.MODE_GRID : ChannelGridAdapter.MODE_LIST;
        prefs.edit().putInt("viewMode", next).apply();
        applyViewMode();
    }

    private void applyViewMode() {
        boolean list = viewMode() == ChannelGridAdapter.MODE_LIST;
        layoutManager.setSpanCount(list ? 1 : gridSpan);
        preview.setVisibility(list ? View.VISIBLE : View.GONE);
        adapter.setMode(list ? ChannelGridAdapter.MODE_LIST : ChannelGridAdapter.MODE_GRID, cardWidth);
        viewToggle.setText(list ? "▦  Grille" : "☰  Liste");
        if (list && adapter.getItemCount() > 0) onChannelFocused(0);
    }

    // ---------- Fond teinté + aperçu (style Apple TV) ----------

    private void onChannelFocused(int position) {
        if (position < 0 || position >= adapter.getItemCount()) return;
        Channel c = adapter.getItem(position);
        tintBackdrop(colorFor(c));
        if (preview.getVisibility() != View.VISIBLE) return;
        float r = 20 * getResources().getDisplayMetrics().density;
        previewName.setText(ChannelGridAdapter.cleanName(c));
        previewNumber.setText("N° " + (position + 1));
        String q = ChannelGridAdapter.quality(c);
        previewQuality.setText(q);
        previewQuality.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        previewFav.setVisibility(repo.isFavorite(c) ? View.VISIBLE : View.GONE);
        previewGroup.setText(c.group);
        previewInitials.setText(Bubbles.initials(c.name));
        previewInitials.setVisibility(View.VISIBLE);
        previewLogo.setBackground(Bubbles.colorful(c.name, r));
        LogoLoader.get().load(c.logo, previewLogo, ok -> {
            if (ok) {
                previewInitials.setVisibility(View.GONE);
                previewLogo.setBackground(Bubbles.light(r));
            }
        });
    }

    private int colorFor(Channel c) {
        android.graphics.Bitmap b = LogoLoader.get().cached(c.logo);
        if (b != null) {
            int px = android.graphics.Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0);
            float[] hsv = new float[3];
            android.graphics.Color.colorToHSV(px | 0xFF000000, hsv);
            if (android.graphics.Color.alpha(px) > 40 && hsv[1] > 0.18f) return Bubbles.backdrop(px);
        }
        return Bubbles.backdrop(Bubbles.accent(c.name));
    }

    private void tintBackdrop(int target) {
        if (backdropAnim != null) backdropAnim.cancel();
        backdropAnim = android.animation.ValueAnimator.ofObject(
                new android.animation.ArgbEvaluator(), backdropColor, target);
        backdropAnim.setDuration(500);
        backdropAnim.addUpdateListener(a -> {
            backdropColor = (int) a.getAnimatedValue();
            backdrop.setColors(new int[]{backdropColor, 0xFF070A10, 0xFF05070B});
        });
        backdropAnim.start();
    }

    private void setChipsVisible(boolean visible) {
        if (chipsVisible == visible) return;
        chipsVisible = visible;
        chipScroll.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // ---------- Catégories ----------

    private void buildChips() {
        for (int i = 0; i < Category.ALL.length; i++) {
            TextView chip = (TextView) getLayoutInflater().inflate(R.layout.chip, chips, false);
            chip.setText(Category.ALL[i].label);
            final int idx = i;
            chip.setOnClickListener(v -> onChipClick(idx));
            if (Category.CUSTOM.equals(Category.ALL[i].id)) {
                chip.setOnLongClickListener(v -> {
                    showCustomDialog();
                    return true;
                });
            }
            chips.addView(chip);
            chipViews.add(chip);
        }
    }

    private void onChipClick(int idx) {
        if (Category.CUSTOM.equals(Category.ALL[idx].id) && repo.customUrl().isEmpty()) {
            showCustomDialog();
            return;
        }
        openCategory(idx, true);
    }

    private void openCategory(int idx, boolean focusGrid) {
        health.cancel();
        checkStatus = "";
        current = idx;
        for (int i = 0; i < chipViews.size(); i++) chipViews.get(i).setSelected(i == idx);
        Category c = Category.ALL[idx];
        prefs.edit().putString("lastCategory", c.id).apply();
        categoryTitle.setText(c.label.replaceAll("^\\W+\\s*", ""));
        setChipsVisible(true);

        loaded = new ArrayList<>();
        adapter.setItems(loaded);
        empty.setVisibility(View.GONE);
        statusSuffix = "";

        if (Category.FAVORITES.equals(c.id) || Category.RECENTS.equals(c.id)) {
            boolean fav = Category.FAVORITES.equals(c.id);
            loaded = fav ? repo.favorites() : repo.recents();
            applyFilter(focusGrid);
            if (loaded.isEmpty()) {
                showEmpty(fav ? "Appui long sur OK sur une chaîne → « Ajouter aux favoris » ★"
                        : "Les chaînes que tu regardes apparaîtront ici");
            }
            return;
        }
        if (Category.CUSTOM.equals(c.id) && repo.customUrl().isEmpty()) {
            showEmpty("Appui long sur « Ma liste » pour ajouter ta playlist M3U");
            return;
        }

        progress.setVisibility(View.VISIBLE);
        status.setText(c.isMerged() ? "Chargement des listes…" : "Chargement…");
        final int requested = idx;
        repo.load(c, new PlaylistRepo.Callback() {
            @Override
            public void onResult(List<Channel> channels, boolean fromCache) {
                if (requested != current || isFinishing()) return;
                progress.setVisibility(View.GONE);
                loaded = channels;
                statusSuffix = fromCache ? " · hors ligne" : "";
                applyFilter(focusGrid);
                if (prefs.getBoolean("autoCheck", true) && channels.size() <= AUTO_CHECK_MAX) {
                    startCheck();
                }
            }

            @Override
            public void onError(String message) {
                if (requested != current || isFinishing()) return;
                progress.setVisibility(View.GONE);
                status.setText("");
                showEmpty("Impossible de charger : " + message);
            }
        });
    }

    // ---------- Vérification des chaînes ----------

    private void startCheck() {
        if (loaded.isEmpty()) return;
        final int requested = current;
        health.check(loaded, new Health.Listener() {
            @Override
            public void onProgress(int done, int total, int dead) {
                if (requested != current) return;
                checkStatus = "  ·  vérif. " + done + "/" + total + (dead > 0 ? " · " + dead + " HS" : "");
                updateStatus();
            }

            @Override
            public void onDone(int dead) {
                if (requested != current) return;
                checkStatus = dead > 0 ? "  ·  " + dead + " HS retirées" : "  ·  ✓ vérifiées";
                refreshKeepingFocus();
            }
        });
    }

    // ---------- Filtre (HS, masquées, recherche) ----------

    private void applyFilter(boolean focus) {
        String q = normalize(search.getText().toString());
        boolean hideDead = prefs.getBoolean("hideDead", true);
        List<Channel> shown = new ArrayList<>();
        for (Channel c : loaded) {
            if (health.isHidden(c.url)) continue;
            if (hideDead && health.isDead(c.url)) continue;
            if (!q.isEmpty() && !normalize(c.name).contains(q) && !normalize(c.group).contains(q)) continue;
            shown.add(c);
        }
        adapter.setItems(shown);
        updateStatus();
        if (shown.isEmpty() && !loaded.isEmpty()) {
            showEmpty(q.isEmpty() ? "Aucune chaîne disponible ici pour le moment"
                    : "Aucune chaîne « " + search.getText() + " » ici — essaie 🌍 Toutes");
        } else if (!shown.isEmpty()) {
            empty.setVisibility(View.GONE);
        }
        if (focus && !shown.isEmpty()) focusFirst();
    }

    private void updateStatus() {
        status.setText(adapter.getItemCount() + " chaînes" + statusSuffix + checkStatus);
    }

    private void refreshKeepingFocus() {
        View focused = grid.getFocusedChild();
        Channel keep = null;
        if (focused != null) {
            int p = grid.getChildAdapterPosition(focused);
            if (p != RecyclerView.NO_POSITION && p < adapter.getItemCount()) keep = adapter.getItem(p);
        }
        applyFilter(false);
        if (keep == null) return;
        List<Channel> items = adapter.getItems();
        int idx = 0;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).url.equals(keep.url)) {
                idx = i;
                break;
            }
        }
        final int target = idx;
        grid.scrollToPosition(target);
        grid.post(() -> {
            View v = layoutManager.findViewByPosition(target);
            if (v != null) v.requestFocus();
        });
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase().replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private void showEmpty(String text) {
        empty.setText(text);
        empty.setVisibility(View.VISIBLE);
    }

    private void focusFirst() {
        grid.scrollToPosition(0);
        grid.post(() -> {
            View v = layoutManager.findViewByPosition(0);
            if (v != null) v.requestFocus();
        });
    }

    // ---------- Actions sur une chaîne ----------

    private void play(int position) {
        Channel picked = adapter.getItem(position);
        if (Official.is(picked)) {
            repo.addRecent(picked);
            Official.open(this, picked);
            return;
        }
        PlaylistRepo.nowPlaying = new ArrayList<>(adapter.getItems());
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_INDEX, position);
        startActivity(i);
    }

    private void showChannelMenu(int position) {
        Channel c = adapter.getItem(position);
        boolean fav = repo.isFavorite(c);
        String[] items = {
                "▶   Regarder",
                fav ? "☆   Retirer des favoris" : "★   Ajouter aux favoris",
                "🚫   Masquer cette chaîne"
        };
        new AlertDialog.Builder(this, DIALOG_THEME)
                .setTitle(c.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        play(position);
                    } else if (which == 1) {
                        toggleFavorite(position);
                    } else {
                        health.hide(c.url);
                        Toast.makeText(this, "Chaîne masquée (Réglages ⚙ pour la réafficher)", Toast.LENGTH_SHORT).show();
                        refreshKeepingFocus();
                    }
                })
                .show();
    }

    private void toggleFavorite(int position) {
        Channel c = adapter.getItem(position);
        boolean added = repo.toggleFavorite(c);
        Toast.makeText(this, (added ? "★ Ajoutée aux favoris : " : "Retirée des favoris : ") + c.name,
                Toast.LENGTH_SHORT).show();
        if (Category.FAVORITES.equals(Category.ALL[current].id)) {
            loaded = repo.favorites();
            applyFilter(false);
        } else {
            adapter.notifyItemChanged(position);
        }
    }

    // ---------- Réglages ----------

    private void showSettings() {
        boolean list = viewMode() == ChannelGridAdapter.MODE_LIST;
        boolean hideDead = prefs.getBoolean("hideDead", true);
        boolean autoCheck = prefs.getBoolean("autoCheck", true);
        boolean resume = prefs.getBoolean("resumeLast", false);
        boolean sound = prefs.getBoolean("introSound", true);
        int masked = health.hiddenCount() + health.deadCount();
        String[] items = {
                "Affichage : " + (list ? "☰ Liste" : "▦ Grille"),
                "Masquer les chaînes qui ne marchent pas : " + (hideDead ? "Oui" : "Non"),
                "Vérifier les chaînes de cette catégorie maintenant",
                "Vérification automatique à l'ouverture : " + (autoCheck ? "Oui" : "Non"),
                "Reprendre la dernière chaîne au démarrage : " + (resume ? "Oui" : "Non"),
                "Réafficher les chaînes masquées / HS (" + masked + ")",
                "Ma liste M3U…",
                "Rechercher une mise à jour (v" + BuildConfig.VERSION_NAME + ")",
                "Son d'ouverture : " + (sound ? "Oui" : "Non")
        };
        new AlertDialog.Builder(this, DIALOG_THEME)
                .setTitle("⚙   Réglages")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            toggleViewMode();
                            break;
                        case 1:
                            prefs.edit().putBoolean("hideDead", !hideDead).apply();
                            applyFilter(false);
                            break;
                        case 2:
                            Toast.makeText(this, "Vérification en cours…", Toast.LENGTH_SHORT).show();
                            startCheck();
                            break;
                        case 3:
                            prefs.edit().putBoolean("autoCheck", !autoCheck).apply();
                            break;
                        case 4:
                            prefs.edit().putBoolean("resumeLast", !resume).apply();
                            break;
                        case 5:
                            health.resetAll();
                            checkStatus = "";
                            applyFilter(false);
                            Toast.makeText(this, "Toutes les chaînes sont réaffichées", Toast.LENGTH_SHORT).show();
                            break;
                        case 6:
                            showCustomDialog();
                            break;
                        case 8:
                            prefs.edit().putBoolean("introSound", !sound).apply();
                            break;
                        default:
                            Updater.check(this, versionName -> Updater.install(this),
                                    () -> Toast.makeText(this, "Tu as déjà la dernière version ✓",
                                            Toast.LENGTH_SHORT).show());
                            break;
                    }
                })
                .show();
    }

    private void showCustomDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…/ma-playlist.m3u");
        input.setText(repo.customUrl());
        new AlertDialog.Builder(this, DIALOG_THEME)
                .setTitle("Ma liste M3U")
                .setMessage("Colle l'adresse d'une playlist M3U (la tienne ou celle de ton abonnement).")
                .setView(input)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String url = input.getText().toString().trim();
                    repo.setCustomUrl(url);
                    if (!url.isEmpty()) openCategory(Category.indexOf(Category.CUSTOM), true);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if ((grid.hasFocus() || search.hasFocus()) && current >= 0) {
            setChipsVisible(true);
            grid.scrollToPosition(0);
            TextView chip = chipViews.get(current);
            chip.post(chip::requestFocus);
        } else if (search.getText().length() > 0) {
            search.setText("");
        } else {
            super.onBackPressed();
        }
    }
}
