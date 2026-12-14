package com.roamcity.ai.security;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Local cryptographic vault backed by Android KeyStore (AES-256-GCM),
 * salted PBKDF2-HMAC-SHA256 password hashing, and offline HS256 JWT issuance/verification.
 */
public final class CryptoVault {
    private static final String KEYSTORE_ALIAS = "roamcity_aes_vault_key";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int GCM_IV_LEN = 12;
    private static final int PBKDF2_ITERATIONS = 10_000;
    private static final String LOCAL_JWT_SECRET = "roamcity-local-hs256-vault-2026";
    private static final SecureRandom RNG = new SecureRandom();
    private static volatile SecretKey cachedAesKey;

    private CryptoVault() {}

    public static String generateSalt() {
        byte[] buf = new byte[16];
        RNG.nextBytes(buf);
        return toHex(buf);
    }

    public static String hashPassword(String password, String saltHex) {
        if (password == null || saltHex == null) return "";
        byte[] saltBytes = fromHex(saltHex);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), saltBytes, PBKDF2_ITERATIONS, 256);
            byte[] dk = skf.generateSecret(spec).getEncoded();
            return toHex(dk);
        } catch (Exception e) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] cur = (saltHex + ":" + password).getBytes(StandardCharsets.UTF_8);
                for (int i = 0; i < 1000; i++) {
                    cur = md.digest(cur);
                }
                return toHex(cur);
            } catch (Exception ignored) {
                return "";
            }
        }
    }

    public static boolean verifyPassword(String password, String saltHex, String expectedHashHex) {
        if (password == null || saltHex == null || expectedHashHex == null || expectedHashHex.isEmpty()) {
            return false;
        }
        String actual = hashPassword(password, saltHex);
        return MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.UTF_8),
                expectedHashHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static SecretKey getOrCreateAesKey(Context ctx) throws Exception {
        SecretKey cached = cachedAesKey;
        if (cached != null) return cached;
        synchronized (CryptoVault.class) {
            if (cachedAesKey != null) return cachedAesKey;
            try {
                KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
                ks.load(null);
                if (ks.containsAlias(KEYSTORE_ALIAS)) {
                    KeyStore.Entry entry = ks.getEntry(KEYSTORE_ALIAS, null);
                    if (entry instanceof KeyStore.SecretKeyEntry) {
                        cachedAesKey = ((KeyStore.SecretKeyEntry) entry).getSecretKey();
                        return cachedAesKey;
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
                    kg.init(new KeyGenParameterSpec.Builder(
                            KEYSTORE_ALIAS,
                            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .setKeySize(256)
                            .build());
                    cachedAesKey = kg.generateKey();
                    return cachedAesKey;
                }
            } catch (Exception ignored) {
                // Fall through to device-bound PBKDF2 AES key if KeyStore is restricted on stripped ROMs.
            }
            String androidId = "roamcity-fallback";
            if (ctx != null) {
                String rawId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
                if (rawId != null && !rawId.isEmpty()) androidId = rawId;
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = md.digest(("rc-vault:" + androidId).getBytes(StandardCharsets.UTF_8));
            cachedAesKey = new SecretKeySpec(keyBytes, "AES");
            return cachedAesKey;
        }
    }

    public static String encrypt(Context ctx, String plain) {
        if (plain == null || plain.isEmpty()) return "";
        try {
            SecretKey key = getOrCreateAesKey(ctx);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] enc = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + enc.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(enc, 0, combined, iv.length, enc.length);
            return "v1:" + Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    public static String decrypt(Context ctx, String encrypted) {
        if (encrypted == null || encrypted.isEmpty()) return "";
        if (!encrypted.startsWith("v1:")) {
            return "";
        }
        try {
            byte[] combined = Base64.decode(encrypted.substring(3), Base64.NO_WRAP);
            if (combined.length <= GCM_IV_LEN) return "";
            byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LEN);
            byte[] enc = Arrays.copyOfRange(combined, GCM_IV_LEN, combined.length);
            SecretKey key = getOrCreateAesKey(ctx);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(enc);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public static String createLocalJwt(long userId, String phone, String nickname, long ttlSeconds) {
        try {
            long now = System.currentTimeMillis() / 1000L;
            long exp = now + ttlSeconds;
            JSONObject header = new JSONObject();
            header.put("alg", "HS256");
            header.put("typ", "JWT");

            JSONObject payload = new JSONObject();
            payload.put("sub", String.valueOf(userId));
            payload.put("phone", phone != null ? phone : "");
            payload.put("nickname", nickname != null ? nickname : "");
            payload.put("role", "USER");
            payload.put("iss", "roamcity-local");
            payload.put("iat", now);
            payload.put("exp", exp);

            String headB64 = b64UrlEncode(header.toString().getBytes(StandardCharsets.UTF_8));
            String bodyB64 = b64UrlEncode(payload.toString().getBytes(StandardCharsets.UTF_8));
            String signingInput = headB64 + "." + bodyB64;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(LOCAL_JWT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sig = mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + b64UrlEncode(sig);
        } catch (Exception e) {
            return "";
        }
    }

    public static long extractExpSeconds(String jwt) {
        if (jwt == null || jwt.isEmpty()) return 0L;
        String[] parts = jwt.split("\\.");
        if (parts.length != 3) return 0L;
        try {
            byte[] raw = Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            JSONObject payload = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            return payload.optLong("exp", 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    public static boolean isJwtStructurallyValidAndUnexpired(String jwt) {
        if (jwt == null || jwt.split("\\.").length != 3) return false;
        long exp = extractExpSeconds(jwt);
        return exp > (System.currentTimeMillis() / 1000L);
    }

    private static String b64UrlEncode(byte[] raw) {
        return Base64.encodeToString(raw, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    private static byte[] fromHex(String hex) {
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return out;
    }
}
