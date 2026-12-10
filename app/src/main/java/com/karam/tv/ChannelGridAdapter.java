package com.karam.tv;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deux affichages : bulles en nid d'abeille (Apple Watch) ou liste détaillée. */
final class ChannelGridAdapter extends RecyclerView.Adapter<ChannelGridAdapter.VH> {

    static final int MODE_BUBBLES = 0;
    static final int MODE_LIST = 1;

    interface Listener {
        void onClick(int position);
        void onLongClick(int position);
    }

    private static final Pattern RES = Pattern.compile("(\\d{3,4})p");

    private final LayoutInflater inflater;
    private final PlaylistRepo repo;
    private final Health health;
    private final Listener listener;
    private List<Channel> items = new ArrayList<>();
    private int mode = MODE_BUBBLES;
    private int span = 1;
    private float rowShift = 0f;

    ChannelGridAdapter(Context ctx, Listener listener) {
        this.inflater = LayoutInflater.from(ctx);
        this.repo = PlaylistRepo.get(ctx);
        this.health = Health.get(ctx);
        this.listener = listener;
    }

    void setMode(int mode, int span, float rowShift) {
        this.mode = mode;
        this.span = Math.max(1, span);
        this.rowShift = rowShift;
        notifyDataSetChanged();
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

    @Override
    public int getItemViewType(int position) {
        return mode;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == MODE_LIST ? R.layout.item_row : R.layout.item_bubble;
        return new VH(inflater.inflate(layout, parent, false), viewType);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Channel c = items.get(position);
        String clean = c.name.replaceAll("\\s*\\[.*?\\]", "");

        if (h.mode == MODE_BUBBLES) {
            h.itemView.setTranslationX((position / span) % 2 == 1 ? rowShift : 0f);
            h.name.setText(clean);
        } else {
            h.itemView.setTranslationX(0f);
            h.name.setText(clean.replaceAll("\\s*\\(\\d{3,4}p\\)", ""));
            h.number.setText(String.valueOf(position + 1));
            h.group.setText(c.group);
            h.group.setVisibility(c.group.isEmpty() ? View.GONE : View.VISIBLE);
            Matcher m = RES.matcher(c.name);
            if (m.find()) {
                int q = Integer.parseInt(m.group(1));
                h.quality.setText(q >= 2160 ? "4K" : q >= 1080 ? "FULL HD" : q >= 720 ? "HD" : q + "p");
                h.quality.setVisibility(View.VISIBLE);
            } else {
                h.quality.setVisibility(View.GONE);
            }
        }

        h.itemView.setAlpha(health.isDead(c.url) ? 0.4f : 1f);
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
        final int mode;
        final ImageView logo;
        final TextView initials, name, fav, number, group, quality;

        VH(View v, int mode) {
            super(v);
            this.mode = mode;
            logo = v.findViewById(R.id.logo);
            initials = v.findViewById(R.id.initials);
            name = v.findViewById(R.id.name);
            fav = v.findViewById(R.id.fav);
            number = v.findViewById(R.id.number);
            group = v.findViewById(R.id.group);
            quality = v.findViewById(R.id.quality);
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
                if (mode == MODE_BUBBLES) {
                    float s = focused ? 1.28f : 1f;
                    x.animate().scaleX(s).scaleY(s).translationZ(focused ? 24f : 0f)
                            .setDuration(180).setInterpolator(new OvershootInterpolator(1.4f)).start();
                    name.setTextColor(focused ? 0xFFFFFFFF : 0x80FFFFFF);
                    name.setTypeface(null, focused ? Typeface.BOLD : Typeface.NORMAL);
                } else {
                    float s = focused ? 1.03f : 1f;
                    x.animate().scaleX(s).scaleY(s).translationZ(focused ? 12f : 0f)
                            .setDuration(140).setInterpolator(new DecelerateInterpolator()).start();
                }
            });
        }
    }
}
