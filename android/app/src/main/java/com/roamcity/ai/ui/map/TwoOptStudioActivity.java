package com.roamcity.ai.ui.map;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityTwoOptStudioBinding;
import com.roamcity.ai.ui.theme.ScenicThemeManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class TwoOptStudioActivity extends AppCompatActivity {
    private ActivityTwoOptStudioBinding binding;
    private RoamRepository repo;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private RoutePlanner2Opt.SolveHistory history;
    private int stepIdx = 0;
    private boolean playing = true;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!playing || history == null || history.steps.isEmpty()) return;
            if (stepIdx < history.steps.size() - 1) {
                stepIdx++;
                renderCurrentStep();
                handler.postDelayed(this, 900);
            } else {
                playing = false;
                binding.btnPlayPause.setText("🔄 重新演示");
            }
        }
    };

    @SuppressWarnings("unchecked")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTwoOptStudioBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        ScenicThemeManager.getThemeLive(this).observe(this, theme -> {
            if (theme != null) {
                binding.rootTwoOptStudio.setBackgroundColor(ScenicThemeManager.resolvePageBg(this, theme));
            }
        });

        binding.btnBack.setOnClickListener(v -> finish());

        ArrayList<String> extraIds = (ArrayList<String>) getIntent().getSerializableExtra("spot_ids");
        List<Spot> initial = new ArrayList<>();
        if (extraIds != null && extraIds.size() >= 3) {
            for (String id : extraIds) {
                Spot s = repo.getSpotById(id);
                if (s != null) initial.add(s);
            }
        }
        if (initial.size() < 4) {
            String[] defaults = {"gugong", "xihu", "bingmayong", "jiuzhaigou", "guilin", "zhangjiajie", "budalagong", "huangshan"};
            initial.clear();
            for (String id : defaults) {
                Spot s = repo.getSpotById(id);
                if (s != null) initial.add(s);
            }
        }
        startSimulation(initial);

        binding.btnShuffle8.setOnClickListener(v -> {
            List<Spot> pool = new ArrayList<>(repo.getAllSpots());
            Collections.shuffle(pool);
            startSimulation(pool.subList(0, Math.min(8, pool.size())));
        });

        binding.btnPlayPause.setOnClickListener(v -> {
            if (history == null || history.steps.isEmpty()) return;
            if (stepIdx >= history.steps.size() - 1 && !playing) {
                stepIdx = 0;
                playing = true;
                binding.btnPlayPause.setText("⏸ 暂停演示");
                renderCurrentStep();
                handler.postDelayed(ticker, 900);
            } else {
                playing = !playing;
                binding.btnPlayPause.setText(playing ? "⏸ 暂停演示" : "▶ 继续演示");
                if (playing) handler.postDelayed(ticker, 900);
            }
        });

        binding.btnNextStep.setOnClickListener(v -> {
            playing = false;
            binding.btnPlayPause.setText("▶ 继续演示");
            if (history != null && !history.steps.isEmpty()) {
                stepIdx = (stepIdx + 1) % history.steps.size();
                renderCurrentStep();
            }
        });

        binding.btnSendToMap3d.setOnClickListener(v -> {
            if (history == null || history.steps.isEmpty()) return;
            List<Spot> finalSpots = history.steps.get(history.steps.size() - 1).order;
            ItineraryPlan plan = RoutePlanner2Opt.buildItinerary(finalSpots, Math.max(3, finalSpots.size() / 2), null, 8.5, finalSpots.get(0).id);
            repo.setActiveMapPlan(plan);
            startActivity(new Intent(this, Map3DActivity.class));
            finish();
        });
    }

    private void startSimulation(List<Spot> spots) {
        handler.removeCallbacks(ticker);
        history = RoutePlanner2Opt.solveWithHistory(spots);
        stepIdx = 0;
        playing = true;
        binding.btnPlayPause.setText("⏸ 暂停演示");
        renderCurrentStep();
        handler.postDelayed(ticker, 900);
    }

    private void renderCurrentStep() {
        if (history == null || history.steps.isEmpty()) return;
        RoutePlanner2Opt.SolveStep st = history.steps.get(stepIdx);
        boolean isFinal = stepIdx == history.steps.size() - 1;
        binding.canvasTwoOpt.setStep(st, isFinal);
        binding.tvStepProgress.setText(String.format(Locale.CHINA, "优化第 %d / %d 步  %s",
                stepIdx + 1, history.steps.size(), isFinal ? "✅ 已排成最顺路线" : "🔄 正在优化绕路站点..."));
        binding.tvStepCaption.setText(st.caption);
        double savedSoFar = Math.max(0, history.initialKm - st.totalKm);
        binding.tvSummaryDelta.setText(String.format(Locale.CHINA,
                "初始 %.1f km → 当前 %.1f km（已削减 %.1f km · 约省 %.1f 小时高铁车程）",
                history.initialKm, st.totalKm, savedSoFar, savedSoFar / 240.0));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(ticker);
    }
}
