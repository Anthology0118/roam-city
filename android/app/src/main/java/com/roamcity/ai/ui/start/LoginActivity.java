package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivityLoginBinding;
import com.roamcity.ai.ui.main.MainActivity;

public class LoginActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityLoginBinding binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SharedPreferences prefs = RoamRepository.getInstance(this).getPrefs();
        binding.etNickname.setText(prefs.getString("user_name", "山河漫游者"));
        binding.etPhone.setText(prefs.getString("user_phone", "13800138000"));
        binding.etBio.setText(prefs.getString("user_bio", "走遍华夏 34 省市的山川湖海"));

        binding.btnLoginSubmit.setOnClickListener(v -> {
            String nick = binding.etNickname.getText().toString().trim();
            String phone = binding.etPhone.getText().toString().trim();
            String bio = binding.etBio.getText().toString().trim();
            if (nick.isEmpty()) nick = "山河漫游者";
            if (!phone.isEmpty() && phone.length() < 11) {
                Toast.makeText(this, "请输入 11 位手机号或留空游客体验", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit()
                    .putBoolean("logged_in", true)
                    .putString("user_name", nick)
                    .putString("user_phone", phone.isEmpty() ? "13800138000" : phone)
                    .putString("user_bio", bio.isEmpty() ? "山河远阔，向美而行" : bio)
                    .apply();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });

        binding.btnGuestMode.setOnClickListener(v -> {
            prefs.edit()
                    .putBoolean("logged_in", true)
                    .putString("user_name", "漫游体验官")
                    .putString("user_phone", "13800138000")
                    .putString("user_bio", "探索全国 126 处精选实景地标")
                    .apply();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
