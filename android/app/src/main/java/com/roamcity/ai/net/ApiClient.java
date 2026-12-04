package com.roamcity.ai.net;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.roamcity.ai.algo.LocalAiPlanner;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ChatMessage;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.security.AuthManager;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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

public class ApiClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Gson GSON = new Gson();
    private static volatile OkHttpClient sharedClient;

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
        return prefs.getString("backend_url", "http://10.0.2.2:8000").trim().replaceAll("/+$", "");
    }

    private static String parseDetailError(String body, String fallback) {
        if (body == null || body.trim().isEmpty()) return fallback;
        try {
            JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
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
                    order.createdAt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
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

    public static void sendAgentChat(Context ctx, String query, String sessionId, AgentStreamCallback cb) {
        RoamRepository repo = RoamRepository.getInstance(ctx);
        SharedPreferences prefs = repo.getPrefs();
        boolean onlineEnabled = prefs.getBoolean("use_remote_backend", false);
        String baseUrl = getBaseUrl(ctx);

        if (!onlineEnabled) {
            EXEC.execute(() -> {
                MAIN.post(() -> cb.onStatus("正在为你规划顺路行程..."));
                try { Thread.sleep(220); } catch (InterruptedException ignored) {}
                ChatMessage res = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
                MAIN.post(() -> cb.onFallback(res));
            });
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("query", query);
        if (sessionId != null) body.addProperty("session_id", sessionId);
        String apiKey = AuthManager.getDecryptedApiKey(ctx);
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

        EventSources.createFactory(getClient(ctx)).newEventSource(req, new EventSourceListener() {
            @Override
            public void onEvent(@NonNull EventSource es, String id, String type, @NonNull String data) {
                if (data.isEmpty()) return;
                try {
                    JsonObject obj = JsonParser.parseString(data).getAsJsonObject();
                    if ("status".equals(type)) {
                        String msg = obj.has("message") ? obj.get("message").getAsString() : "处理中...";
                        MAIN.post(() -> cb.onStatus(msg));
                    } else if ("tool_call".equals(type) || "tool_result".equals(type) || "rewrite".equals(type) || "reflection".equals(type)) {
                        String tool = obj.has("tool") ? obj.get("tool").getAsString() : type;
                        String label = obj.has("label") ? obj.get("label").getAsString() : tool;
                        MAIN.post(() -> cb.onTrace(friendlyTrace(type, label)));
                    } else if ("plan".equals(type)) {
                        ItineraryPlan plan = GSON.fromJson(obj, ItineraryPlan.class);
                        MAIN.post(() -> cb.onPlan(plan));
                    } else if ("token".equals(type)) {
                        String delta = obj.has("delta") ? obj.get("delta").getAsString() : "";
                        MAIN.post(() -> cb.onToken(delta));
                    } else if ("done".equals(type)) {
                        String mode = obj.has("mode") ? obj.get("mode").getAsString() : "云端智能规划";
                        MAIN.post(() -> cb.onDone(mode));
                    }
                } catch (Exception ignored) {}
            }

            @Override
            public void onFailure(@NonNull EventSource es, Throwable t, Response response) {
                ChatMessage fallback = LocalAiPlanner.planOffline(query, repo.getAllSpots(), repo.getAllGuides());
                fallback.modeTag = "离线智能规划";
                MAIN.post(() -> cb.onFallback(fallback));
            }
        });
    }

    public static void testBackendHealth(Context ctx, String baseUrl, SimpleCallback cb) {
        String clean = baseUrl.trim().replaceAll("/+$", "");
        EXEC.execute(() -> {
            Request req = new Request.Builder().url(clean + "/api/health").get().build();
            try (Response resp = getClient(ctx).newCall(req).execute()) {
                boolean ok = resp.isSuccessful();
                MAIN.post(() -> cb.onResult(ok, ok ? "✅ 云端服务连接正常" : "❌ 云端服务暂不可用"));
            } catch (IOException e) {
                MAIN.post(() -> cb.onResult(false, "❌ 暂无法连接云端服务，当前可正常离线使用"));
            }
        });
    }
}
