package com.roamcity.ai.ui.discover;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SpotAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public interface Listener {
        void onSpotClick(Spot spot, View sharedImage);
        void onFavClick(Spot spot);
    }

    public static final int TYPE_HEADER = 0;
    public static final int TYPE_SPOT = 1;

    private final Context ctx;
    private final Listener listener;
    private View headerView;
    private List<Spot> items = new ArrayList<>();
    private Set<String> favIds = new HashSet<>();

    public SpotAdapter(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
        setHasStableIds(true);
    }

    public void setHeaderView(View headerView) {
        this.headerView = headerView;
        notifyDataSetChanged();
    }

    public boolean hasHeader() {
        return headerView != null;
    }

    public void submit(List<Spot> list, Set<String> favs) {
        this.items = new ArrayList<>(list);
        this.favIds = favs != null ? new HashSet<>(favs) : new HashSet<>();
        notifyDataSetChanged();
    }

    public void updateFavorites(Set<String> favs) {
        this.favIds = favs != null ? new HashSet<>(favs) : new HashSet<>();
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (headerView != null && position == 0) return TYPE_HEADER;
        return TYPE_SPOT;
    }

    @Override
    public long getItemId(int position) {
        if (headerView != null && position == 0) return 0L;
        int idx = headerView != null ? position - 1 : position;
        Spot s = items.get(idx);
        return s.id != null ? (long) s.id.hashCode() & 0xffffffffL : (idx + 1L);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(headerView);
        }
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_spot_card, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (getItemViewType(position) == TYPE_HEADER) return;
        Holder h = (Holder) holder;
        Spot s = items.get(headerView != null ? position - 1 : position);

        ImageLoader.loadThumb(ctx, s.getAssetSceneUri(), h.ivCover, 420, 320);
        h.tvCat.setText(s.category);
        h.tvCity.setText(s.city);
        h.tvRating.setText("★ " + s.rating);
        h.tvTitle.setText(s.name);
        h.tvDesc.setText(s.description);
        if (s.tags != null && !s.tags.isEmpty()) {
            h.tvTag.setVisibility(View.VISIBLE);
            h.tvTag.setText("#" + s.tags.get(0));
        } else {
            h.tvTag.setVisibility(View.GONE);
        }
        String viewsTxt = s.views >= 10000
                ? String.format(Locale.CHINA, "%.1f万逛过", s.views / 10000.0)
                : (s.views + "逛过");
        h.tvViews.setText(viewsTxt);
        h.tvPrice.setText(s.price == 0 ? "免费开放" : "¥" + s.price + " 起");
        h.tvDuration.setText(s.duration_hours + "h · " + s.getAssetGalleryUris().size() + "图");

        boolean liked = favIds.contains(s.id);
        h.ivFav.setImageResource(liked ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
        h.ivFav.setColorFilter(ContextCompat.getColor(ctx, liked ? R.color.accent_rose : android.R.color.white));

        h.itemView.setOnClickListener(v -> listener.onSpotClick(s, h.ivCover));
        h.ivFav.setOnClickListener(v -> {
            v.animate().scaleX(1.28f).scaleY(1.28f).setDuration(90).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            listener.onFavClick(s);
        });
    }

    @Override
    public int getItemCount() {
        return items.size() + (headerView != null ? 1 : 0);
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        HeaderHolder(@NonNull View v) {
            super(v);
        }
    }

    static class Holder extends RecyclerView.ViewHolder {
        ImageView ivCover, ivFav;
        TextView tvCat, tvCity, tvRating, tvTitle, tvDesc, tvTag, tvViews, tvPrice, tvDuration;

        Holder(@NonNull View v) {
            super(v);
            ivCover = v.findViewById(R.id.ivSpotCover);
            ivFav = v.findViewById(R.id.ivSpotFav);
            tvCat = v.findViewById(R.id.tvSpotCat);
            tvCity = v.findViewById(R.id.tvSpotCity);
            tvRating = v.findViewById(R.id.tvSpotRating);
            tvTitle = v.findViewById(R.id.tvSpotTitle);
            tvDesc = v.findViewById(R.id.tvSpotDesc);
            tvTag = v.findViewById(R.id.tvSpotTag);
            tvViews = v.findViewById(R.id.tvSpotViews);
            tvPrice = v.findViewById(R.id.tvSpotPrice);
            tvDuration = v.findViewById(R.id.tvSpotDuration);
        }
    }
}