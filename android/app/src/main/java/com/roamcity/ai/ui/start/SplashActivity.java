package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.DecelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivitySplashBinding;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.ui.main.MainActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

public class SplashActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        RoamRepository repo = RoamRepository.getInstance(this);
        SharedPreferences prefs = repo.getPrefs();
        if (prefs.getBoolean("dark_mode", false)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }

        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ActivitySplashBinding binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ScenicThemeManager.ScenicTheme theme = ScenicThemeManager.getCurrent(this);
        ImageLoader.load(this, "file:///android_asset/scenes/" + theme.sceneFile, binding.ivSplashBg);
        binding.vSplashScrim.setBackgroundColor(theme.dockOverlayColor);

        DecelerateInterpolator ease = new DecelerateInterpolator(1.6f);

        // Gentle scenic zoom (Ken Burns feel)
        binding.ivSplashBg.setScaleX(1.08f);
        binding.ivSplashBg.setScaleY(1.08f);
        binding.ivSplashBg.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration(1150)
                .setInterpolator(ease)
                .start();

        // Staggered entrance for icon card, title, and subtitle
        binding.splashIconCard.setAlpha(0f);
        binding.splashIconCard.setTranslationY(28f);
        binding.splashIconCard.setScaleX(0.9f);
        binding.splashIconCard.setScaleY(0.9f);
        binding.splashIconCard.animate()
                .alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(520)
                .setInterpolator(ease)
                .start();

        binding.tvSplashTitle.setAlpha(0f);
        binding.tvSplashTitle.setTranslationY(20f);
        binding.tvSplashTitle.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(160)
                .setDuration(460)
                .setInterpolator(ease)
                .start();

        binding.tvSplashSub.setAlpha(0f);
        binding.tvSplashSub.setTranslationY(14f);
        binding.tvSplashSub.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(280)
                .setDuration(460)
                .setInterpolator(ease)
                .start();

        // Subtle progress fill
        binding.vSplashProgress.setScaleX(0f);
        binding.vSplashProgress.animate()
                .scaleX(1f)
                .setStartDelay(120)
                .setDuration(1050)
                .setInterpolator(ease)
                .start();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            boolean seenOb = prefs.getBoolean("seen_onboarding", false);
            boolean loggedIn = AuthManager.isLoggedIn(this);
            Intent next;
            if (!seenOb) {
                next = new Intent(this, OnboardingActivity.class);
            } else if (!loggedIn) {
                next = new Intent(this, LoginActivity.class);
            } else {
                next = new Intent(this, MainActivity.class);
            }
            startActivity(next);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, 1250);
    }
}
