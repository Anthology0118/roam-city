package com.roamcity.ai.ui.theme;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.roamcity.ai.data.RoamRepository;

import java.util.Arrays;
import java.util.List;

/**
 * Multi-theme Oriental Landscape engine supporting 5 distinct QQ-style scenic skins
 * including bottom dock backgrounds, distinct tab card radii, and photo-backed tab thumbnails.
 */
public class ScenicThemeManager {
    private static final String PREF_KEY = "scenic_theme_id";

    public static class ScenicTheme {
        public final String id;
        public final String name;
        public final String sceneFile;
        public final int primary;
        public final int primaryLight;
        public final int accent;
        public final int pageBgLight;
        public final int headerScrim;
        public final String[] tabScenes; // 4 scenic thumbnails for Discover/Mall/Community/Profile
        public final String centerTreeScene;
        public final int dockOverlayColor;
        public final int tabLabelColor;
        public final int tabLabelIdleColor;
        public final float cardRadiusDp;
        public final boolean isNativeStyle;

        public ScenicTheme(String id, String name, String sceneFile,
                           int primary, int primaryLight, int accent, int pageBgLight, int headerScrim,
                           String[] tabScenes, String centerTreeScene,
                           int dockOverlayColor, int tabLabelColor, int tabLabelIdleColor, float cardRadiusDp) {
            this(id, name, sceneFile, primary, primaryLight, accent, pageBgLight, headerScrim,
                    tabScenes, centerTreeScene, dockOverlayColor, tabLabelColor, tabLabelIdleColor, cardRadiusDp, false);
        }

        public ScenicTheme(String id, String name, String sceneFile,
                           int primary, int primaryLight, int accent, int pageBgLight, int headerScrim,
                           String[] tabScenes, String centerTreeScene,
                           int dockOverlayColor, int tabLabelColor, int tabLabelIdleColor, float cardRadiusDp,
                           boolean isNativeStyle) {
            this.id = id;
            this.name = name;
            this.sceneFile = sceneFile;
            this.primary = primary;
            this.primaryLight = primaryLight;
            this.accent = accent;
            this.pageBgLight = pageBgLight;
            this.headerScrim = headerScrim;
            this.tabScenes = tabScenes;
            this.centerTreeScene = centerTreeScene;
            this.dockOverlayColor = dockOverlayColor;
            this.tabLabelColor = tabLabelColor;
            this.tabLabelIdleColor = tabLabelIdleColor;
            this.cardRadiusDp = cardRadiusDp;
            this.isNativeStyle = isNativeStyle;
        }
    }

    public static final List<ScenicTheme> PRESETS = Arrays.asList(
            new ScenicTheme("jade", "千里青绿", "jiuzhaigou.webp",
                    0xFF0F766E, 0xFF14B8A6, 0xFFD97706, 0xFFF6F4EE, 0x990A2B28,
                    new String[]{"guilin.webp", "huangshan.webp", "jiuzhaigou.webp", "chaka.webp"},
                    "jiuzhaigou.webp", 0xD80A2623, 0xFFFDE68A, 0xD9E2F5F1, 12f),
            new ScenicTheme("danxia", "丹霞熔金", "danxia.webp",
                    0xFFB91C1C, 0xFFEA580C, 0xFFF59E0B, 0xFFFAF5F0, 0x993B1206,
                    new String[]{"danxia.webp", "gugong.webp", "greatwall.webp", "jiayuguan.webp"},
                    "danxia.webp", 0xD83A1407, 0xFFFDE68A, 0xD9FFE8D6, 18f),
            new ScenicTheme("snow", "晴雪苍穹", "daocheng.webp",
                    0xFF0369A1, 0xFF0EA5E9, 0xFF38BDF8, 0xFFF2F7FA, 0x990B263D,
                    new String[]{"everest.webp", "daocheng.webp", "changbaishan.webp", "harbinice.webp"},
                    "daocheng.webp", 0xD80B243A, 0xFFBAE6FD, 0xD9E0F2FE, 8f),
            new ScenicTheme("mist", "江南烟雨", "hongcun.webp",
                    0xFF334155, 0xFF475569, 0xFFEC4899, 0xFFF6F4F7, 0x991E293B,
                    new String[]{"hongcun.webp", "fenghuang.webp", "dali.webp", "gulangyu.webp"},
                    "hongcun.webp", 0xDC1C2434, 0xFFFBCFE8, 0xD9E2E8F0, 6f),
            new ScenicTheme("palace", "紫禁秋韵", "gugong.webp",
                    0xFF92400E, 0xFFD97706, 0xFFF59E0B, 0xFFFAF6EE, 0x99381A08,
                    new String[]{"gugong.webp", "chengde.webp", "fuzimiao.webp", "hongyadong.webp"},
                    "gugong.webp", 0xDC381808, 0xFFFDE047, 0xD9FEF3C7, 10f),
            new ScenicTheme("native", "原生极简", "jiuzhaigou.webp",
                    0xFF0F766E, 0xFF14B8A6, 0xFF0F766E, 0xFFF7F8FA, 0xFF0F766E,
                    new String[]{"guilin.webp", "huangshan.webp", "jiuzhaigou.webp", "chaka.webp"},
                    "jiuzhaigou.webp", 0xFFFFFFFF, 0xFF0F766E, 0xFF64748B, 0f, true)
    );

    private static final MutableLiveData<ScenicTheme> THEME_LIVE = new MutableLiveData<>();

    public static ScenicTheme getCurrent(Context ctx) {
        ScenicTheme cached = THEME_LIVE.getValue();
        if (cached != null) return cached;
        String saved = RoamRepository.getInstance(ctx).getPrefs().getString(PREF_KEY, "jade");
        ScenicTheme found = findById(saved);
        THEME_LIVE.setValue(found);
        return found;
    }

    public static LiveData<ScenicTheme> getThemeLive(Context ctx) {
        if (THEME_LIVE.getValue() == null) {
            getCurrent(ctx);
        }
        return THEME_LIVE;
    }

    public static void setTheme(Context ctx, String themeId) {
        ScenicTheme next = findById(themeId);
        RoamRepository.getInstance(ctx).getPrefs().edit().putString(PREF_KEY, next.id).apply();
        THEME_LIVE.setValue(next);
    }

    public static ScenicTheme findById(String id) {
        for (ScenicTheme t : PRESETS) {
            if (t.id.equals(id)) return t;
        }
        return PRESETS.get(0);
    }

    public static boolean isDarkMode(Context ctx) {
        int mask = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int resolvePageBg(Context ctx, ScenicTheme t) {
        return isDarkMode(ctx) ? 0xFF0C1618 : t.pageBgLight;
    }

    public static int resolveNativeDockBg(Context ctx) {
        return isDarkMode(ctx) ? 0xFF111827 : 0xFFFFFFFF;
    }

    public static int resolveNativeDivider(Context ctx) {
        return isDarkMode(ctx) ? 0xFF1F2937 : 0xFFE5E7EB;
    }

    public static int resolveNativeTabIdle(Context ctx) {
        return isDarkMode(ctx) ? 0xFF94A3B8 : 0xFF64748B;
    }

    public static GradientDrawable makePillGradient(int startColor, int endColor, float radiusPx) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable makeOrbDrawable(int startColor, int endColor) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        d.setShape(GradientDrawable.OVAL);
        d.setStroke(8, 0xFFFFFFFF);
        return d;
    }
}
