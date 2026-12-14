package com.roamcity.ai.ui.discover;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
import com.roamcity.ai.data.model.SearchHistoryItem;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TravelNote;
import com.roamcity.ai.databinding.ActivitySearchBinding;
import com.roamcity.ai.ui.community.NoteDetailActivity;
import com.roamcity.ai.ui.mall.ProductDetailActivity;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SearchActivity extends AppCompatActivity {
    private static class SearchResult {
        String kind; // spot, product, note
        String id;
        String title;
        String sub;
        String rightText;
        String imageUri;
    }

    private ActivitySearchBinding binding;
    private RoamRepository repo;
    private final List<SearchResult> results = new ArrayList<>();
    private final List<SearchHistoryItem> historyList = new ArrayList<>();
    private String activeKindFilter = "all"; // all, spot, product, note
    private RecyclerView.Adapter<Holder> adapter;
    private SearchHistoryAdapter historyAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        String[] hots = {"故宫", "黄鹤楼", "江汉路", "九寨沟", "五大道", "橘子洲", "热干面", "氧气瓶", "免费"};
        for (String kw : hots) {
            TextView tv = new TextView(this);
            tv.setText(kw);
            tv.setTextSize(12f);
            tv.setPadding(24, 10, 24, 10);
            tv.setBackgroundResource(R.drawable.bg_tag_indigo);
            tv.setTextColor(getResources().getColor(R.color.brand_primary));
            ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(16);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                binding.etSearchInput.setText(kw);
                binding.etSearchInput.setSelection(kw.length());
                saveCurrentQueryHistory(kw);
            });
            binding.hotTagsBar.addView(tv);
        }

        historyAdapter = new SearchHistoryAdapter();
        binding.lvSearchHistory.setAdapter(historyAdapter);
        binding.btnClearHistory.setOnClickListener(v -> {
            repo.clearSearchHistory();
            refreshHistoryUi();
        });

        binding.rvSearchResults.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSearchResults.setHasFixedSize(true);
        binding.rvSearchResults.setItemViewCacheSize(10);
        adapter = new RecyclerView.Adapter<Holder>() {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_rank_card, parent, false);
                return new Holder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull Holder h, int pos) {
                SearchResult r = results.get(pos);
                h.badge.setText("spot".equals(r.kind) ? "景点" : "product".equals(r.kind) ? "好物" : "游记");
                ImageLoader.loadThumb(SearchActivity.this, r.imageUri, h.iv, 200, 200);
                h.title.setText(r.title);
                h.sub.setText(r.sub);
                h.right.setText(r.rightText);
                h.itemView.setOnClickListener(v -> {
                    String q = binding.etSearchInput.getText().toString().trim();
                    if (!q.isEmpty()) {
                        saveCurrentQueryHistory(q);
                    }
                    if ("spot".equals(r.kind)) {
                        startActivity(new Intent(SearchActivity.this, SpotDetailActivity.class).putExtra("spot_id", r.id));
                    } else if ("product".equals(r.kind)) {
                        startActivity(new Intent(SearchActivity.this, ProductDetailActivity.class).putExtra("product_id", r.id));
                    } else {
                        startActivity(new Intent(SearchActivity.this, NoteDetailActivity.class).putExtra("note_id", r.id));
                    }
                });
            }

            @Override
            public int getItemCount() {
                return results.size();
            }
        };
        binding.rvSearchResults.setAdapter(adapter);

        binding.etSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { doSearch(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.cgSearchFilter.setOnCheckedChangeListener((g, id) -> {
            if (id == R.id.chipSearchSpots) activeKindFilter = "spot";
            else if (id == R.id.chipSearchProducts) activeKindFilter = "product";
            else if (id == R.id.chipSearchNotes) activeKindFilter = "note";
            else activeKindFilter = "all";
            doSearch(binding.etSearchInput.getText().toString());
        });

        binding.etSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String q = binding.etSearchInput.getText().toString().trim();
                if (!q.isEmpty()) {
                    doSearch(q);
                    saveCurrentQueryHistory(q);
                }
                return true;
            }
            return false;
        });

        String preset = getIntent().getStringExtra("preset_query");
        if (preset != null && !preset.isEmpty()) {
            binding.etSearchInput.setText(preset);
        } else {
            doSearch("");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshHistoryUi();
    }

    private void saveCurrentQueryHistory(String kw) {
        if (kw == null || kw.trim().isEmpty()) return;
        repo.recordSearchHistory(kw.trim(), results.size());
        refreshHistoryUi();
    }

    private void refreshHistoryUi() {
        historyList.clear();
        historyList.addAll(repo.getSearchHistory());
        historyAdapter.notifyDataSetChanged();
        String current = binding.etSearchInput.getText().toString().trim();
        binding.layoutHistorySection.setVisibility(
                current.isEmpty() && !historyList.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void doSearch(String raw) {
        String q = raw.trim().toLowerCase(Locale.ROOT);
        results.clear();

        int spotCnt = 0, prodCnt = 0, noteCnt = 0;
        for (Spot s : repo.getAllSpots()) {
            if (q.isEmpty() || (s.name + " " + s.city + " " + s.category + " " + s.description + " " + (s.tags != null ? s.tags : "")).toLowerCase(Locale.ROOT).contains(q)
                    || ("免费".equals(q) && s.price == 0)) {
                spotCnt++;
                if ("all".equals(activeKindFilter) || "spot".equals(activeKindFilter)) {
                    SearchResult r = new SearchResult();
                    r.kind = "spot";
                    r.id = s.id;
                    r.title = s.name;
                    r.sub = s.city + " · " + s.category + " · ⭐" + s.rating;
                    r.rightText = s.price == 0 ? "免费" : "¥" + s.price;
                    r.imageUri = s.getAssetSceneUri();
                    results.add(r);
                }
            }
        }
        if (!q.isEmpty() || !"all".equals(activeKindFilter)) {
            for (Product p : repo.getAllProducts()) {
                if (q.isEmpty() || (p.title + " " + p.category + " " + p.origin + " " + p.desc + " " + (p.tags != null ? p.tags : "")).toLowerCase(Locale.ROOT).contains(q)) {
                    prodCnt++;
                    if ("all".equals(activeKindFilter) || "product".equals(activeKindFilter)) {
                        SearchResult r = new SearchResult();
                        r.kind = "product";
                        r.id = p.id;
                        r.title = p.title;
                        r.sub = "文旅商城 · " + p.origin;
                        r.rightText = "¥" + p.price;
                        r.imageUri = p.getAssetImageUri();
                        results.add(r);
                    }
                }
            }
            for (TravelNote n : repo.getAllNotes()) {
                if (q.isEmpty() || (n.title + " " + n.city + " " + n.category + " " + n.content).toLowerCase(Locale.ROOT).contains(q)) {
                    noteCnt++;
                    if ("all".equals(activeKindFilter) || "note".equals(activeKindFilter)) {
                        SearchResult r = new SearchResult();
                        r.kind = "note";
                        r.id = n.id;
                        r.title = n.title;
                        r.sub = "旅拍游记 · " + n.author;
                        r.rightText = "♥ " + n.likes;
                        r.imageUri = n.getCoverUri();
                        results.add(r);
                    }
                }
            }
        }
        int totalCnt = spotCnt + prodCnt + noteCnt;
        binding.chipSearchAll.setText("全部 (" + totalCnt + ")");
        binding.chipSearchSpots.setText("景点 (" + spotCnt + ")");
        binding.chipSearchProducts.setText("好物 (" + (q.isEmpty() && "all".equals(activeKindFilter) ? repo.getAllProducts().size() : prodCnt) + ")");
        binding.chipSearchNotes.setText("游记 (" + (q.isEmpty() && "all".equals(activeKindFilter) ? repo.getAllNotes().size() : noteCnt) + ")");
        adapter.notifyDataSetChanged();
        boolean emptyRes = results.isEmpty();
        binding.tvEmptySearch.setVisibility(emptyRes ? View.VISIBLE : View.GONE);
        binding.rvSearchResults.setVisibility(emptyRes ? View.GONE : View.VISIBLE);
        binding.layoutHistorySection.setVisibility(
                q.isEmpty() && !historyList.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private class SearchHistoryAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return historyList.size();
        }

        @Override
        public SearchHistoryItem getItem(int position) {
            return historyList.get(position);
        }

        @Override
        public long getItemId(int position) {
            return historyList.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            HistoryViewHolder h;
            if (convertView == null) {
                convertView = LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.item_search_history, parent, false);
                h = new HistoryViewHolder(convertView);
                convertView.setTag(h);
            } else {
                h = (HistoryViewHolder) convertView.getTag();
            }

            SearchHistoryItem item = getItem(position);
            h.tvKeyword.setText(item.keyword);
            h.tvMeta.setText(String.format(Locale.CHINA, "%d 条匹配结果 · %s", item.resultCount, item.searchedAt));
            convertView.setOnClickListener(v -> {
                binding.etSearchInput.setText(item.keyword);
                binding.etSearchInput.setSelection(item.keyword.length());
            });
            h.btnDelete.setOnClickListener(v -> {
                repo.deleteSearchHistory(item.id);
                refreshHistoryUi();
            });
            return convertView;
        }
    }

    private static class HistoryViewHolder {
        final TextView tvKeyword;
        final TextView tvMeta;
        final TextView btnDelete;

        HistoryViewHolder(View v) {
            tvKeyword = v.findViewById(R.id.tvHistoryKeyword);
            tvMeta = v.findViewById(R.id.tvHistoryMeta);
            btnDelete = v.findViewById(R.id.btnDeleteHistory);
        }
    }

    static class Holder extends RecyclerView.ViewHolder {
        TextView badge, title, sub, right;
        ImageView iv;

        Holder(@NonNull View v) {
            super(v);
            badge = v.findViewById(R.id.tvRankNum);
            iv = v.findViewById(R.id.ivRankImg);
            title = v.findViewById(R.id.tvRankTitle);
            sub = v.findViewById(R.id.tvRankMeta);
            right = v.findViewById(R.id.tvRankPrice);
        }
    }
}
