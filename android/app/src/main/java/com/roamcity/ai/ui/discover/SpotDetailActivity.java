package com.roamcity.ai.ui.discover;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.ReviewItem;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivitySpotDetailBinding;
import com.roamcity.ai.ui.community.PhotoViewerActivity;
import com.roamcity.ai.ui.main.MainActivity;
import com.roamcity.ai.ui.mall.ProductDetailActivity;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.profile.BookingActivity;
import com.roamcity.ai.utils.AudioGuideHelper;
import com.roamcity.ai.utils.ImageLoader;
import com.roamcity.ai.utils.ReviewDialogHelper;

import java.util.ArrayList;
import java.util.Comparator;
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
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.topMargin = top + Math.round(10 * getResources().getDisplayMetrics().density);
            v.setLayoutParams(lp);
            return insets;
        });

        repo = RoamRepository.getInstance(this);
        String spotId = getIntent().getStringExtra("spot_id");
        spot = repo.getSpotById(spotId != null ? spotId : "gugong");
        if (spot == null) {
            finish();
            return;
        }

        setupDetailGallery();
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

        setupTravelTips();
        setupNearbySpots();
        setupRelatedProducts();
        setupAudioGuide();
        binding.btnDetailShare.setOnClickListener(v -> copySpotShareCard());
        binding.btnPlanSpotAi.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            i.putExtra("open_ai_prompt", "请以" + spot.city + spot.name + "为核心，规划一份顺路省心的2-3日深度游玩攻略");
            startActivity(i);
            finish();
        });
        binding.btnWriteSpotReview.setOnClickListener(v -> ReviewDialogHelper.showReviewDialog(
                this, "SPOT", spot.id, spot.name, "", this::renderSpotReviews));
        renderSpotReviews();
    }

    private void setupDetailGallery() {
        List<String> uris = spot.getAssetGalleryUris();
        binding.vpDetailGallery.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                ImageView iv = new ImageView(parent.getContext());
                iv.setLayoutParams(new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                return new RecyclerView.ViewHolder(iv) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int position) {
                ImageView iv = (ImageView) h.itemView;
                ImageLoader.load(SpotDetailActivity.this, uris.get(position), iv);
                iv.setOnClickListener(v -> openGalleryFullscreen(position, uris));
            }

            @Override
            public int getItemCount() {
                return uris.size();
            }
        });

        binding.galleryThumbsStrip.setVisibility(uris.size() > 1 ? View.VISIBLE : View.GONE);
        binding.tvGalleryCount.setVisibility(uris.size() > 1 ? View.VISIBLE : View.GONE);
        binding.tvGalleryFullscreen.setOnClickListener(v ->
                openGalleryFullscreen(binding.vpDetailGallery.getCurrentItem(), uris));

        if (uris.size() > 1) {
            renderThumbStrip(uris, 0);
            binding.tvGalleryCount.setText("📷 1 / " + uris.size());
            binding.vpDetailGallery.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
                @Override
                public void onPageSelected(int position) {
                    binding.tvGalleryCount.setText("📷 " + (position + 1) + " / " + uris.size());
                    renderThumbStrip(uris, position);
                }
            });
        }
    }

    private void renderThumbStrip(List<String> uris, int activeIndex) {
        binding.llGalleryThumbs.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        int w = Math.round(64 * d);
        int h = Math.round(44 * d);
        int gap = Math.round(8 * d);
        int radius = Math.round(8 * d);
        int pad = Math.round(2 * d);

        for (int i = 0; i < uris.size(); i++) {
            final int idx = i;
            boolean active = i == activeIndex;
            android.widget.FrameLayout box = new android.widget.FrameLayout(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
            if (i < uris.size() - 1) lp.setMarginEnd(gap);
            box.setLayoutParams(lp);
            box.setPadding(pad, pad, pad, pad);
            GradientDrawable border = new GradientDrawable();
            border.setCornerRadius(radius);
            border.setColor(Color.WHITE);
            border.setStroke(Math.round((active ? 2.2f : 1f) * d), active ? 0xFF0F766E : 0xFFE2E8F0);
            box.setBackground(border);

            ShapeableImageView iv = new ShapeableImageView(this);
            iv.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                    .setAllCorners(CornerFamily.ROUNDED, Math.round(6 * d))
                    .build());
            iv.setAlpha(active ? 1f : 0.76f);
            ImageLoader.load(this, uris.get(i), iv);
            box.addView(iv);
            box.setOnClickListener(v -> binding.vpDetailGallery.setCurrentItem(idx, true));
            binding.llGalleryThumbs.addView(box);
        }
    }

    private void openGalleryFullscreen(int startIndex, List<String> uris) {
        Intent i = new Intent(this, PhotoViewerActivity.class);
        i.putStringArrayListExtra("gallery_uris", new ArrayList<>(uris));
        i.putExtra("start_index", startIndex);
        i.putExtra("spot_id", spot.id);
        startActivity(i);
    }

    private void copySpotShareCard() {
        String shareText = "【山河行精选地标】" + spot.name + "（" + spot.city + "）\n"
                + "分类：" + spot.category + " · 评分 " + spot.rating
                + " · 门票 " + (spot.price == 0 ? "免费开放" : "¥" + spot.price) + "\n"
                + "简介：" + spot.description;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("山河行景点攻略", shareText));
            Toast.makeText(this, "已复制景点攻略卡片，可粘贴分享给同行伙伴", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupTravelTips() {
        String season = "自然山水".equals(spot.category) ? "春秋最佳（4-5月、9-11月层次感最强）"
                : "海岛海滨".equals(spot.category) ? "全年皆宜（6-9月踏浪避暑，冬季暖阳）"
                : "四季皆宜（避开法定节假日高峰体验更佳）";
        String bestTime = "建议预留 " + spot.duration_hours + " 小时，清晨开园或日落前 2 小时光线最出片。";
        String city = spot.city != null ? spot.city : "";
        String advice;
        if (city.contains("西藏") || city.contains("阿坝") || city.contains("甘孜") || city.contains("青海") || city.contains("迪庆")) {
            advice = "高原提醒：注意防晒与昼夜温差，提前备好防风外套和便携氧气瓶，切忌初到剧烈运动。";
        } else if (spot.price > 0) {
            advice = "购票提醒：旺季建议提前线上预约时段入园，携带身份证及学生/优惠证件享受半价或免票政策。";
        } else {
            advice = "出行提醒：开放式景区免费游览，周边文化驿站支持好物线上预约、现场核验自提。";
        }
        binding.tvTipSeason.setText("• 推荐季节：" + season);
        binding.tvTipBestTime.setText("• 错峰时长：" + bestTime);
        binding.tvTipAdvice.setText("• 实用贴士：" + advice);
    }

    private void setupNearbySpots() {
        List<SpotDistance> ranked = new ArrayList<>();
        for (Spot other : repo.getAllSpots()) {
            if (other.id.equals(spot.id)) continue;
            double km = haversineKm(spot.lat, spot.lng, other.lat, other.lng);
            ranked.add(new SpotDistance(other, km));
        }
        ranked.sort(Comparator.comparingDouble(sd -> sd.distKm));
        List<SpotDistance> top6 = ranked.size() > 6 ? ranked.subList(0, 6) : ranked;

        binding.rvNearbySpots.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvNearbySpots.setAdapter(new RecyclerView.Adapter<NearbyHolder>() {
            @NonNull
            @Override
            public NearbyHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_nearby_spot, parent, false);
                return new NearbyHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull NearbyHolder h, int pos) {
                SpotDistance sd = top6.get(pos);
                ImageLoader.load(SpotDetailActivity.this, sd.spot.getAssetSceneUri(), h.iv);
                h.tvName.setText(sd.spot.name);
                h.tvDist.setText(String.format(Locale.CHINA, "距此 %.0f km · %s", sd.distKm, sd.spot.city));
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(SpotDetailActivity.this, SpotDetailActivity.class);
                    i.putExtra("spot_id", sd.spot.id);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return top6.size();
            }
        });
    }

    private static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    static class SpotDistance {
        final Spot spot;
        final double distKm;

        SpotDistance(Spot spot, double distKm) {
            this.spot = spot;
            this.distKm = distKm;
        }
    }

    static class NearbyHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView tvName, tvDist;

        NearbyHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivNearbyImg);
            tvName = v.findViewById(R.id.tvNearbyName);
            tvDist = v.findViewById(R.id.tvNearbyDist);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (spot != null) renderSpotReviews();
    }

    private void renderSpotReviews() {
        List<ReviewItem> reviews = repo.getReviews("SPOT", spot.id);
        binding.tvSpotReviewHeader.setText("游客真实点评 (" + reviews.size() + " 条)");
        binding.llSpotReviews.removeAllViews();
        if (reviews.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无点评，去过这里后点击右上角写下第一条分享吧");
            empty.setTextColor(getResources().getColor(R.color.text_tertiary));
            empty.setTextSize(12.5f);
            binding.llSpotReviews.addView(empty);
            return;
        }
        for (int i = 0; i < reviews.size(); i++) {
            ReviewItem r = reviews.get(i);
            StringBuilder stars = new StringBuilder();
            for (int s = 0; s < r.rating; s++) stars.append("★");
            TextView tv = new TextView(this);
            String tagPart = (r.tags != null && !r.tags.isEmpty()) ? "  [" + r.tags + "]" : "";
            tv.setText(stars + " " + r.author + " · " + r.createdAt + tagPart + "\n" + r.content);
            tv.setTextColor(getResources().getColor(R.color.text_secondary));
            tv.setTextSize(13f);
            tv.setLineSpacing(4f, 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < reviews.size() - 1) lp.bottomMargin = 18;
            tv.setLayoutParams(lp);
            binding.llSpotReviews.addView(tv);
        }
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
