package com.roamcity.ai.ui.discover;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Product;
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
    private RecyclerView.Adapter<Holder> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        String[] hots = {"故宫", "九寨沟", "四川", "云南", "新疆", "氧气瓶", "鲜花饼", "免费"};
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
            tv.setOnClickListener(v -> binding.etSearchInput.setText(kw));
            binding.hotTagsBar.addView(tv);
        }

        binding.rvSearchResults.setLayoutManager(new LinearLayoutManager(this));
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
                ImageLoader.load(SearchActivity.this, r.imageUri, h.iv);
                h.title.setText(r.title);
                h.sub.setText(r.sub);
                h.right.setText(r.rightText);
                h.itemView.setOnClickListener(v -> {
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

        String preset = getIntent().getStringExtra("preset_query");
        if (preset != null && !preset.isEmpty()) {
            binding.etSearchInput.setText(preset);
        } else {
            doSearch("");
        }
    }

    private void doSearch(String raw) {
        String q = raw.trim().toLowerCase(Locale.ROOT);
        results.clear();

        for (Spot s : repo.getAllSpots()) {
            if (q.isEmpty() || (s.name + " " + s.city + " " + s.category + " " + s.description + " " + (s.tags != null ? s.tags : "")).toLowerCase(Locale.ROOT).contains(q)
                    || ("免费".equals(q) && s.price == 0)) {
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
        if (!q.isEmpty()) {
            for (Product p : repo.getAllProducts()) {
                if ((p.title + " " + p.category + " " + p.origin + " " + p.desc).toLowerCase(Locale.ROOT).contains(q)) {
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
            for (TravelNote n : repo.getAllNotes()) {
                if ((n.title + " " + n.city + " " + n.content).toLowerCase(Locale.ROOT).contains(q)) {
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
        adapter.notifyDataSetChanged();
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
