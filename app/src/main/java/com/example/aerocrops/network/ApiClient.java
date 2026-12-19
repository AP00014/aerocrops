package com.example.aerocrops.network;

import android.content.Context;

import com.example.aerocrops.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Singleton Retrofit client configured against BuildConfig.API_BASE_URL.
 */
public final class ApiClient {

    private static volatile AeroCropApiService apiService;
    private static volatile SessionManager sessionManager;

    private ApiClient() {}

    public static SessionManager getSessionManager(Context context) {
        if (sessionManager == null) {
            synchronized (ApiClient.class) {
                if (sessionManager == null) {
                    sessionManager = new SessionManager(context.getApplicationContext());
                }
            }
        }
        return sessionManager;
    }

    public static AeroCropApiService getService(Context context) {
        if (apiService == null) {
            synchronized (ApiClient.class) {
                if (apiService == null) {
                    SessionManager manager = getSessionManager(context);

                    HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
                    // Use HEADERS (not BODY) so multipart JPEG uploads never dump raw binary bytes into memory/Logcat
                    logging.setLevel(BuildConfig.DEBUG
                            ? HttpLoggingInterceptor.Level.HEADERS
                            : HttpLoggingInterceptor.Level.NONE);

                    OkHttpClient okHttpClient = new OkHttpClient.Builder()
                            .addInterceptor(new AuthInterceptor(manager))
                            .addInterceptor(logging)
                            .authenticator(new TokenAuthenticator(manager))
                            .connectTimeout(45, TimeUnit.SECONDS)
                            .readTimeout(90, TimeUnit.SECONDS)
                            .writeTimeout(60, TimeUnit.SECONDS)
                            .build();

                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(BuildConfig.API_BASE_URL)
                            .client(okHttpClient)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();

                    apiService = retrofit.create(AeroCropApiService.class);
                }
            }
        }
        return apiService;
    }
}
