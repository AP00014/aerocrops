package com.example.aerocrops.network;

import android.text.TextUtils;

import androidx.annotation.NonNull;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Automatically injects "Authorization: Bearer <idToken>" into outgoing Express API requests.
 */
public class AuthInterceptor implements Interceptor {

    private final SessionManager sessionManager;

    public AuthInterceptor(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        String path = original.url().encodedPath();

        // Skip auth header for public auth endpoints
        if (path.endsWith("/auth/login")
                || path.endsWith("/auth/register")
                || path.endsWith("/auth/refresh")) {
            return chain.proceed(original);
        }

        String idToken = sessionManager.getIdToken();
        if (TextUtils.isEmpty(idToken)) {
            return chain.proceed(original);
        }

        Request authorized = original.newBuilder()
                .header("Authorization", "Bearer " + idToken)
                .build();

        return chain.proceed(authorized);
    }
}
