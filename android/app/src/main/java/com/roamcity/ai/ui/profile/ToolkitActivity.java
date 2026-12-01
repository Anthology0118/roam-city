package com.roamcity.ai.ui.profile;

import android.os.Bundle;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityToolkitBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ToolkitActivity extends AppCompatActivity {
    private ActivityToolkitBinding binding;
    private RoamRepository repo;
    private Spot altSpot, fromSpot, toSpot;
    private final List<Spot> budgetSpots = new ArrayList<>();
    private int tierIdx = 1; // 0 穷游, 1 舒适, 2 奢华
    private final String[] tierNames = {"学生穷游 (¥220/天)", "舒适精选 (¥480/天)", "轻奢度假 (¥960/天)"};
    private final int[] tierDailyCost = {220, 480, 960};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityToolkitBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());

        altSpot = findOrFirst("budalagong");
        fromSpot = findOrFirst("gugong");
        toSpot = findOrFirst("jiuzhaigou");
        budgetSpots.add(findOrFirst("gugong"));
        budgetSpots.add(findOrFirst("xihu"));
        budgetSpots.add(findOrFirst("bingmayong"));

        binding.btnPickAltSpot.setOnClickListener(v -> pickSpot("选择目标海拔景点", s -> {
            altSpot = s;
            updateAltitudeCard();
        }));
        binding.btnPickFrom.setOnClickListener(v -> pickSpot("选择出发地标", s -> {
            fromSpot = s;
            updateTransitCard();
        }));
        binding.btnPickTo.setOnClickListener(v -> pickSpot("选择到达地标", s -> {
            toSpot = s;
            updateTransitCard();
        }));
        binding.btnBudgetSpots.setOnClickListener(v -> showBudgetMultiPicker());
        binding.btnBudgetTier.setOnClickListener(v -> {
            tierIdx = (tierIdx + 1) % 3;
            updateBudgetCard();
        });

        updateAltitudeCard();
        updateTransitCard();
        updateBudgetCard();
    }

    private Spot findOrFirst(String id) {
        Spot s = repo.getSpotById(id);
        if (s != null) return s;
        return repo.getAllSpots().isEmpty() ? null : repo.getAllSpots().get(0);
    }

    interface SpotCb { void onPicked(Spot s); }

    private void pickSpot(String title, SpotCb cb) {
        List<Spot> all = repo.getAllSpots();
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) labels[i] = all.get(i).name + " (" + all.get(i).city + ")";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels, (d, which) -> cb.onPicked(all.get(which)))
                .show();
    }

    private void updateAltitudeCard() {
        if (altSpot == null) return;
        binding.btnPickAltSpot.setText("当前景区：" + altSpot.name + " (" + altSpot.city + ")");
        int elev = estimateElevMeters(altSpot);
        String risk = elev >= 3000 ? "⚠️ 高原风险（建议备氧气瓶/红景天，首日勿洗头剧烈运动）"
                : (elev >= 1500 ? "🌤️ 中高海拔（昼夜温差较大，建议带冲锋衣抓绒）"
                : "✅ 低海拔平原/盆地（气候温和，常规轻装出行即可）");
        double tempDrop = elev / 1000.0 * 6.0;
        binding.tvAltAdvice.setText(String.format(Locale.CHINA,
                "估算海拔：约 %d 米\n海拔温差：较同纬度海平面低约 %.1f ℃\n健康与穿衣建议：%s",
                elev, tempDrop, risk));
    }

    private int estimateElevMeters(Spot s) {
        if (s.lng < 94 && s.lat < 33) return 3650; // Tibet plateau
        if (s.lng < 103 && s.lat < 36) return 2600; // Western Sichuan / Qinghai / Yunnan
        if (s.lng < 105 && s.lat >= 36) return 1450; // Hexi corridor / Xinjiang
        if (s.name.contains("山") || s.name.contains("谷")) return 1100;
        return 120;
    }

    private void updateTransitCard() {
        if (fromSpot == null || toSpot == null) return;
        binding.btnPickFrom.setText("出发：" + fromSpot.name);
        binding.btnPickTo.setText("到达：" + toSpot.name);

        double km = RoutePlanner2Opt.haversineKm(fromSpot.lat, fromSpot.lng, toSpot.lat, toSpot.lng);
        double railH = km / 230.0 + 0.8;
        int railFee = (int) Math.round(km * 0.46);
        double airH = km / 780.0 + 2.5;
        int airFee = (int) Math.round(Math.max(420, km * 0.65));
        double carH = km / 82.0;
        int carFee = (int) Math.round(km * 0.95);

        binding.tvTransitResult.setText(String.format(Locale.CHINA,
                "大圆直线距离：%.1f km\n• 🚄 高铁：约 %.1f 小时 · 预估 ¥%d\n• ✈️ 航空：约 %.1f 小时（含值机）· 预估 ¥%d\n• 🚗 自驾：约 %.1f 小时（油费+过路）· 预估 ¥%d\n推荐方案：%s",
                km, railH, railFee, airH, airFee, carH, carFee, RoutePlanner2Opt.estimateTransit(km)));
    }

    private void showBudgetMultiPicker() {
        List<Spot> all = repo.getAllSpots();
        String[] labels = new String[all.size()];
        boolean[] checked = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Spot s = all.get(i);
            labels[i] = s.name + " (¥" + s.price + ")";
            for (Spot b : budgetSpots) if (b.id.equals(s.id)) checked[i] = true;
        }
        new AlertDialog.Builder(this)
                .setTitle("勾选行程计划景区")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (d, w) -> {
                    budgetSpots.clear();
                    for (int i = 0; i < all.size(); i++) if (checked[i]) budgetSpots.add(all.get(i));
                    updateBudgetCard();
                }).show();
    }

    private void updateBudgetCard() {
        binding.btnBudgetSpots.setText("已选景区 (" + budgetSpots.size() + ")");
        binding.btnBudgetTier.setText(tierNames[tierIdx]);
        int tickets = 0;
        for (Spot s : budgetSpots) tickets += s.price;
        int days = Math.max(1, (budgetSpots.size() + 1) / 2);
        int stayFood = days * tierDailyCost[tierIdx];
        int transit = Math.max(0, (budgetSpots.size() - 1) * 180);
        int total = tickets + stayFood + transit;
        binding.tvBudgetResult.setText(String.format(Locale.CHINA,
                "建议游览天数：%d 天\n• 景区门票合计：¥%d\n• 食宿开销估算：%d 天 × ¥%d = ¥%d\n• 城际/市内接驳：¥%d\n总预算预估：¥%d（人均）",
                days, tickets, days, tierDailyCost[tierIdx], stayFood, transit, total));
    }
}
