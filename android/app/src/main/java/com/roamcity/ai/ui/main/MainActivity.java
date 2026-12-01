package com.roamcity.ai.ui.main;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        fragments = new Fragment[]{
                new DiscoverFragment(),
                new MallFragment(),
                new AiPlannerFragment(),
                new CommunityFragment(),
                new ProfileFragment()
        };

        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        for (int i = 0; i < fragments.length; i++) {
            tx.add(R.id.fragmentContainer, fragments[i], "tab_" + i);
            if (i != 0) tx.hide(fragments[i]);
        }
        tx.commit();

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
    }

    private void applyDockTheme(ScenicThemeManager.ScenicTheme t) {
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.sceneFile, binding.ivDockBg);
        binding.vDockOverlay.setBackgroundColor(t.dockOverlayColor);
        binding.vDockTopAccent.setBackgroundColor(t.primaryLight);

        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[0], binding.ivTabBgDiscover);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[1], binding.ivTabBgMall);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[2], binding.ivTabBgCommunity);
        ImageLoader.load(this, "file:///android_asset/scenes/" + t.tabScenes[3], binding.ivTabBgProfile);

        float radPx = dpF(t.cardRadiusDp);
        binding.cardNavDiscover.setRadius(radPx);
        binding.cardNavMall.setRadius(radPx);
        binding.cardNavCommunity.setRadius(radPx);
        binding.cardNavProfile.setRadius(radPx);

        ImageLoader.load(this, "file:///android_asset/scenes/" + t.centerTreeScene, binding.ivAiOrbBg);
        binding.vAiOrbTint.setBackgroundColor((t.primary & 0x00FFFFFF) | 0x66000000);
        binding.fabAiCenter.setStrokeColor(t.accent);
    }

    public void switchTab(int index) {
        if (index < 0 || index >= fragments.length) return;
        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        tx.hide(fragments[currentTab]).show(fragments[index]).commitAllowingStateLoss();
        currentTab = index;
        refreshTabTint();
    }

    private void refreshTabTint() {
        ScenicThemeManager.ScenicTheme t = activeTheme != null ? activeTheme : ScenicThemeManager.getCurrent(this);
        int onColor = t.tabLabelColor;
        int offColor = t.tabLabelIdleColor;
        int strokeOn = t.accent;

        setCardTabState(binding.cardNavDiscover, binding.tvNavDiscover, currentTab == 0, onColor, offColor, strokeOn);
        setCardTabState(binding.cardNavMall, binding.tvNavMall, currentTab == 1, onColor, offColor, strokeOn);
        binding.tvNavAi.setTextColor(currentTab == 2 ? onColor : offColor);
        binding.fabAiCenter.setStrokeColor(currentTab == 2 ? onColor : 0xFFFFFFFF);
        setCardTabState(binding.cardNavCommunity, binding.tvNavCommunity, currentTab == 3, onColor, offColor, strokeOn);
        setCardTabState(binding.cardNavProfile, binding.tvNavProfile, currentTab == 4, onColor, offColor, strokeOn);
    }

    public void openAiWithPrompt(String prompt) {
        switchTab(2);
        if (fragments != null && fragments.length > 2 && fragments[2] instanceof AiPlannerFragment) {
            ((AiPlannerFragment) fragments[2]).sendExternalQuery(prompt);
        }
    }

    private void setCardTabState(MaterialCardView card, TextView tv, boolean on, int onColor, int offColor, int strokeOn) {
        tv.setTextColor(on ? onColor : offColor);
        tv.getPaint().setFakeBoldText(on);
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

    private float dpF(float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private int dpInt(float dp) {
        return Math.round(dpF(dp));
    }
}
