package com.example.aerocrops.weather;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.BuildConfig;
import com.google.gson.Gson;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Dedicated WeatherAPI Agriculture client + lightweight disk/memory cache
 * shared between the Home weather pill and the full Weather screen.
 */
public final class WeatherRepository {

    public static final String WEATHER_BASE_URL = "https://api.weatherapi.com/v1/";
    public static final String WEATHER_API_KEY = "3e3c9b19244742de813190427261812";
    private static final String LEGACY_DEMO_QUERY = "52.2,0.12";
    public static final String DEFAULT_QUERY = "auto:ip";
    public static final int DEFAULT_DAYS = 7;
    public static final String DEFAULT_CROP = "wheat";

    private static final String PREFS_NAME = "aerocrop_weather_cache";
    private static final String KEY_CACHED_JSON = "cached_agriculture_json";
    private static final String KEY_CACHED_AT_MS = "cached_at_ms";
    private static final String KEY_CACHED_QUERY = "cached_query";
    private static final String KEY_SELECTED_CROP = "selected_crop";
    private static final String KEY_LOCATION_QUERY = "location_query";
    private static final String KEY_LAST_LAT = "last_resolved_lat";
    private static final String KEY_LAST_LNG = "last_resolved_lng";

    private static final long CACHE_FRESH_MS = 10 * 60 * 1000L; // 10 minutes

    public interface WeatherCallback {
        void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data);
        void onError(@NonNull String message);
    }

    private static volatile WeatherRepository instance;

    private final WeatherApiService apiService;
    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    @Nullable
    private WeatherApiModels.AgricultureResponse memoryCache;
    private long memoryCacheTimestampMs = 0L;

    private WeatherRepository(@NonNull Context appContext) {
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(BuildConfig.DEBUG
                ? HttpLoggingInterceptor.Level.BASIC
                : HttpLoggingInterceptor.Level.NONE);

        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(logging)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(WEATHER_BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();

        apiService = retrofit.create(WeatherApiService.class);
        restoreFromPrefs();
    }

    public static WeatherRepository getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (WeatherRepository.class) {
                if (instance == null) {
                    instance = new WeatherRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    @NonNull
    public String getSelectedCrop() {
        String crop = prefs.getString(KEY_SELECTED_CROP, DEFAULT_CROP);
        return TextUtils.isEmpty(crop) ? DEFAULT_CROP : crop;
    }

    public void setSelectedCrop(@NonNull String crop) {
        prefs.edit().putString(KEY_SELECTED_CROP, crop.toLowerCase(java.util.Locale.US).trim()).apply();
    }

    @NonNull
    public String getLocationQuery() {
        String q = prefs.getString(KEY_LOCATION_QUERY, DEFAULT_QUERY);
        if (TextUtils.isEmpty(q) || LEGACY_DEMO_QUERY.equals(q.trim())) {
            return DEFAULT_QUERY;
        }
        return q;
    }

    /**
     * Updates WeatherAPI query to real device GPS coordinates and invalidates cache
     * whenever the user moves more than ~1 km or transitions off auto:ip/demo coords.
     *
     * @return true if coordinates changed meaningfully and a fresh fetch is recommended.
     */
    public boolean updateDeviceCoordinates(double latitude, double longitude) {
        if (Double.isNaN(latitude) || Double.isNaN(longitude)
                || (Math.abs(latitude) < 0.0001 && Math.abs(longitude) < 0.0001)) {
            return false;
        }
        String newQuery = String.format(java.util.Locale.US, "%.4f,%.4f", latitude, longitude);
        String oldQuery = getLocationQuery();

        boolean movedMeaningfully = !newQuery.equals(oldQuery);
        if (movedMeaningfully && prefs.contains(KEY_LAST_LAT) && prefs.contains(KEY_LAST_LNG)) {
            double prevLat = Double.longBitsToDouble(prefs.getLong(KEY_LAST_LAT, 0L));
            double prevLng = Double.longBitsToDouble(prefs.getLong(KEY_LAST_LNG, 0L));
            if (Math.abs(prevLat - latitude) < 0.01 && Math.abs(prevLng - longitude) < 0.01
                    && !DEFAULT_QUERY.equals(oldQuery)) {
                movedMeaningfully = false;
            }
        }

        SharedPreferences.Editor ed = prefs.edit()
                .putString(KEY_LOCATION_QUERY, newQuery)
                .putLong(KEY_LAST_LAT, Double.doubleToRawLongBits(latitude))
                .putLong(KEY_LAST_LNG, Double.doubleToRawLongBits(longitude));
        if (movedMeaningfully) {
            memoryCacheTimestampMs = 0L;
            ed.putLong(KEY_CACHED_AT_MS, 0L);
        }
        ed.apply();
        return movedMeaningfully;
    }

    @Nullable
    public Double getLastKnownLat() {
        if (prefs.contains(KEY_LAST_LAT)) {
            return Double.longBitsToDouble(prefs.getLong(KEY_LAST_LAT, 0L));
        }
        if (memoryCache != null && memoryCache.location != null) {
            return memoryCache.location.lat;
        }
        return null;
    }

    @Nullable
    public Double getLastKnownLng() {
        if (prefs.contains(KEY_LAST_LNG)) {
            return Double.longBitsToDouble(prefs.getLong(KEY_LAST_LNG, 0L));
        }
        if (memoryCache != null && memoryCache.location != null) {
            return memoryCache.location.lon;
        }
        return null;
    }

    @Nullable
    public WeatherApiModels.AgricultureResponse getCachedForecast() {
        return memoryCache;
    }

    public boolean isCacheFresh() {
        return memoryCache != null && (System.currentTimeMillis() - memoryCacheTimestampMs) < CACHE_FRESH_MS;
    }

    public void fetchForecast(boolean forceRefresh, @NonNull WeatherCallback callback) {
        fetchForecastForCrop(getSelectedCrop(), forceRefresh, callback);
    }

    public void fetchForecastForCrop(
            @NonNull String crop,
            boolean forceRefresh,
            @NonNull WeatherCallback callback
    ) {
        String normalizedCrop = crop.toLowerCase(java.util.Locale.US).trim();
        if (normalizedCrop.isEmpty()) {
            normalizedCrop = DEFAULT_CROP;
        }
        setSelectedCrop(normalizedCrop);

        if (!forceRefresh
                && isCacheFresh()
                && memoryCache != null
                && memoryCache.crop != null
                && normalizedCrop.equalsIgnoreCase(memoryCache.crop.name)) {
            callback.onSuccess(memoryCache);
            return;
        }

        apiService.getAgricultureForecast(
                WEATHER_API_KEY,
                getLocationQuery(),
                DEFAULT_DAYS,
                normalizedCrop
        ).enqueue(new Callback<WeatherApiModels.AgricultureResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<WeatherApiModels.AgricultureResponse> call,
                    @NonNull Response<WeatherApiModels.AgricultureResponse> response
            ) {
                if (response.isSuccessful() && response.body() != null) {
                    WeatherApiModels.AgricultureResponse body = response.body();
                    cacheResponse(body);
                    callback.onSuccess(body);
                } else {
                    callback.onError("Weather service returned HTTP " + response.code());
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<WeatherApiModels.AgricultureResponse> call,
                    @NonNull Throwable t
            ) {
                String msg = t.getMessage() != null ? t.getMessage() : "Unable to reach weather service";
                callback.onError(msg);
            }
        });
    }

    private void cacheResponse(@NonNull WeatherApiModels.AgricultureResponse data) {
        memoryCache = data;
        memoryCacheTimestampMs = System.currentTimeMillis();
        try {
            String json = gson.toJson(data);
            SharedPreferences.Editor ed = prefs.edit()
                    .putString(KEY_CACHED_JSON, json)
                    .putString(KEY_CACHED_QUERY, getLocationQuery())
                    .putLong(KEY_CACHED_AT_MS, memoryCacheTimestampMs);
            if (data.location != null && !prefs.contains(KEY_LAST_LAT)) {
                ed.putLong(KEY_LAST_LAT, Double.doubleToRawLongBits(data.location.lat));
                ed.putLong(KEY_LAST_LNG, Double.doubleToRawLongBits(data.location.lon));
            }
            ed.apply();
        } catch (Exception ignored) {
            // Non-fatal cache write failure
        }
    }

    private void restoreFromPrefs() {
        try {
            String cachedQuery = prefs.getString(KEY_CACHED_QUERY, "");
            if (LEGACY_DEMO_QUERY.equals(cachedQuery) || LEGACY_DEMO_QUERY.equals(prefs.getString(KEY_LOCATION_QUERY, ""))) {
                prefs.edit().remove(KEY_CACHED_JSON).remove(KEY_LOCATION_QUERY).putLong(KEY_CACHED_AT_MS, 0L).apply();
                return;
            }
            String json = prefs.getString(KEY_CACHED_JSON, null);
            if (TextUtils.isEmpty(json)) return;
            WeatherApiModels.AgricultureResponse parsed =
                    gson.fromJson(json, WeatherApiModels.AgricultureResponse.class);
            if (parsed != null && parsed.location != null
                    && Math.abs(parsed.location.lat - 52.197) < 0.02
                    && Math.abs(parsed.location.lon - 0.113) < 0.02
                    && !LEGACY_DEMO_QUERY.equals(getLocationQuery())) {
                prefs.edit().remove(KEY_CACHED_JSON).putLong(KEY_CACHED_AT_MS, 0L).apply();
                return;
            }
            memoryCache = parsed;
            memoryCacheTimestampMs = prefs.getLong(KEY_CACHED_AT_MS, 0L);
        } catch (Exception ignored) {
            memoryCache = null;
            memoryCacheTimestampMs = 0L;
        }
    }
}
