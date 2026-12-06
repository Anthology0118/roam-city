package com.roamcity.ai.view;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal photographic theme picker letting users switch landscape skins in one tap.
 */
public class ScenicThemeStripView extends HorizontalScrollView {
    private final LinearLayout row;
    private final List<MaterialCardView> cards = new ArrayList<>();
    private final List<ScenicThemeManager.ScenicTheme> items = ScenicThemeManager.PRESETS;

    public ScenicThemeStripView(Context context) {
        this(context, null);
    }

    public ScenicThemeStripView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        buildItems(context);
    }

    private void buildItems(Context ctx) {
        int cardW = dp(104);
        int cardH = dp(58);
        int gap = dp(8);
        String activeId = ScenicThemeManager.getCurrent(ctx).id;

        for (int i = 0; i < items.size(); i++) {
            ScenicThemeManager.ScenicTheme t = items.get(i);
            MaterialCardView card = new MaterialCardView(ctx);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
            if (i < items.size() - 1) lp.setMarginEnd(gap);
            card.setLayoutParams(lp);
            card.setRadius(dp(12));
            card.setCardElevation(dp(1));
            boolean active = t.id.equals(activeId);
            card.setStrokeWidth(active ? dp(2.2f) : dp(1));
            card.setStrokeColor(active ? t.accent : (t.isNativeStyle ? 0xFFCBD5E1 : 0x33FFFFFF));

            FrameLayout inner = new FrameLayout(ctx);
            if (t.isNativeStyle) {
                View bg = new View(ctx);
                bg.setBackgroundColor(ScenicThemeManager.isDarkMode(ctx) ? 0xFF1E293B : 0xFFF8FAFC);
                inner.addView(bg, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            } else {
                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if (!isInEditMode()) {
                    ImageLoader.load(ctx, "file:///android_asset/scenes/" + t.sceneFile, iv);
                } else {
                    iv.setBackgroundColor(t.primary);
                }
                inner.addView(iv, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

                View scrim = new View(ctx);
                scrim.setBackgroundColor(t.headerScrim);
                inner.addView(scrim, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            }

            TextView label = new TextView(ctx);
            label.setText((active ? "✓ " : "") + t.name);
            label.setTextColor(t.isNativeStyle
                    ? (ScenicThemeManager.isDarkMode(ctx) ? Color.WHITE : 0xFF0F172A)
                    : Color.WHITE);
            label.setTextSize(11.5f);
            label.getPaint().setFakeBoldText(true);
            label.setGravity(Gravity.CENTER);
            inner.addView(label, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            card.addView(inner);
            card.setTag(label);
            card.setOnClickListener(v -> {
                ScenicThemeManager.setTheme(ctx, t.id);
                refreshSelection(t.id);
            });
            cards.add(card);
            row.addView(card);
        }
    }

    public void refreshSelection(String activeId) {
        for (int i = 0; i < cards.size(); i++) {
            MaterialCardView card = cards.get(i);
            ScenicThemeManager.ScenicTheme t = items.get(i);
            boolean active = t.id.equals(activeId);
            card.setStrokeWidth(active ? dp(2.2f) : dp(1));
            card.setStrokeColor(active ? t.accent : (t.isNativeStyle ? 0xFFCBD5E1 : 0x33FFFFFF));
            Object tag = card.getTag();
            if (tag instanceof TextView) {
                ((TextView) tag).setText((active ? "✓ " : "") + t.name);
            }
        }
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
