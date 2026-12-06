package com.roamcity.ai.ui.community;

import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityPhotoViewerBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;

public class PhotoViewerActivity extends AppCompatActivity {
    private ActivityPhotoViewerBinding binding;
    private final List<Spot> spots = new ArrayList<>();
    private final List<String> singleSpotUris = new ArrayList<>();
    private Spot singleSpot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityPhotoViewerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        RoamRepository repo = RoamRepository.getInstance(this);
        ArrayList<String> extraUris = getIntent().getStringArrayListExtra("gallery_uris");
        String targetId = getIntent().getStringExtra("spot_id");

        int startPos = 0;
        if (extraUris != null && !extraUris.isEmpty()) {
            singleSpotUris.addAll(extraUris);
            singleSpot = repo.getSpotById(targetId != null ? targetId : "gugong");
            startPos = Math.max(0, Math.min(getIntent().getIntExtra("start_index", 0), singleSpotUris.size() - 1));
        } else {
            String cat = getIntent().getStringExtra("category");
            for (Spot s : repo.getAllSpots()) {
                if (cat == null || "全部".equals(cat) || cat.equals(s.category)) {
                    if (s.id.equals(targetId)) startPos = spots.size();
                    spots.add(s);
                }
            }
            if (spots.isEmpty()) spots.addAll(repo.getAllSpots());
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.viewPager.setAdapter(new PhotoPagerAdapter());
        binding.viewPager.setCurrentItem(startPos, false);
        updateOverlay(startPos);

        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateOverlay(position);
            }
        });
    }

    private void updateOverlay(int pos) {
        final Spot s;
        int total;
        if (!singleSpotUris.isEmpty()) {
            total = singleSpotUris.size();
            if (pos < 0 || pos >= total || singleSpot == null) return;
            s = singleSpot;
        } else {
            total = spots.size();
            if (pos < 0 || pos >= total) return;
            s = spots.get(pos);
        }
        binding.tvIndex.setText((pos + 1) + " / " + total);
        binding.tvSpotName.setText(s.name + " · " + s.city);
        binding.tvSpotMeta.setText(s.category + " · ⭐ " + s.rating + " · 海拔参考 " + (s.lng < 103 ? "高原" : "平原/山地"));
        binding.tvSpotStory.setText(s.description != null ? s.description : "");

        binding.btnOpenDetail.setOnClickListener(v -> {
            Intent i = new Intent(this, SpotDetailActivity.class);
            i.putExtra("spot_id", s.id);
            startActivity(i);
        });
        binding.btnLocate3D.setOnClickListener(v -> {
            Intent i = new Intent(this, Map3DActivity.class);
            i.putExtra("focus_spot_id", s.id);
            startActivity(i);
        });
    }

    class PhotoPagerAdapter extends RecyclerView.Adapter<PhotoPagerAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView iv = new ImageView(parent.getContext());
            iv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            return new VH(iv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            String uri = !singleSpotUris.isEmpty()
                    ? singleSpotUris.get(position)
                    : spots.get(position).getAssetSceneUri();
            com.bumptech.glide.Glide.with(h.itemView.getContext())
                    .load(uri)
                    .fitCenter()
                    .into(h.iv);
        }

        @Override
        public int getItemCount() {
            return !singleSpotUris.isEmpty() ? singleSpotUris.size() : spots.size();
        }

        class VH extends RecyclerView.ViewHolder {
            ImageView iv;
            VH(@NonNull ImageView iv) {
                super(iv);
                this.iv = iv;
            }
        }
    }
}
