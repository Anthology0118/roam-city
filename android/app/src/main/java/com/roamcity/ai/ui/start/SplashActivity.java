package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivitySplashBinding;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.ui.main.MainActivity;

import java.util.concurrent.atomic.AtomicBoolean;

public class SplashActivity extends AppCompatActivity {
    private static final long SPLASH_DURATION_MS = 4500L;
    private static final long FAILSAFE_TIMEOUT_MS = 5200L;

    private ActivitySplashBinding binding;
    private SharedPreferences prefs;
    private MediaPlayer mediaPlayer;
    private Surface videoSurface;
    private CountDownTimer skipTimer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean navigated = new AtomicBoolean(false);
    private final Runnable failsafeRunnable = this::navigateNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences earlyPrefs = getSharedPreferences("roam_city_prefs", MODE_PRIVATE);
        prefs = earlyPrefs;
        if (earlyPrefs.getBoolean("dark_mode", false)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }

        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Pre-warm all 766 spots + RAG guides + SQLite completely off the main thread during splash
        new Thread(() -> {
            try {
                RoamRepository.getInstance(getApplicationContext());
            } catch (Throwable ignored) {
            }
        }, "RoamRepoPrewarm").start();

        final float density = getResources().getDisplayMetrics().density;
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ViewGroup.MarginLayoutParams skipLp = (ViewGroup.MarginLayoutParams) binding.btnSplashSkip.getLayoutParams();
            skipLp.topMargin = sysBars.top + Math.round(14 * density);
            binding.btnSplashSkip.setLayoutParams(skipLp);

            ViewGroup.MarginLayoutParams progLp = (ViewGroup.MarginLayoutParams) binding.layoutSplashProgress.getLayoutParams();
            progLp.bottomMargin = sysBars.bottom + Math.round(24 * density);
            binding.layoutSplashProgress.setLayoutParams(progLp);
            return insets;
        });

        binding.btnSplashSkip.setOnClickListener(v -> navigateNext());

        binding.vSplashProgress.setScaleX(0f);
        binding.vSplashProgress.animate()
                .scaleX(1f)
                .setDuration(SPLASH_DURATION_MS)
                .setInterpolator(new LinearInterpolator())
                .start();

        skipTimer = new CountDownTimer(SPLASH_DURATION_MS, 400L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (binding == null || isFinishing() || isDestroyed()) return;
                int sec = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                binding.btnSplashSkip.setText("跳过 " + sec + "s");
            }

            @Override
            public void onFinish() {
                if (binding == null || isFinishing() || isDestroyed()) return;
                binding.btnSplashSkip.setText("进入");
            }
        }.start();

        binding.tvSplashVideo.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                startSplashVideo(surface, width, height);
            }

            @Override
            public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {
                if (mediaPlayer != null && mediaPlayer.getVideoWidth() > 0 && mediaPlayer.getVideoHeight() > 0) {
                    applyCenterCropTransform(width, height, mediaPlayer.getVideoWidth(), mediaPlayer.getVideoHeight());
                }
            }

            @Override
            public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
                releaseMediaPlayer();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {
            }
        });

        mainHandler.postDelayed(failsafeRunnable, FAILSAFE_TIMEOUT_MS);
    }

    private void startSplashVideo(SurfaceTexture surfaceTexture, int viewW, int viewH) {
        if (navigated.get() || isFinishing() || isDestroyed()) {
            return;
        }
        try {
            releaseMediaPlayer();
            videoSurface = new Surface(surfaceTexture);
            mediaPlayer = new MediaPlayer();
            try (AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.splash_3d_journey)) {
                mediaPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            }
            mediaPlayer.setSurface(videoSurface);
            mediaPlayer.setVolume(0f, 0f);
            mediaPlayer.setLooping(false);

            mediaPlayer.setOnVideoSizeChangedListener((mp, vw, vh) ->
                    applyCenterCropTransform(viewW, viewH, vw, vh));

            mediaPlayer.setOnInfoListener((mp, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    fadeOutPoster();
                }
                return false;
            });

            mediaPlayer.setOnPreparedListener(mp -> {
                if (navigated.get()) return;
                applyCenterCropTransform(viewW, viewH, mp.getVideoWidth(), mp.getVideoHeight());
                mp.start();
                mainHandler.postDelayed(this::fadeOutPoster, 120L);
            });

            mediaPlayer.setOnCompletionListener(mp -> navigateNext());
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                scheduleFallbackTransition();
                return true;
            });

            mediaPlayer.prepareAsync();
        } catch (Exception ex) {
            scheduleFallbackTransition();
        }
    }

    private void fadeOutPoster() {
        if (binding == null || binding.ivSplashPoster.getVisibility() != android.view.View.VISIBLE) {
            return;
        }
        binding.ivSplashPoster.animate()
                .alpha(0f)
                .setDuration(180L)
                .withEndAction(() -> {
                    if (binding != null) {
                        binding.ivSplashPoster.setVisibility(android.view.View.GONE);
                    }
                })
                .start();
    }

    private void applyCenterCropTransform(int viewW, int viewH, int videoW, int videoH) {
        if (binding == null || viewW <= 0 || viewH <= 0 || videoW <= 0 || videoH <= 0) {
            return;
        }
        float viewRatio = (float) viewW / viewH;
        float videoRatio = (float) videoW / videoH;
        float scaleX = 1f;
        float scaleY = 1f;
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio;
        } else {
            scaleY = viewRatio / videoRatio;
        }
        Matrix matrix = new Matrix();
        matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f);
        binding.tvSplashVideo.setTransform(matrix);
    }

    private void scheduleFallbackTransition() {
        mainHandler.removeCallbacks(failsafeRunnable);
        mainHandler.postDelayed(this::navigateNext, 1600L);
    }

    private void navigateNext() {
        if (!navigated.compareAndSet(false, true)) {
            return;
        }
        mainHandler.removeCallbacksAndMessages(null);
        if (skipTimer != null) {
            skipTimer.cancel();
            skipTimer = null;
        }
        releaseMediaPlayer();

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
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
        if (videoSurface != null) {
            videoSurface.release();
            videoSurface = null;
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (skipTimer != null) {
            skipTimer.cancel();
            skipTimer = null;
        }
        releaseMediaPlayer();
        super.onDestroy();
    }
}