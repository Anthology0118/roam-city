package com.roamcity.ai.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.roamcity.ai.algo.LocalAiPlanner;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.ItineraryPlan;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.sse.EventSource;
import okhttp3.sse.EventSourceListener;
import okhttp3.sse.EventSources;

public class ApiClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Gson GSON = new Gson();

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();

    public interface AgentStreamCallback {
        void onStatus(String msg);
        void onTrace(String trace);
        void onPlan(ItineraryPlan plan);
        void onToken(String delta);
        void onDone(String modeLabel);
        void onFallback(ChatMessage offlineResult);
    }

    public static void sendAgentChat(Context ctx, String query, String sessionId, AgentStreamCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        SharedPreferences prefs = repo.getPrefs();
        boolean onlineEnabled = prefs.getBoolean("use_remote_backend", false);
        String baseUrl = prefs.getString("backend_url", "http://10.0.2.2:8000").trim().replaceAll("/+$", "");

        if (!onlineEnabled) {
            EXEC.execute(() -> {
                MAIN.post(() -> cb.onStatus("本地确定性引擎解析中..."));
                try { Thread.sleep(220); } catch (InterruptedException ignored) {}
                ChatMessage res = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
                MAIN.post(() -> cb.onFallback(res));
            });
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("query", query);
        if (sessionId != null) body.addProperty("session_id", sessionId);
        String apiKey = prefs.getString("llm_api_key", "");
        String llmUrl = prefs.getString("llm_base_url", "");
        String llmModel = prefs.getString("llm_model", "");
        if (!apiKey.isEmpty()) body.addProperty("llm_api_key", apiKey);
        if (!llmUrl.isEmpty()) body.addProperty("llm_base_url", llmUrl);
        if (!llmModel.isEmpty()) body.addProperty("llm_model", llmModel);

        Request req = new Request.Builder()
                .url(baseUrl + "/api/agent/chat")
                .post(RequestBody.create(body.toString(), JSON))
                .header("Accept", "text/event-stream")
                .build();

        EventSources.createFactory(CLIENT).newEventSource(req, new EventSourceListener() {
            @Override
            public void onEvent(EventSource es, String id, String type, String data) {
                if (data == null || data.isEmpty()) return;
                try {
                    JsonObject obj = JsonParser.parseString(data).getAsJsonObject();
                    if ("status".equals(type)) {
                        String msg = obj.has("message") ? obj.get("message").getAsString() : "处理中...";
                        MAIN.post(() -> cb.onStatus(msg));
                    } else if ("tool_call".equals(type) || "tool_result".equals(type) || "rewrite".equals(type) || "reflection".equals(type)) {
                        String tool = obj.has("tool") ? obj.get("tool").getAsString() : type;
                        String label = obj.has("label") ? obj.get("label").getAsString() : tool;
                        MAIN.post(() -> cb.onTrace("[" + type + "] " + label));
                    } else if ("plan".equals(type)) {
                        ItineraryPlan plan = GSON.fromJson(obj, ItineraryPlan.class);
                        MAIN.post(() -> cb.onPlan(plan));
                    } else if ("token".equals(type)) {
                        String delta = obj.has("delta") ? obj.get("delta").getAsString() : "";
                        MAIN.post(() -> cb.onToken(delta));
                    } else if ("done".equals(type)) {
                        String mode = obj.has("mode") ? obj.get("mode").getAsString() : "FastAPI SSE";
                        MAIN.post(() -> cb.onDone(mode));
                    }
                } catch (Exception ignored) {}
            }

            @Override
            public void onFailure(EventSource es, Throwable t, Response response) {
                ChatMessage fallback = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
                fallback.modeTag = "远程未连接，已无缝切换本地引擎";
                MAIN.post(() -> cb.onFallback(fallback));
            }
        });
    }

    public interface SimpleCallback {
        void onResult(boolean ok, String msg);
    }

    public static void testBackendHealth(String baseUrl, SimpleCallback cb) {
        String clean = baseUrl.trim().replaceAll("/+$", "");
        EXEC.execute(() -> {
            Request req = new Request.Builder().url(clean + "/api/health").get().build();
            try (Response resp = CLIENT.newCall(req).execute()) {
                boolean ok = resp.isSuccessful();
                MAIN.post(() -> cb.onResult(ok, ok ? "✅ 已连接 FastAPI 后端服务" : "❌ HTTP " + resp.code()));
            } catch (IOException e) {
                MAIN.post(() -> cb.onResult(false, "❌ 无法连接 (" + e.getMessage() + ")，将使用内置离线引擎"));
            }
        });
    }
}
