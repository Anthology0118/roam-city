package com.roamcity.ai.utils;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.roamcity.ai.R;
import com.roamcity.ai.data.model.Spot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Searchable single/multi-select landmark picker dialog backed by real-time keyword filtering
 * across all 766+ scenic spots.
 */
public final class SpotPickerDialog {

    public interface SingleCallback {
        void onPicked(Spot spot);
    }

    public interface MultiCallback {
        void onConfirmed(List<Spot> picked);
    }

    private SpotPickerDialog() {}

    public static void showSingle(Context ctx, String title, List<Spot> allSpots, SingleCallback cb) {
        if (allSpots == null || allSpots.isEmpty()) return;
        float d = ctx.getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        container.setPadding(pad, Math.round(10 * d), pad, Math.round(4 * d));

        EditText etSearch = new EditText(ctx);
        etSearch.setHint("🔍 搜景点名 / 城市 / 类别 / 标签...");
        etSearch.setTextSize(13.5f);
        etSearch.setSingleLine(true);
        etSearch.setBackgroundResource(R.drawable.bg_search_bar);
        etSearch.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        container.addView(etSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvStatus = new TextView(ctx);
        tvStatus.setTextSize(12f);
        tvStatus.setTextColor(ctx.getResources().getColor(R.color.text_tertiary));
        tvStatus.setPadding(Math.round(4 * d), Math.round(8 * d), 0, Math.round(6 * d));
        container.addView(tvStatus);

        List<Spot> filtered = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_list_item_1, labels);

        ListView lv = new ListView(ctx);
        lv.setAdapter(adapter);
        container.addView(lv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(320 * d)));

        Runnable applyFilter = () -> {
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            labels.clear();
            for (Spot s : allSpots) {
                if (matches(s, q)) {
                    filtered.add(s);
                    labels.add(s.name + " · " + s.city + " (" + (s.price == 0 ? "免费" : "¥" + s.price) + ")");
                }
            }
            tvStatus.setText("共匹配 " + filtered.size() + " / " + allSpots.size() + " 处地标");
            adapter.notifyDataSetChanged();
        };
        applyFilter.run();

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(container)
                .setNegativeButton("取消", null)
                .create();

        lv.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filtered.size()) {
                Spot chosen = filtered.get(position);
                dialog.dismiss();
                if (cb != null) cb.onPicked(chosen);
            }
        });

        dialog.show();
    }

    public static void showMulti(
            Context ctx,
            String title,
            List<Spot> allSpots,
            List<Spot> preselected,
            MultiCallback cb
    ) {
        if (allSpots == null || allSpots.isEmpty()) return;
        float d = ctx.getResources().getDisplayMetrics().density;

        Set<String> selectedIds = new HashSet<>();
        if (preselected != null) {
            for (Spot s : preselected) {
                if (s != null && s.id != null) selectedIds.add(s.id);
            }
        }

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        container.setPadding(pad, Math.round(10 * d), pad, Math.round(4 * d));

        EditText etSearch = new EditText(ctx);
        etSearch.setHint("🔍 搜景点名 / 城市快速勾选...");
        etSearch.setTextSize(13.5f);
        etSearch.setSingleLine(true);
        etSearch.setBackgroundResource(R.drawable.bg_search_bar);
        etSearch.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        container.addView(etSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvStatus = new TextView(ctx);
        tvStatus.setTextSize(12f);
        tvStatus.setGravity(Gravity.CENTER_VERTICAL);
        tvStatus.setTextColor(ctx.getResources().getColor(R.color.text_tertiary));
        tvStatus.setPadding(Math.round(4 * d), Math.round(8 * d), 0, Math.round(6 * d));
        container.addView(tvStatus);

        List<Spot> filtered = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ctx, android.R.layout.simple_list_item_multiple_choice, labels);

        ListView lv = new ListView(ctx);
        lv.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        lv.setAdapter(adapter);
        container.addView(lv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(320 * d)));

        Runnable applyFilter = () -> {
            String q = etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            filtered.clear();
            labels.clear();
            for (Spot s : allSpots) {
                if (matches(s, q)) {
                    filtered.add(s);
                    labels.add(s.name + " · " + s.city + " (" + (s.price == 0 ? "免费" : "¥" + s.price) + ")");
                }
            }
            adapter.notifyDataSetChanged();
            for (int i = 0; i < filtered.size(); i++) {
                lv.setItemChecked(i, selectedIds.contains(filtered.get(i).id));
            }
            tvStatus.setText("已选 " + selectedIds.size() + " 处 · 当前匹配 " + filtered.size() + " 处地标");
        };
        applyFilter.run();

        lv.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < filtered.size()) {
                Spot s = filtered.get(position);
                if (lv.isItemChecked(position)) {
                    selectedIds.add(s.id);
                } else {
                    selectedIds.remove(s.id);
                }
                tvStatus.setText("已选 " + selectedIds.size() + " 处 · 当前匹配 " + filtered.size() + " 处地标");
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(container)
                .setNeutralButton("清空已选", null)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (d1, w) -> {
                    if (cb == null) return;
                    List<Spot> picked = new ArrayList<>();
                    for (Spot s : allSpots) {
                        if (selectedIds.contains(s.id)) picked.add(s);
                    }
                    cb.onConfirmed(picked);
                })
                .create();

        dialog.setOnShowListener(dlg -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            selectedIds.clear();
            applyFilter.run();
        }));

        dialog.show();
    }

    private static boolean matches(Spot s, String q) {
        if (q.isEmpty()) return true;
        if ("免费".equals(q) && s.price == 0) return true;
        String hay = (s.name + " " + s.city + " " + s.category + " " + (s.tags != null ? s.tags : "")).toLowerCase(Locale.ROOT);
        return hay.contains(q);
    }
}
