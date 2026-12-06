package com.roamcity.ai.utils;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.roamcity.ai.R;

/**
 * Helper utilities for polished, accessible form dialogs with non-dismissing validation.
 */
public final class UiDialogs {
    private UiDialogs() {}

    public interface ConfirmValidator {
        boolean onConfirm();
    }

    public static LinearLayout createFormContainer(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(ctx, 20);
        int padTop = dp(ctx, 14);
        int padBot = dp(ctx, 6);
        box.setPadding(padH, padTop, padH, padBot);
        return box;
    }

    public static EditText addField(Context ctx, LinearLayout container, String label, String hint, String value, int inputType) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTextColor(ctx.getResources().getColor(R.color.text_secondary));
        tv.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (container.getChildCount() > 0) {
            lblLp.topMargin = dp(ctx, 12);
        }
        tv.setLayoutParams(lblLp);
        container.addView(tv);

        EditText et = new EditText(ctx);
        et.setHint(hint);
        if (value != null) et.setText(value);
        et.setInputType(inputType);
        et.setTextSize(14f);
        et.setTextColor(ctx.getResources().getColor(R.color.text_primary));
        et.setHintTextColor(ctx.getResources().getColor(R.color.text_tertiary));
        et.setBackgroundResource(R.drawable.bg_search_bar);
        int pH = dp(ctx, 12);
        int pV = dp(ctx, 10);
        et.setPadding(pH, pV, pH, pV);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dp(ctx, 5);
        et.setMinHeight(dp(ctx, 44));
        et.setLayoutParams(etLp);
        container.addView(et);
        return et;
    }

    public static void showValidatedDialog(Context ctx, String title, View content,
                                           String positiveText, ConfirmValidator validator) {
        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton(positiveText, null)
                .create();
        dialog.setOnShowListener(d -> {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos != null) {
                pos.setOnClickListener(v -> {
                    if (validator.onConfirm()) {
                        dialog.dismiss();
                    }
                });
            }
        });
        dialog.show();
    }

    private static int dp(Context ctx, int dpVal) {
        return Math.round(dpVal * ctx.getResources().getDisplayMetrics().density);
    }
}
