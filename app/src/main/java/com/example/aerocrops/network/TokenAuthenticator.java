package com.example.aerocrops.network;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.BuildConfig;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.AuthModels;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Authenticator;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Handles HTTP 401 responses by exchanging the stored Firebase refreshToken
 * via POST /api/v1/auth/refresh and retrying the failed request once.
 */
public class TokenAuthenticator implements Authenticator {

    private final SessionManager sessionManager;
    private final AeroCropApiService refreshApi;

    public TokenAuthenticator(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
        OkHttpClient refreshClient = new OkHttpClient.Builder()
                .connectTimeout(45, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
        Retrofit refreshRetrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(refreshClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
        this.refreshApi = refreshRetrofit.create(AeroCropApiService.class);
    }

    @Nullable
    @Override
    public Request authenticate(@Nullable Route route, @NonNull Response response) throws IOException {
        // Prevent infinite retry loops
        if (responseCount(response) >= 2) {
            return null;
        }

        String path = response.request().url().encodedPath();
        if (path.endsWith("/auth/login") || path.endsWith("/auth/refresh")) {
            return null;
        }

        String refreshToken = sessionManager.getRefreshToken();
        if (TextUtils.isEmpty(refreshToken)) {
            return null;
        }

        synchronized (this) {
            String latestToken = sessionManager.getIdToken();
            String failedHeader = response.request().header("Authorization");
            if (!TextUtils.isEmpty(latestToken)
                    && failedHeader != null
                    && !failedHeader.equals("Bearer " + latestToken)) {
                return response.request().newBuilder()
                        .header("Authorization", "Bearer " + latestToken)
                        .build();
            }

            retrofit2.Response<ApiResponse<AuthModels.AuthData>> refreshRes =
                    refreshApi.refreshToken(new AuthModels.RefreshTokenRequest(refreshToken)).execute();

            if (refreshRes.isSuccessful()
                    && refreshRes.body() != null
                    && refreshRes.body().success
                    && refreshRes.body().data != null
                    && !TextUtils.isEmpty(refreshRes.body().data.idToken)) {

                AuthModels.AuthData refreshed = refreshRes.body().data;
                sessionManager.updateTokens(refreshed.idToken, refreshed.refreshToken);

                return response.request().newBuilder()
                        .header("Authorization", "Bearer " + refreshed.idToken)
                        .build();
            }

            // Refresh failed — clear stale session
            sessionManager.clear();
            return null;
        }
    }

    private int responseCount(Response response) {
        int count = 1;
        Response prior = response.priorResponse();
        while (prior != null) {
            count++;
            prior = prior.priorResponse();
        }
        return count;
    }
}
