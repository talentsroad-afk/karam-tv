package com.karam.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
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

    private RecyclerView grid;
    private GridLayoutManager layoutManager;
    private ChannelGridAdapter adapter;
    private LinearLayout chips;
    private EditText search;
    private TextView status, empty, updateBanner;
    private ProgressBar progress;
    private PlaylistRepo repo;

    private final List<TextView> chipViews = new ArrayList<>();
    private List<Channel> loaded = new ArrayList<>();
    private int current = -1;
    private String statusSuffix = "";
    private View chipScroll;
    private TextView categoryTitle;
    private boolean chipsVisible = true;
    private long lastUpdateCheck = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        repo = PlaylistRepo.get(this);

        grid = findViewById(R.id.grid);
        chips = findViewById(R.id.chips);
        search = findViewById(R.id.search);
        status = findViewById(R.id.status);
        empty = findViewById(R.id.empty);
        progress = findViewById(R.id.progress);
        updateBanner = findViewById(R.id.update_banner);
        TextView version = findViewById(R.id.version);
        version.setText("v" + BuildConfig.VERSION_NAME);

        chipScroll = findViewById(R.id.chip_scroll);
        categoryTitle = findViewById(R.id.category_title);

        // Nid d'abeille : span bulles + une demi-bulle de décalage sur les lignes impaires.
        DisplayMetrics m = getResources().getDisplayMetrics();
        int span = computeSpan();
        float usable = m.widthPixels - 96 * m.density;
        float cell = usable / (span + 0.5f);
        grid.setPadding(0, grid.getPaddingTop(), (int) (cell / 2), grid.getPaddingBottom());

        layoutManager = new GridLayoutManager(this, span);
        grid.setLayoutManager(layoutManager);
        grid.setItemAnimator(null);
        adapter = new ChannelGridAdapter(this, new ChannelGridAdapter.Listener() {
            @Override public void onClick(int position) { play(position); }
            @Override public void onLongClick(int position) { toggleFavorite(position); }
        });
        adapter.setHoneycomb(span, cell / 2);
        grid.setAdapter(adapter);

        // Les catégories se cachent quand on descend dans la grille, reviennent en haut.
        final int hideAfter = span * 2;
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                int first = layoutManager.findFirstVisibleItemPosition();
                if (first == 0) setChipsVisible(true);
                else if (first >= hideAfter) setChipsVisible(false);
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

        updateBanner.setOnClickListener(v -> Updater.install(this));

        int last = Category.indexOf(repo.prefs().getString("lastCategory", "nilesat"));
        openCategory(last < 0 ? 1 : last, true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        adapter.notifyDataSetChanged(); // rafraîchit les ★
        long now = System.currentTimeMillis();
        if (now - lastUpdateCheck > 10 * 60 * 1000L) {
            lastUpdateCheck = now;
            Updater.check(this, versionName -> {
                updateBanner.setText("✨  Nouvelle version " + versionName + " disponible — OK pour mettre à jour");
                updateBanner.setVisibility(View.VISIBLE);
                setChipsVisible(true);
                updateBanner.requestFocus();
            });
        }
    }

    private void setChipsVisible(boolean visible) {
        if (chipsVisible == visible) return;
        chipsVisible = visible;
        chipScroll.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private int computeSpan() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        float widthDp = m.widthPixels / m.density;
        return Math.max(4, (int) ((widthDp - 96) / 160));
    }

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
        current = idx;
        for (int i = 0; i < chipViews.size(); i++) chipViews.get(i).setSelected(i == idx);
        Category c = Category.ALL[idx];
        repo.prefs().edit().putString("lastCategory", c.id).apply();
        categoryTitle.setText(c.label.replaceAll("^\\W+\\s*", ""));
        setChipsVisible(true);

        loaded = new ArrayList<>();
        adapter.setItems(loaded);
        empty.setVisibility(View.GONE);
        statusSuffix = "";

        if (Category.FAVORITES.equals(c.id)) {
            loaded = repo.favorites();
            applyFilter(focusGrid);
            if (loaded.isEmpty()) showEmpty("Appui long sur OK sur une chaîne pour l'ajouter ici ★");
            return;
        }
        if (Category.CUSTOM.equals(c.id) && repo.customUrl().isEmpty()) {
            showEmpty("Appui long sur « Ma liste » pour ajouter ta playlist M3U");
            return;
        }

        progress.setVisibility(View.VISIBLE);
        status.setText(c.isMerged() ? "Chargement des chaînes arabes…" : "Chargement…");
        final int requested = idx;
        repo.load(c, new PlaylistRepo.Callback() {
            @Override
            public void onResult(List<Channel> channels, boolean fromCache) {
                if (requested != current || isFinishing()) return;
                progress.setVisibility(View.GONE);
                loaded = channels;
                statusSuffix = fromCache ? " · hors ligne" : "";
                applyFilter(focusGrid);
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

    private void applyFilter(boolean focus) {
        String q = normalize(search.getText().toString());
        List<Channel> shown;
        if (q.isEmpty()) {
            shown = loaded;
        } else {
            shown = new ArrayList<>();
            for (Channel c : loaded) {
                if (normalize(c.name).contains(q) || normalize(c.group).contains(q)) shown.add(c);
            }
        }
        adapter.setItems(shown);
        status.setText(shown.size() + " chaînes" + statusSuffix);
        if (shown.isEmpty() && !loaded.isEmpty()) {
            showEmpty("Aucune chaîne « " + search.getText() + " » ici — essaie 🌍 Toutes");
        } else if (!shown.isEmpty()) {
            empty.setVisibility(View.GONE);
        }
        if (focus && !shown.isEmpty()) focusFirst();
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

    private void play(int position) {
        PlaylistRepo.nowPlaying = new ArrayList<>(adapter.getItems());
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_INDEX, position);
        startActivity(i);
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

    private void showCustomDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…/ma-playlist.m3u");
        input.setText(repo.customUrl());
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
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
        if (grid.hasFocus() && current >= 0) {
            setChipsVisible(true);
            grid.scrollToPosition(0);
            chipViews.get(current).post(() -> chipViews.get(current).requestFocus());
        } else if (search.hasFocus() && current >= 0) {
            chipViews.get(current).requestFocus();
        } else if (search.getText().length() > 0) {
            search.setText("");
        } else {
            super.onBackPressed();
        }
    }
}
