package com.karam.tv;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Grille de bulles rondes qui grossissent au focus (style Apple Watch). */
final class ChannelGridAdapter extends RecyclerView.Adapter<ChannelGridAdapter.VH> {

    interface Listener {
        void onClick(int position);
        void onLongClick(int position);
    }

    private final LayoutInflater inflater;
    private final PlaylistRepo repo;
    private final Listener listener;
    private List<Channel> items = new ArrayList<>();

    ChannelGridAdapter(Context ctx, Listener listener) {
        this.inflater = LayoutInflater.from(ctx);
        this.repo = PlaylistRepo.get(ctx);
        this.listener = listener;
    }

    void setItems(List<Channel> list) {
        items = new ArrayList<>(list);
        notifyDataSetChanged();
    }

    List<Channel> getItems() {
        return items;
    }

    Channel getItem(int position) {
        return items.get(position);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(inflater.inflate(R.layout.item_bubble, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Channel c = items.get(position);
        h.name.setText(c.name);
        h.fav.setVisibility(repo.isFavorite(c) ? View.VISIBLE : View.GONE);
        h.initials.setText(Bubbles.initials(c.name));
        h.initials.setVisibility(View.VISIBLE);
        h.logo.setBackground(Bubbles.colorful(c.name));
        LogoLoader.get().load(c.logo, h.logo, ok -> {
            if (ok) {
                h.initials.setVisibility(View.GONE);
                h.logo.setBackground(Bubbles.light());
            }
        });
    }

    final class VH extends RecyclerView.ViewHolder {
        final ImageView logo;
        final TextView initials, name, fav;

        VH(View v) {
            super(v);
            logo = v.findViewById(R.id.logo);
            initials = v.findViewById(R.id.initials);
            name = v.findViewById(R.id.name);
            fav = v.findViewById(R.id.fav);
            logo.setClipToOutline(true);

            v.setOnClickListener(x -> {
                int p = getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) listener.onClick(p);
            });
            v.setOnLongClickListener(x -> {
                int p = getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) listener.onLongClick(p);
                return true;
            });
            v.setOnFocusChangeListener((x, focused) -> {
                float s = focused ? 1.22f : 1f;
                x.animate().scaleX(s).scaleY(s).translationZ(focused ? 16f : 0f)
                        .setDuration(160).start();
                name.setTextColor(focused ? 0xFFFFFFFF : 0x99FFFFFF);
            });
        }
    }
}
