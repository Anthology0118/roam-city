package com.roamcity.ai.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.roamcity.ai.algo.HybridRagEngine;
import com.roamcity.ai.algo.LocalAiPlanner;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.GuideChunk;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.security.AuthManager;
import com.roamcity.ai.security.BuiltinDemoVault;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.sse.EventSource;
import okhttp3.sse.EventSourceListener;
import okhttp3.sse.EventSources;
import okio.BufferedSource;

public class ApiClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Gson GSON = new Gson();
    private static volatile OkHttpClient sharedClient;
    private static final OkHttpClient DIRECT_LLM_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build();

    public static OkHttpClient getClient(Context ctx) {
        if (sharedClient == null) {
            synchronized (ApiClient.class) {
                if (sharedClient == null) {
                    sharedClient = new OkHttpClient.Builder()
                            .addInterceptor(new AuthInterceptor(ctx.getApplicationContext()))
                            .connectTimeout(6, TimeUnit.SECONDS)
                            .readTimeout(60, TimeUnit.SECONDS)
                            .build();
                }
            }
        }
        return sharedClient;
    }

    private static String getBaseUrl(Context ctx) {
        SharedPreferences prefs = RoamRepository.getInstance(ctx).getPrefs();
        return prefs.getString("backend_url", "http://127.0.0.1:8000").trim().replaceAll("/+$", "");
    }

    private static String normalizeLlmBaseUrl(String raw) {
        if (raw == null) return "";
        String clean = raw.trim().replaceAll("/+$", "");
        if (clean.endsWith("/chat/completions")) {
            clean = clean.substring(0, clean.length() - "/chat/completions".length());
        }
        if (clean.equalsIgnoreCase("https://api.deepseek.com")
                || clean.equalsIgnoreCase("https://api.siliconflow.cn")
                || clean.equalsIgnoreCase("https://api.openai.com")
                || clean.equalsIgnoreCase("https://api.moonshot.cn")) {
            clean = clean + "/v1";
        }
        return clean;
    }

    private static String parseDetailError(String body, String fallback) {
        if (body == null || body.trim().isEmpty()) return fallback;
        try {
            JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
            if (obj.has("error") && obj.get("error").isJsonObject()) {
                JsonObject err = obj.getAsJsonObject("error");
                if (err.has("message")) return err.get("message").getAsString();
            }
            if (obj.has("detail")) {
                if (obj.get("detail").isJsonPrimitive()) {
                    return obj.get("detail").getAsString();
                }
                return obj.get("detail").toString();
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    private static String friendlyTrace(String type, String label) {
        if ("rewrite".equals(type)) return "💡 已理解你的出行需求";
        if ("reflection".equals(type)) return "✅ 已复核行程安排是否合理";
        String key = label != null ? label : "";
        if (key.contains("search_spots") || key.contains("景点")) return "🔍 正在筛选合适的景点";
        if (key.contains("guide") || key.contains("攻略")) return "📚 正在查找实用避坑攻略";
        if (key.contains("route") || key.contains("路线")) return "🧭 正在安排顺路游览顺序";
        if (key.contains("booking") || key.contains("预约")) return "🎫 正在准备门票预约信息";
        if (key.contains("favorite") || key.contains("收藏")) return "♥ 正在读取你的收藏";
        return "tool_result".equals(type) ? "✔ 已完成一步规划" : "⏳ 正在规划中";
    }

    public interface Cancelable {
        void cancel();
    }

    public interface AgentStreamCallback {
        void onStatus(String msg);
        void onTrace(String trace);
        void onPlan(ItineraryPlan plan);
        void onToken(String delta);
        void onDone(String modeLabel);
        void onFallback(ChatMessage offlineResult);
    }

    public interface SimpleCallback {
        void onResult(boolean ok, String msg);
    }

    public interface LlmModelsCallback {
        void onSuccess(List<String> models);
        void onFailure(String errorMessage);
    }

    public interface AuthCallback {
        void onSuccess(String token, long expSec, String phone, String username, String nickname, String bio);
        void onFailure(int httpCode, String message, boolean networkUnreachable);
    }

    public interface SpotsCallback {
        void onLoaded(List<Spot> spots, String statusMessage);
    }

    public interface BookingCallback {
        void onBooked(TicketOrder order, String notice);
        void onError(String message);
    }

    public static void fetchLlmModels(String rawBaseUrl, String apiKey, LlmModelsCallback cb) {
        fetchLlmModels(rawBaseUrl, apiKey, false, cb);
    }

    public static void fetchLlmModels(String rawBaseUrl, String apiKey, boolean builtinDemoOnly, LlmModelsCallback cb) {
        boolean restrictToDemo = builtinDemoOnly || BuiltinDemoVault.isBuiltinDemoKeyValue(apiKey);
        if (restrictToDemo && !BuiltinDemoVault.isDefaultBaseUrl(rawBaseUrl)) {
            MAIN.post(() -> cb.onFailure("内置默认 API 仅支持 DeepSeek，查询其他服务商模型请先填写自有 API Key"));
            return;
        }
        String baseUrl = restrictToDemo ? BuiltinDemoVault.DEFAULT_BASE_URL : normalizeLlmBaseUrl(rawBaseUrl);
        if (baseUrl.isEmpty()) {
            MAIN.post(() -> cb.onFailure("请先填写或选择一个 API 地址"));
            return;
        }
        if (apiKey == null || apiKey.trim().isEmpty()) {
            MAIN.post(() -> cb.onFailure("请先填写 API Key 再查询模型列表"));
            return;
        }
        Request req = new Request.Builder()
                .url(baseUrl + "/models")
                .header("Authorization", "Bearer " + apiKey.trim())
                .get()
                .build();
        DIRECT_LLM_CLIENT.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onFailure("无法连接到该地址：" + (e.getMessage() != null ? e.getMessage() : "网络异常")));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    ResponseBody rb = resp.body();
                    String raw = rb != null ? rb.string() : "";
                    if (!resp.isSuccessful()) {
                        String hint = resp.code() == 401 ? "API Key 无效或无权限 (401)"
                                : resp.code() == 404 ? "该服务商暂不支持查询模型列表 (404)，请直接手动输入模型名"
                                : parseDetailError(raw, "查询失败 (HTTP " + resp.code() + ")");
                        MAIN.post(() -> cb.onFailure(hint));
                        return;
                    }
                    JsonElement root = JsonParser.parseString(raw);
                    JsonArray arr = null;
                    if (root.isJsonObject() && root.getAsJsonObject().has("data") && root.getAsJsonObject().get("data").isJsonArray()) {
                        arr = root.getAsJsonObject().getAsJsonArray("data");
                    } else if (root.isJsonArray()) {
                        arr = root.getAsJsonArray();
                    }
                    Set<String> set = new LinkedHashSet<>();
                    if (arr != null) {
                        for (JsonElement el : arr) {
                            String id = null;
                            if (el.isJsonObject() && el.getAsJsonObject().has("id")) {
                                id = el.getAsJsonObject().get("id").getAsString();
                            } else if (el.isJsonPrimitive()) {
                                id = el.getAsString();
                            }
                            if (id != null && !id.trim().isEmpty()) {
                                if (!restrictToDemo || BuiltinDemoVault.isAllowedDemoModel(id)) {
                                    set.add(id.trim());
                                }
                            }
                        }
                    }
                    if (restrictToDemo && set.isEmpty()) {
                        set.add(BuiltinDemoVault.DEFAULT_MODEL);
                    }
                    List<String> list = new ArrayList<>(set);
                    Collections.sort(list);
                    if (list.isEmpty()) {
                        MAIN.post(() -> cb.onFailure("服务商未返回任何可用模型，请手动填写模型名"));
                    } else {
                        MAIN.post(() -> cb.onSuccess(list));
                    }
                } catch (Exception ex) {
                    MAIN.post(() -> cb.onFailure("模型列表解析失败：" + ex.getMessage()));
                }
            }
        });
    }

    public static void testDirectLlm(String rawBaseUrl, String apiKey, String model, SimpleCallback cb) {
        boolean restrictToDemo = BuiltinDemoVault.isBuiltinDemoKeyValue(apiKey);
        if (restrictToDemo && !BuiltinDemoVault.isDefaultBaseUrl(rawBaseUrl)) {
            MAIN.post(() -> cb.onResult(false, "❌ 内置默认 API 仅支持 DeepSeek，测试其他服务商请先填写自有 API Key"));
            return;
        }
        String baseUrl = restrictToDemo ? BuiltinDemoVault.DEFAULT_BASE_URL : normalizeLlmBaseUrl(rawBaseUrl);
        if (baseUrl.isEmpty() || apiKey == null || apiKey.trim().isEmpty()) {
            MAIN.post(() -> cb.onResult(false, "❌ 请先填写 API 地址和 API Key"));
            return;
        }
        String resolvedModel = (model != null && !model.trim().isEmpty()) ? model.trim() : BuiltinDemoVault.DEFAULT_MODEL;
        if (restrictToDemo && !BuiltinDemoVault.isAllowedDemoModel(resolvedModel)) {
            MAIN.post(() -> cb.onResult(false, "❌ 内置默认 API 仅开放 deepseek-flash（不支持 " + resolvedModel + "），如需使用其他模型请填写自有 API Key"));
            return;
        }
        JsonObject msg = new JsonObject();
        msg.addProperty("role", "user");
        msg.addProperty("content", "hi");
        JsonArray messages = new JsonArray();
        messages.add(msg);

        JsonObject body = new JsonObject();
        body.addProperty("model", resolvedModel);
        body.add("messages", messages);
        body.addProperty("max_tokens", 64);
        body.addProperty("temperature", 0);

        long t0 = System.currentTimeMillis();
        Request req = new Request.Builder()
                .url(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey.trim())
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        DIRECT_LLM_CLIENT.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onResult(false, "❌ 连接失败：" + (e.getMessage() != null ? e.getMessage() : "网络异常")));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    long ms = System.currentTimeMillis() - t0;
                    ResponseBody rb = resp.body();
                    String raw = rb != null ? rb.string() : "";
                    if (!resp.isSuccessful()) {
                        String err = parseDetailError(raw, "HTTP " + resp.code());
                        MAIN.post(() -> cb.onResult(false, "❌ 测试未通过：" + err));
                        return;
                    }
                    MAIN.post(() -> cb.onResult(true, String.format(Locale.CHINA, "✅ 连接成功 · %s · 延迟 %d ms", resolvedModel, ms)));
                } catch (Exception ex) {
                    MAIN.post(() -> cb.onResult(false, "❌ 响应异常：" + ex.getMessage()));
                }
            }
        });
    }

    public static void register(Context ctx, String phone, String password, String nickname, String bio, AuthCallback cb) {
        JsonObject body = new JsonObject();
        body.addProperty("phone", phone);
        body.addProperty("password", password);
        body.addProperty("nickname", nickname);
        body.addProperty("bio", bio);

        Request req = new Request.Builder()
                .url(getBaseUrl(ctx) + "/api/auth/register")
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        executeAuthRequest(ctx, req, cb);
    }

    public static void login(Context ctx, String account, String password, AuthCallback cb) {
        JsonObject body = new JsonObject();
        body.addProperty("account", account);
        body.addProperty("password", password);

        Request req = new Request.Builder()
                .url(getBaseUrl(ctx) + "/api/auth/login")
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        executeAuthRequest(ctx, req, cb);
    }

    private static void executeAuthRequest(Context ctx, Request req, AuthCallback cb) {
        getClient(ctx).newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onFailure(0, e.getMessage() != null ? e.getMessage() : "网络未连接", true));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    ResponseBody rb = resp.body();
                    String raw = rb != null ? rb.string() : "";
                    if (!resp.isSuccessful()) {
                        String msg = parseDetailError(raw, "登录失败，请稍后重试");
                        MAIN.post(() -> cb.onFailure(resp.code(), msg, false));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    String token = obj.get("access_token").getAsString();
                    long exp = obj.has("expires_at") ? obj.get("expires_at").getAsLong() : 0L;
                    JsonObject user = obj.getAsJsonObject("user");
                    String phone = user.has("phone") ? user.get("phone").getAsString() : "";
                    String uname = user.has("username") ? user.get("username").getAsString() : "";
                    String nick = user.has("nickname") ? user.get("nickname").getAsString() : "山河漫游者";
                    String bio = user.has("bio") ? user.get("bio").getAsString() : "";
                    MAIN.post(() -> cb.onSuccess(token, exp, phone, uname, nick, bio));
                } catch (Exception ex) {
                    MAIN.post(() -> cb.onFailure(500, "服务异常，请稍后重试", false));
                }
            }
        });
    }

    public static void updateProfile(Context ctx, String nickname, String bio, SimpleCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        if (!repo.getPrefs().getBoolean("use_remote_backend", false)) {
            MAIN.post(() -> cb.onResult(true, "已更新本地名片"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("nickname", nickname);
        body.addProperty("bio", bio);

        Request req = new Request.Builder()
                .url(getBaseUrl(ctx) + "/api/auth/me")
                .put(RequestBody.create(body.toString(), JSON))
                .build();
        getClient(ctx).newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onResult(false, "资料已保存"));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    boolean ok = resp.isSuccessful();
                    MAIN.post(() -> cb.onResult(ok, ok ? "资料已更新" : "资料已保存，稍后自动同步"));
                }
            }
        });
    }

    public static void fetchSpotsWithCache(Context ctx, SpotsCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        boolean online = repo.getPrefs().getBoolean("use_remote_backend", false);
        String url = getBaseUrl(ctx) + "/api/spots";

        if (!online) {
            EXEC.execute(() -> {
                String cached = repo.getNetworkCache("spots_list");
                if (cached != null && !cached.isEmpty()) {
                    try {
                        List<Spot> cachedList = GSON.fromJson(cached, new TypeToken<List<Spot>>() {}.getType());
                        repo.mergeRemoteSpots(cachedList);
                    } catch (Exception ignored) {}
                    MAIN.post(() -> cb.onLoaded(repo.getAllSpots(), "已刷新 " + repo.getAllSpots().size() + " 处精选景点"));
                } else {
                    repo.putNetworkCache("spots_list", GSON.toJson(repo.getAllSpots()), "asset://spots_data.json");
                    MAIN.post(() -> cb.onLoaded(repo.getAllSpots(), "已刷新精选景点列表"));
                }
            });
            return;
        }

        Request req = new Request.Builder().url(url).get().build();
        getClient(ctx).newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                loadFromSqliteCacheFallback(repo, cb);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    ResponseBody rb = resp.body();
                    String raw = rb != null ? rb.string() : "";
                    if (!resp.isSuccessful()) {
                        loadFromSqliteCacheFallback(repo, cb);
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    JsonArray items = obj.getAsJsonArray("items");
                    List<Spot> remoteList = GSON.fromJson(items, new TypeToken<List<Spot>>() {}.getType());
                    repo.putNetworkCache("spots_list", items.toString(), url);
                    repo.mergeRemoteSpots(remoteList);
                    MAIN.post(() -> cb.onLoaded(repo.getAllSpots(), "已更新 " + remoteList.size() + " 处最新景区信息"));
                } catch (Exception ex) {
                    loadFromSqliteCacheFallback(repo, cb);
                }
            }
        });
    }

    private static void loadFromSqliteCacheFallback(RoamRepository repo, SpotsCallback cb) {
        String cached = repo.getNetworkCache("spots_list");
        if (cached != null && !cached.isEmpty()) {
            try {
                List<Spot> list = GSON.fromJson(cached, new TypeToken<List<Spot>>() {}.getType());
                repo.mergeRemoteSpots(list);
                MAIN.post(() -> cb.onLoaded(repo.getAllSpots(), "当前网络较慢，已展示本地景点数据"));
                return;
            } catch (Exception ignored) {}
        }
        MAIN.post(() -> cb.onLoaded(repo.getAllSpots(), "已刷新精选景点列表"));
    }

    public static void createBookingOnlineOrOffline(
            Context ctx,
            Spot spot,
            String visitDate,
            String slot,
            String ticketType,
            int count,
            String name,
            String phone,
            String idCard,
            String email,
            BookingCallback cb
    ) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        String cleanType = ticketType != null && ticketType.contains("学生") ? "学生票" : "成人票";
        boolean online = repo.getPrefs().getBoolean("use_remote_backend", false);

        if (!online) {
            EXEC.execute(() -> {
                TicketOrder local = repo.bookTicketOffline(spot, visitDate, slot, cleanType, count, name, phone, idCard, email);
                MAIN.post(() -> cb.onBooked(local, "预约出票成功！凭证号 " + local.id));
            });
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("spot_id", spot.id);
        body.addProperty("visit_date", visitDate);
        body.addProperty("session_slot", slot);
        body.addProperty("ticket_type", cleanType);
        body.addProperty("count", count);
        body.addProperty("visitor_name", name);
        body.addProperty("phone", phone);
        body.addProperty("id_card", idCard != null ? idCard : "");
        body.addProperty("email", email != null ? email : "");

        Request req = new Request.Builder()
                .url(getBaseUrl(ctx) + "/api/bookings")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        getClient(ctx).newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                TicketOrder local = repo.bookTicketOffline(spot, visitDate, slot, cleanType, count, name, phone, idCard, email);
                MAIN.post(() -> cb.onBooked(local, "预约出票成功！凭证号 " + local.id));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response resp = response) {
                    ResponseBody rb = resp.body();
                    String raw = rb != null ? rb.string() : "";
                    if (!resp.isSuccessful()) {
                        String msg = parseDetailError(raw, "预约失败，请稍后重试");
                        MAIN.post(() -> cb.onError(msg));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    TicketOrder order = new TicketOrder();
                    order.id = obj.get("id").getAsString();
                    order.spotId = obj.get("spot_id").getAsString();
                    order.spotName = obj.get("spot_name").getAsString();
                    order.visitDate = obj.get("visit_date").getAsString();
                    order.sessionSlot = obj.get("session_slot").getAsString();
                    order.ticketType = obj.get("ticket_type").getAsString();
                    order.count = obj.get("count").getAsInt();
                    order.visitorName = obj.get("visitor_name").getAsString();
                    order.phone = obj.get("phone").getAsString();
                    order.idCardMasked = obj.has("id_card_masked") ? obj.get("id_card_masked").getAsString() : "";
                    order.email = obj.has("email") ? obj.get("email").getAsString() : "";
                    order.totalPrice = obj.get("total_price").getAsInt();
                    order.status = obj.get("status").getAsString();
                    order.createdAt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                            .format(new java.util.Date());
                    if (obj.has("remaining_stock")) {
                        spot.daily_stock = obj.get("remaining_stock").getAsInt();
                    }
                    repo.saveTicketOrder(order);
                    repo.markFootprint(spot.id);
                    repo.addExpense("门票", spot.name + " ×" + count, order.totalPrice);
                    MAIN.post(() -> cb.onBooked(order, "预约出票成功！凭证号 " + order.id));
                } catch (Exception ex) {
                    MAIN.post(() -> cb.onError("订单生成异常，请稍后重试"));
                }
            }
        });
    }

    public static void ingestGuideOnlineOrOffline(Context ctx, String title, String category, String content, SimpleCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        repo.ingestCustomGuide(title, category, content);
        if (!repo.getPrefs().getBoolean("use_remote_backend", false)) {
            MAIN.post(() -> cb.onResult(true, "攻略已发布并保存"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("title", title);
        body.addProperty("category", category);
        body.addProperty("content", content);
        Request req = new Request.Builder()
                .url(getBaseUrl(ctx) + "/api/guides/ingest")
                .post(RequestBody.create(body.toString(), JSON))
                .build();
        getClient(ctx).newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onResult(true, "攻略已保存"));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response resp = response) {
                    boolean ok = resp.isSuccessful();
                    MAIN.post(() -> cb.onResult(true, ok ? "攻略已发布并同步" : "攻略已保存"));
                }
            }
        });
    }

    public static Cancelable sendAgentChat(Context ctx, String query, String sessionId, AgentStreamCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        SharedPreferences prefs = repo.getPrefs();
        boolean remoteBackend = prefs.getBoolean("use_remote_backend", false);
        boolean usingBuiltin = AuthManager.isUsingBuiltinDemoKey(ctx);
        String apiKey = AuthManager.getEffectiveApiKey(ctx);
        String llmUrl = normalizeLlmBaseUrl(AuthManager.getEffectiveLlmBaseUrl(ctx));
        String llmModel = AuthManager.getEffectiveLlmModel(ctx);

        // Mode 1: Direct OpenAI-compatible streaming from Android when API URL + API Key are configured
        if (!remoteBackend && !llmUrl.isEmpty() && !apiKey.isEmpty()) {
            if (usingBuiltin) {
                llmUrl = BuiltinDemoVault.DEFAULT_BASE_URL;
                llmModel = BuiltinDemoVault.DEFAULT_MODEL;
            }
            return streamDirectLlmChat(repo, query, llmUrl, apiKey, llmModel.isEmpty() ? BuiltinDemoVault.DEFAULT_MODEL : llmModel, cb);
        }

        // Mode 2: Optional developer-configured FastAPI backend SSE
        if (remoteBackend) {
            String customKey = AuthManager.getDecryptedApiKey(ctx);
            String customUrl = customKey.isEmpty() ? "" : normalizeLlmBaseUrl(prefs.getString("llm_base_url", ""));
            String customModel = customKey.isEmpty() ? "" : prefs.getString("llm_model", "").trim();
            return streamRemoteBackendChat(ctx, repo, query, sessionId, customKey, customUrl, customModel, cb);
        }

        // Mode 3: Zero-config offline itinerary planner
        AtomicBoolean cancelled = new AtomicBoolean(false);
        EXEC.execute(() -> {
            if (cancelled.get()) return;
            MAIN.post(() -> {
                if (!cancelled.get()) cb.onStatus("正在为你规划顺路行程...");
            });
            try { Thread.sleep(220); } catch (InterruptedException ignored) {}
            if (cancelled.get()) return;
            ChatMessage res = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
            MAIN.post(() -> {
                if (!cancelled.get()) cb.onFallback(res);
            });
        });
        return () -> cancelled.set(true);
    }

    private static boolean isRoutePlanningQuery(String q) {
        if (q == null) return false;
        return q.contains("天") || q.contains("日") || q.contains("规划") || q.contains("路线")
                || q.contains("行程") || q.contains("预算") || q.contains("推荐") || q.contains("去哪")
                || q.contains("怎么玩") || q.contains("游玩");
    }

    private static Cancelable streamDirectLlmChat(
            RoamRepository repo,
            String query,
            String llmUrl,
            String apiKey,
            String model,
            AgentStreamCallback cb
    ) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicReference<Call> callRef = new AtomicReference<>();

        EXEC.execute(() -> {
            if (cancelled.get()) return;
            MAIN.post(() -> {
                if (!cancelled.get()) cb.onStatus("正在匹配全国地标并连接大模型...");
            });
            ChatMessage offlineDraft = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
            List<Spot> matchedSpots = LocalAiPlanner.findTopRelevantSpots(query, repo.getAllSpots(), 8);
            List<GuideChunk> ragGuides = HybridRagEngine.search(repo.getAllGuides(), query, "hybrid", 3);
            boolean emitPlan = isRoutePlanningQuery(query) && offlineDraft.plan != null && offlineDraft.plan.days != null && !offlineDraft.plan.days.isEmpty();

            StringBuilder ctxInfo = new StringBuilder();
            ctxInfo.append("你是「山河行」旅行 App 的专业旅行助手，语气亲切实用，使用清晰的 Markdown 排版（避免使用程序员术语）。\n");
            if (!matchedSpots.isEmpty()) {
                ctxInfo.append("本地景点知识库匹配结果（全库 ").append(repo.getAllSpots().size()).append(" 处，供优先准确引用）：\n");
                for (Spot sp : matchedSpots) {
                    ctxInfo.append("- ").append(sp.name).append("（").append(sp.city)
                            .append(" · ").append(sp.category)
                            .append(" · ").append(sp.price == 0 ? "免费" : "门票¥" + sp.price)
                            .append("）：").append(sp.description).append("\n");
                }
            }
            if (!ragGuides.isEmpty()) {
                ctxInfo.append("本地避坑与实用攻略参考（请结合给出实用建议）：\n");
                for (int i = 0; i < ragGuides.size(); i++) {
                    GuideChunk g = ragGuides.get(i);
                    ctxInfo.append("- [").append(i + 1).append("] ").append(g.guide_title)
                            .append(" · ").append(g.section_title).append("：").append(g.content).append("\n");
                }
            }
            if (emitPlan) {
                ctxInfo.append("系统已为该用户筛选并排好了一条顺路候选方案（可引导用户点击下方按钮进入 3D 沙盘或预订门票），供你参考完善建议：\n");
                for (ItineraryPlan.DayPlan dp : offlineDraft.plan.days) {
                    ctxInfo.append("- ").append(dp.day).append("：");
                    for (int i = 0; i < dp.stops.size(); i++) {
                        ItineraryPlan.PlanStop st = dp.stops.get(i);
                        if (i > 0) ctxInfo.append(" -> ");
                        ctxInfo.append(st.name).append("(").append(st.city).append(", 门票¥").append(st.price).append(")");
                    }
                    ctxInfo.append("\n");
                }
            }

            JsonObject sysMsg = new JsonObject();
            sysMsg.addProperty("role", "system");
            sysMsg.addProperty("content", ctxInfo.toString());

            JsonArray messages = new JsonArray();
            messages.add(sysMsg);

            // Inject recent multi-turn conversation memory (up to last 6 turns)
            List<ChatMessage> history = repo.loadLatestAiChatMessages();
            if (history != null && !history.isEmpty()) {
                List<ChatMessage> recent = new ArrayList<>();
                for (ChatMessage cm : history) {
                    if (cm == null || cm.text == null || cm.text.trim().isEmpty()) continue;
                    if (!cm.isUser && ("随时待命".equals(cm.modeTag)
                            || "正在为你挑选景点并规划路线...".equals(cm.text.trim())
                            || "（已手动停止生成）".equals(cm.text.trim()))) {
                        continue;
                    }
                    recent.add(cm);
                }
                if (!recent.isEmpty() && recent.get(recent.size() - 1).isUser && query.equals(recent.get(recent.size() - 1).text)) {
                    recent.remove(recent.size() - 1);
                }
                int startIdx = Math.max(0, recent.size() - 6);
                for (int i = startIdx; i < recent.size(); i++) {
                    ChatMessage cm = recent.get(i);
                    JsonObject hm = new JsonObject();
                    hm.addProperty("role", cm.isUser ? "user" : "assistant");
                    String txt = cm.text.trim();
                    if (txt.length() > 600) txt = txt.substring(0, 600) + "...";
                    hm.addProperty("content", txt);
                    messages.add(hm);
                }
            }

            JsonObject usrMsg = new JsonObject();
            usrMsg.addProperty("role", "user");
            usrMsg.addProperty("content", query);
            messages.add(usrMsg);

            JsonObject body = new JsonObject();
            body.addProperty("model", model);
            body.add("messages", messages);
            body.addProperty("stream", true);
            body.addProperty("temperature", 0.7);

            Request req = new Request.Builder()
                    .url(llmUrl + "/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Accept", "text/event-stream")
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();

            Call call = DIRECT_LLM_CLIENT.newCall(req);
            callRef.set(call);
            if (cancelled.get()) {
                call.cancel();
                return;
            }

            try (Response resp = call.execute()) {
                if (cancelled.get()) return;
                if (!resp.isSuccessful()) {
                    ResponseBody eb = resp.body();
                    String errRaw = eb != null ? eb.string() : "";
                    String reason = parseDetailError(errRaw, "HTTP " + resp.code());
                    offlineDraft.modeTag = "模型直连失败 (" + reason + ") · 已切换离线规划";
                    MAIN.post(() -> {
                        if (!cancelled.get()) cb.onFallback(offlineDraft);
                    });
                    return;
                }
                if (emitPlan && !cancelled.get()) {
                    MAIN.post(() -> {
                        if (!cancelled.get()) cb.onPlan(offlineDraft.plan);
                    });
                }
                ResponseBody rb = resp.body();
                if (rb != null) {
                    MediaType mt = rb.contentType();
                    String contentType = mt != null ? mt.toString().toLowerCase(Locale.ROOT) : "";
                    boolean emittedAny = false;
                    if (contentType.contains("application/json") && !contentType.contains("event-stream")) {
                        String rawJson = rb.string();
                        try {
                            JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
                            JsonArray choices = root.getAsJsonArray("choices");
                            if (choices != null && choices.size() > 0) {
                                JsonObject c0 = choices.get(0).getAsJsonObject();
                                JsonObject msgObj = c0.has("message") && c0.get("message").isJsonObject()
                                        ? c0.getAsJsonObject("message") : null;
                                if (msgObj != null && msgObj.has("content") && !msgObj.get("content").isJsonNull()) {
                                    String full = msgObj.get("content").getAsString();
                                    if (!full.isEmpty() && !cancelled.get()) {
                                        emittedAny = true;
                                        MAIN.post(() -> {
                                            if (!cancelled.get()) cb.onToken(full);
                                        });
                                    }
                                }
                            }
                        } catch (Exception ignored) {}
                    } else {
                        BufferedSource src = rb.source();
                        boolean announcedThinking = false;
                        boolean announcedWriting = false;
                        while (!cancelled.get() && !src.exhausted()) {
                            String line = src.readUtf8Line();
                            if (line == null) break;
                            line = line.trim();
                            if (!line.startsWith("data:")) continue;
                            String data = line.substring(5).trim();
                            if (data.isEmpty() || "[DONE]".equals(data)) break;
                            try {
                                JsonObject chunk = JsonParser.parseString(data).getAsJsonObject();
                                JsonArray choices = chunk.getAsJsonArray("choices");
                                if (choices != null && choices.size() > 0) {
                                    JsonObject c0 = choices.get(0).getAsJsonObject();
                                    JsonObject delta = c0.has("delta") && c0.get("delta").isJsonObject()
                                            ? c0.getAsJsonObject("delta")
                                            : (c0.has("message") && c0.get("message").isJsonObject() ? c0.getAsJsonObject("message") : null);
                                    if (delta != null) {
                                        if (!announcedThinking && delta.has("reasoning_content") && !delta.get("reasoning_content").isJsonNull()) {
                                            String rPiece = delta.get("reasoning_content").getAsString();
                                            if (!rPiece.isEmpty()) {
                                                announcedThinking = true;
                                                MAIN.post(() -> {
                                                    if (!cancelled.get()) cb.onStatus("🧠 " + model + " 深度思考中...");
                                                });
                                            }
                                        }
                                        String piece = "";
                                        if (delta.has("content") && !delta.get("content").isJsonNull()) {
                                            piece = delta.get("content").getAsString();
                                        } else if (delta.has("text") && !delta.get("text").isJsonNull()) {
                                            piece = delta.get("text").getAsString();
                                        }
                                        if (!piece.isEmpty() && !cancelled.get()) {
                                            if (!announcedWriting) {
                                                announcedWriting = true;
                                                MAIN.post(() -> {
                                                    if (!cancelled.get()) cb.onStatus("✍️ " + model + " 正在生成方案...");
                                                });
                                            }
                                            emittedAny = true;
                                            final String out = piece;
                                            MAIN.post(() -> {
                                                if (!cancelled.get()) cb.onToken(out);
                                            });
                                        }
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    if (cancelled.get()) return;
                    if (!emittedAny) {
                        offlineDraft.modeTag = model + " 未返回内容 · 已展示离线参考";
                        MAIN.post(() -> {
                            if (!cancelled.get()) cb.onFallback(offlineDraft);
                        });
                        return;
                    }
                }
                if (!cancelled.get()) {
                    MAIN.post(() -> {
                        if (!cancelled.get()) cb.onDone("直连大模型 · " + model);
                    });
                }
            } catch (Exception e) {
                if (cancelled.get()) return;
                offlineDraft.modeTag = "网络暂不可达 · 已切换离线规划";
                MAIN.post(() -> {
                    if (!cancelled.get()) cb.onFallback(offlineDraft);
                });
            }
        });

        return () -> {
            cancelled.set(true);
            Call c = callRef.get();
            if (c != null) c.cancel();
        };
    }

    private static Cancelable streamRemoteBackendChat(
            Context ctx,
            RoamRepository repo,
            String query,
            String sessionId,
            String apiKey,
            String llmUrl,
            String llmModel,
            AgentStreamCallback cb
    ) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicReference<EventSource> esRef = new AtomicReference<>();
        String baseUrl = getBaseUrl(ctx);
        JsonObject body = new JsonObject();
        body.addProperty("query", query);
        if (sessionId != null) body.addProperty("session_id", sessionId);
        if (!apiKey.isEmpty()) body.addProperty("llm_api_key", apiKey);
        if (!llmUrl.isEmpty()) body.addProperty("llm_base_url", llmUrl);
        if (!llmModel.isEmpty()) body.addProperty("llm_model", llmModel);

        Request req = new Request.Builder()
                .url(baseUrl + "/api/agent/chat")
                .post(RequestBody.create(body.toString(), JSON))
                .header("Accept", "text/event-stream")
                .build();

        EventSource es = EventSources.createFactory(getClient(ctx)).newEventSource(req, new EventSourceListener() {
            @Override
            public void onEvent(@NonNull EventSource es, String id, String type, @NonNull String data) {
                if (cancelled.get() || data.isEmpty()) return;
                try {
                    JsonObject obj = JsonParser.parseString(data).getAsJsonObject();
                    if ("status".equals(type)) {
                        String msg = obj.has("message") ? obj.get("message").getAsString() : "处理中...";
                        MAIN.post(() -> { if (!cancelled.get()) cb.onStatus(msg); });
                    } else if ("tool_call".equals(type) || "tool_result".equals(type) || "rewrite".equals(type) || "reflection".equals(type)) {
                        String tool = obj.has("tool") ? obj.get("tool").getAsString() : type;
                        String label = obj.has("label") ? obj.get("label").getAsString() : tool;
                        MAIN.post(() -> { if (!cancelled.get()) cb.onTrace(friendlyTrace(type, label)); });
                    } else if ("plan".equals(type)) {
                        ItineraryPlan plan = GSON.fromJson(obj, ItineraryPlan.class);
                        MAIN.post(() -> { if (!cancelled.get()) cb.onPlan(plan); });
                    } else if ("token".equals(type)) {
                        String delta = obj.has("text") ? obj.get("text").getAsString()
                                : (obj.has("delta") ? obj.get("delta").getAsString() : "");
                        if (!delta.isEmpty()) {
                            MAIN.post(() -> { if (!cancelled.get()) cb.onToken(delta); });
                        }
                    } else if ("done".equals(type)) {
                        String mode = obj.has("mode") ? obj.get("mode").getAsString() : "云端智能规划";
                        MAIN.post(() -> { if (!cancelled.get()) cb.onDone(mode); });
                    }
                } catch (Exception ignored) {}
            }

            @Override
            public void onFailure(@NonNull EventSource es, Throwable t, Response response) {
                if (cancelled.get()) return;
                ChatMessage fallback = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
                fallback.modeTag = "离线智能规划";
                MAIN.post(() -> { if (!cancelled.get()) cb.onFallback(fallback); });
            }
        });
        esRef.set(es);
        return () -> {
            cancelled.set(true);
            EventSource source = esRef.get();
            if (source != null) source.cancel();
        };
    }

    public static void testBackendHealth(Context ctx, String baseUrl, SimpleCallback cb) {
        String clean = baseUrl.trim().replaceAll("/+$", "");
        EXEC.execute(() -> {
            Request req = new Request.Builder().url(clean + "/api/health").get().build();
            try (Response resp = getClient(ctx).newCall(req).execute()) {
                boolean ok = resp.isSuccessful();
                MAIN.post(() -> cb.onResult(ok, ok ? "✅ 自建后端服务连接正常" : "❌ 后端返回 HTTP " + resp.code()));
            } catch (IOException e) {
                MAIN.post(() -> cb.onResult(false, "❌ 暂无法连接自建后端，请检查地址与网络"));
            }
        });
    }
}
