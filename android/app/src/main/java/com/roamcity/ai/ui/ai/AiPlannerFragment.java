package com.roamcity.ai.ui.ai;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.google.android.material.chip.Chip;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.databinding.FragmentAiPlannerBinding;
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.security.BuiltinDemoVault;
import com.roamcity.ai.ui.mall.GearBundleSheet;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.profile.BookingActivity;
import com.roamcity.ai.ui.profile.SettingsActivity;
import com.roamcity.ai.ui.profile.TripHubActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;

public class AiPlannerFragment extends Fragment {
    private static final String PREF_CHAT_HISTORY = "ai_chat_history_v1";
    private FragmentAiPlannerBinding binding;
    private RoamRepository repo;
    private Markwon markwon;
    private final Gson gson = new Gson();
    private final Handler streamHandler = new Handler(Looper.getMainLooper());
    private final List<ChatMessage> messages = new ArrayList<>();
    private ChatAdapter adapter;
    private String sessionId = "android_" + System.currentTimeMillis();
    private ApiClient.Cancelable activeRequest;
    private boolean isGenerating = false;
    private int activeBotPos = -1;
    private boolean streamFlushScheduled = false;
    private ScenicThemeManager.ScenicTheme currentTheme;

    private final Runnable streamFlushRunnable = () -> {
        streamFlushScheduled = false;
        if (!isAdded() || binding == null) return;
        if (activeBotPos >= 0 && activeBotPos < messages.size()) {
            adapter.notifyItemChanged(activeBotPos);
            binding.rvChat.scrollToPosition(activeBotPos);
        }
    };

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
            "武汉3天黄鹤楼与江汉路行程",
            "北京3天历史文博深度游",
            "川西5天高原摄影与防寒攻略",
            "江南4天园林美食慢游"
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
        if (binding.rvChat.getItemAnimator() instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) binding.rvChat.getItemAnimator()).setSupportsChangeAnimations(false);
        }

        if (!restoreConversation()) {
            resetConversation(false);
        }

        binding.btnSend.setOnClickListener(v -> {
            if (isGenerating) {
                stopGeneration();
            } else {
                sendQuery(binding.etInput.getText().toString().trim());
            }
        });
        binding.etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND && !isGenerating) {
                sendQuery(binding.etInput.getText().toString().trim());
                return true;
            }
            return false;
        });

        binding.btnNewChat.setOnClickListener(v -> resetConversation(true));
        binding.btnOpenMap3d.setOnClickListener(v -> startActivity(new Intent(requireContext(), Map3DActivity.class)));
        binding.btnAiConfig.setOnClickListener(v -> startActivity(new Intent(requireContext(), SettingsActivity.class)));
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
            currentTheme = theme;
            if (theme.isNativeStyle) {
                binding.ivAiHeaderBg.setVisibility(View.GONE);
                binding.vAiHeaderScrim.setBackgroundColor(theme.primary);
            } else {
                binding.ivAiHeaderBg.setVisibility(View.VISIBLE);
                ImageLoader.load(requireContext(), "file:///android_asset/scenes/" + theme.sceneFile, binding.ivAiHeaderBg);
                binding.vAiHeaderScrim.setBackgroundColor(theme.headerScrim);
            }
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            updateSendButtonUi();
        });
    }

    private void updateSendButtonUi() {
        if (binding == null) return;
        if (isGenerating) {
            binding.btnSend.setText("停止");
            binding.btnSend.setBackground(ScenicThemeManager.makePillGradient(0xFFE11D48, 0xFFEA580C, 28f));
        } else {
            binding.btnSend.setText("发送");
            int p = currentTheme != null ? currentTheme.primary : 0xFF0F766E;
            int a = currentTheme != null ? currentTheme.accent : 0xFFD97706;
            binding.btnSend.setBackground(ScenicThemeManager.makePillGradient(p, a, 28f));
        }
    }

    private void saveChatHistory() {
        if (repo == null) return;
        repo.saveAiChatMessages(sessionId, messages);
    }

    private boolean restoreConversation() {
        if (repo == null) return false;
        List<ChatMessage> saved = repo.loadLatestAiChatMessages();
        if (saved != null && !saved.isEmpty()) {
            messages.clear();
            messages.addAll(saved);
            adapter.notifyDataSetChanged();
            binding.rvChat.scrollToPosition(messages.size() - 1);
            return true;
        }
        return false;
    }

    private void cancelActiveRequest() {
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
        streamHandler.removeCallbacks(streamFlushRunnable);
        streamFlushScheduled = false;
    }

    private void stopGeneration() {
        cancelActiveRequest();
        if (activeBotPos >= 0 && activeBotPos < messages.size()) {
            ChatMessage m = messages.get(activeBotPos);
            m.modeTag = "已停止生成";
            if ("正在为你挑选景点并规划路线...".equals(m.text)) {
                m.text = "（已手动停止生成）";
            }
            if (binding != null && isAdded()) {
                adapter.notifyItemChanged(activeBotPos);
            }
        }
        isGenerating = false;
        activeBotPos = -1;
        updateSendButtonUi();
        saveChatHistory();
    }

    @Override
    public void onDestroyView() {
        cancelActiveRequest();
        streamHandler.removeCallbacksAndMessages(null);
        isGenerating = false;
        super.onDestroyView();
    }

    private void resetConversation(boolean showToast) {
        cancelActiveRequest();
        isGenerating = false;
        activeBotPos = -1;
        updateSendButtonUi();
        sessionId = "android_" + System.currentTimeMillis();
        messages.clear();
        ChatMessage welcome = new ChatMessage();
        welcome.isUser = false;
        welcome.modeTag = "随时待命";
        int spotCount = repo != null ? repo.getAllSpots().size() : 766;
        int guideCount = repo != null ? repo.getAllGuides().size() : 59;
        welcome.text = "你好！我是 **山河行程助手**。\n\n"
                + "我可以结合 **全国 " + spotCount + " 处精选地标** 与 **" + guideCount + " 篇深度避坑攻略**，为你一键规划顺路不绕弯的逐日行程与预算参考。\n\n"
                + "点击上方快捷指令或直接告诉我你的目的地与天数吧（右上角「模型」可一键接入自定义大模型）！";
        messages.add(welcome);
        adapter.notifyDataSetChanged();
        saveChatHistory();
        if (showToast && isAdded()) {
            Toast.makeText(requireContext(), "已开启新对话", Toast.LENGTH_SHORT).show();
        }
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
        SharedPreferences prefs = repo.getPrefs();
        boolean remote = prefs.getBoolean("use_remote_backend", false);
        String llmUrl = AuthManager.getEffectiveLlmBaseUrl(requireContext());
        String llmKey = AuthManager.getEffectiveApiKey(requireContext());
        String llmModel = AuthManager.getEffectiveLlmModel(requireContext());

        if (!remote && !llmUrl.isEmpty() && !llmKey.isEmpty()) {
            String suffix = AuthManager.isUsingBuiltinDemoKey(requireContext()) ? " · 内置加密直连" : " · 手机直连";
            binding.tvEngineBadge.setText("已接入 " + (llmModel.isEmpty() ? "deepseek-flash" : llmModel) + suffix);
        } else if (remote) {
            binding.tvEngineBadge.setText("自建后端规划 · 离线自动兜底");
        } else {
            binding.tvEngineBadge.setText("内置离线规划 · 点右上角可接入大模型");
        }
    }

    private void sendQuery(String query) {
        if (TextUtils.isEmpty(query)) return;
        if (isGenerating) {
            Toast.makeText(requireContext(), "正在生成中，可先点击「停止」", Toast.LENGTH_SHORT).show();
            return;
        }
        binding.etInput.setText("");

        ChatMessage userMsg = new ChatMessage();
        userMsg.isUser = true;
        userMsg.text = query;
        messages.add(userMsg);

        ChatMessage botMsg = new ChatMessage();
        botMsg.isUser = false;
        botMsg.modeTag = "思考中...";
        botMsg.text = "正在为你挑选景点并规划路线...";
        messages.add(botMsg);
        int botPos = messages.size() - 1;
        activeBotPos = botPos;
        isGenerating = true;
        updateSendButtonUi();
        adapter.notifyDataSetChanged();
        binding.rvChat.scrollToPosition(botPos);

        StringBuilder streamBuf = new StringBuilder();
        activeRequest = ApiClient.sendAgentChat(requireContext(), query, sessionId, new ApiClient.AgentStreamCallback() {
            @Override
            public void onStatus(String msg) {
                if (!isAdded() || binding == null) return;
                botMsg.modeTag = msg;
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onTrace(String trace) {
                if (!isAdded() || binding == null) return;
                botMsg.traces.add(trace);
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onPlan(ItineraryPlan plan) {
                if (!isAdded() || binding == null) return;
                botMsg.plan = plan;
                repo.setActiveMapPlan(plan);
                adapter.notifyItemChanged(botPos);
            }

            @Override
            public void onToken(String delta) {
                if (!isAdded() || binding == null) return;
                streamBuf.append(delta);
                botMsg.text = streamBuf.toString();
                if (!streamFlushScheduled) {
                    streamFlushScheduled = true;
                    streamHandler.postDelayed(streamFlushRunnable, 50L);
                }
            }

            @Override
            public void onDone(String modeLabel) {
                streamHandler.removeCallbacks(streamFlushRunnable);
                streamFlushScheduled = false;
                activeRequest = null;
                isGenerating = false;
                activeBotPos = -1;
                if (!isAdded() || binding == null) return;
                botMsg.modeTag = modeLabel;
                if (streamBuf.length() > 0) botMsg.text = streamBuf.toString();
                updateSendButtonUi();
                adapter.notifyItemChanged(botPos);
                binding.rvChat.scrollToPosition(botPos);
                saveChatHistory();
            }

            @Override
            public void onFallback(ChatMessage offlineResult) {
                streamHandler.removeCallbacks(streamFlushRunnable);
                streamFlushScheduled = false;
                activeRequest = null;
                isGenerating = false;
                activeBotPos = -1;
                if (!isAdded() || binding == null) return;
                botMsg.text = offlineResult.text;
                botMsg.traces = offlineResult.traces;
                botMsg.plan = offlineResult.plan;
                botMsg.modeTag = offlineResult.modeTag;
                if (botMsg.plan != null) repo.setActiveMapPlan(botMsg.plan);
                updateSendButtonUi();
                adapter.notifyItemChanged(botPos);
                binding.rvChat.scrollToPosition(botPos);
                saveChatHistory();
                if (offlineResult.modeTag != null
                        && offlineResult.modeTag.contains("模型直连失败")
                        && !AuthManager.isUsingBuiltinDemoKey(requireContext())
                        && BuiltinDemoVault.hasBuiltinDemoKey()) {
                    new AlertDialog.Builder(requireContext())
                            .setTitle("自定义接口连接异常")
                            .setMessage("当前自定义的模型接口返回异常，是否一键恢复为内置加密 DeepSeek-Flash 默认通道？")
                            .setPositiveButton("一键恢复默认", (d, w) -> {
                                AuthManager.resetToDefaultLlm(requireContext());
                                updateEngineBadge();
                                Toast.makeText(requireContext(), "已恢复默认 DeepSeek-Flash 通道，请重新提问", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("留待设置修改", null)
                            .show();
                }
            }
        });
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

            h.btnCopyMsg.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && m.text != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("山河行行程", m.text));
                    Toast.makeText(requireContext(), "已复制回复内容", Toast.LENGTH_SHORT).show();
                }
            });

            if (m.traces != null && !m.traces.isEmpty()) {
                h.btnToggleTrace.setVisibility(View.VISIBLE);
                h.tvTraceBox.setText(TextUtils.join("\n", m.traces));
                h.btnToggleTrace.setOnClickListener(v -> {
                    boolean shown = h.tvTraceBox.getVisibility() == View.VISIBLE;
                    h.tvTraceBox.setVisibility(shown ? View.GONE : View.VISIBLE);
                    h.btnToggleTrace.setText(shown ? "规划过程 ▾" : "收起过程 ▴");
                });
            } else {
                h.btnToggleTrace.setVisibility(View.GONE);
                h.tvTraceBox.setVisibility(View.GONE);
            }

            if (m.plan != null && m.plan.days != null && !m.plan.days.isEmpty()) {
                h.cardPlanActions.setVisibility(View.VISIBLE);
                h.tvPlanSummary.setText(String.format(Locale.CHINA,
                        "🗺️ 推荐行程：%d 天 · 门票 ¥%d · 总里程 %.1fkm（省 %.1fkm）",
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
            TextView tvUserText, tvModeTag, btnToggleTrace, btnCopyMsg, tvTraceBox, tvBotMarkdown, tvPlanSummary, btnSaveTrip, btnSendTo3D, btnBookFirst, btnPackGearBundle;

            VH(@NonNull View v) {
                super(v);
                layoutUser = v.findViewById(R.id.layoutUser);
                cardBot = v.findViewById(R.id.cardBot);
                tvUserText = v.findViewById(R.id.tvUserText);
                tvModeTag = v.findViewById(R.id.tvModeTag);
                btnToggleTrace = v.findViewById(R.id.btnToggleTrace);
                btnCopyMsg = v.findViewById(R.id.btnCopyMsg);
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
