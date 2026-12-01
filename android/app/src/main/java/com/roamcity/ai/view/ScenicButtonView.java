package com.roamcity.ai.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;
import com.roamcity.ai.R;
import com.roamcity.ai.utils.ImageLoader;

/**
 * Reusable photo-backed scenic button control with frosted badge, scrim overlay, and spring press feedback.
 */
public class ScenicButtonView extends FrameLayout {
    private MaterialCardView cardRoot;
    private ImageView ivBg;
    private TextView tvBadge;
    private TextView tvTitle;
    private TextView tvSub;

    public ScenicButtonView(@NonNull Context context) {
        super(context);
        init(context, null);
    }

    public ScenicButtonView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    public ScenicButtonView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context ctx, AttributeSet attrs) {
        setClickable(true);
        setFocusable(true);
        LayoutInflater.from(ctx).inflate(R.layout.view_scenic_button, this, true);
        cardRoot = findViewById(R.id.cardRoot);
        ivBg = findViewById(R.id.ivScenicBg);
        tvBadge = findViewById(R.id.tvScenicBadge);
        tvTitle = findViewById(R.id.tvScenicTitle);
        tvSub = findViewById(R.id.tvScenicSub);

        String img = "jiuzhaigou.webp";
        String title = "";
        String sub = "";
        String badge = "";
        boolean compact = false;

        if (attrs != null) {
            TypedArray a = ctx.obtainStyledAttributes(attrs, R.styleable.ScenicButtonView);
            String sImg = a.getString(R.styleable.ScenicButtonView_scenicImage);
            String sTitle = a.getString(R.styleable.ScenicButtonView_scenicTitle);
            String sSub = a.getString(R.styleable.ScenicButtonView_scenicSubtitle);
            String sBadge = a.getString(R.styleable.ScenicButtonView_scenicBadge);
            compact = a.getBoolean(R.styleable.ScenicButtonView_scenicCompact, false);
            a.recycle();
            if (!TextUtils.isEmpty(sImg)) img = sImg;
            if (!TextUtils.isEmpty(sTitle)) title = sTitle;
            if (!TextUtils.isEmpty(sSub)) sub = sSub;
            if (!TextUtils.isEmpty(sBadge)) badge = sBadge;
        }

        if (compact) {
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            cardRoot.setRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 14f, getResources().getDisplayMetrics()));
        }

        setScenic(img, title, sub, badge);
    }

    public void setScenic(String imageFile, String title, String subtitle, String badge) {
        tvTitle.setText(title != null ? title : "");
        if (TextUtils.isEmpty(subtitle)) {
            tvSub.setVisibility(View.GONE);
        } else {
            tvSub.setVisibility(View.VISIBLE);
            tvSub.setText(subtitle);
        }
        if (TextUtils.isEmpty(badge)) {
            tvBadge.setVisibility(View.GONE);
        } else {
            tvBadge.setVisibility(View.VISIBLE);
            tvBadge.setText(badge);
        }
        if (!isInEditMode() && !TextUtils.isEmpty(imageFile)) {
            String uri = imageFile.startsWith("file://") || imageFile.startsWith("content://")
                    ? imageFile
                    : "file:///android_asset/scenes/" + imageFile;
            ImageLoader.load(getContext(), uri, ivBg);
        }
    }

    public void setAccentStroke(int color) {
        if (cardRoot != null) {
            cardRoot.setStrokeColor(color);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start();
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            animate().scaleX(1f).scaleY(1f).setDuration(140).start();
        }
        return super.dispatchTouchEvent(ev);
    }
}
