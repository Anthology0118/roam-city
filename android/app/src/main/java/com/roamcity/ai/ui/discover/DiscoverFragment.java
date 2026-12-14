package com.roamcity.ai.ui.discover;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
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
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.roamcity.ai.R;
import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.algo.TravelPersonaEngine;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.DialogBlindBoxBinding;
import com.roamcity.ai.databinding.FragmentDiscoverBinding;
import com.roamcity.ai.databinding.HeaderDiscoverBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.ui.common.SingleHeaderAdapter;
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
    private HeaderDiscoverBinding headerBinding;
    private RoamRepository repo;
    private SpotAdapter adapter;
    private String activeCat = "全部";
    private String activeRegion = "全部地区";
    private boolean onlyFree = false;
    private boolean onlyFav = false;
    private int sortMode = 0; // 0: rating, 1: price asc, 2: views, 3: AI persona
    private Set<String> favIds = new HashSet<>();
    private SensorManager sensorManager;
    private Sensor accelSensor;
    private long lastShakeAt = 0L;
    private boolean blindBoxOpen = false;
    private final Random random = new Random();
    private final Handler bannerHandler = new Handler(Looper.getMainLooper());
    private final Runnable bannerTicker = new Runnable() {
        @Override
        public void run() {
            if (headerBinding != null && isAdded() && !isHidden() && BANNERS.length > 1) {
                int next = (headerBinding.vpHeroBanner.getCurrentItem() + 1) % BANNERS.length;
                headerBinding.vpHeroBanner.setCurrentItem(next, true);
                bannerHandler.postDelayed(this, 4500L);
            }
        }
    };

    private static final String[][] BANNERS = {
            {"jiuzhaigou", "banner_jiuzhaigou.webp", "自然山水 · 川西秘境", "九寨沟五花海秋色", "碧水彩林倒映雪峰，一键生成顺路川西环线"},
            {"gugong", "banner_gugong.webp", "人文古迹 · 紫禁初雪", "故宫红墙金瓦冬韵", "漫步六百年中轴线，支持门票直约与神武门自提"},
            {"guilin", "banner_guilin.webp", "山水画卷 · 桂林漓江", "漓江晨雾喀斯特峰林", "舟行碧波水墨画境，体验离线导览与实景打卡"},
            {"daocheng", "banner_daocheng.webp", "雪域高原 · 稻城亚丁", "神山日照金山与牛奶海", "打开 3D 立体地形沙盘，提前掌握高海拔装备"},
            {"westlake", "banner_westlake.webp", "江南烟雨 · 杭州西湖", "断桥春晓与湖山暮色", "漫步白堤品明前龙井，断桥风物驿站核验自提"},
            {"yellowcrane", "banner_yellowcrane.webp", "极目楚天 · 武汉黄鹤楼", "白云千载江汉三镇风华", "联动江汉路与户部巷过早，黄鹤楼南门驿站核验直取"},
            {"datang_night", "banner_datang_night.webp", "盛唐华灯 · 大唐不夜城", "十三朝古都璀璨不夜街", "穿越长安灯火长街，大唐不夜城驿站 22 点超长取货"},
            {"kanas", "banner_kanas.webp", "大美北疆 · 喀纳斯秋色", "神仙湾金色白桦与碧湾", "收藏心愿目的地，畅游全国 766 处精选山河地标"}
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

        headerBinding = HeaderDiscoverBinding.inflate(getLayoutInflater());
        ConcatAdapter concatAdapter = new ConcatAdapter(new SingleHeaderAdapter(headerBinding.getRoot()), adapter);

        GridLayoutManager glm = new GridLayoutManager(requireContext(), 2);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return position == 0 ? 2 : 1;
            }
        });
        binding.rvSpots.setLayoutManager(glm);
        binding.rvSpots.setItemAnimator(null);
        binding.rvSpots.setHasFixedSize(true);
        binding.rvSpots.setItemViewCacheSize(10);
        binding.rvSpots.setAdapter(concatAdapter);

        setupBanner();
        updateCategoryChipCounts();

        repo.getFavoriteIdsLive().observe(getViewLifecycleOwner(), set -> {
            favIds = set != null ? set : new HashSet<>();
            binding.chipFav.setText("♥ 心愿单 (" + favIds.size() + ")");
            if (onlyFav) {
                refreshList();
            } else {
                adapter.updateFavorites(favIds);
            }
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

        headerBinding.chipGroupRegion.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipRegBeijing) activeRegion = "北京";
            else if (checkedId == R.id.chipRegJiangZhe) activeRegion = "江浙沪";
            else if (checkedId == R.id.chipRegCentral) activeRegion = "华中湘鄂";
            else if (checkedId == R.id.chipRegChuanYu) activeRegion = "川渝";
            else if (checkedId == R.id.chipRegYunnan) activeRegion = "云南";
            else if (checkedId == R.id.chipRegNorthWest) activeRegion = "西北";
            else if (checkedId == R.id.chipRegTibet) activeRegion = "西藏";
            else if (checkedId == R.id.chipRegSouthIsland) activeRegion = "两广海岛";
            else if (checkedId == R.id.chipRegNorthEast) activeRegion = "东北华北";
            else activeRegion = "全部地区";
            refreshList();
        });

        headerBinding.tvSortSwitch.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 4;
            headerBinding.tvSortSwitch.setText(sortMode == 0 ? "按评分排序 ▾"
                    : sortMode == 1 ? "票价从低到高 ▾"
                    : sortMode == 2 ? "人气热度优先 ▾"
                    : "猜你喜欢(推荐) ▾");
            refreshList();
        });

        headerBinding.btnResetDiscoverFilter.setOnClickListener(v -> {
            binding.chipAll.setChecked(true);
            headerBinding.chipRegAll.setChecked(true);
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
        headerBinding.kkMap3d.setOnClickListener(v -> startActivity(new Intent(requireContext(), Map3DActivity.class)));
        headerBinding.kkDestinations.setOnClickListener(v -> startActivity(new Intent(requireContext(), DestinationActivity.class)));
        headerBinding.kkRank.setOnClickListener(v -> startActivity(new Intent(requireContext(), RankListActivity.class)));
        headerBinding.kkGallery.setOnClickListener(v -> startActivity(new Intent(requireContext(), GalleryActivity.class)));
        headerBinding.kkToolkit.setOnClickListener(v -> startActivity(new Intent(requireContext(), ToolkitActivity.class)));
        headerBinding.cardRadarStrip.setOnClickListener(v -> startActivity(new Intent(requireContext(), RadarCompassActivity.class)));
        headerBinding.cardBlindBoxStrip.setOnClickListener(v -> showBlindBoxDialog());

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            if (theme.isNativeStyle) {
                binding.ivDiscoverHeroBg.setVisibility(View.GONE);
                binding.vDiscoverHeroScrim.setBackgroundColor(theme.primary);
            } else {
                binding.ivDiscoverHeroBg.setVisibility(View.VISIBLE);
                ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivDiscoverHeroBg);
                binding.vDiscoverHeroScrim.setBackgroundColor(theme.headerScrim);
            }
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            headerBinding.tvSortSwitch.setTextColor(theme.primary);
        });

        refreshList();
    }

    private void setupBanner() {
        headerBinding.vpHeroBanner.setAdapter(new RecyclerView.Adapter<BannerHolder>() {
            @NonNull
            @Override
            public BannerHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_banner, parent, false);
                return new BannerHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull BannerHolder h, int pos) {
                String[] b = BANNERS[pos];
                String assetSub = b[1].startsWith("banner_") ? "banners/" : "scenes/";
                ImageLoader.load(requireContext(), "file:///android_asset/" + assetSub + b[1], h.iv);
                h.indexBadge.setText((pos + 1) + " / " + BANNERS.length);
                h.tag.setText(b[2]);
                h.title.setText(b[3]);
                h.sub.setText(b[4]);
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

        updateBannerDots(0);
        headerBinding.vpHeroBanner.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateBannerDots(position);
            }

            @Override
            public void onPageScrollStateChanged(int state) {
                bannerHandler.removeCallbacks(bannerTicker);
                if (state == ViewPager2.SCROLL_STATE_IDLE && !isHidden()) {
                    bannerHandler.postDelayed(bannerTicker, 4500L);
                }
            }
        });
    }

    private void updateBannerDots(int activeIndex) {
        if (headerBinding == null) return;
        headerBinding.bannerDots.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int dotH = Math.round(6 * density);
        int gap = Math.round(5 * density);
        for (int i = 0; i < BANNERS.length; i++) {
            boolean active = i == activeIndex;
            View dot = new View(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Math.round((active ? 16 : 6) * density), dotH);
            if (i < BANNERS.length - 1) lp.setMarginEnd(gap);
            dot.setLayoutParams(lp);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dotH / 2f);
            bg.setColor(active ? 0xFFFFFFFF : 0x77FFFFFF);
            dot.setBackground(bg);
            headerBinding.bannerDots.addView(dot);
        }
    }

    private void refreshList() {
        List<Spot> filtered = new ArrayList<>();
        for (Spot s : repo.getAllSpots()) {
            if (!"全部".equals(activeCat) && !activeCat.equals(s.category)) continue;
            if (!matchesRegion(s, activeRegion)) continue;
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
        headerBinding.tvSectionTitle.setText((sortMode == 3 && persona != null)
                ? "为你精选「" + persona.title + "」· " + filtered.size() + " 处"
                : "精选实景地标 · " + filtered.size() + " 处");
        boolean empty = filtered.isEmpty();
        headerBinding.emptyDiscoverSpots.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            headerBinding.tvEmptyDiscover.setText(onlyFav
                    ? "心愿单还是空的\n浏览景点时点亮红心即可收藏"
                    : "该分类下暂无符合条件的景点");
        }
        adapter.submit(filtered, favIds);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            if (sensorManager != null) sensorManager.unregisterListener(this);
            bannerHandler.removeCallbacks(bannerTicker);
        } else {
            if (sensorManager != null && accelSensor != null) {
                sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            }
            bannerHandler.removeCallbacks(bannerTicker);
            bannerHandler.postDelayed(bannerTicker, 4500L);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            if (sensorManager != null && accelSensor != null) {
                sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            }
            bannerHandler.removeCallbacks(bannerTicker);
            bannerHandler.postDelayed(bannerTicker, 4500L);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        bannerHandler.removeCallbacks(bannerTicker);
    }

    @Override
    public void onDestroyView() {
        bannerHandler.removeCallbacks(bannerTicker);
        if (binding != null) {
            binding.rvSpots.setAdapter(null);
        }
        headerBinding = null;
        binding = null;
        super.onDestroyView();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER || blindBoxOpen) return;
        if (!repo.getPrefs().getBoolean("shake_blind_box", true)) return;
        double g = Math.sqrt(event.values[0] * event.values[0]
                + event.values[1] * event.values[1]
                + event.values[2] * event.values[2]) / SensorManager.GRAVITY_EARTH;
        long now = System.currentTimeMillis();
        if (g > 2.45 && now - lastShakeAt > 2000) {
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

        DialogBlindBoxBinding db = DialogBlindBoxBinding.inflate(getLayoutInflater());
        ImageLoader.load(requireContext(), pick.getAssetSceneUri(), db.ivBlindBoxCover);
        db.tvBlindBoxTitle.setText(pick.name + " · " + pick.city);
        db.tvBlindBoxMeta.setText(pick.category + " · 评分 " + pick.rating + " · 门票 " + (pick.price == 0 ? "免费" : "¥" + pick.price));
        db.tvBlindBoxDesc.setText(pick.description != null ? pick.description : "山河胜景，适合放慢脚步深度游览。");

        db.btnCloseBlindBox.setOnClickListener(v -> d.dismiss());
        db.btnBlindBoxAiPlan.setOnClickListener(v -> {
            d.dismiss();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openAiWithPrompt("请以" + pick.city + pick.name + "为核心规划3天深度文化自然行程并控制预算");
            }
        });
        db.btnBlindBoxReshake.setOnClickListener(v -> {
            d.dismiss();
            showBlindBoxDialog();
        });
        if (matchProd != null) {
            db.btnBlindBoxShop.setVisibility(View.VISIBLE);
            db.btnBlindBoxShop.setOnClickListener(v -> {
                d.dismiss();
                Intent i = new Intent(requireContext(), ProductDetailActivity.class);
                i.putExtra("product_id", matchProd.id);
                startActivity(i);
            });
        } else {
            db.btnBlindBoxShop.setVisibility(View.GONE);
        }

        d.setContentView(db.getRoot());
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int widthPx = Math.round(getResources().getDisplayMetrics().widthPixels * 0.90f);
            d.getWindow().setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        db.ivBlindBoxCover.setScaleX(0.92f);
        db.ivBlindBoxCover.setScaleY(0.92f);
        db.ivBlindBoxCover.animate().scaleX(1f).scaleY(1f).setDuration(260).start();
        d.show();
    }

    private boolean matchesRegion(Spot s, String region) {
        if (region == null || "全部地区".equals(region)) return true;
        String c = s.city != null ? s.city : "";
        switch (region) {
            case "北京":
                return c.contains("北京");
            case "江浙沪":
                return containsAny(c, "杭州", "苏州", "南京", "上海", "浙江", "江苏", "安徽", "合肥", "黄山", "宣城", "池州", "安庆", "桐城", "滁州", "淮南", "亳州", "芜湖", "马鞍山", "铜陵", "桐乡", "湖州", "昆山", "嘉兴", "舟山", "扬州", "无锡", "温州", "台州", "衢州", "绍兴", "宁波", "镇江", "常州", "连云港", "南通", "徐州", "泰州", "宜兴", "盐城", "淮安", "丽水", "金华");
            case "华中湘鄂":
                return containsAny(c, "湖北", "武汉", "宜昌", "襄阳", "荆州", "神农架", "十堰", "随州", "咸宁", "荆门", "黄冈", "恩施", "湖南", "长沙", "张家界", "湘西", "岳阳", "湘潭", "怀化", "邵阳", "常德", "永州", "衡阳", "娄底", "郴州", "江西", "南昌", "九江", "景德镇", "上饶", "吉安", "鹰潭", "赣州", "宜春", "萍乡", "河南", "洛阳", "郑州", "焦作", "开封", "安阳", "新乡", "三门峡", "商丘", "许昌", "南阳");
            case "川渝":
                return containsAny(c, "成都", "四川", "重庆", "阿坝", "甘孜", "乐山", "德阳", "绵阳", "广元", "宜宾", "自贡", "雅安", "眉山", "凉山", "南充", "酉阳", "奉节", "云阳", "江津", "武隆");
            case "云南":
                return containsAny(c, "云南", "丽江", "大理", "昆明", "迪庆", "西双版纳", "红河", "文山", "玉溪", "保山", "腾冲", "普洱", "曲靖", "德宏", "怒江", "贵州", "贵阳", "安顺", "荔波", "黔南", "黔东南", "黔西南", "毕节", "铜仁", "遵义", "六盘水");
            case "西北":
                return containsAny(c, "陕西", "西安", "渭南", "延安", "宝鸡", "韩城", "商洛", "榆林", "甘肃", "敦煌", "张掖", "嘉峪关", "天水", "甘南", "兰州", "临夏", "武威", "定西", "青海", "海西", "海北", "黄南", "西宁", "青海海南", "新疆", "喀什", "阿勒泰", "博尔塔拉", "伊犁", "吐鲁番", "昌吉", "克拉玛依", "乌鲁木齐", "克孜勒苏", "巴音郭楞", "阿克苏", "和田", "宁夏", "中卫", "银川", "石嘴山");
            case "西藏":
                return containsAny(c, "西藏", "拉萨", "山南", "日喀则", "林芝", "阿里", "昌都", "那曲");
            case "两广海岛":
                return containsAny(c, "海南", "三亚", "万宁", "陵水", "海口", "保亭", "琼海", "文昌", "昌江", "广东", "广州", "深圳", "汕头", "江门", "珠海", "惠州", "阳江", "韶关", "肇庆", "潮州", "佛山", "梅州", "湛江", "汕尾", "东莞", "清远", "广西", "桂林", "北海", "崇左", "贺州", "南宁", "百色", "柳州", "钦州", "河池", "福建", "厦门", "福州", "南平", "漳州", "莆田", "宁德", "泉州", "龙岩", "三明", "台湾", "台北", "新北", "花莲", "嘉义", "台中", "台东", "高雄", "宜兰", "南投", "屏东", "香港", "澳门");
            case "东北华北":
                return containsAny(c, "黑龙江", "哈尔滨", "牡丹江", "黑河", "漠河", "大兴安岭", "佳木斯", "伊春", "齐齐哈尔", "吉林", "延边", "长春", "通化", "松原", "辽宁", "大连", "沈阳", "盘锦", "本溪", "丹东", "鞍山", "葫芦岛", "锦州", "内蒙古", "呼伦贝尔", "兴安盟", "赤峰", "鄂尔多斯", "呼和浩特", "乌兰察布", "河北", "承德", "秦皇岛", "雄安", "保定", "石家庄", "邯郸", "张家口", "唐山", "天津", "山西", "晋中", "大同", "临汾", "忻州", "太原", "朔州", "运城", "晋城", "吕梁", "山东", "泰安", "青岛", "威海", "济宁", "济南", "烟台", "枣庄", "日照", "潍坊", "临沂", "淄博", "东营", "菏泽");
            default:
                return true;
        }
    }

    private void updateCategoryChipCounts() {
        List<Spot> all = repo.getAllSpots();
        int nNat = 0, nHis = 0, nTown = 0, nSea = 0;
        for (Spot s : all) {
            if ("自然山水".equals(s.category)) nNat++;
            else if ("人文历史".equals(s.category)) nHis++;
            else if ("古城古镇".equals(s.category)) nTown++;
            else if ("海岛海滨".equals(s.category)) nSea++;
        }
        binding.chipAll.setText("全部 (" + all.size() + ")");
        binding.chipNature.setText("自然山水 (" + nNat + ")");
        binding.chipHistory.setText("人文历史 (" + nHis + ")");
        binding.chipTown.setText("古城古镇 (" + nTown + ")");
        binding.chipIsland.setText("海岛海滨 (" + nSea + ")");
        headerBinding.btnResetDiscoverFilter.setText("查看全部 " + all.size() + " 处景点");
    }

    private boolean containsAny(String src, String... keys) {
        for (String k : keys) {
            if (src.contains(k)) return true;
        }
        return false;
    }

    static class BannerHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView indexBadge, tag, title, sub;

        BannerHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivBannerImg);
            indexBadge = v.findViewById(R.id.tvBannerIndex);
            tag = v.findViewById(R.id.tvBannerTag);
            title = v.findViewById(R.id.tvBannerTitle);
            sub = v.findViewById(R.id.tvBannerSub);
        }
    }
}
