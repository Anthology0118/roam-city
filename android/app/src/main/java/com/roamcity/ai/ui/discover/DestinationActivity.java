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

        List<DestinationRegion> list = RoamRepository.getInstance(this).getDestinations();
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
                ImageLoader.load(DestinationActivity.this, d.getCoverUri(), h.iv);
                h.region.setText(d.region);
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
