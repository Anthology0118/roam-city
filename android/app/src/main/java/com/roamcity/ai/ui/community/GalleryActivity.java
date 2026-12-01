package com.roamcity.ai.ui.community;

import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityGalleryBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class GalleryActivity extends AppCompatActivity {
    private ActivityGalleryBinding binding;
    private RoamRepository repo;
    private final String[] cats = {"全部", "自然风光", "历史文化", "主题乐园", "都市地标", "博物馆"};
    private String selectedCat = "全部";
    private final List<Spot> visible = new ArrayList<>();
    private GalleryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGalleryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());
        for (String c : cats) {
            Chip chip = new Chip(this);
            chip.setText(c);
            chip.setCheckable(true);
            chip.setChecked("全部".equals(c));
            chip.setOnClickListener(v -> {
                selectedCat = c;
                reload();
            });
            binding.chipGroupFilter.addView(chip);
        }

        adapter = new GalleryAdapter();
        binding.rvGallery.setLayoutManager(new GridLayoutManager(this, 3));
        binding.rvGallery.setAdapter(adapter);
        reload();
    }

    private void reload() {
        visible.clear();
        for (Spot s : repo.getAllSpots()) {
            if ("全部".equals(selectedCat) || selectedCat.equals(s.category)) {
                visible.add(s);
            }
        }
        binding.tvGalleryTitle.setText("中国山河 HD 画廊 (" + visible.size() + ")");
        adapter.notifyDataSetChanged();
    }

    class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout root = new FrameLayout(parent.getContext());
            int size = parent.getResources().getDisplayMetrics().widthPixels / 3 - 12;
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size);
            lp.setMargins(4, 4, 4, 4);
            root.setLayoutParams(lp);

            ImageView iv = new ImageView(parent.getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            root.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView tv = new TextView(parent.getContext());
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(11f);
            tv.setBackgroundColor(0x880F172A);
            tv.setPadding(10, 6, 10, 6);
            FrameLayout.LayoutParams tvLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvLp.gravity = android.view.Gravity.BOTTOM;
            root.addView(tv, tvLp);
            return new VH(root, iv, tv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Spot s = visible.get(position);
            ImageLoader.load(h.itemView.getContext(), s.getAssetSceneUri(), h.iv);
            h.tv.setText(s.name);
            h.itemView.setOnClickListener(v -> {
                Intent i = new Intent(GalleryActivity.this, PhotoViewerActivity.class);
                i.putExtra("spot_id", s.id);
                i.putExtra("category", selectedCat);
                startActivity(i);
            });
        }

        @Override
        public int getItemCount() {
            return visible.size();
        }

        class VH extends RecyclerView.ViewHolder {
            ImageView iv;
            TextView tv;

            VH(@NonNull ViewGroup root, ImageView iv, TextView tv) {
                super(root);
                this.iv = iv;
                this.tv = tv;
            }
        }
    }
}
