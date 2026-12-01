package com.roamcity.ai.ui.discover;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivitySpotDetailBinding;
import com.roamcity.ai.ui.mall.ProductDetailActivity;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.profile.BookingActivity;
import com.roamcity.ai.utils.AudioGuideHelper;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SpotDetailActivity extends AppCompatActivity {
    private ActivitySpotDetailBinding binding;
    private RoamRepository repo;
    private Spot spot;
    private AudioGuideHelper audioGuide;
    private float speechRate = 1.0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivitySpotDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repo = RoamRepository.getInstance(this);
        String spotId = getIntent().getStringExtra("spot_id");
        spot = repo.getSpotById(spotId != null ? spotId : "gugong");
        if (spot == null) {
            finish();
            return;
        }

        ImageLoader.load(this, spot.getAssetSceneUri(), binding.ivDetailCover);
        binding.tvDetailBadge.setText(spot.category + " · " + spot.en_name);
        binding.tvDetailTitle.setText(spot.name);
        binding.tvDetailSub.setText("📍 " + spot.city + " · ⭐ " + spot.rating + " 分 · " + spot.views + " 人逛过");
        binding.tvMetricPrice.setText(spot.price == 0 ? "免费" : "¥" + spot.price);
        binding.tvMetricDuration.setText(spot.duration_hours + "h");
        binding.tvMetricStock.setText(spot.daily_stock + " 张");
        binding.tvDetailDesc.setText(spot.description);

        StringBuilder tags = new StringBuilder();
        if (spot.tags != null) {
            for (String t : spot.tags) tags.append("#").append(t).append("   ");
        }
        binding.tvDetailTags.setText(tags.toString());
        binding.tvDetailGeo.setText(String.format(Locale.CHINA, "🧭 精确地理坐标：%.4f°N, %.4f°E（支持 3D 地形海拔采样）", spot.lat, spot.lng));

        repo.getFavoriteIdsLive().observe(this, set -> updateFavIcon(set));
        binding.btnBack.setOnClickListener(v -> supportFinishAfterTransition());
        binding.btnDetailFav.setOnClickListener(v -> {
            boolean added = repo.toggleFavorite(spot.id);
            Toast.makeText(this, added ? "已加入心愿单 ♥" : "已移出心愿单", Toast.LENGTH_SHORT).show();
        });

        binding.btnLocate3d.setOnClickListener(v -> {
            Intent i = new Intent(this, Map3DActivity.class);
            i.putExtra("focus_spot_id", spot.id);
            startActivity(i);
        });

        binding.btnBookTicket.setOnClickListener(v -> {
            Intent i = new Intent(this, BookingActivity.class);
            i.putExtra("spot_id", spot.id);
            startActivity(i);
        });

        setupRelatedProducts();
        setupAudioGuide();
    }

    private void setupAudioGuide() {
        audioGuide = new AudioGuideHelper(this, (speaking, statusMsg) -> runOnUiThread(() -> {
            binding.tvAudioStatus.setText(statusMsg);
            binding.btnAudioToggle.setText(speaking ? "⏸ 暂停" : "▶ 听讲解");
        }));

        binding.btnAudioToggle.setOnClickListener(v -> {
            if (audioGuide.isSpeaking()) {
                audioGuide.stop();
            } else {
                audioGuide.speak(AudioGuideHelper.buildSpotScript(spot), speechRate);
            }
        });

        binding.btnAudioSpeed.setOnClickListener(v -> {
            speechRate = speechRate == 1.0f ? 1.25f : (speechRate == 1.25f ? 1.5f : 1.0f);
            binding.btnAudioSpeed.setText(speechRate + "x");
            if (audioGuide.isSpeaking()) {
                audioGuide.speak(AudioGuideHelper.buildSpotScript(spot), speechRate);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (audioGuide != null) audioGuide.shutdown();
    }

    private void updateFavIcon(Set<String> set) {
        boolean liked = set != null && set.contains(spot.id);
        binding.btnDetailFav.setImageResource(liked ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
        binding.btnDetailFav.setColorFilter(ContextCompat.getColor(this, liked ? R.color.accent_rose : android.R.color.white));
    }

    private void setupRelatedProducts() {
        List<Product> rec = new ArrayList<>();
        for (Product p : repo.getAllProducts()) {
            if (spot.id.equals(p.spotId)) rec.add(p);
        }
        if (rec.isEmpty()) {
            for (int i = 0; i < Math.min(4, repo.getAllProducts().size()); i++) {
                rec.add(repo.getAllProducts().get(i));
            }
        }
        binding.rvRelatedProducts.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvRelatedProducts.setAdapter(new RecyclerView.Adapter<RecHolder>() {
            @NonNull
            @Override
            public RecHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_product_mini, parent, false);
                return new RecHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull RecHolder h, int pos) {
                Product p = rec.get(pos);
                ImageLoader.load(SpotDetailActivity.this, p.getAssetImageUri(), h.iv);
                h.title.setText(p.title);
                h.price.setText("¥" + p.price);
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(SpotDetailActivity.this, ProductDetailActivity.class);
                    i.putExtra("product_id", p.id);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return rec.size();
            }
        });
    }

    static class RecHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView title, price;

        RecHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivMiniProd);
            title = v.findViewById(R.id.tvMiniTitle);
            price = v.findViewById(R.id.tvMiniPrice);
        }
    }
}
