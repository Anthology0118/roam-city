package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.OvershootInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivitySplashBinding;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.ui.main.MainActivity;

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

        binding.splashCenter.setAlpha(0f);
        binding.splashCenter.setScaleX(0.84f);
        binding.splashCenter.setScaleY(0.84f);
        binding.splashCenter.animate()
                .alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(600)
                .setInterpolator(new OvershootInterpolator(1.1f))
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
        }, 850);
    }
}
