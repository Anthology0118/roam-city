package com.roamcity.ai.security;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.roamcity.ai.ui.start.LoginActivity;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages encrypted JWT session persistence, encrypted API key storage,
 * and automatic HTTP 401 session invalidation / redirect to LoginActivity.
 */
public final class AuthManager {
    private static final String PREFS_NAME = "roam_city_prefs";
    private static final String KEY_ENC_JWT = "enc_jwt_token";
    private static final String KEY_JWT_EXP = "jwt_exp_sec";
    private static final String KEY_AUTH_MODE = "auth_mode";
    private static final String KEY_LOGGED_IN = "logged_in";
    private static final String KEY_ENC_LLM_KEY = "enc_llm_api_key";
    private static final String KEY_LEGACY_LLM_KEY = "llm_api_key";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean REDIRECTING_401 = new AtomicBoolean(false);

    private AuthManager() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void saveSession(Context ctx, String jwt, long expSec,
                                   String phone, String nickname, String bio, String mode) {
        REDIRECTING_401.set(false);
        long resolvedExp = expSec > 0 ? expSec : CryptoVault.extractExpSeconds(jwt);
        String encToken = CryptoVault.encrypt(ctx.getApplicationContext(), jwt);
        prefs(ctx).edit()
                .putString(KEY_ENC_JWT, encToken)
                .putLong(KEY_JWT_EXP, resolvedExp)
                .putString(KEY_AUTH_MODE, mode != null ? mode : "local")
                .putString("user_phone", phone != null ? phone : "")
                .putString("user_name", nickname != null && !nickname.isEmpty() ? nickname : "山河漫游者")
                .putString("user_bio", bio != null && !bio.isEmpty() ? bio : "探索山河湖海 · 记录每一程风景")
                .putBoolean(KEY_LOGGED_IN, true)
                .apply();
    }

    public static String getToken(Context ctx) {
        String enc = prefs(ctx).getString(KEY_ENC_JWT, "");
        if (enc == null || enc.isEmpty()) return "";
        return CryptoVault.decrypt(ctx.getApplicationContext(), enc);
    }

    public static boolean isLoggedIn(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean(KEY_LOGGED_IN, false)) return false;
        String token = getToken(ctx);
        if (token.isEmpty()) return false;
        long exp = p.getLong(KEY_JWT_EXP, 0L);
        long nowSec = System.currentTimeMillis() / 1000L;
        if (exp <= nowSec) {
            logout(ctx);
            return false;
        }
        return CryptoVault.isJwtStructurallyValidAndUnexpired(token);
    }

    public static void logout(Context ctx) {
        prefs(ctx).edit()
                .remove(KEY_ENC_JWT)
                .remove(KEY_JWT_EXP)
                .remove(KEY_AUTH_MODE)
                .putBoolean(KEY_LOGGED_IN, false)
                .apply();
    }

    public static void handleUnauthorized401(Context ctx, String detail) {
        Context app = ctx.getApplicationContext();
        logout(app);
        if (!REDIRECTING_401.compareAndSet(false, true)) {
            return;
        }
        MAIN.post(() -> {
            String msg = (detail != null && !detail.isEmpty())
                    ? detail + "，请重新登录"
                    : "登录凭证已过期或无效，请重新登录";
            Toast.makeText(app, msg, Toast.LENGTH_LONG).show();
            Intent i = new Intent(app, LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            app.startActivity(i);
        });
    }

    public static void saveEncryptedApiKey(Context ctx, String rawApiKey) {
        String clean = rawApiKey != null ? rawApiKey.trim() : "";
        SharedPreferences.Editor ed = prefs(ctx).edit().remove(KEY_LEGACY_LLM_KEY);
        if (clean.isEmpty()) {
            ed.remove(KEY_ENC_LLM_KEY);
        } else {
            ed.putString(KEY_ENC_LLM_KEY, CryptoVault.encrypt(ctx.getApplicationContext(), clean));
        }
        ed.apply();
    }

    public static String getDecryptedApiKey(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String enc = p.getString(KEY_ENC_LLM_KEY, "");
        if (enc != null && !enc.isEmpty()) {
            return CryptoVault.decrypt(ctx.getApplicationContext(), enc);
        }
        // Migrate any legacy plaintext key transparently into AES-GCM encrypted storage.
        String legacy = p.getString(KEY_LEGACY_LLM_KEY, "");
        if (legacy != null && !legacy.trim().isEmpty()) {
            saveEncryptedApiKey(ctx, legacy.trim());
            return legacy.trim();
        }
        return "";
    }

    public static String getEffectiveApiKey(Context ctx) {
        String custom = getDecryptedApiKey(ctx);
        if (!custom.isEmpty()) return custom;
        return BuiltinDemoVault.resolveDemoKey();
    }

    public static boolean isUsingBuiltinDemoKey(Context ctx) {
        return getDecryptedApiKey(ctx).isEmpty() && !BuiltinDemoVault.resolveDemoKey().isEmpty();
    }

    public static String getEffectiveLlmBaseUrl(Context ctx) {
        if (isUsingBuiltinDemoKey(ctx)) {
            return BuiltinDemoVault.DEFAULT_BASE_URL;
        }
        String saved = prefs(ctx).getString("llm_base_url", "").trim();
        if (!saved.isEmpty()) return saved;
        return BuiltinDemoVault.hasBuiltinDemoKey() ? BuiltinDemoVault.DEFAULT_BASE_URL : "";
    }

    public static String getEffectiveLlmModel(Context ctx) {
        if (isUsingBuiltinDemoKey(ctx)) {
            return BuiltinDemoVault.DEFAULT_MODEL;
        }
        String saved = prefs(ctx).getString("llm_model", "").trim();
        if (!saved.isEmpty()) return saved;
        return BuiltinDemoVault.DEFAULT_MODEL;
    }

    public static void resetToDefaultLlm(Context ctx) {
        prefs(ctx).edit()
                .remove("llm_base_url")
                .remove("llm_model")
                .remove(KEY_ENC_LLM_KEY)
                .remove(KEY_LEGACY_LLM_KEY)
                .putBoolean("use_remote_backend", false)
                .apply();
    }
}
