package com.roamcity.ai.ui.community;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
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
import java.util.Locale;

public class GalleryActivity extends AppCompatActivity {
    private ActivityGalleryBinding binding;
    private RoamRepository repo;
    private final String[] cats = {"全部", "自然山水", "人文历史", "古城古镇", "海岛海滨"};
    private String selectedCat = "全部";
    private String keyword = "";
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
        binding.rvGallery.setHasFixedSize(true);
        binding.rvGallery.setItemViewCacheSize(12);
        binding.rvGallery.setAdapter(adapter);

        binding.etGallerySearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                keyword = s.toString().trim().toLowerCase(Locale.ROOT);
                reload();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        reload();
    }

    private void reload() {
        List<Spot> all = repo.getAllSpots();
        visible.clear();
        for (Spot s : all) {
            if (!"全部".equals(selectedCat) && !selectedCat.equals(s.category)) continue;
            if (!keyword.isEmpty() && !(s.name + " " + s.city + " " + s.category).toLowerCase(Locale.ROOT).contains(keyword)) continue;
            visible.add(s);
        }
        binding.tvGalleryTitle.setText("中国山河 HD 画廊 (" + visible.size() + " / " + all.size() + "景)");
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

            TextView badge = new TextView(parent.getContext());
            badge.setText("3图");
            badge.setTextColor(0xFFFFFFFF);
            badge.setTextSize(9.5f);
            badge.setBackgroundColor(0x990F766E);
            badge.setPadding(8, 3, 8, 3);
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
            bLp.setMargins(0, 6, 6, 0);
            root.addView(badge, bLp);
            return new VH(root, iv, tv, badge);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Spot s = visible.get(position);
            ImageLoader.loadThumb(h.itemView.getContext(), s.getAssetSceneUri(), h.iv, 300, 300);
            h.tv.setText(s.name);
            int imgCnt = s.gallery_webp != null && !s.gallery_webp.isEmpty() ? s.gallery_webp.size() : 3;
            h.badge.setText(imgCnt + "图");
            h.badge.setVisibility(imgCnt > 1 ? View.VISIBLE : View.GONE);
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
            TextView tv, badge;

            VH(@NonNull ViewGroup root, ImageView iv, TextView tv, TextView badge) {
                super(root);
                this.iv = iv;
                this.tv = tv;
                this.badge = badge;
            }
        }
    }
}
