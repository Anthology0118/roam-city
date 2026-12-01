package com.roamcity.ai.ui.discover;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityCommonListBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class RankListActivity extends AppCompatActivity {
    private ActivityCommonListBinding binding;
    private RoamRepository repo;
    private List<Spot> current = new ArrayList<>();
    private RecyclerView.Adapter<Holder> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCommonListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repo = RoamRepository.getInstance(this);
        binding.tvPageTitle.setText("年度口碑必去 TOP 榜单");
        binding.btnBack.setOnClickListener(v -> finish());
        binding.subTabScroll.setVisibility(View.VISIBLE);

        String[] tabs = {"高分总榜", "人气热榜", "免费宝藏榜", "自然山水榜", "人文古迹榜"};
        for (int i = 0; i < tabs.length; i++) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.view_chip_choice, binding.subChipGroup, false);
            chip.setId(View.generateViewId());
            chip.setText(tabs[i]);
            if (i == 0) chip.setChecked(true);
            binding.subChipGroup.addView(chip);
        }

        binding.rvCommonList.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RecyclerView.Adapter<Holder>() {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_rank_card, parent, false);
                return new Holder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull Holder h, int pos) {
                Spot s = current.get(pos);
                h.rank.setText(pos == 0 ? "🥇" : pos == 1 ? "🥈" : pos == 2 ? "🥉" : String.valueOf(pos + 1));
                ImageLoader.load(RankListActivity.this, s.getAssetSceneUri(), h.iv);
                h.title.setText(s.name);
                h.meta.setText(s.city + " · ⭐ " + s.rating + " · 人气 " + (s.views / 1000) + "k");
                h.price.setText(s.price == 0 ? "免费" : "¥" + s.price);
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(RankListActivity.this, SpotDetailActivity.class);
                    i.putExtra("spot_id", s.id);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return current.size();
            }
        };
        binding.rvCommonList.setAdapter(adapter);

        binding.subChipGroup.setOnCheckedChangeListener((g, id) -> {
            Chip c = findViewById(id);
            if (c != null) loadRank(c.getText().toString());
        });
        loadRank("高分总榜");
    }

    private void loadRank(String tab) {
        List<Spot> list = new ArrayList<>();
        for (Spot s : repo.getAllSpots()) {
            if ("免费宝藏榜".equals(tab) && s.price != 0) continue;
            if ("自然山水榜".equals(tab) && !"自然山水".equals(s.category)) continue;
            if ("人文古迹榜".equals(tab) && !"人文历史".equals(s.category)) continue;
            list.add(s);
        }
        list.sort((a, b) -> "人气热榜".equals(tab)
                ? Integer.compare(b.views, a.views)
                : Double.compare(b.rating, a.rating));
        current = list.subList(0, Math.min(20, list.size()));
        adapter.notifyDataSetChanged();
    }

    static class Holder extends RecyclerView.ViewHolder {
        TextView rank, title, meta, price;
        ImageView iv;

        Holder(@NonNull View v) {
            super(v);
            rank = v.findViewById(R.id.tvRankNum);
            iv = v.findViewById(R.id.ivRankImg);
            title = v.findViewById(R.id.tvRankTitle);
            meta = v.findViewById(R.id.tvRankMeta);
            price = v.findViewById(R.id.tvRankPrice);
        }
    }
}
