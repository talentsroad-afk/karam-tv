package com.karam.tv;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class ChannelAdapter extends BaseAdapter {

    private final LayoutInflater inflater;
    private final PlaylistRepo repo;
    private List<Channel> items = new ArrayList<>();

    ChannelAdapter(Context ctx) {
        inflater = LayoutInflater.from(ctx);
        repo = PlaylistRepo.get(ctx);
    }

    void setItems(List<Channel> list) {
        items = new ArrayList<>(list);
        notifyDataSetChanged();
    }

    List<Channel> getItems() {
        return items;
    }

    @Override public int getCount() { return items.size(); }
    @Override public Channel getItem(int position) { return items.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder h;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_channel, parent, false);
            h = new Holder();
            h.number = convertView.findViewById(R.id.number);
            h.logo = convertView.findViewById(R.id.logo);
            h.name = convertView.findViewById(R.id.name);
            h.group = convertView.findViewById(R.id.group);
            convertView.setTag(h);
        } else {
            h = (Holder) convertView.getTag();
        }
        Channel c = items.get(position);
        h.number.setText(String.valueOf(position + 1));
        h.name.setText(repo.isFavorite(c) ? "★ " + c.name : c.name);
        h.group.setText(c.group);
        h.group.setVisibility(c.group.isEmpty() ? View.GONE : View.VISIBLE);
        LogoLoader.get().load(c.logo, h.logo);
        return convertView;
    }

    private static final class Holder {
        TextView number, name, group;
        ImageView logo;
    }
}
