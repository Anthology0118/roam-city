package com.roamcity.ai.net;

import android.content.Context;

import androidx.annotation.NonNull;

import com.roamcity.ai.security.AuthManager;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * OkHttp interceptor that attaches the encrypted JWT Bearer token to outgoing requests
 * and handles HTTP 401 unauthorized responses globally.
 */
public class AuthInterceptor implements Interceptor {
    private final Context appContext;

    public AuthInterceptor(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        String path = original.url().encodedPath();
        boolean isAuthPublic = path.endsWith("/api/auth/login")
                || path.endsWith("/api/auth/register")
                || path.endsWith("/api/health");

        Request.Builder builder = original.newBuilder()
                .header("X-Client-Platform", "Android-RoamCity");

        if (!isAuthPublic && original.header("Authorization") == null) {
            String token = AuthManager.getToken(appContext);
            if (!token.isEmpty()) {
                builder.header("Authorization", "Bearer " + token);
            }
        }

        Response response = chain.proceed(builder.build());
        if (response.code() == 401 && !isAuthPublic) {
            AuthManager.handleUnauthorized401(appContext, "令牌过期或无访问权限 (401)");
        }
        return response;
    }
}
