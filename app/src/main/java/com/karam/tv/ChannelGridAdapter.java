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
    private int span = 1;
    private float rowShift = 0f;

    /** Décalage d'une demi-bulle une ligne sur deux → nid d'abeille façon Apple Watch. */
    void setHoneycomb(int span, float rowShift) {
        this.span = Math.max(1, span);
        this.rowShift = rowShift;
    }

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
        h.itemView.setTranslationX((position / span) % 2 == 1 ? rowShift : 0f);
        h.name.setText(c.name.replaceAll("\\s*\\[.*?\\]", ""));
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
            logo.setElevation(v.getResources().getDisplayMetrics().density * 6);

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
                float s = focused ? 1.28f : 1f;
                x.animate().scaleX(s).scaleY(s).translationZ(focused ? 24f : 0f)
                        .setDuration(180)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f))
                        .start();
                name.setTextColor(focused ? 0xFFFFFFFF : 0x80FFFFFF);
                name.setTypeface(null, focused ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            });
        }
    }
}
