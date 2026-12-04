package com.roamcity.ai.ui.community;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.roamcity.ai.R;
import com.roamcity.ai.algo.HybridRagEngine;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.GuideChunk;
import com.roamcity.ai.databinding.ActivityGuideRagBinding;
import com.roamcity.ai.net.ApiClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GuideRagActivity extends AppCompatActivity {
    private ActivityGuideRagBinding binding;
    private RoamRepository repo;
    private String mode = "hybrid";
    private String currentQuery = "";
    private final List<GuideChunk> hits = new ArrayList<>();
    private HitAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGuideRagBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.chipHybrid.setOnClickListener(v -> { mode = "hybrid"; runSearch(); });
        binding.chipBm25.setOnClickListener(v -> { mode = "bm25"; runSearch(); });
        binding.chipVector.setOnClickListener(v -> { mode = "vector"; runSearch(); });
        binding.btnIngest.setOnClickListener(v -> showIngestSheet());

        binding.etQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                currentQuery = s.toString().trim();
                runSearch();
            }
        });

        adapter = new HitAdapter();
        binding.rvHits.setLayoutManager(new LinearLayoutManager(this));
        binding.rvHits.setAdapter(adapter);
        runSearch();
    }

    private void runSearch() {
        hits.clear();
        List<GuideChunk> corpus = repo.getAllGuides();
        if (TextUtils.isEmpty(currentQuery)) {
            hits.addAll(corpus);
        } else {
            hits.addAll(HybridRagEngine.search(corpus, currentQuery, mode, 15));
        }
        adapter.notifyDataSetChanged();
    }

    private void showIngestSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 36, 48, 36);

        TextView head = new TextView(this);
        head.setText("导入自定义攻略到 RAG 知识库");
        head.setTextSize(17f);
        head.setTextColor(getResources().getColor(R.color.text_primary));
        box.addView(head);

        EditText etTitle = new EditText(this);
        etTitle.setHint("攻略标题（如：川西雨季拍照穿衣清单）");
        EditText etCat = new EditText(this);
        etCat.setHint("分类标签（如：高原贴士 / 交通避坑）");
        EditText etBody = new EditText(this);
        etBody.setHint("攻略正文内容（支持长文实时分块检索）");
        etBody.setMinLines(4);

        box.addView(etTitle);
        box.addView(etCat);
        box.addView(etBody);

        TextView btnSave = new TextView(this);
        btnSave.setText("写入本地 SQLite 知识库");
        btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
        btnSave.setTextColor(Color.WHITE);
        btnSave.setGravity(android.view.Gravity.CENTER);
        btnSave.setPadding(24, 28, 24, 28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 32;
        btnSave.setLayoutParams(lp);
        btnSave.setOnClickListener(v -> {
            String t = etTitle.getText().toString().trim();
            String c = etCat.getText().toString().trim();
            String b = etBody.getText().toString().trim();
            if (TextUtils.isEmpty(t) || TextUtils.isEmpty(b)) {
                Toast.makeText(this, "请填写标题和正文", Toast.LENGTH_SHORT).show();
                return;
            }
            ApiClient.ingestGuideOnlineOrOffline(
                    this, t, TextUtils.isEmpty(c) ? "个人收藏" : c, b,
                    (ok, msg) -> {
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                        runSearch();
                    });
            dialog.dismiss();
        });
        box.addView(btnSave);
        dialog.setContentView(box);
        dialog.show();
    }

    private CharSequence highlightText(String src, String query) {
        if (TextUtils.isEmpty(query) || TextUtils.isEmpty(src)) return src;
        SpannableStringBuilder ssb = new SpannableStringBuilder(src);
        String lowerSrc = src.toLowerCase(Locale.ROOT);
        for (String term : query.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (term.isEmpty()) continue;
            int idx = lowerSrc.indexOf(term);
            while (idx >= 0 && idx + term.length() <= ssb.length()) {
                ssb.setSpan(new BackgroundColorSpan(Color.parseColor("#FEF08A")), idx, idx + term.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                idx = lowerSrc.indexOf(term, idx + term.length());
            }
        }
        return ssb;
    }

    class HitAdapter extends RecyclerView.Adapter<HitAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_guide_hit, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            GuideChunk g = hits.get(position);
            h.tvCategory.setText(g.category);
            h.tvGuideTitle.setText(g.guide_title);
            h.tvSection.setText(g.section_title);
            h.tvSnippet.setText(highlightText(g.content, currentQuery));
            if (TextUtils.isEmpty(currentQuery)) {
                h.tvScore.setText("知识库文档");
            } else {
                h.tvScore.setText(String.format(Locale.CHINA, "RRF %.3f · BM25 %.2f · Vec %.2f", g.rrfScore, g.bm25Score, g.vectorScore));
            }
            h.itemView.setOnClickListener(v -> new AlertDialog.Builder(GuideRagActivity.this)
                    .setTitle(g.guide_title + " · " + g.section_title)
                    .setMessage(g.content + "\n\n分类：" + g.category)
                    .setPositiveButton("收起", null)
                    .show());
        }

        @Override
        public int getItemCount() {
            return hits.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvCategory, tvScore, tvGuideTitle, tvSection, tvSnippet;

            VH(@NonNull View v) {
                super(v);
                tvCategory = v.findViewById(R.id.tvCategory);
                tvScore = v.findViewById(R.id.tvScore);
                tvGuideTitle = v.findViewById(R.id.tvGuideTitle);
                tvSection = v.findViewById(R.id.tvSection);
                tvSnippet = v.findViewById(R.id.tvSnippet);
            }
        }
    }
}
