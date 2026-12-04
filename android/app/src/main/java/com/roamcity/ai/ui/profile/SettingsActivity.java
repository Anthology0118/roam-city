package com.roamcity.ai.ui.profile;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivitySettingsBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;

public class SettingsActivity extends AppCompatActivity {
    private ActivitySettingsBinding binding;
    private RoamRepository repo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);
        SharedPreferences prefs = repo.getPrefs();

        binding.btnBack.setOnClickListener(v -> finish());

        boolean dark = prefs.getBoolean("dark_mode", false);
        binding.swDarkMode.setChecked(dark);
        binding.swDarkMode.setOnCheckedChangeListener((btn, isChecked) -> {
            prefs.edit().putBoolean("dark_mode", isChecked).apply();
            AppCompatDelegate.setDefaultNightMode(isChecked
                    ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_NO);
        });

        binding.swRemoteBackend.setChecked(prefs.getBoolean("use_remote_backend", false));
        binding.etBackendUrl.setText(prefs.getString("backend_url", "http://10.0.2.2:8000"));
        binding.etLlmUrl.setText(prefs.getString("llm_base_url", ""));
        binding.etLlmKey.setText(AuthManager.getDecryptedApiKey(this));
        binding.etLlmModel.setText(prefs.getString("llm_model", ""));

        binding.btnSaveSettings.setOnClickListener(v -> {
            prefs.edit()
                    .putBoolean("use_remote_backend", binding.swRemoteBackend.isChecked())
                    .putString("backend_url", binding.etBackendUrl.getText().toString().trim())
                    .putString("llm_base_url", binding.etLlmUrl.getText().toString().trim())
                    .putString("llm_model", binding.etLlmModel.getText().toString().trim())
                    .apply();
            AuthManager.saveEncryptedApiKey(this, binding.etLlmKey.getText().toString().trim());
            Toast.makeText(this, "设置已保存（API Key 已通过 AES-GCM 加密保管）", Toast.LENGTH_SHORT).show();
        });

        binding.btnTestBackend.setOnClickListener(v -> {
            binding.tvTestStatus.setText("正在探测 FastAPI 健康检查端点...");
            String url = binding.etBackendUrl.getText().toString().trim();
            ApiClient.testBackendHealth(this, url, (ok, msg) -> binding.tvTestStatus.setText(msg));
        });
    }
}
