package com.roamcity.ai.ui.community;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.chip.Chip;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityPublishNoteBinding;
import com.roamcity.ai.utils.ImageLoader;

import java.util.Arrays;
import java.util.List;

public class PublishNoteActivity extends AppCompatActivity {
    private ActivityPublishNoteBinding binding;
    private RoamRepository repo;
    private Spot selectedSpot;
    private String localUri;
    private String selectedCat = "深度攻略";
    private final String[] cats = {"深度攻略", "摄影打卡", "美食探店", "避坑指南"};

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    localUri = uri.toString();
                    ImageLoader.load(this, localUri, binding.ivPreview);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPublishNoteBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        selectedSpot = repo.getSpotById("gugong");
        if (selectedSpot == null && !repo.getAllSpots().isEmpty()) {
            selectedSpot = repo.getAllSpots().get(0);
        }
        updatePreviewSpot();

        binding.btnBack.setOnClickListener(v -> finish());
        for (String c : cats) {
            Chip chip = new Chip(this);
            chip.setText(c);
            chip.setCheckable(true);
            chip.setChecked(c.equals(selectedCat));
            chip.setOnClickListener(v -> selectedCat = c);
            binding.chipGroupCat.addView(chip);
        }

        binding.btnPickLocalPhoto.setOnClickListener(v -> pickImageLauncher.launch("image/*"));
        binding.btnPickSpot.setOnClickListener(v -> showSpotPicker());
        binding.btnPublishSubmit.setOnClickListener(v -> submit());
    }

    private void updatePreviewSpot() {
        if (selectedSpot != null) {
            binding.btnPickSpot.setText("📍 " + selectedSpot.name);
            if (localUri == null) {
                ImageLoader.load(this, selectedSpot.getAssetSceneUri(), binding.ivPreview);
            }
        }
    }

    private void showSpotPicker() {
        List<Spot> spots = repo.getAllSpots();
        String[] names = new String[spots.size()];
        for (int i = 0; i < spots.size(); i++) {
            names[i] = spots.get(i).name + " (" + spots.get(i).city + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("选择关联景区地标")
                .setItems(names, (d, which) -> {
                    selectedSpot = spots.get(which);
                    updatePreviewSpot();
                }).show();
    }

    private void submit() {
        String title = binding.etTitle.getText().toString().trim();
        String content = binding.etContent.getText().toString().trim();
        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(content)) {
            Toast.makeText(this, "请填写标题和正文内容", Toast.LENGTH_SHORT).show();
            return;
        }
        String rawTags = binding.etTags.getText().toString().trim();
        List<String> tags = rawTags.isEmpty()
                ? Arrays.asList(selectedCat, selectedSpot != null ? selectedSpot.city : "中国")
                : Arrays.asList(rawTags.split("\\s+"));

        repo.publishNote(title, content, selectedCat, selectedSpot != null ? selectedSpot.id : "gugong", localUri, tags);
        Toast.makeText(this, "游记已发布到山河社区！", Toast.LENGTH_SHORT).show();
        finish();
    }
}
