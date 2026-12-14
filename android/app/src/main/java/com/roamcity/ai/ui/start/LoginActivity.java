package com.roamcity.ai.ui.start;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivityLoginBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.security.CryptoVault;
import com.roamcity.ai.ui.main.MainActivity;

import java.util.regex.Pattern;

public class LoginActivity extends AppCompatActivity {
    private static final Pattern PHONE_RX = Pattern.compile("^1[3-9]\\d{9}$");
    private static final long LOCAL_JWT_TTL_SEC = 7 * 24 * 3600L;

    private static final String DEFAULT_TEST_PHONE = "13622223333";

    private ActivityLoginBinding binding;
    private boolean registerMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SharedPreferences prefs = getSharedPreferences("roam_city_prefs", MODE_PRIVATE);
        String lastPhone = prefs.getString("user_phone", DEFAULT_TEST_PHONE);
        if ("13800138000".equals(lastPhone != null ? lastPhone.trim() : "")) {
            lastPhone = DEFAULT_TEST_PHONE;
            prefs.edit().putString("user_phone", lastPhone).apply();
        }
        if (!TextUtils.isEmpty(lastPhone)) {
            binding.etPhone.setText(lastPhone);
        }

        binding.tabLoginMode.setOnClickListener(v -> setRegisterMode(false));
        binding.tabRegisterMode.setOnClickListener(v -> setRegisterMode(true));
        binding.btnSwitchMode.setOnClickListener(v -> setRegisterMode(!registerMode));
        binding.btnLoginSubmit.setOnClickListener(v -> handleSubmit());
        setRegisterMode(false);
    }

    private void setRegisterMode(boolean reg) {
        registerMode = reg;
        binding.layoutRegisterExtra.setVisibility(reg ? View.VISIBLE : View.GONE);
        binding.tvAuthHint.setVisibility(reg ? View.GONE : View.VISIBLE);
        binding.btnLoginSubmit.setText(reg ? "注册账号并安全登录" : "安全登录并进入");
        binding.btnSwitchMode.setText(reg ? "已有账号？返回登录 →" : "还没有账号？立即注册 →");

        if (reg) {
            binding.tabRegisterMode.setBackgroundResource(R.drawable.bg_btn_primary);
            binding.tabRegisterMode.setTextColor(Color.WHITE);
            binding.tabLoginMode.setBackground(null);
            binding.tabLoginMode.setTextColor(getResources().getColor(R.color.text_secondary));
        } else {
            binding.tabLoginMode.setBackgroundResource(R.drawable.bg_btn_primary);
            binding.tabLoginMode.setTextColor(Color.WHITE);
            binding.tabRegisterMode.setBackground(null);
            binding.tabRegisterMode.setTextColor(getResources().getColor(R.color.text_secondary));
        }
    }

    private void handleSubmit() {
        String account = binding.etPhone.getText().toString().trim();
        String password = binding.etPassword.getText().toString();

        if (TextUtils.isEmpty(account)) {
            Toast.makeText(this, "请输入手机号或账号", Toast.LENGTH_SHORT).show();
            return;
        }
        if (password.length() < 6) {
            Toast.makeText(this, "密码长度至少需要 6 位", Toast.LENGTH_SHORT).show();
            return;
        }

        String nickname = binding.etNickname.getText().toString().trim();
        String bio = binding.etBio.getText().toString().trim();
        if (registerMode) {
            if (!PHONE_RX.matcher(account).matches()) {
                Toast.makeText(this, "注册请输入有效的 11 位大陆手机号", Toast.LENGTH_SHORT).show();
                return;
            }
            String confirm = binding.etConfirmPassword.getText().toString();
            if (!password.equals(confirm)) {
                Toast.makeText(this, "两次输入的密码不一致", Toast.LENGTH_SHORT).show();
                return;
            }
            if (TextUtils.isEmpty(nickname)) {
                Toast.makeText(this, "请输入旅行昵称", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        setLoading(true);
        boolean remoteEnabled = getSharedPreferences("roam_city_prefs", MODE_PRIVATE)
                .getBoolean("use_remote_backend", false);
        if (!remoteEnabled) {
            performLocalAuth(account, password, nickname, bio);
            return;
        }

        ApiClient.AuthCallback cb = new ApiClient.AuthCallback() {
            @Override
            public void onSuccess(String token, long expSec, String phone, String username, String nick, String uBio) {
                new Thread(() -> {
                    try {
                        RoamRepository.getInstance(getApplicationContext())
                                .upsertRemoteUser(phone, username, nick, uBio, password);
                        AuthManager.saveSession(LoginActivity.this, token, expSec, phone, nick, uBio, "remote");
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            setLoading(false);
                            goMain();
                        });
                    } catch (Throwable ex) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            setLoading(false);
                            Toast.makeText(LoginActivity.this, "会话保存失败：" + ex.getMessage(), Toast.LENGTH_LONG).show();
                        });
                    }
                }, "RoamRemoteAuthSave").start();
            }

            @Override
            public void onFailure(int httpCode, String message, boolean networkUnreachable) {
                if (networkUnreachable) {
                    Toast.makeText(LoginActivity.this, "云端暂未连接，已使用本地账号登录", Toast.LENGTH_SHORT).show();
                    performLocalAuth(account, password, nickname, bio);
                } else {
                    setLoading(false);
                    Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        };

        if (registerMode) {
            ApiClient.register(this, account, password, nickname, bio, cb);
        } else {
            ApiClient.login(this, account, password, cb);
        }
    }

    private void performLocalAuth(String account, String password, String nickname, String bio) {
        final boolean isRegister = registerMode;
        new Thread(() -> {
            try {
                RoamRepository localRepo = RoamRepository.getInstance(getApplicationContext());
                RoamRepository.UserAuthResult res = isRegister
                        ? localRepo.registerLocalUser(account, password, nickname, bio)
                        : localRepo.verifyLocalUser(account, password);
                if (!res.ok) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        setLoading(false);
                        Toast.makeText(LoginActivity.this, res.message, Toast.LENGTH_LONG).show();
                    });
                    return;
                }
                String localJwt = CryptoVault.createLocalJwt(res.userId, res.phone, res.nickname, LOCAL_JWT_TTL_SEC);
                long expSec = CryptoVault.extractExpSeconds(localJwt);
                AuthManager.saveSession(LoginActivity.this, localJwt, expSec, res.phone, res.nickname, res.bio, "local");
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    goMain();
                });
            } catch (Throwable ex) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false);
                    Toast.makeText(LoginActivity.this, "登录处理异常：" + ex.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }, "RoamLocalAuth").start();
    }

    private void setLoading(boolean loading) {
        binding.btnLoginSubmit.setEnabled(!loading);
        binding.btnLoginSubmit.setAlpha(loading ? 0.65f : 1f);
        if (loading) {
            binding.btnLoginSubmit.setText("安全认证中...");
        } else {
            binding.btnLoginSubmit.setText(registerMode ? "注册账号并安全登录" : "安全登录并进入");
        }
    }

    private void goMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
