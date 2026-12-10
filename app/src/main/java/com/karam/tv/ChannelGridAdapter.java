package com.karam.tv;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deux affichages inspirés d'Apple TV : grille de tuiles ou liste style « Réglages ». */
final class ChannelGridAdapter extends RecyclerView.Adapter<ChannelGridAdapter.VH> {

    static final int MODE_GRID = 0;
    static final int MODE_LIST = 1;

    interface Listener {
        void onClick(int position);
        void onLongClick(int position);
        void onFocused(int position);
    }

    private static final Pattern RES = Pattern.compile("(\\d{3,4})p");

    private final LayoutInflater inflater;
    private final PlaylistRepo repo;
    private final Health health;
    private final Listener listener;
    private final float density;
    private List<Channel> items = new ArrayList<>();
    private int mode = MODE_GRID;
    private int cardWidth;

    ChannelGridAdapter(Context ctx, Listener listener) {
        this.inflater = LayoutInflater.from(ctx);
        this.repo = PlaylistRepo.get(ctx);
        this.health = Health.get(ctx);
        this.listener = listener;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.cardWidth = (int) (200 * density);
    }

    void setMode(int mode, int cardWidthPx) {
        this.mode = mode;
        this.cardWidth = cardWidthPx;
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

    static String quality(Channel c) {
        Matcher m = RES.matcher(c.name);
        if (!m.find()) return "";
        int q = Integer.parseInt(m.group(1));
        return q >= 2160 ? "4K" : q >= 1080 ? "FULL HD" : q >= 720 ? "HD" : "SD";
    }

    static String cleanName(Channel c) {
        return c.name.replaceAll("\\s*\\[.*?\\]", "").replaceAll("\\s*\\(\\d{3,4}p\\)", "").trim();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        boolean list = viewType == MODE_LIST;
        View v = inflater.inflate(list ? R.layout.item_row : R.layout.item_tile, parent, false);
        if (!list) {
            View card = v.findViewById(R.id.card);
            ViewGroup.LayoutParams lp = card.getLayoutParams();
            lp.width = cardWidth;
            lp.height = cardWidth * 9 / 16;
            card.setLayoutParams(lp);
            View name = v.findViewById(R.id.name);
            ViewGroup.LayoutParams np = name.getLayoutParams();
            np.width = cardWidth;
            name.setLayoutParams(np);
        }
        return new VH(v, viewType);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Channel c = items.get(position);
        h.name.setText(cleanName(c));
        if (h.mode == MODE_LIST) {
            h.number.setText(String.valueOf(position + 1));
            String q = quality(c);
            h.quality.setText(q);
            h.quality.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        }
        h.itemView.setAlpha(health.isDead(c.url) ? 0.4f : 1f);
        h.fav.setVisibility(repo.isFavorite(c) ? View.VISIBLE : View.GONE);
        h.initials.setText(Bubbles.initials(c.name));
        h.initials.setVisibility(View.VISIBLE);
        h.logo.setBackground(Bubbles.colorful(c.name, h.radius));
        LogoLoader.get().load(c.logo, h.logo, ok -> {
            if (ok) {
                h.initials.setVisibility(View.GONE);
                h.logo.setBackground(Bubbles.light(h.radius));
            }
        });
    }

    final class VH extends RecyclerView.ViewHolder {
        final int mode;
        final float radius;
        final View card, glare;
        final ImageView logo;
        final TextView initials, name, fav, number, quality;

        VH(View v, int mode) {
            super(v);
            this.mode = mode;
            this.radius = (mode == MODE_LIST ? 8 : 14) * density;
            card = v.findViewById(R.id.card);
            glare = v.findViewById(R.id.glare);
            logo = v.findViewById(R.id.logo);
            initials = v.findViewById(R.id.initials);
            name = v.findViewById(R.id.name);
            fav = v.findViewById(R.id.fav);
            number = v.findViewById(R.id.number);
            quality = v.findViewById(R.id.quality);
            logo.setClipToOutline(true);
            logo.setElevation((mode == MODE_LIST ? 2 : 6) * density);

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
                if (mode == MODE_GRID) {
                    float s = focused ? 1.14f : 1f;
                    card.animate().scaleX(s).scaleY(s).translationY(focused ? -6 * density : 0f)
                            .setDuration(200).setInterpolator(new DecelerateInterpolator(1.6f)).start();
                    logo.animate().translationZ(focused ? 26 * density : 0f).setDuration(200).start();
                    glare.setVisibility(focused ? View.VISIBLE : View.INVISIBLE);
                    name.setTextColor(focused ? 0xFFFFFFFF : 0x80FFFFFF);
                    name.animate().translationY(focused ? 10 * density : 0f).setDuration(200).start();
                } else {
                    float s = focused ? 1.035f : 1f;
                    x.animate().scaleX(s).scaleY(s).translationZ(focused ? 14 * density : 0f)
                            .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                    name.setTextColor(focused ? 0xFF1C1C1E : 0xFFFFFFFF);
                    number.setTextColor(focused ? 0x991C1C1E : 0x80FFFFFF);
                }
                if (focused) {
                    int p = getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) listener.onFocused(p);
                }
            });
        }
    }
}
