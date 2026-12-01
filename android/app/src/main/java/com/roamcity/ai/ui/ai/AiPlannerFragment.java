package com.roamcity.ai.ui.ai;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.databinding.FragmentAiPlannerBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.ui.mall.GearBundleSheet;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.profile.BookingActivity;
import com.roamcity.ai.ui.profile.TripHubActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;

public class AiPlannerFragment extends Fragment {
    private FragmentAiPlannerBinding binding;
    private RoamRepository repo;
    private Markwon markwon;
    private final List<ChatMessage> messages = new ArrayList<>();
    private ChatAdapter adapter;
    private final String sessionId = "android_" + System.currentTimeMillis();

    private final ActivityResultLauncher<Intent> voiceLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    ArrayList<String> list = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (list != null && !list.isEmpty()) {
                        sendQuery(list.get(0));
                    }
                }
            });

    private final String[] presets = {
            "北京3天历史文博深度游",
            "川西5天高原摄影与防寒攻略",
            "江南4天园林美食慢游",
            "西安3天古都精华省钱版"
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentAiPlannerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = RoamRepository.getInstance(requireContext());
        markwon = Markwon.builder(requireContext()).usePlugin(TablePlugin.create(requireContext())).build();

        updateEngineBadge();
        for (String p : presets) {
            Chip chip = new Chip(requireContext());
            chip.setText(p);
            chip.setOnClickListener(v -> sendQuery(p));
            binding.chipGroupPrompts.addView(chip);
        }

        adapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(requireContext());
        lm.setStackFromEnd(true);
        binding.rvChat.setLayoutManager(lm);
        binding.rvChat.setAdapter(adapter);

        ChatMessage welcome = new ChatMessage();
        welcome.isUser = false;
        welcome.modeTag = "系统就绪";
        welcome.text = "你好！我是 **RoamCity AI 行程规划师**。\n\n"
                + "我可以结合 **126 个全国地标** 与 **Hybrid RRF 攻略知识库**，在本地离线或远端 FastAPI 模式下，为你实时规划包含 **2-opt 最优路径求解** 与预算拆解的逐日方案。\n\n"
                + "点击上方快捷指令或直接告诉我你的目的地与天数吧！";
        messages.add(welcome);
        adapter.notifyDataSetChanged();

        binding.btnSend.setOnClickListener(v -> sendQuery(binding.etInput.getText().toString().trim()));
        binding.etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendQuery(binding.etInput.getText().toString().trim());
                return true;
            }
            return false;
        });

        binding.btnOpenMap3d.setOnClickListener(v -> startActivity(new Intent(requireContext(), Map3DActivity.class)));
        binding.btnAiConfig.setOnClickListener(v -> showConfigSheet());
        binding.btnVoiceInput.setOnClickListener(v -> {
            try {
                Intent vi = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                vi.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                vi.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
                vi.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出想去的目的地、天数和预算...");
                voiceLauncher.launch(vi);
            } catch (Exception e) {
                Toast.makeText(requireContext(), "当前设备暂未开启系统语音识别服务", Toast.LENGTH_SHORT).show();
            }
        });

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivAiHeaderBg);
            binding.vAiHeaderScrim.setBackgroundColor(theme.headerScrim);
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            binding.btnSend.setBackground(ScenicThemeManager.makePillGradient(theme.primary, theme.accent, 28f));
        });
    }

    public void sendExternalQuery(String q) {
        if (binding != null && isAdded()) {
            sendQuery(q);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateEngineBadge();
    }

    private void updateEngineBadge() {
        boolean remote = repo.getPrefs().getBoolean("use_remote_backend", false);
        binding.tvEngineBadge.setText(remote
                ? "远端 SSE Agent 模式 · 自动兜底离线 2-opt"
                : "本地确定性引擎 · ReAct + 2-opt TSP + RRF");
    }

    private void sendQuery(String query) {
        if (TextUtils.isEmpty(query)) return;
        binding.etInput.setText("");

        ChatMessage userMsg = new ChatMessage();
        userMsg.isUser = true;
        userMsg.text = query;
        messages.add(userMsg);

        ChatMessage botMsg = new ChatMessage();
        botMsg.isUser = false;
        botMsg.modeTag = "思考中...";
        botMsg.text = "正在分析需求并检索知识库...";
        messages.add(botMsg);
        int botPos = messages.size() - 1;
        adapter.notifyDataSetChanged();
        binding.rvChat.scrollToPosition(botPos);

        StringBuilder streamBuf = new StringBuilder();
        ApiClient.sendAgentChat(requireContext(), query, sessionId, new ApiClient.AgentStreamCallback() {
            @Override
            public void onStatus(String msg) {
                botMsg.modeTag = msg;
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onTrace(String trace) {
                botMsg.traces.add(trace);
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onPlan(ItineraryPlan plan) {
                botMsg.plan = plan;
                repo.setActiveMapPlan(plan);
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onToken(String delta) {
                streamBuf.append(delta);
                botMsg.text = streamBuf.toString();
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onDone(String modeLabel) {
                botMsg.modeTag = modeLabel;
                if (streamBuf.length() > 0) botMsg.text = streamBuf.toString();
                adapter.notifyItemChanged(botPos);
                binding.rvChat.scrollToPosition(botPos);
            }

            @Override
            public void onFallback(ChatMessage offlineResult) {
                botMsg.text = offlineResult.text;
                botMsg.traces = offlineResult.traces;
                botMsg.plan = offlineResult.plan;
                botMsg.modeTag = offlineResult.modeTag;
                if (botMsg.plan != null) repo.setActiveMapPlan(botMsg.plan);
                adapter.notifyItemChanged(botPos);
                binding.rvChat.scrollToPosition(botPos);
            }
        });
    }

    private void showConfigSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        SharedPreferences prefs = repo.getPrefs();
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 36, 48, 36);

        TextView head = new TextView(requireContext());
        head.setText("AI 引擎与模型接口配置");
        head.setTextSize(17f);
        head.setTextColor(getResources().getColor(R.color.text_primary));
        box.addView(head);

        CheckBox cbRemote = new CheckBox(requireContext());
        cbRemote.setText("启用远端 FastAPI SSE 流式规划");
        cbRemote.setChecked(prefs.getBoolean("use_remote_backend", false));

        EditText etUrl = new EditText(requireContext());
        etUrl.setHint("FastAPI 后端地址（如 http://10.0.2.2:8000）");
        etUrl.setText(prefs.getString("backend_url", "http://10.0.2.2:8000"));

        EditText etKey = new EditText(requireContext());
        etKey.setHint("LLM API Key（选填，覆盖后端环境变量）");
        etKey.setText(prefs.getString("llm_api_key", ""));

        EditText etModel = new EditText(requireContext());
        etModel.setHint("模型名称（如 deepseek-chat / gpt-4o-mini）");
        etModel.setText(prefs.getString("llm_model", ""));

        box.addView(cbRemote);
        box.addView(etUrl);
        box.addView(etKey);
        box.addView(etModel);

        TextView btnSave = new TextView(requireContext());
        btnSave.setText("保存配置");
        btnSave.setBackgroundResource(R.drawable.bg_btn_primary);
        btnSave.setTextColor(Color.WHITE);
        btnSave.setGravity(android.view.Gravity.CENTER);
        btnSave.setPadding(24, 28, 24, 28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 28;
        btnSave.setLayoutParams(lp);
        btnSave.setOnClickListener(v -> {
            prefs.edit()
                    .putBoolean("use_remote_backend", cbRemote.isChecked())
                    .putString("backend_url", etUrl.getText().toString().trim())
                    .putString("llm_api_key", etKey.getText().toString().trim())
                    .putString("llm_model", etModel.getText().toString().trim())
                    .apply();
            updateEngineBadge();
            dialog.dismiss();
            Toast.makeText(requireContext(), "AI 引擎配置已保存", Toast.LENGTH_SHORT).show();
        });
        box.addView(btnSave);
        dialog.setContentView(box);
        dialog.show();
    }

    class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_msg, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ChatMessage m = messages.get(position);
            if (m.isUser) {
                h.layoutUser.setVisibility(View.VISIBLE);
                h.cardBot.setVisibility(View.GONE);
                h.tvUserText.setText(m.text);
                return;
            }
            h.layoutUser.setVisibility(View.GONE);
            h.cardBot.setVisibility(View.VISIBLE);
            h.tvModeTag.setText(m.modeTag != null ? m.modeTag : "");
            markwon.setMarkdown(h.tvBotMarkdown, m.text != null ? m.text : "");

            if (m.traces != null && !m.traces.isEmpty()) {
                h.btnToggleTrace.setVisibility(View.VISIBLE);
                h.tvTraceBox.setText(TextUtils.join("\n", m.traces));
                h.btnToggleTrace.setOnClickListener(v -> {
                    boolean shown = h.tvTraceBox.getVisibility() == View.VISIBLE;
                    h.tvTraceBox.setVisibility(shown ? View.GONE : View.VISIBLE);
                    h.btnToggleTrace.setText(shown ? "推理轨迹 ▾" : "收起轨迹 ▴");
                });
            } else {
                h.btnToggleTrace.setVisibility(View.GONE);
                h.tvTraceBox.setVisibility(View.GONE);
            }

            if (m.plan != null && m.plan.days != null && !m.plan.days.isEmpty()) {
                h.cardPlanActions.setVisibility(View.VISIBLE);
                h.tvPlanSummary.setText(String.format(Locale.CHINA,
                        "🗺️ 2-opt 路线：%d 天 · 门票 ¥%d · 优化里程 %.1fkm（省 %.1fkm）",
                        m.plan.days_requested, m.plan.total_ticket_cost,
                        m.plan.optimized_distance_km, m.plan.distance_saved_km));

                h.btnSaveTrip.setOnClickListener(v -> {
                    String firstCity = m.plan.days.get(0).stops.isEmpty() ? "漫游" : m.plan.days.get(0).stops.get(0).city;
                    repo.saveTrip(firstCity + " " + m.plan.days_requested + "日定制行程", m.plan);
                    Toast.makeText(requireContext(), "已保存到「我的行程中心」", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(requireContext(), TripHubActivity.class));
                });

                h.btnSendTo3D.setOnClickListener(v -> {
                    repo.setActiveMapPlan(m.plan);
                    startActivity(new Intent(requireContext(), Map3DActivity.class));
                });

                h.btnBookFirst.setOnClickListener(v -> {
                    String sid = m.plan.days.get(0).stops.isEmpty() ? "gugong" : m.plan.days.get(0).stops.get(0).spot_id;
                    Intent i = new Intent(requireContext(), BookingActivity.class);
                    i.putExtra("spot_id", sid);
                    startActivity(i);
                });

                h.btnPackGearBundle.setOnClickListener(v -> GearBundleSheet.show(requireContext(), m.plan));
            } else {
                h.cardPlanActions.setVisibility(View.GONE);
            }
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        class VH extends RecyclerView.ViewHolder {
            LinearLayout layoutUser, cardPlanActions;
            com.google.android.material.card.MaterialCardView cardBot;
            TextView tvUserText, tvModeTag, btnToggleTrace, tvTraceBox, tvBotMarkdown, tvPlanSummary, btnSaveTrip, btnSendTo3D, btnBookFirst, btnPackGearBundle;

            VH(@NonNull View v) {
                super(v);
                layoutUser = v.findViewById(R.id.layoutUser);
                cardBot = v.findViewById(R.id.cardBot);
                tvUserText = v.findViewById(R.id.tvUserText);
                tvModeTag = v.findViewById(R.id.tvModeTag);
                btnToggleTrace = v.findViewById(R.id.btnToggleTrace);
                tvTraceBox = v.findViewById(R.id.tvTraceBox);
                tvBotMarkdown = v.findViewById(R.id.tvBotMarkdown);
                cardPlanActions = v.findViewById(R.id.cardPlanActions);
                tvPlanSummary = v.findViewById(R.id.tvPlanSummary);
                btnSaveTrip = v.findViewById(R.id.btnSaveTrip);
                btnSendTo3D = v.findViewById(R.id.btnSendTo3D);
                btnBookFirst = v.findViewById(R.id.btnBookFirst);
                btnPackGearBundle = v.findViewById(R.id.btnPackGearBundle);
            }
        }
    }
}
