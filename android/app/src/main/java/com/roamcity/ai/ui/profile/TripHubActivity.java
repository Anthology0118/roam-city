package com.roamcity.ai.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.tabs.TabLayout;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ExpenseItem;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.PackingItem;
import com.roamcity.ai.data.model.TripRecord;
import com.roamcity.ai.databinding.ActivityTripHubBinding;
import com.roamcity.ai.ui.mall.GearBundleSheet;
import com.roamcity.ai.ui.mall.ProductDetailActivity;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.utils.TripPdfExporter;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TripHubActivity extends AppCompatActivity {
    private ActivityTripHubBinding binding;
    private RoamRepository repo;
    private int currentTab = 0; // 0 Trips, 1 Expenses, 2 Packing
    private final List<TripRecord> trips = new ArrayList<>();
    private final List<ExpenseItem> expenses = new ArrayList<>();
    private final List<PackingItem> packing = new ArrayList<>();
    private HubAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTripHubBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("已存行程"));
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("旅行账本"));
        binding.tabLayout.addTab(binding.tabLayout.newTab().setText("智能清单"));

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                refreshTab();
            }

            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        binding.btnQuickAction.setOnClickListener(v -> {
            if (currentTab == 0) {
                startActivity(new Intent(this, Map3DActivity.class));
            } else if (currentTab == 1) {
                showExpenseDialog(null);
            } else {
                showPackingDialog(null);
            }
        });

        adapter = new HubAdapter();
        binding.rvContent.setLayoutManager(new LinearLayoutManager(this));
        binding.rvContent.setAdapter(adapter);
        refreshTab();
    }

    private void refreshTab() {
        binding.cardChart.setVisibility(currentTab == 1 ? View.VISIBLE : View.GONE);
        if (currentTab == 0) {
            binding.btnQuickAction.setText("3D规划");
            trips.clear();
            trips.addAll(repo.getTrips());
        } else if (currentTab == 1) {
            binding.btnQuickAction.setText("+ 记一笔");
            expenses.clear();
            expenses.addAll(repo.getExpenses());
            updateDonut();
        } else {
            binding.btnQuickAction.setText("+ 添装备");
            packing.clear();
            packing.addAll(repo.getPackingItems());
        }
        adapter.notifyDataSetChanged();
    }

    private void updateDonut() {
        Map<String, Double> byCat = new LinkedHashMap<>();
        for (ExpenseItem e : expenses) {
            byCat.put(e.category, byCat.getOrDefault(e.category, 0.0) + e.amount);
        }
        binding.donutChart.setData(byCat);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> en : byCat.entrySet()) {
            sb.append("• ").append(en.getKey()).append("：¥").append(Math.round(en.getValue())).append("\n");
        }
        if (sb.length() == 0) sb.append("暂无记账明细");
        binding.tvExpenseLegend.setText(sb.toString().trim());
    }

    private void showRenameTripDialog(TripRecord tr) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etTitle = new EditText(this);
        etTitle.setHint("行程名称");
        etTitle.setText(tr.title);
        box.addView(etTitle);

        new AlertDialog.Builder(this)
                .setTitle("重命名行程")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String next = etTitle.getText().toString().trim();
                    if (TextUtils.isEmpty(next)) {
                        Toast.makeText(this, "行程名称不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    repo.updateTripTitle(tr.id, next);
                    refreshTab();
                    Toast.makeText(this, "行程名称已更新", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void showExpenseDialog(ExpenseItem existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        Spinner spCat = new Spinner(this);
        String[] cats = {"交通", "住宿", "门票", "餐饮", "购物"};
        spCat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cats));
        if (existing != null && existing.category != null) {
            for (int i = 0; i < cats.length; i++) {
                if (cats[i].equals(existing.category)) {
                    spCat.setSelection(i);
                    break;
                }
            }
        }

        EditText etTitle = new EditText(this);
        etTitle.setHint("消费项目（如：京沪高铁二等座）");
        if (existing != null) etTitle.setText(existing.title);

        EditText etAmount = new EditText(this);
        etAmount.setHint("金额 (元)");
        etAmount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (existing != null) etAmount.setText(String.valueOf(existing.amount));

        box.addView(spCat);
        box.addView(etTitle);
        box.addView(etAmount);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "新增旅行账目" : "编辑旅行账目")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton(existing == null ? "记录" : "保存", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    String amtStr = etAmount.getText().toString().trim();
                    if (TextUtils.isEmpty(title) || TextUtils.isEmpty(amtStr)) {
                        Toast.makeText(this, "请完整填写消费项目与金额", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double amt = 0;
                    try { amt = Double.parseDouble(amtStr); } catch (Exception ignored) {}
                    if (amt <= 0) {
                        Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String cat = spCat.getSelectedItem().toString();
                    if (existing == null) {
                        repo.addExpense(cat, title, amt);
                    } else {
                        repo.updateExpense(existing.id, cat, title, amt);
                    }
                    refreshTab();
                }).show();
    }

    private void showPackingDialog(PackingItem existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etName = new EditText(this);
        etName.setHint("物品名称（如：抗高反氧气瓶）");
        if (existing != null) etName.setText(existing.name);

        EditText etCat = new EditText(this);
        etCat.setHint("分类（证件 / 防护 / 摄影 / 日用）");
        if (existing != null) etCat.setText(existing.category);

        box.addView(etName);
        box.addView(etCat);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "添加出行装备清单" : "编辑装备清单")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton(existing == null ? "添加" : "保存", (d, w) -> {
                    String n = etName.getText().toString().trim();
                    if (TextUtils.isEmpty(n)) {
                        Toast.makeText(this, "物品名称不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String c = etCat.getText().toString().trim();
                    String resolvedCat = TextUtils.isEmpty(c) ? "日用" : c;
                    if (existing == null) {
                        repo.addPackingItem(n, resolvedCat);
                    } else {
                        repo.updatePackingItem(existing.id, n, resolvedCat);
                    }
                    refreshTab();
                }).show();
    }

    private void exportPdf(TripRecord tr) {
        try {
            File pdf = TripPdfExporter.exportTripToPdf(this, tr, repo.getPackingItems(), repo.getExpenses());
            android.net.Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdf);
            Intent share = new Intent(Intent.ACTION_VIEW);
            share.setDataAndType(uri, "application/pdf");
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            new AlertDialog.Builder(this)
                    .setTitle("PDF 路书生成成功")
                    .setMessage("A4 矢量路书已保存至：\n" + pdf.getName() + "\n含 2-opt 里程统计、逐日站点、二维码与装备账本快照。")
                    .setPositiveButton("直接打开 / 打印", (d, w) -> {
                        try {
                            startActivity(Intent.createChooser(share, "查看出行路书 PDF"));
                        } catch (Exception ex) {
                            startActivity(Intent.createChooser(send, "分享出行路书 PDF"));
                        }
                    })
                    .setNeutralButton("转发微信/好友", (d, w) -> startActivity(Intent.createChooser(send, "发送 PDF 路书")))
                    .setNegativeButton("关闭", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "PDF 生成失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    class HubAdapter extends RecyclerView.Adapter<HubAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(parent.getContext());
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 20;
            card.setLayoutParams(lp);
            card.setRadius(32f);
            card.setCardElevation(0f);
            card.setCardBackgroundColor(getResources().getColor(R.color.bg_surface));

            LinearLayout body = new LinearLayout(parent.getContext());
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(36, 28, 36, 28);
            card.addView(body);
            return new VH(card, body);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            h.body.removeAllViews();
            if (currentTab == 0) {
                TripRecord tr = trips.get(position);
                TextView t1 = new TextView(TripHubActivity.this);
                t1.setText(tr.title + " · " + tr.createdAt);
                t1.setTextSize(15f);
                t1.setTextColor(getResources().getColor(R.color.text_primary));
                t1.getPaint().setFakeBoldText(true);
                h.body.addView(t1);

                StringBuilder sb = new StringBuilder();
                if (tr.plan != null && tr.plan.days != null) {
                    sb.append(String.format(Locale.CHINA, "%d 天 · 门票 ¥%d · 总里程 %.1fkm\n",
                            tr.plan.days_requested, tr.plan.total_ticket_cost, tr.plan.optimized_distance_km));
                    for (ItineraryPlan.DayPlan dp : tr.plan.days) {
                        sb.append("• ").append(dp.day).append("：");
                        for (int i = 0; i < dp.stops.size(); i++) {
                            if (i > 0) sb.append(" → ");
                            sb.append(dp.stops.get(i).name);
                        }
                        sb.append("\n");
                    }
                }
                TextView t2 = new TextView(TripHubActivity.this);
                t2.setText(sb.toString().trim());
                t2.setTextSize(12f);
                t2.setTextColor(getResources().getColor(R.color.text_secondary));
                t2.setPadding(0, 12, 0, 14);
                h.body.addView(t2);

                android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(TripHubActivity.this);
                hsv.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(TripHubActivity.this);
                TextView btnMap = new TextView(TripHubActivity.this);
                btnMap.setText("3D沙盘");
                btnMap.setBackgroundResource(R.drawable.bg_btn_primary);
                btnMap.setTextColor(0xFFFFFFFF);
                btnMap.setPadding(24, 12, 24, 12);
                btnMap.setTextSize(12f);
                btnMap.setOnClickListener(v -> {
                    if (tr.plan != null) repo.setActiveMapPlan(tr.plan);
                    startActivity(new Intent(TripHubActivity.this, Map3DActivity.class));
                });

                TextView btnPdf = new TextView(TripHubActivity.this);
                btnPdf.setText("📄 导出PDF路书");
                btnPdf.setBackgroundResource(R.drawable.bg_tag_indigo);
                btnPdf.setTextColor(getResources().getColor(R.color.brand_primary));
                btnPdf.setPadding(22, 12, 22, 12);
                btnPdf.setTextSize(12f);
                LinearLayout.LayoutParams pdfLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pdfLp.setMarginStart(14);
                btnPdf.setLayoutParams(pdfLp);
                btnPdf.setOnClickListener(v -> exportPdf(tr));

                TextView btnGear = new TextView(TripHubActivity.this);
                btnGear.setText("🎒 配齐装备");
                btnGear.setBackgroundResource(R.drawable.bg_btn_coral);
                btnGear.setTextColor(0xFFFFFFFF);
                btnGear.setPadding(22, 12, 22, 12);
                btnGear.setTextSize(12f);
                LinearLayout.LayoutParams gearLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                gearLp.setMarginStart(14);
                btnGear.setLayoutParams(gearLp);
                btnGear.setOnClickListener(v -> GearBundleSheet.show(TripHubActivity.this, tr.plan));

                TextView btnRename = new TextView(TripHubActivity.this);
                btnRename.setText("重命名");
                btnRename.setTextColor(getResources().getColor(R.color.brand_primary));
                btnRename.setPadding(24, 12, 8, 12);
                btnRename.setTextSize(12f);
                btnRename.setOnClickListener(v -> showRenameTripDialog(tr));

                TextView btnDel = new TextView(TripHubActivity.this);
                btnDel.setText("删除");
                btnDel.setTextColor(getResources().getColor(R.color.accent_rose));
                btnDel.setPadding(20, 12, 12, 12);
                btnDel.setTextSize(12f);
                btnDel.setOnClickListener(v -> {
                    repo.deleteTrip(tr.id);
                    refreshTab();
                });
                row.addView(btnMap);
                row.addView(btnPdf);
                row.addView(btnGear);
                row.addView(btnRename);
                row.addView(btnDel);
                hsv.addView(row);
                h.body.addView(hsv);
            } else if (currentTab == 1) {
                ExpenseItem ex = expenses.get(position);
                LinearLayout row = new LinearLayout(TripHubActivity.this);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                TextView t = new TextView(TripHubActivity.this);
                t.setText("[" + ex.category + "] " + ex.title + "\n" + ex.date);
                t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                t.setTextColor(getResources().getColor(R.color.text_primary));
                t.setTextSize(13f);

                TextView amt = new TextView(TripHubActivity.this);
                amt.setText("¥" + Math.round(ex.amount));
                amt.setTextColor(getResources().getColor(R.color.accent_coral));
                amt.setTextSize(15f);
                amt.getPaint().setFakeBoldText(true);

                TextView edit = new TextView(TripHubActivity.this);
                edit.setText("  编辑");
                edit.setTextColor(getResources().getColor(R.color.brand_primary));
                edit.setTextSize(12f);
                edit.setOnClickListener(v -> showExpenseDialog(ex));

                TextView del = new TextView(TripHubActivity.this);
                del.setText("  删除");
                del.setTextColor(getResources().getColor(R.color.text_tertiary));
                del.setTextSize(12f);
                del.setOnClickListener(v -> {
                    repo.deleteExpense(ex.id);
                    refreshTab();
                });
                row.addView(t);
                row.addView(amt);
                row.addView(edit);
                row.addView(del);
                h.body.addView(row);
            } else {
                PackingItem pk = packing.get(position);
                LinearLayout row = new LinearLayout(TripHubActivity.this);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                CheckBox cb = new CheckBox(TripHubActivity.this);
                cb.setChecked(pk.checked);
                cb.setText("[" + pk.category + "] " + pk.name);
                cb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                cb.setOnCheckedChangeListener((b, c) -> repo.togglePackingItem(pk.id, c));
                row.addView(cb);

                if (pk.relatedProductId != null && !pk.relatedProductId.isEmpty()) {
                    TextView buy = new TextView(TripHubActivity.this);
                    buy.setText("去补购 ›");
                    buy.setTextColor(getResources().getColor(R.color.brand_primary));
                    buy.setTextSize(12f);
                    buy.setPadding(16, 8, 16, 8);
                    buy.setOnClickListener(v -> {
                        Intent i = new Intent(TripHubActivity.this, ProductDetailActivity.class);
                        i.putExtra("product_id", pk.relatedProductId);
                        startActivity(i);
                    });
                    row.addView(buy);
                }

                TextView edit = new TextView(TripHubActivity.this);
                edit.setText("编辑");
                edit.setTextColor(getResources().getColor(R.color.brand_primary));
                edit.setTextSize(12f);
                edit.setPadding(10, 8, 10, 8);
                edit.setOnClickListener(v -> showPackingDialog(pk));
                row.addView(edit);

                TextView del = new TextView(TripHubActivity.this);
                del.setText("✕");
                del.setTextColor(getResources().getColor(R.color.text_tertiary));
                del.setPadding(12, 8, 8, 8);
                del.setOnClickListener(v -> {
                    repo.deletePackingItem(pk.id);
                    refreshTab();
                });
                row.addView(del);
                h.body.addView(row);
            }
        }

        @Override
        public int getItemCount() {
            if (currentTab == 0) return trips.size();
            if (currentTab == 1) return expenses.size();
            return packing.size();
        }

        class VH extends RecyclerView.ViewHolder {
            LinearLayout body;
            VH(@NonNull View itemView, LinearLayout body) {
                super(itemView);
                this.body = body;
            }
        }
    }
}
