package com.roamcity.ai.security;

import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM encrypted showcase credential vault so out-of-the-box demos connect to DeepSeek
 * without committing any plaintext API key into source control.
 * Clear ENCRYPTED_DEMO_KEY_B64 to "" after course presentation to disable built-in access.
 */
public final class BuiltinDemoVault {
    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com/v1";
    public static final String DEFAULT_MODEL = "deepseek-flash";

    // Clear this constant to "" when retiring the showcase key.
    private static final String ENCRYPTED_DEMO_KEY_B64 =
            "QDqdkpXr7UxPuuTQZb/tYPRoFXnPNS/JwmzzXicC0IhPJs8//lM97kntBD18XpmvkazgU5qcpe0EBaQ75sr0";

    private static final String[] SALT_PARTS = {
            "shx-vault:", "com.roamcity.ai", ":shanhe-2026-demo", ":v3"
    };

    private static volatile String cachedPlainKey;

    private BuiltinDemoVault() {}

    public static boolean hasBuiltinDemoKey() {
        return !ENCRYPTED_DEMO_KEY_B64.isEmpty();
    }

    public static boolean isAllowedDemoModel(String model) {
        return model != null && DEFAULT_MODEL.equalsIgnoreCase(model.trim());
    }

    public static boolean isDefaultBaseUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            return true;
        }
        String clean = rawUrl.trim().replaceAll("/+$", "");
        if (clean.endsWith("/chat/completions")) {
            clean = clean.substring(0, clean.length() - "/chat/completions".length()).replaceAll("/+$", "");
        }
        return DEFAULT_BASE_URL.equalsIgnoreCase(clean)
                || "https://api.deepseek.com".equalsIgnoreCase(clean);
    }

    public static boolean isBuiltinDemoKeyValue(String candidateKey) {
        if (!hasBuiltinDemoKey() || candidateKey == null) {
            return false;
        }
        String trimmed = candidateKey.trim();
        return !trimmed.isEmpty() && trimmed.equals(resolveDemoKey());
    }

    public static String resolveDemoKey() {
        if (!hasBuiltinDemoKey()) return "";
        if (cachedPlainKey != null) return cachedPlainKey;
        synchronized (BuiltinDemoVault.class) {
            if (cachedPlainKey != null) return cachedPlainKey;
            try {
                byte[] combined = Base64.decode(ENCRYPTED_DEMO_KEY_B64, Base64.DEFAULT);
                if (combined.length <= 12) return "";
                byte[] iv = new byte[12];
                byte[] ct = new byte[combined.length - 12];
                System.arraycopy(combined, 0, iv, 0, 12);
                System.arraycopy(combined, 12, ct, 0, ct.length);

                StringBuilder seed = new StringBuilder();
                for (String part : SALT_PARTS) seed.append(part);
                byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                        .digest(seed.toString().getBytes(StandardCharsets.UTF_8));
                SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");

                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(128, iv));
                String decoded = new String(cipher.doFinal(ct), StandardCharsets.UTF_8).trim();
                cachedPlainKey = decoded;
                return decoded;
            } catch (Exception ignored) {
                return "";
            }
        }
    }
}
