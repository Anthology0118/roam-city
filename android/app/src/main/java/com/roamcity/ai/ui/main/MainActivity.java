package com.roamcity.ai.ui.main;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.ImageViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.card.MaterialCardView;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivityMainBinding;
import com.roamcity.ai.ui.ai.AiPlannerFragment;
import com.roamcity.ai.ui.community.CommunityFragment;
import com.roamcity.ai.ui.discover.DiscoverFragment;
import com.roamcity.ai.ui.mall.MallFragment;
import com.roamcity.ai.ui.profile.ProfileFragment;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private Fragment[] fragments;
    private int currentTab = 0;
    private ScenicThemeManager.ScenicTheme activeTheme;
    private long lastBackPressAt = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        fragments = new Fragment[5];
        for (int i = 0; i < fragments.length; i++) {
            fragments[i] = getSupportFragmentManager().findFragmentByTag("tab_" + i);
        }
        if (fragments[0] == null) {
            fragments[0] = new DiscoverFragment();
            getSupportFragmentManager()
                    .beginTransaction()
                    .add(R.id.fragmentContainer, fragments[0], "tab_0")
                    .commit();
        }

        binding.navDiscover.setOnClickListener(v -> switchTab(0));
        binding.navMall.setOnClickListener(v -> switchTab(1));
        binding.navAiSpacer.setOnClickListener(v -> switchTab(2));
        binding.fabAiCenter.setOnClickListener(v -> {
            v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction(() ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            switchTab(2);
        });
        binding.navCommunity.setOnClickListener(v -> switchTab(3));
        binding.navProfile.setOnClickListener(v -> switchTab(4));

        RoamRepository.getInstance(this).getCartCountLive().observe(this, count -> {
            if (count != null && count > 0) {
                binding.tvCartBadge.setVisibility(View.VISIBLE);
                binding.tvCartBadge.setText(count > 99 ? "99+" : String.valueOf(count));
            } else {
                binding.tvCartBadge.setVisibility(View.GONE);
            }
        });

        ScenicThemeManager.getThemeLive(this).observe(this, theme -> {
            if (theme == null) return;
            activeTheme = theme;
            applyDockTheme(theme);
            refreshTabTint();
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (currentTab != 0) {
                    switchTab(0);
                    return;
                }
                long now = System.currentTimeMillis();
                if (now - lastBackPressAt < 2000L) {
                    finish();
                } else {
                    lastBackPressAt = now;
                    Toast.makeText(MainActivity.this, "再按一次返回键退出山河行", Toast.LENGTH_SHORT).show();
                }
            }
        });

        handleIntentPrompt(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntentPrompt(intent);
    }

    private void handleIntentPrompt(Intent intent) {
        if (intent == null) return;
        String prompt = intent.getStringExtra("open_ai_prompt");
        if (!TextUtils.isEmpty(prompt)) {
            intent.removeExtra("open_ai_prompt");
            binding.getRoot().post(() -> openAiWithPrompt(prompt));
        }
    }

    private void applyDockTheme(ScenicThemeManager.ScenicTheme t) {
        if (t.isNativeStyle) {
            binding.ivDockBg.setVisibility(View.GONE);
            binding.vDockOverlay.setBackgroundColor(ScenicThemeManager.resolveNativeDockBg(this));
            binding.vDockTopAccent.setBackgroundColor(ScenicThemeManager.resolveNativeDivider(this));

            setTabSceneVisibility(View.GONE);
            clearCardStyle(binding.cardNavDiscover);
            clearCardStyle(binding.cardNavMall);
            clearCardStyle(binding.cardNavCommunity);
            clearCardStyle(binding.cardNavProfile);
            return;
        }

        binding.ivDockBg.setVisibility(View.VISIBLE);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.sceneFile, binding.ivDockBg);
        binding.vDockOverlay.setBackgroundColor(t.dockOverlayColor);
        binding.vDockTopAccent.setBackgroundColor(t.primaryLight);

        setTabSceneVisibility(View.VISIBLE);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[0], binding.ivTabBgDiscover);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[1], binding.ivTabBgMall);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[2], binding.ivTabBgCommunity);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[3], binding.ivTabBgProfile);

        float radPx = dpF(t.cardRadiusDp);
        binding.cardNavDiscover.setRadius(radPx);
        binding.cardNavMall.setRadius(radPx);
        binding.cardNavCommunity.setRadius(radPx);
        binding.cardNavProfile.setRadius(radPx);

        binding.cardNavDiscover.setCardElevation(dpF(1.5f));
        binding.cardNavMall.setCardElevation(dpF(1.5f));
        binding.cardNavCommunity.setCardElevation(dpF(1.5f));
        binding.cardNavProfile.setCardElevation(dpF(1.5f));

        binding.fabAiCenter.setStrokeColor(t.accent);
    }

    private void setTabSceneVisibility(int visibility) {
        binding.ivTabBgDiscover.setVisibility(visibility);
        binding.ivTabBgMall.setVisibility(visibility);
        binding.ivTabBgCommunity.setVisibility(visibility);
        binding.ivTabBgProfile.setVisibility(visibility);
        binding.vTabScrimDiscover.setVisibility(visibility);
        binding.vTabScrimMall.setVisibility(visibility);
        binding.vTabScrimCommunity.setVisibility(visibility);
        binding.vTabScrimProfile.setVisibility(visibility);
    }

    private void clearCardStyle(MaterialCardView card) {
        card.setCardBackgroundColor(Color.TRANSPARENT);
        card.setCardElevation(0f);
        card.setStrokeWidth(0);
        card.setRadius(0f);
    }

    private Fragment createTabFragment(int index) {
        switch (index) {
            case 1: return new MallFragment();
            case 2: return new AiPlannerFragment();
            case 3: return new CommunityFragment();
            case 4: return new ProfileFragment();
            default: return new DiscoverFragment();
        }
    }

    public void switchTab(int index) {
        if (index < 0 || index >= fragments.length) return;
        if (index == currentTab && fragments[index] != null) return;
        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        if (fragments[currentTab] != null && fragments[currentTab].isAdded()) {
            tx.hide(fragments[currentTab]);
        }
        if (fragments[index] == null) {
            fragments[index] = createTabFragment(index);
            tx.add(R.id.fragmentContainer, fragments[index], "tab_" + index);
        } else {
            tx.show(fragments[index]);
        }
        tx.commitAllowingStateLoss();
        currentTab = index;
        refreshTabTint();
    }

    private void refreshTabTint() {
        ScenicThemeManager.ScenicTheme t = activeTheme != null ? activeTheme : ScenicThemeManager.getCurrent(this);
        boolean nativeStyle = t.isNativeStyle;
        int onColor = t.tabLabelColor;
        int offColor = nativeStyle ? ScenicThemeManager.resolveNativeTabIdle(this) : t.tabLabelIdleColor;
        int strokeOn = t.accent;

        setCardTabState(binding.cardNavDiscover, binding.ivNavDiscover, binding.tvNavDiscover, currentTab == 0, nativeStyle, onColor, offColor, strokeOn);
        setCardTabState(binding.cardNavMall, binding.ivNavMall, binding.tvNavMall, currentTab == 1, nativeStyle, onColor, offColor, strokeOn);
        boolean aiSelected = currentTab == 2;
        binding.tvNavAi.setTextColor(aiSelected ? onColor : offColor);
        binding.tvNavAi.getPaint().setFakeBoldText(aiSelected);
        int idleAiStroke = nativeStyle ? ScenicThemeManager.resolveNativeDivider(this) : 0xE6FFFFFF;
        binding.fabAiCenter.setStrokeColor(aiSelected ? onColor : idleAiStroke);
        binding.fabAiCenter.setStrokeWidth(aiSelected ? dpInt(2.5f) : dpInt(1.8f));
        binding.fabAiCenter.animate()
                .scaleX(aiSelected ? 1.06f : 1.0f)
                .scaleY(aiSelected ? 1.06f : 1.0f)
                .setDuration(150)
                .start();
        setCardTabState(binding.cardNavCommunity, binding.ivNavCommunity, binding.tvNavCommunity, currentTab == 3, nativeStyle, onColor, offColor, strokeOn);
        setCardTabState(binding.cardNavProfile, binding.ivNavProfile, binding.tvNavProfile, currentTab == 4, nativeStyle, onColor, offColor, strokeOn);
    }

    public void openAiWithPrompt(String prompt) {
        switchTab(2);
        getSupportFragmentManager().executePendingTransactions();
        if (fragments != null && fragments.length > 2 && fragments[2] instanceof AiPlannerFragment) {
            ((AiPlannerFragment) fragments[2]).sendExternalQuery(prompt);
        }
    }

    private void setCardTabState(MaterialCardView card, ImageView icon, TextView tv,
                                 boolean on, boolean nativeStyle, int onColor, int offColor, int strokeOn) {
        tv.setTextColor(on ? onColor : offColor);
        tv.getPaint().setFakeBoldText(on);
        if (nativeStyle) {
            card.setStrokeWidth(0);
            card.setCardBackgroundColor(Color.TRANSPARENT);
            ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(on ? onColor : offColor));
            card.animate()
                    .scaleX(on ? 1.1f : 1f)
                    .scaleY(on ? 1.1f : 1f)
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(150)
                    .start();
        } else {
            ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(Color.WHITE));
            card.setStrokeWidth(on ? dpInt(2.2f) : dpInt(1f));
            card.setStrokeColor(on ? strokeOn : 0x66FFFFFF);
            card.animate()
                    .scaleX(on ? 1.08f : 1f)
                    .scaleY(on ? 1.08f : 1f)
                    .translationY(on ? -dpF(2f) : 0f)
                    .alpha(on ? 1f : 0.80f)
                    .setDuration(150)
                    .start();
        }
    }

    private float dpF(float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private int dpInt(float dp) {
        return Math.round(dpF(dp));
    }
}
