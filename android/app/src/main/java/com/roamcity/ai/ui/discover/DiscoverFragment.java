package com.roamcity.ai.ui.discover;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityOptionsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.roamcity.ai.R;
import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.algo.TravelPersonaEngine;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.FragmentDiscoverBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.ui.community.GalleryActivity;
import com.roamcity.ai.ui.main.MainActivity;
import com.roamcity.ai.ui.mall.ProductDetailActivity;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.profile.ToolkitActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class DiscoverFragment extends Fragment implements SensorEventListener {
    private FragmentDiscoverBinding binding;
    private RoamRepository repo;
    private SpotAdapter adapter;
    private String activeCat = "全部";
    private boolean onlyFree = false;
    private boolean onlyFav = false;
    private int sortMode = 0; // 0: rating, 1: price asc, 2: views, 3: AI persona
    private Set<String> favIds = new HashSet<>();
    private SensorManager sensorManager;
    private Sensor accelSensor;
    private long lastShakeAt = 0L;
    private boolean blindBoxOpen = false;
    private final Random random = new Random();

    private static final String[][] BANNERS = {
            {"jiuzhaigou", "自然山水 · 川西秘境", "九寨沟五花海秋色", "AI 智能规划 + 2-opt 排线一键生成川西环线"},
            {"gugong", "人文古迹 · 北京中轴线", "紫禁城六百年雪景", "支持门票预约 + 故宫联名文创商城直邮"},
            {"kanas", "大美北疆 · 秋景天花板", "喀纳斯神仙湾晨雾", "点亮 3D 中国沙盘，探索 34 省海拔与气候带"}
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDiscoverBinding.inflate(inflater, container, false);
        repo = RoamRepository.getInstance(requireContext());
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        setupBanner();
        adapter = new SpotAdapter(requireContext(), new SpotAdapter.Listener() {
            @Override
            public void onSpotClick(Spot spot, View sharedImage) {
                Intent i = new Intent(requireContext(), SpotDetailActivity.class);
                i.putExtra("spot_id", spot.id);
                ActivityOptionsCompat opt = ActivityOptionsCompat.makeSceneTransitionAnimation(requireActivity(), sharedImage, "spot_cover");
                startActivity(i, opt.toBundle());
            }

            @Override
            public void onFavClick(Spot spot) {
                repo.toggleFavorite(spot.id);
            }
        });

        binding.rvSpots.setLayoutManager(new StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL));
        binding.rvSpots.setAdapter(adapter);

        repo.getFavoriteIdsLive().observe(getViewLifecycleOwner(), set -> {
            favIds = set != null ? set : new HashSet<>();
            binding.chipFav.setText("♥ 心愿单 (" + favIds.size() + ")");
            refreshList();
        });

        binding.chipGroupCat.setOnCheckedChangeListener((group, checkedId) -> {
            onlyFree = false;
            onlyFav = false;
            if (checkedId == R.id.chipNature) activeCat = "自然山水";
            else if (checkedId == R.id.chipHistory) activeCat = "人文历史";
            else if (checkedId == R.id.chipTown) activeCat = "古城古镇";
            else if (checkedId == R.id.chipIsland) activeCat = "海岛海滨";
            else if (checkedId == R.id.chipFree) {
                activeCat = "全部";
                onlyFree = true;
            } else if (checkedId == R.id.chipFav) {
                activeCat = "全部";
                onlyFav = true;
            } else {
                activeCat = "全部";
            }
            refreshList();
        });

        binding.tvSortSwitch.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 4;
            binding.tvSortSwitch.setText(sortMode == 0 ? "按评分排序 ▾"
                    : sortMode == 1 ? "票价从低到高 ▾"
                    : sortMode == 2 ? "人气热度优先 ▾"
                    : "✨ 猜你喜欢(AI人格) ▾");
            refreshList();
        });

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        binding.swipeDiscover.setOnRefreshListener(() -> {
            ApiClient.fetchSpotsWithCache(requireContext(), (spots, statusMsg) -> {
                if (!isAdded()) return;
                binding.swipeDiscover.setRefreshing(false);
                refreshList();
                Toast.makeText(requireContext(), statusMsg, Toast.LENGTH_SHORT).show();
            });
        });

        binding.searchBox.setOnClickListener(v -> startActivity(new Intent(requireContext(), SearchActivity.class)));
        binding.btnOpen3dQuick.setOnClickListener(v -> startActivity(new Intent(requireContext(), Map3DActivity.class)));
        binding.kkMap3d.setOnClickListener(v -> startActivity(new Intent(requireContext(), Map3DActivity.class)));
        binding.kkDestinations.setOnClickListener(v -> startActivity(new Intent(requireContext(), DestinationActivity.class)));
        binding.kkRank.setOnClickListener(v -> startActivity(new Intent(requireContext(), RankListActivity.class)));
        binding.kkGallery.setOnClickListener(v -> startActivity(new Intent(requireContext(), GalleryActivity.class)));
        binding.kkToolkit.setOnClickListener(v -> startActivity(new Intent(requireContext(), ToolkitActivity.class)));
        binding.cardRadarStrip.setOnClickListener(v -> startActivity(new Intent(requireContext(), RadarCompassActivity.class)));
        binding.cardBlindBoxStrip.setOnClickListener(v -> showBlindBoxDialog());

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivDiscoverHeroBg);
            binding.vDiscoverHeroScrim.setBackgroundColor(theme.headerScrim);
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            binding.tvSortSwitch.setTextColor(theme.primary);
            binding.scenicThemeStrip.refreshSelection(theme.id);
        });

        refreshList();
    }

    private void setupBanner() {
        binding.vpHeroBanner.setAdapter(new RecyclerView.Adapter<BannerHolder>() {
            @NonNull
            @Override
            public BannerHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_banner, parent, false);
                return new BannerHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull BannerHolder h, int pos) {
                String[] b = BANNERS[pos];
                Spot sp = repo.getSpotById(b[0]);
                ImageLoader.load(requireContext(), sp != null ? sp.getAssetSceneUri() : "file:///android_asset/scenes/jiuzhaigou.webp", h.iv);
                h.tag.setText(b[1]);
                h.title.setText(b[2]);
                h.sub.setText(b[3]);
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(requireContext(), SpotDetailActivity.class);
                    i.putExtra("spot_id", b[0]);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return BANNERS.length;
            }
        });
    }

    private void refreshList() {
        List<Spot> filtered = new ArrayList<>();
        for (Spot s : repo.getAllSpots()) {
            if (!"全部".equals(activeCat) && !activeCat.equals(s.category)) continue;
            if (onlyFree && s.price != 0) continue;
            if (onlyFav && !favIds.contains(s.id)) continue;
            filtered.add(s);
        }
        TravelPersonaEngine.PersonaResult persona = sortMode == 3 ? TravelPersonaEngine.analyze(repo) : null;
        filtered.sort((a, b) -> {
            if (sortMode == 1) return Integer.compare(a.price, b.price);
            if (sortMode == 2) return Integer.compare(b.views, a.views);
            if (sortMode == 3) return Double.compare(TravelPersonaEngine.scoreSpot(b, persona), TravelPersonaEngine.scoreSpot(a, persona));
            return Double.compare(b.rating, a.rating);
        });
        binding.tvSectionTitle.setText((sortMode == 3 && persona != null)
                ? "✨ AI 为「" + persona.title + "」精选 · " + filtered.size() + " 处"
                : "精选实景地标 · " + filtered.size() + " 处");
        adapter.submit(filtered, favIds);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sensorManager != null && accelSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER || blindBoxOpen) return;
        double g = Math.sqrt(event.values[0] * event.values[0]
                + event.values[1] * event.values[1]
                + event.values[2] * event.values[2]) / SensorManager.GRAVITY_EARTH;
        long now = System.currentTimeMillis();
        if (g > 2.15 && now - lastShakeAt > 1800) {
            lastShakeAt = now;
            if (isVisible()) showBlindBoxDialog();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void showBlindBoxDialog() {
        List<Spot> all = repo.getAllSpots();
        if (all.isEmpty()) return;
        blindBoxOpen = true;
        Spot pick = all.get(random.nextInt(all.size()));
        Product matchProd = GearRecommender.findBestProductForSpot(pick, repo.getAllProducts());

        Dialog d = new Dialog(requireContext());
        d.setOnDismissListener(x -> blindBoxOpen = false);

        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(getResources().getColor(R.color.bg_surface));
        box.setPadding(36, 36, 36, 36);

        TextView head = new TextView(requireContext());
        head.setText("🎲 华夏奇遇登机牌 · 今日盲盒开箱");
        head.setTextColor(getResources().getColor(R.color.accent_coral));
        head.setTextSize(13f);
        head.getPaint().setFakeBoldText(true);
        box.addView(head);

        ImageView iv = new ImageView(requireContext());
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 430);
        ivLp.topMargin = 18;
        iv.setLayoutParams(ivLp);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ImageLoader.load(requireContext(), pick.getAssetSceneUri(), iv);
        box.addView(iv);

        TextView title = new TextView(requireContext());
        title.setText(pick.name + " · " + pick.city);
        title.setTextColor(getResources().getColor(R.color.text_primary));
        title.setTextSize(19f);
        title.getPaint().setFakeBoldText(true);
        title.setPadding(0, 20, 0, 6);
        box.addView(title);

        TextView meta = new TextView(requireContext());
        meta.setText(pick.category + " · ⭐ " + pick.rating + " · 门票 " + (pick.price == 0 ? "免费" : "¥" + pick.price)
                + "\n" + (pick.description != null ? pick.description : ""));
        meta.setTextColor(getResources().getColor(R.color.text_secondary));
        meta.setTextSize(12.5f);
        meta.setPadding(0, 0, 0, 20);
        box.addView(meta);

        TextView btnAiPlan = new TextView(requireContext());
        btnAiPlan.setText("🤖 让 AI 以「" + pick.city + "」为中心排 3 日深度游");
        btnAiPlan.setBackgroundResource(R.drawable.bg_btn_primary);
        btnAiPlan.setTextColor(0xFFFFFFFF);
        btnAiPlan.setGravity(android.view.Gravity.CENTER);
        btnAiPlan.setPadding(18, 24, 18, 24);
        btnAiPlan.setTextSize(13f);
        btnAiPlan.setOnClickListener(v -> {
            d.dismiss();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openAiWithPrompt("请以" + pick.city + pick.name + "为核心规划3天深度文化自然行程并控制预算");
            }
        });
        box.addView(btnAiPlan);

        LinearLayout row = new LinearLayout(requireContext());
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = 16;
        row.setLayoutParams(rLp);

        TextView btnReShake = new TextView(requireContext());
        btnReShake.setText("🎲 再抽一次");
        btnReShake.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnReShake.setGravity(android.view.Gravity.CENTER);
        btnReShake.setBackgroundColor(getResources().getColor(R.color.bg_surface_alt));
        btnReShake.setPadding(12, 22, 12, 22);
        btnReShake.setOnClickListener(v -> {
            d.dismiss();
            showBlindBoxDialog();
        });
        row.addView(btnReShake);

        if (matchProd != null) {
            TextView btnShop = new TextView(requireContext());
            btnShop.setText("🛍️ 买当地好物");
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sLp.setMarginStart(14);
            btnShop.setLayoutParams(sLp);
            btnShop.setGravity(android.view.Gravity.CENTER);
            btnShop.setBackgroundResource(R.drawable.bg_btn_coral);
            btnShop.setTextColor(0xFFFFFFFF);
            btnShop.setPadding(12, 22, 12, 22);
            btnShop.setOnClickListener(v -> {
                d.dismiss();
                Intent i = new Intent(requireContext(), ProductDetailActivity.class);
                i.putExtra("product_id", matchProd.id);
                startActivity(i);
            });
            row.addView(btnShop);
        }
        box.addView(row);

        d.setContentView(box);
        if (d.getWindow() != null) {
            d.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        iv.setScaleX(0.92f);
        iv.setScaleY(0.92f);
        iv.animate().scaleX(1f).scaleY(1f).setDuration(260).start();
        d.show();
    }

    static class BannerHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView tag, title, sub;

        BannerHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivBannerImg);
            tag = v.findViewById(R.id.tvBannerTag);
            title = v.findViewById(R.id.tvBannerTitle);
            sub = v.findViewById(R.id.tvBannerSub);
        }
    }
}
