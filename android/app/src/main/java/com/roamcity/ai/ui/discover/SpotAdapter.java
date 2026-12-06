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

public class SpotAdapter extends RecyclerView.Adapter<SpotAdapter.Holder> {
    public interface Listener {
        void onSpotClick(Spot spot, View sharedImage);
        void onFavClick(Spot spot);
    }

    private final Context ctx;
    private final Listener listener;
    private List<Spot> items = new ArrayList<>();
    private Set<String> favIds = new HashSet<>();

    public SpotAdapter(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
    }

    public void submit(List<Spot> list, Set<String> favs) {
        this.items = new ArrayList<>(list);
        this.favIds = favs != null ? new HashSet<>(favs) : new HashSet<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_spot_card, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Spot s = items.get(position);
        // Staggered visual rhythm: vary height slightly on alternating cards
        ViewGroup.LayoutParams lp = h.ivCover.getLayoutParams();
        lp.height = (int) (((position % 3 == 0) ? 182 : 148) * ctx.getResources().getDisplayMetrics().density);
        h.ivCover.setLayoutParams(lp);

        ImageLoader.load(ctx, s.getAssetSceneUri(), h.ivCover);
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
        return items.size();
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
