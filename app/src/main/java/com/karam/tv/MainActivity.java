package com.karam.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {

    private ListView categoryList;
    private ListView channelList;
    private TextView title;
    private TextView status;
    private ProgressBar progress;
    private ChannelAdapter channelAdapter;
    private PlaylistRepo repo;
    private int currentCategory = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        repo = PlaylistRepo.get(this);

        categoryList = findViewById(R.id.categories);
        channelList = findViewById(R.id.channels);
        title = findViewById(R.id.title);
        status = findViewById(R.id.status);
        progress = findViewById(R.id.progress);

        List<String> labels = new ArrayList<>(Arrays.asList(PlaylistRepo.LABELS));
        categoryList.setAdapter(new ArrayAdapter<>(this, R.layout.item_category, labels));
        categoryList.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        categoryList.setOnItemClickListener((parent, view, pos, id) -> openCategory(pos, true));

        channelAdapter = new ChannelAdapter(this);
        channelList.setAdapter(channelAdapter);
        channelList.setOnItemClickListener((parent, view, pos, id) -> play(pos));
        channelList.setOnItemLongClickListener((parent, view, pos, id) -> {
            toggleFavorite(pos);
            return true;
        });

        int last = repo.prefs().getInt("lastCategory", 1);
        if (last < 0 || last >= PlaylistRepo.LABELS.length) last = 1;
        openCategory(last, true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        channelAdapter.notifyDataSetChanged(); // rafraîchit les ★
    }

    private void openCategory(int pos, boolean focusChannels) {
        currentCategory = pos;
        categoryList.setItemChecked(pos, true);
        categoryList.setSelection(pos);
        repo.prefs().edit().putInt("lastCategory", pos).apply();
        title.setText(PlaylistRepo.LABELS[pos]);
        channelAdapter.setItems(Collections.emptyList());

        if (pos == PlaylistRepo.FAVORITES) {
            List<Channel> favs = repo.favorites();
            show(favs, focusChannels, false);
            if (favs.isEmpty()) status.setText("Appui long sur une chaîne pour l'ajouter");
            return;
        }

        progress.setVisibility(View.VISIBLE);
        status.setText("Chargement…");
        final int requested = pos;
        repo.load(PlaylistRepo.PATHS[pos], new PlaylistRepo.Callback() {
            @Override
            public void onResult(List<Channel> channels, boolean fromCache) {
                if (requested != currentCategory || isFinishing()) return;
                progress.setVisibility(View.GONE);
                show(channels, focusChannels, fromCache);
            }

            @Override
            public void onError(String message) {
                if (requested != currentCategory || isFinishing()) return;
                progress.setVisibility(View.GONE);
                status.setText("Erreur : " + message);
            }
        });
    }

    private void show(List<Channel> channels, boolean focus, boolean fromCache) {
        channelAdapter.setItems(channels);
        status.setText(channels.size() + " chaînes" + (fromCache ? " (hors ligne)" : ""));
        if (focus && !channels.isEmpty()) {
            channelList.requestFocus();
            channelList.setSelection(0);
        }
    }

    private void play(int position) {
        PlaylistRepo.nowPlaying = new ArrayList<>(channelAdapter.getItems());
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_INDEX, position);
        startActivity(i);
    }

    private void toggleFavorite(int position) {
        Channel c = channelAdapter.getItem(position);
        boolean added = repo.toggleFavorite(c);
        Toast.makeText(this, (added ? "Ajoutée aux favoris : " : "Retirée des favoris : ") + c.name,
                Toast.LENGTH_SHORT).show();
        if (currentCategory == PlaylistRepo.FAVORITES) {
            List<Channel> favs = repo.favorites();
            channelAdapter.setItems(favs);
            status.setText(favs.size() + " chaînes");
            if (!favs.isEmpty()) channelList.setSelection(Math.min(position, favs.size() - 1));
        } else {
            channelAdapter.notifyDataSetChanged();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (channelList.hasFocus()) {
            categoryList.requestFocus();
        } else {
            super.onBackPressed();
        }
    }
}
