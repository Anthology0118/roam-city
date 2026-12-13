package com.roamcity.ai.ui.profile;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.databinding.ActivitySettingsBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.security.BuiltinDemoVault;
import com.roamcity.ai.utils.UiDialogs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {
    private ActivitySettingsBinding binding;
    private RoamRepository repo;
    private boolean keyVisible = false;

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

        boolean shakeEnabled = prefs.getBoolean("shake_blind_box", true);
        binding.swShakeBlindBox.setChecked(shakeEnabled);
        binding.swShakeBlindBox.setOnCheckedChangeListener((btn, isChecked) -> {
            prefs.edit().putBoolean("shake_blind_box", isChecked).apply();
            Toast.makeText(this, isChecked ? "已开启首页摇一摇推荐" : "已关闭首页摇一摇", Toast.LENGTH_SHORT).show();
        });

        String savedUrl = prefs.getString("llm_base_url", "");
        String savedKey = AuthManager.getDecryptedApiKey(this);
        String savedModel = prefs.getString("llm_model", "");
        boolean usingBuiltin = AuthManager.isUsingBuiltinDemoKey(this);
        String displayUrl = usingBuiltin ? BuiltinDemoVault.DEFAULT_BASE_URL : savedUrl;
        String displayModel = usingBuiltin ? BuiltinDemoVault.DEFAULT_MODEL : savedModel;
        binding.etLlmUrl.setText(displayUrl);
        binding.etLlmKey.setText(savedKey);
        binding.etLlmModel.setText(displayModel);
        if (usingBuiltin) {
            binding.etLlmKey.setHint("已启用加密内置 DeepSeek 通道（留空即用，填写即覆盖）");
            showStatus(true, "✅ 已启用加密内置 DeepSeek (" + BuiltinDemoVault.DEFAULT_MODEL + ") 演示通道（仅开放 flash，填写自有 Key 可使用全部模型与厂商）");
        }

        // Preset provider chips
        binding.chipPresetDeepSeek.setOnClickListener(v -> applyPreset("https://api.deepseek.com/v1", "deepseek-flash"));
        binding.chipPresetQwen.setOnClickListener(v -> applyPreset("https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"));
        binding.chipPresetGlm.setOnClickListener(v -> applyPreset("https://open.bigmodel.cn/api/paas/v4", "glm-4-flash"));
        binding.chipPresetKimi.setOnClickListener(v -> applyPreset("https://api.moonshot.cn/v1", "moonshot-v1-8k"));
        binding.chipPresetSilicon.setOnClickListener(v -> applyPreset("https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"));
        binding.chipPresetOpenAi.setOnClickListener(v -> applyPreset("https://api.openai.com/v1", "gpt-4o-mini"));
        binding.chipPresetCustom.setOnClickListener(v -> {
            binding.etLlmUrl.requestFocus();
            Toast.makeText(this, "请输入自定义 OpenAI 兼容 API 地址", Toast.LENGTH_SHORT).show();
        });
        preselectPresetChip(displayUrl);

        binding.btnToggleKey.setOnClickListener(v -> {
            keyVisible = !keyVisible;
            binding.etLlmKey.setTransformationMethod(keyVisible
                    ? HideReturnsTransformationMethod.getInstance()
                    : PasswordTransformationMethod.getInstance());
            binding.etLlmKey.setSelection(binding.etLlmKey.getText().length());
            binding.btnToggleKey.setText(keyVisible ? "隐藏" : "显示");
        });

        binding.btnFetchModels.setOnClickListener(v -> {
            String url = binding.etLlmUrl.getText().toString().trim();
            String rawKey = binding.etLlmKey.getText().toString().trim();
            final boolean builtinMode = rawKey.isEmpty() && BuiltinDemoVault.hasBuiltinDemoKey();
            if (builtinMode && !BuiltinDemoVault.isDefaultBaseUrl(url)) {
                String msg = "内置默认 API 仅支持 DeepSeek，查询其他服务商模型请先填写自有 API Key";
                showStatus(false, "❌ " + msg);
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                return;
            }
            String key = builtinMode ? BuiltinDemoVault.resolveDemoKey() : rawKey;
            String effectiveUrl = builtinMode ? BuiltinDemoVault.DEFAULT_BASE_URL : url;
            binding.btnFetchModels.setEnabled(false);
            binding.btnFetchModels.setText("查询中...");
            ApiClient.fetchLlmModels(effectiveUrl, key, builtinMode, new ApiClient.LlmModelsCallback() {
                @Override
                public void onSuccess(List<String> models) {
                    binding.btnFetchModels.setEnabled(true);
                    binding.btnFetchModels.setText("获取模型");
                    if (builtinMode) {
                        showStatus(true, "ℹ️ 内置默认 API 仅开放 deepseek-flash（填写自有 API Key 后可获取并使用全部模型）");
                    }
                    showModelPickerDialog(models);
                }

                @Override
                public void onFailure(String errorMessage) {
                    binding.btnFetchModels.setEnabled(true);
                    binding.btnFetchModels.setText("获取模型");
                    showStatus(false, "❌ " + errorMessage);
                    Toast.makeText(SettingsActivity.this, errorMessage, Toast.LENGTH_LONG).show();
                }
            });
        });

        binding.btnTestLlm.setOnClickListener(v -> {
            String url = binding.etLlmUrl.getText().toString().trim();
            String rawKey = binding.etLlmKey.getText().toString().trim();
            String model = binding.etLlmModel.getText().toString().trim();
            boolean builtinMode = rawKey.isEmpty() && BuiltinDemoVault.hasBuiltinDemoKey();
            if (builtinMode) {
                if (!BuiltinDemoVault.isDefaultBaseUrl(url)) {
                    showStatus(false, "❌ 内置默认 API 仅支持 DeepSeek，测试其他服务商请先填写自有 API Key");
                    return;
                }
                String resolvedModel = model.isEmpty() ? BuiltinDemoVault.DEFAULT_MODEL : model;
                if (!BuiltinDemoVault.isAllowedDemoModel(resolvedModel)) {
                    showStatus(false, "❌ 内置默认 API 仅开放 deepseek-flash（不支持 " + resolvedModel + "），使用其他模型请先填写自有 API Key");
                    return;
                }
                url = BuiltinDemoVault.DEFAULT_BASE_URL;
                model = BuiltinDemoVault.DEFAULT_MODEL;
            }
            String key = builtinMode ? BuiltinDemoVault.resolveDemoKey() : rawKey;
            binding.btnTestLlm.setEnabled(false);
            showStatus(true, "正在连接并探测接口延迟...");
            ApiClient.testDirectLlm(url, key, model, (ok, msg) -> {
                binding.btnTestLlm.setEnabled(true);
                showStatus(ok, msg);
            });
        });

        binding.btnSaveSettings.setOnClickListener(v -> {
            String rawKey = binding.etLlmKey.getText().toString().trim();
            String inputUrl = binding.etLlmUrl.getText().toString().trim();
            String inputModel = binding.etLlmModel.getText().toString().trim();
            boolean builtinMode = rawKey.isEmpty() && BuiltinDemoVault.hasBuiltinDemoKey() && !binding.swRemoteBackend.isChecked();
            boolean restricted = false;
            String urlToSave = inputUrl;
            String modelToSave = inputModel;
            if (builtinMode) {
                restricted = (!inputUrl.isEmpty() && !BuiltinDemoVault.isDefaultBaseUrl(inputUrl))
                        || (!inputModel.isEmpty() && !BuiltinDemoVault.isAllowedDemoModel(inputModel));
                urlToSave = BuiltinDemoVault.DEFAULT_BASE_URL;
                modelToSave = BuiltinDemoVault.DEFAULT_MODEL;
                binding.etLlmUrl.setText(urlToSave);
                binding.etLlmModel.setText(modelToSave);
                binding.chipPresetDeepSeek.setChecked(true);
            }
            prefs.edit()
                    .putBoolean("use_remote_backend", binding.swRemoteBackend.isChecked())
                    .putString("backend_url", binding.etBackendUrl.getText().toString().trim())
                    .putString("llm_base_url", urlToSave)
                    .putString("llm_model", modelToSave)
                    .apply();
            AuthManager.saveEncryptedApiKey(this, rawKey);
            updateChannelBadge();
            if (restricted) {
                Toast.makeText(this, "内置默认 API 仅支持 deepseek-flash，已自动锁定", Toast.LENGTH_LONG).show();
                showStatus(true, "⚠️ 内置默认 API 仅开放 deepseek-flash，已自动锁定为 deepseek-flash（如需使用其他模型或厂商请先填写自有 Key）");
            } else {
                Toast.makeText(this, "设置已安全保存", Toast.LENGTH_SHORT).show();
                String okTip = (rawKey.isEmpty() && BuiltinDemoVault.hasBuiltinDemoKey())
                        ? "✅ 配置已保存（使用加密内置 DeepSeek-Flash 通道），可前往「行程」提问"
                        : "✅ 自有接口配置已安全保存，可前往「行程」提问";
                showStatus(true, okTip);
            }
        });

        binding.btnResetDefaultLlm.setOnClickListener(v -> {
            AuthManager.resetToDefaultLlm(this);
            binding.swRemoteBackend.setChecked(false);
            binding.etLlmKey.setText("");
            if (BuiltinDemoVault.hasBuiltinDemoKey()) {
                binding.etLlmUrl.setText(BuiltinDemoVault.DEFAULT_BASE_URL);
                binding.etLlmModel.setText(BuiltinDemoVault.DEFAULT_MODEL);
                binding.etLlmKey.setHint("已启用加密内置 DeepSeek 通道（留空即用，填写即覆盖）");
                binding.chipPresetDeepSeek.setChecked(true);
                showStatus(true, "✅ 已恢复默认加密 DeepSeek-Flash 通道，可直接前往「行程」对话");
            } else {
                binding.etLlmUrl.setText("");
                binding.etLlmModel.setText("");
                showStatus(true, "✅ 已清空自定义接口，切换为内置离线规划");
            }
            updateChannelBadge();
            Toast.makeText(this, "已恢复默认 API 配置", Toast.LENGTH_SHORT).show();
        });

        // Account security
        String phone = prefs.getString("user_phone", "");
        binding.tvAccountPhone.setText("当前绑定手机号：" + (TextUtils.isEmpty(phone) ? "未绑定" : phone));
        binding.btnChangePassword.setOnClickListener(v -> showChangePasswordDialog(phone));

        // Collapsible developer options
        binding.swRemoteBackend.setChecked(prefs.getBoolean("use_remote_backend", false));
        binding.swRemoteBackend.setOnCheckedChangeListener((b, c) -> updateChannelBadge());
        binding.etBackendUrl.setText(prefs.getString("backend_url", "http://127.0.0.1:8000"));
        updateChannelBadge();
        binding.btnToggleDevSection.setOnClickListener(v -> {
            boolean shown = binding.layoutDevSection.getVisibility() == View.VISIBLE;
            binding.layoutDevSection.setVisibility(shown ? View.GONE : View.VISIBLE);
            binding.btnToggleDevSection.setText(shown
                    ? "开发者高级选项（自建后端服务） ▾"
                    : "开发者高级选项（自建后端服务） ▴");
        });
        binding.btnTestBackend.setOnClickListener(v -> {
            showStatus(true, "正在检测自建后端服务...");
            String url = binding.etBackendUrl.getText().toString().trim();
            ApiClient.testBackendHealth(this, url, (ok, msg) -> showStatus(ok, msg));
        });
    }

    private void applyPreset(String url, String defaultModel) {
        binding.etLlmUrl.setText(url);
        binding.etLlmModel.setText(defaultModel);
        showStatus(true, "已填入服务地址，粘贴 API Key 后可点「获取模型」或「测试连接」");
    }

    private void preselectPresetChip(String url) {
        if (url == null) return;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("deepseek")) binding.chipPresetDeepSeek.setChecked(true);
        else if (lower.contains("dashscope")) binding.chipPresetQwen.setChecked(true);
        else if (lower.contains("bigmodel")) binding.chipPresetGlm.setChecked(true);
        else if (lower.contains("moonshot")) binding.chipPresetKimi.setChecked(true);
        else if (lower.contains("siliconflow")) binding.chipPresetSilicon.setChecked(true);
        else if (lower.contains("openai.com")) binding.chipPresetOpenAi.setChecked(true);
        else if (!lower.isEmpty()) binding.chipPresetCustom.setChecked(true);
    }

    private void updateChannelBadge() {
        if (binding.swRemoteBackend.isChecked()) {
            binding.tvChannelBadge.setText("🟠 当前通道：自建后端服务");
        } else if (AuthManager.isUsingBuiltinDemoKey(this)) {
            binding.tvChannelBadge.setText("🟢 当前通道：加密内置 DeepSeek-Flash（默认）");
        } else if (!AuthManager.getDecryptedApiKey(this).isEmpty()) {
            binding.tvChannelBadge.setText("🔵 当前通道：自定义手机直连 (" + AuthManager.getEffectiveLlmModel(this) + ")");
        } else {
            binding.tvChannelBadge.setText("⚪ 当前通道：本地离线规划");
        }
    }

    private void showStatus(boolean ok, String msg) {
        binding.tvTestStatus.setVisibility(View.VISIBLE);
        binding.tvTestStatus.setText(msg);
        binding.tvTestStatus.setTextColor(getResources().getColor(ok ? R.color.accent_emerald : R.color.accent_rose));
    }

    private void showModelPickerDialog(List<String> allModels) {
        LinearLayout box = UiDialogs.createFormContainer(this);
        EditText etFilter = UiDialogs.addField(this, box, "共查询到 " + allModels.size() + " 个可用模型",
                "输入关键词筛选（如 chat / qwen / flash）", "", InputType.TYPE_CLASS_TEXT);

        ListView lv = new ListView(this);
        LinearLayout.LayoutParams lvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.round(320 * getResources().getDisplayMetrics().density));
        lvLp.topMargin = Math.round(10 * getResources().getDisplayMetrics().density);
        lv.setLayoutParams(lvLp);

        List<String> filtered = new ArrayList<>(allModels);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, filtered);
        lv.setAdapter(adapter);
        box.addView(lv);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("选择要使用的模型")
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();

        etFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (String m : allModels) {
                    if (q.isEmpty() || m.toLowerCase(Locale.ROOT).contains(q)) {
                        filtered.add(m);
                    }
                }
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        lv.setOnItemClickListener((parent, view, position, id) -> {
            String picked = filtered.get(position);
            binding.etLlmModel.setText(picked);
            dialog.dismiss();
            showStatus(true, "已选择模型：" + picked + "，请记得点击「保存配置」");
        });

        dialog.show();
    }

    private void showChangePasswordDialog(String phone) {
        LinearLayout box = UiDialogs.createFormContainer(this);
        EditText etOld = UiDialogs.addField(this, box, "当前密码", "请输入当前登录密码", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText etNew = UiDialogs.addField(this, box, "新密码", "至少 6 位字符", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText etConfirm = UiDialogs.addField(this, box, "确认新密码", "请再次输入新密码", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        UiDialogs.showValidatedDialog(this, "修改登录密码", box, "确认修改", () -> {
            String oldPwd = etOld.getText().toString();
            String newPwd = etNew.getText().toString();
            String confirm = etConfirm.getText().toString();
            if (oldPwd.isEmpty()) {
                Toast.makeText(this, "请输入当前密码", Toast.LENGTH_SHORT).show();
                return false;
            }
            if (newPwd.length() < 6) {
                Toast.makeText(this, "新密码长度至少需要 6 位", Toast.LENGTH_SHORT).show();
                return false;
            }
            if (!newPwd.equals(confirm)) {
                Toast.makeText(this, "两次输入的新密码不一致", Toast.LENGTH_SHORT).show();
                return false;
            }
            String err = repo.changeLocalPassword(phone, oldPwd, newPwd);
            if (err != null) {
                Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
                return false;
            }
            Toast.makeText(this, "密码已修改成功", Toast.LENGTH_SHORT).show();
            return true;
        });
    }
}
