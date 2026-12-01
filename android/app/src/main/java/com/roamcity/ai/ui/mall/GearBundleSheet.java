package com.roamcity.ai.ui.mall;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.roamcity.ai.R;
import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared BottomSheet presenting plan-driven gear + local cultural merchandise with 1-tap add-to-cart.
 */
public class GearBundleSheet {
    public static void show(Context ctx, ItineraryPlan plan) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        GearRecommender.GearBundle bundle = GearRecommender.recommendForPlan(plan, repo.getAllProducts());
        if (bundle.products.isEmpty()) {
            Toast.makeText(ctx, "暂无匹配商品", Toast.LENGTH_SHORT).show();
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(42, 36, 42, 36);
        root.setBackgroundColor(ctx.getResources().getColor(R.color.bg_surface));

        TextView head = new TextView(ctx);
        head.setText("🎒 " + bundle.headline);
        head.setTextColor(ctx.getResources().getColor(R.color.text_primary));
        head.setTextSize(16f);
        head.getPaint().setFakeBoldText(true);
        root.addView(head);

        TextView sub = new TextView(ctx);
        sub.setText(bundle.reason);
        sub.setTextColor(ctx.getResources().getColor(R.color.text_secondary));
        sub.setTextSize(12f);
        sub.setPadding(0, 8, 0, 20);
        root.addView(sub);

        List<CheckBox> boxes = new ArrayList<>();
        for (Product p : bundle.products) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 12, 0, 12);

            CheckBox cb = new CheckBox(ctx);
            cb.setChecked(true);
            boxes.add(cb);
            row.addView(cb);

            ImageView iv = new ImageView(ctx);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(116, 116);
            ivLp.setMarginStart(10);
            iv.setLayoutParams(ivLp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ImageLoader.load(ctx, p.getAssetImageUri(), iv);
            row.addView(iv);

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cLp.setMarginStart(18);
            col.setLayoutParams(cLp);

            TextView t1 = new TextView(ctx);
            t1.setText(p.title);
            t1.setTextColor(ctx.getResources().getColor(R.color.text_primary));
            t1.setTextSize(13f);
            t1.setMaxLines(1);
            col.addView(t1);

            TextView t2 = new TextView(ctx);
            t2.setText(p.category + " · ¥" + p.price + " · 产地 " + p.origin);
            t2.setTextColor(ctx.getResources().getColor(R.color.accent_coral));
            t2.setTextSize(12f);
            col.addView(t2);

            row.addView(col);
            row.setOnClickListener(v -> cb.setChecked(!cb.isChecked()));
            root.addView(row);
        }

        TextView btnAddAll = new TextView(ctx);
        btnAddAll.setText("一键批量加入购物车并去结算");
        btnAddAll.setBackgroundResource(R.drawable.bg_btn_coral);
        btnAddAll.setTextColor(Color.WHITE);
        btnAddAll.setGravity(Gravity.CENTER);
        btnAddAll.setTextSize(14f);
        btnAddAll.getPaint().setFakeBoldText(true);
        btnAddAll.setPadding(24, 28, 24, 28);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = 24;
        btnAddAll.setLayoutParams(btnLp);

        btnAddAll.setOnClickListener(v -> {
            int added = 0;
            for (int i = 0; i < bundle.products.size(); i++) {
                if (boxes.get(i).isChecked()) {
                    Product p = bundle.products.get(i);
                    String spec = (p.specs != null && !p.specs.isEmpty()) ? p.specs.get(0) : "标准款";
                    repo.addToCart(p, spec, 1);
                    added++;
                }
            }
            dialog.dismiss();
            if (added > 0) {
                Toast.makeText(ctx, "已为您配齐 " + added + " 件装备并加入购物车", Toast.LENGTH_SHORT).show();
                ctx.startActivity(new Intent(ctx, CartActivity.class));
            }
        });
        root.addView(btnAddAll);

        dialog.setContentView(root);
        dialog.show();
    }
}
