package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivityOnboardingBinding;
import com.roamcity.ai.utils.ImageLoader;

public class OnboardingActivity extends AppCompatActivity {
    private ActivityOnboardingBinding binding;

    private static final String[][] PAGES = {
            {"file:///android_asset/scenes/jiuzhaigou.webp", "126 处华夏实景地标", "AI 智能规划 · 零绕路 2-opt", "多轮对话秒级生成不绕路行程，融合 Hybrid RAG 避坑攻略与实时门票余票核验。"},
            {"file:///android_asset/scenes/everest.webp", "Three.js 34 省 3D 沙盘", "立体浮雕地形 · 三大主题", "青藏高原、天山与东部平原真实海拔起伏，飞线动画串联每一段山河旅途。"},
            {"file:///android_asset/scenes/gugong.webp", "文旅严选好物 & 足迹账本", "文创特产 · 一站式闭环", "博物馆联名文创、地道特产与高原户外装备一键加购，记录每一次山海消费与足迹。"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.vpOnboarding.setAdapter(new RecyclerView.Adapter<ObHolder>() {
            @NonNull
            @Override
            public ObHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_onboarding, parent, false);
                return new ObHolder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull ObHolder h, int pos) {
                String[] p = PAGES[pos];
                ImageLoader.load(OnboardingActivity.this, p[0], h.iv);
                h.badge.setText(p[1]);
                h.title.setText(p[2]);
                h.desc.setText(p[3]);
            }

            @Override
            public int getItemCount() {
                return PAGES.length;
            }
        });

        updateDots(0);
        binding.vpOnboarding.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateDots(position);
                binding.btnNext.setText(position == PAGES.length - 1 ? "开启漫游之旅" : "下一步");
            }
        });

        binding.btnSkip.setOnClickListener(v -> finishOnboarding());
        binding.btnNext.setOnClickListener(v -> {
            int cur = binding.vpOnboarding.getCurrentItem();
            if (cur < PAGES.length - 1) {
                binding.vpOnboarding.setCurrentItem(cur + 1, true);
            } else {
                finishOnboarding();
            }
        });
    }

    private void updateDots(int active) {
        binding.dotsContainer.removeAllViews();
        for (int i = 0; i < PAGES.length; i++) {
            View dot = new View(this);
            int w = (int) ((i == active ? 24 : 8) * getResources().getDisplayMetrics().density);
            int h = (int) (8 * getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
            lp.setMargins(6, 0, 6, 0);
            dot.setLayoutParams(lp);
            dot.setBackgroundResource(i == active ? R.drawable.bg_btn_primary : R.drawable.bg_glass_pill);
            binding.dotsContainer.addView(dot);
        }
    }

    private void finishOnboarding() {
        RoamRepository.getInstance(this).getPrefs().edit().putBoolean("seen_onboarding", true).apply();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    static class ObHolder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView badge, title, desc;

        ObHolder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivObCover);
            badge = v.findViewById(R.id.tvObBadge);
            title = v.findViewById(R.id.tvObTitle);
            desc = v.findViewById(R.id.tvObDesc);
        }
    }
}
