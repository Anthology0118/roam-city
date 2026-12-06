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

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.DestinationRegion;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityCommonListBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.List;

public class DestinationActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityCommonListBinding binding = ActivityCommonListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.tvPageTitle.setText("全国 34 省市目的地百科");
        binding.btnBack.setOnClickListener(v -> finish());

        RoamRepository repo = RoamRepository.getInstance(this);
        List<DestinationRegion> list = repo.getDestinations();
        List<Spot> allSpots = repo.getAllSpots();
        binding.tvPageTitle.setText("全国 34 省市目的地百科 (" + list.size() + "大板块 · " + allSpots.size() + "景)");
        binding.rvCommonList.setLayoutManager(new LinearLayoutManager(this));
        binding.rvCommonList.setAdapter(new RecyclerView.Adapter<Holder>() {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_destination_card, parent, false);
                return new Holder(v);
            }

            @Override
            public void onBindViewHolder(@NonNull Holder h, int pos) {
                DestinationRegion d = list.get(pos);
                int regionSpots = countRegionSpots(d, allSpots);
                ImageLoader.load(DestinationActivity.this, d.getCoverUri(), h.iv);
                h.region.setText(d.region + " · " + regionSpots + " 处精选地标");
                h.provs.setText(d.provinces);
                h.meta.setText("🗓️ 最佳季节：" + d.bestSeason + " · " + d.climate);
                h.desc.setText(d.desc);
                StringBuilder foods = new StringBuilder("🍜 必吃美食：");
                if (d.foods != null) {
                    for (int i = 0; i < d.foods.size(); i++) {
                        if (i > 0) foods.append(" / ");
                        foods.append(d.foods.get(i));
                    }
                }
                h.foods.setText(foods.toString());
                h.itemView.setOnClickListener(v -> {
                    Intent i = new Intent(DestinationActivity.this, SearchActivity.class);
                    i.putExtra("preset_query", d.keywords != null && !d.keywords.isEmpty() ? d.keywords.get(0) : d.region);
                    startActivity(i);
                });
            }

            @Override
            public int getItemCount() {
                return list.size();
            }
        });
    }

    private int countRegionSpots(DestinationRegion d, List<Spot> allSpots) {
        int count = 0;
        String[] provTokens = d.provinces != null ? d.provinces.split("\\s*·\\s*") : new String[0];
        for (Spot s : allSpots) {
            String hay = (s.city != null ? s.city : "") + " " + (s.name != null ? s.name : "");
            boolean matched = false;
            for (String pt : provTokens) {
                if (!pt.trim().isEmpty() && hay.contains(pt.trim())) {
                    matched = true;
                    break;
                }
            }
            if (!matched && d.keywords != null) {
                for (String kw : d.keywords) {
                    if (kw != null && !kw.isEmpty() && hay.contains(kw)) {
                        matched = true;
                        break;
                    }
                }
            }
            if (matched) count++;
        }
        return count;
    }

    static class Holder extends RecyclerView.ViewHolder {
        ImageView iv;
        TextView region, provs, meta, desc, foods;

        Holder(@NonNull View v) {
            super(v);
            iv = v.findViewById(R.id.ivDestCover);
            region = v.findViewById(R.id.tvDestRegion);
            provs = v.findViewById(R.id.tvDestProvs);
            meta = v.findViewById(R.id.tvDestMeta);
            desc = v.findViewById(R.id.tvDestDesc);
            foods = v.findViewById(R.id.tvDestFoods);
        }
    }
}
