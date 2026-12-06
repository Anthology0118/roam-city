package com.roamcity.ai.utils;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.Toast;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.roamcity.ai.data.RoamRepository;

import java.util.ArrayList;
import java.util.List;

public class ReviewDialogHelper {
    public interface OnSavedListener {
        void onSaved();
    }

    public static void showReviewDialog(
            Context ctx,
            String targetType,
            String targetId,
            String targetTitle,
            String orderRef,
            OnSavedListener onSaved
    ) {
        LinearLayout box = UiDialogs.createFormContainer(ctx);

        RatingBar ratingBar = new RatingBar(ctx, null, android.R.attr.ratingBarStyle);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1.0f);
        ratingBar.setRating(5.0f);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rbLp.bottomMargin = Math.round(8 * ctx.getResources().getDisplayMetrics().density);
        ratingBar.setLayoutParams(rbLp);
        box.addView(ratingBar);

        ChipGroup chipGroup = new ChipGroup(ctx);
        chipGroup.setChipSpacingHorizontal(Math.round(6 * ctx.getResources().getDisplayMetrics().density));
        String[] presets = "SPOT".equals(targetType)
                ? new String[]{"风景绝美", "服务贴心", "交通顺畅", "出片圣地", "值得二刷"}
                : new String[]{"做工精致", "自提超快", "包装礼盒赞", "性价比高", "送礼首选"};
        List<Chip> tagChips = new ArrayList<>();
        for (String label : presets) {
            Chip chip = new Chip(ctx);
            chip.setText(label);
            chip.setCheckable(true);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chipGroup.addView(chip);
            tagChips.add(chip);
        }
        box.addView(chipGroup);

        EditText etContent = UiDialogs.addField(
                ctx,
                box,
                "评价内容",
                "SPOT".equals(targetType) ? "分享你的游玩感受或避坑建议..." : "分享实物质感、包装或自提体验...",
                "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
        );
        etContent.setMinLines(3);

        UiDialogs.showValidatedDialog(ctx, "评价：" + targetTitle, box, "发布评价", () -> {
            String text = etContent.getText().toString().trim();
            if (TextUtils.isEmpty(text)) {
                etContent.setError("请写下几句真实评价");
                etContent.requestFocus();
                return false;
            }
            List<String> pickedTags = new ArrayList<>();
            for (Chip c : tagChips) {
                if (c.isChecked()) pickedTags.add(c.getText().toString());
            }
            int stars = Math.max(1, Math.round(ratingBar.getRating()));
            RoamRepository.getInstance(ctx).addReview(
                    targetType, targetId, orderRef, stars, text, TextUtils.join(",", pickedTags));
            Toast.makeText(ctx, "感谢评价，已发布到真实口碑墙！", Toast.LENGTH_SHORT).show();
            if (onSaved != null) onSaved.onSaved();
            return true;
        });
    }
}
