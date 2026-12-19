package com.example.aerocrops.weather;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.BuildConfig;
import com.google.gson.Gson;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
    private static final String KEY_ACTIVE_CROPS = "active_crop_models_csv";
    private static final String KEY_LOCATION_QUERY = "location_query";
    private static final String KEY_MANUAL_LOCATION_ENABLED = "manual_location_enabled";
    private static final String KEY_MANUAL_LOCATION_QUERY = "manual_location_query";
    private static final String KEY_MANUAL_LOCATION_LABEL = "manual_location_label";
    private static final String KEY_LAST_LAT = "last_resolved_lat";
    private static final String KEY_LAST_LNG = "last_resolved_lng";

    private static final long CACHE_FRESH_MS = 10 * 60 * 1000L; // 10 minutes

    public interface WeatherCallback {
        void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data);
        void onError(@NonNull String message);
    }

    public interface LocationSearchCallback {
        void onResults(@NonNull List<WeatherApiModels.LocationSearchResult> results);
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
        prefs.edit().putString(KEY_SELECTED_CROP, crop.toLowerCase(Locale.US).trim()).apply();
    }

    @NonNull
    public List<String> getActiveCropKeys() {
        String raw = prefs.getString(KEY_ACTIVE_CROPS, null);
        if (TextUtils.isEmpty(raw)) {
            return new ArrayList<>(CropWeatherTheme.DEFAULT_ACTIVE_KEYS);
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String key = part.trim().toLowerCase(Locale.US);
            if (!key.isEmpty() && CropWeatherTheme.exists(key)) {
                cleaned.add(key);
            }
        }
        if (cleaned.isEmpty()) {
            return new ArrayList<>(CropWeatherTheme.DEFAULT_ACTIVE_KEYS);
        }
        return new ArrayList<>(cleaned);
    }

    public void saveActiveCropKeys(@NonNull List<String> keys) {
        Set<String> cleaned = new LinkedHashSet<>();
        for (String k : keys) {
            if (k == null) continue;
            String key = k.trim().toLowerCase(Locale.US);
            if (!key.isEmpty() && CropWeatherTheme.exists(key)) {
                cleaned.add(key);
            }
        }
        if (cleaned.isEmpty()) {
            cleaned.add(DEFAULT_CROP);
        }
        StringBuilder sb = new StringBuilder();
        for (String key : cleaned) {
            if (sb.length() > 0) sb.append(',');
            sb.append(key);
        }
        prefs.edit().putString(KEY_ACTIVE_CROPS, sb.toString()).apply();
    }

    public boolean isUsingManualLocation() {
        return prefs.getBoolean(KEY_MANUAL_LOCATION_ENABLED, false)
                && !TextUtils.isEmpty(prefs.getString(KEY_MANUAL_LOCATION_QUERY, null));
    }

    @Nullable
    public String getManualLocationLabel() {
        if (!isUsingManualLocation()) return null;
        return prefs.getString(KEY_MANUAL_LOCATION_LABEL, null);
    }

    /**
     * Switches weather lookup to a user-selected city/region from search results.
     */
    public void setManualLocation(double latitude, double longitude, @Nullable String displayLabel) {
        String query = String.format(Locale.US, "%.4f,%.4f", latitude, longitude);
        memoryCacheTimestampMs = 0L;
        prefs.edit()
                .putBoolean(KEY_MANUAL_LOCATION_ENABLED, true)
                .putString(KEY_MANUAL_LOCATION_QUERY, query)
                .putString(KEY_MANUAL_LOCATION_LABEL, displayLabel != null ? displayLabel.trim() : "")
                .putLong(KEY_CACHED_AT_MS, 0L)
                .apply();
    }

    /**
     * Returns weather lookup to live device GPS (or auto:ip fallback when GPS is unavailable).
     */
    public void useLiveGpsLocation() {
        memoryCacheTimestampMs = 0L;
        prefs.edit()
                .putBoolean(KEY_MANUAL_LOCATION_ENABLED, false)
                .remove(KEY_MANUAL_LOCATION_QUERY)
                .remove(KEY_MANUAL_LOCATION_LABEL)
                .putLong(KEY_CACHED_AT_MS, 0L)
                .apply();
    }

    @NonNull
    public String getLocationQuery() {
        if (isUsingManualLocation()) {
            String manualQ = prefs.getString(KEY_MANUAL_LOCATION_QUERY, null);
            if (!TextUtils.isEmpty(manualQ)) {
                return manualQ;
            }
        }
        String q = prefs.getString(KEY_LOCATION_QUERY, DEFAULT_QUERY);
        if (TextUtils.isEmpty(q) || LEGACY_DEMO_QUERY.equals(q.trim())) {
            return DEFAULT_QUERY;
        }
        return q;
    }

    /**
     * Updates WeatherAPI GPS query to real device coordinates and invalidates cache
     * whenever the user moves more than ~1 km or transitions off auto:ip/demo coords.
     * If the user explicitly pinned a manual city in WeatherActivity, device GPS coords
     * are still stored for photo scans without overriding the chosen weather city.
     *
     * @return true if the active weather query changed meaningfully and a fresh fetch is recommended.
     */
    public boolean updateDeviceCoordinates(double latitude, double longitude) {
        if (Double.isNaN(latitude) || Double.isNaN(longitude)
                || (Math.abs(latitude) < 0.0001 && Math.abs(longitude) < 0.0001)) {
            return false;
        }
        String newQuery = String.format(Locale.US, "%.4f,%.4f", latitude, longitude);
        String oldGpsQuery = prefs.getString(KEY_LOCATION_QUERY, DEFAULT_QUERY);

        boolean movedMeaningfully = !newQuery.equals(oldGpsQuery);
        if (movedMeaningfully && prefs.contains(KEY_LAST_LAT) && prefs.contains(KEY_LAST_LNG)) {
            double prevLat = Double.longBitsToDouble(prefs.getLong(KEY_LAST_LAT, 0L));
            double prevLng = Double.longBitsToDouble(prefs.getLong(KEY_LAST_LNG, 0L));
            if (Math.abs(prevLat - latitude) < 0.01 && Math.abs(prevLng - longitude) < 0.01
                    && !DEFAULT_QUERY.equals(oldGpsQuery)) {
                movedMeaningfully = false;
            }
        }

        SharedPreferences.Editor ed = prefs.edit()
                .putString(KEY_LOCATION_QUERY, newQuery)
                .putLong(KEY_LAST_LAT, Double.doubleToRawLongBits(latitude))
                .putLong(KEY_LAST_LNG, Double.doubleToRawLongBits(longitude));

        if (!isUsingManualLocation() && movedMeaningfully) {
            memoryCacheTimestampMs = 0L;
            ed.putLong(KEY_CACHED_AT_MS, 0L);
        }
        ed.apply();
        return !isUsingManualLocation() && movedMeaningfully;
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
        String normalizedCrop = crop.toLowerCase(Locale.US).trim();
        if (normalizedCrop.isEmpty()) {
            normalizedCrop = DEFAULT_CROP;
        }
        setSelectedCrop(normalizedCrop);

        String activeQuery = getLocationQuery();
        String cachedQuery = prefs.getString(KEY_CACHED_QUERY, "");
        if (!forceRefresh
                && isCacheFresh()
                && memoryCache != null
                && activeQuery.equals(cachedQuery)
                && memoryCache.crop != null
                && normalizedCrop.equalsIgnoreCase(memoryCache.crop.name)) {
            callback.onSuccess(memoryCache);
            return;
        }

        CropWeatherTheme theme = CropWeatherTheme.forKey(normalizedCrop);
        enqueueAgricultureRequest(activeQuery, theme.key, theme.apiCrop, true, callback);
    }

    private static void applyLocalCropModelIfNeeded(
            @NonNull WeatherApiModels.AgricultureResponse body,
            @NonNull String requestedCrop
    ) {
        CropWeatherTheme theme = CropWeatherTheme.forKey(requestedCrop);
        if (theme.recomputeLocalModel) {
            recomputeCropAgronomics(
                    body,
                    theme.key,
                    theme.gddBase,
                    theme.gddUpper,
                    theme.kc,
                    theme.heatThreshold
            );
        } else if (body.crop != null) {
            body.crop.name = theme.key;
        }
    }

    private static void recomputeCropAgronomics(
            @NonNull WeatherApiModels.AgricultureResponse body,
            @NonNull String cropName,
            double gddBase,
            double gddUpper,
            double kc,
            double heatThreshold
    ) {
        if (body.crop == null) {
            body.crop = new WeatherApiModels.CropParams();
        }
        body.crop.name = cropName;
        body.crop.gddBase = gddBase;
        body.crop.gddUpper = gddUpper;
        body.crop.kc = kc;
        body.crop.heatThreshold = heatThreshold;

        if (body.forecast == null || body.forecast.forecastday == null) return;

        double cumulativeGdd = 0.0;
        for (WeatherApiModels.ForecastDay fd : body.forecast.forecastday) {
            if (fd == null || fd.day == null) continue;
            WeatherApiModels.DaySummary d = fd.day;

            double tMin = Math.max(gddBase, Math.min(gddUpper, d.minTempC));
            double tMax = Math.max(gddBase, Math.min(gddUpper, d.maxTempC));
            double dailyGdd = Math.max(0.0, ((tMax + tMin) * 0.5) - gddBase);
            d.gdd = Math.round(dailyGdd * 10.0) / 10.0;
            cumulativeGdd += d.gdd;
            d.gddCumulative = Math.round(cumulativeGdd * 10.0) / 10.0;

            d.etcMm = Math.round(d.et0Mm * kc * 100.0) / 100.0;
            d.waterBalanceMm = Math.round((d.rainMm - d.etcMm) * 100.0) / 100.0;

            if (fd.hour != null && !fd.hour.isEmpty()) {
                double heatHours = 0.0;
                for (WeatherApiModels.HourPoint h : fd.hour) {
                    if (h == null) continue;
                    h.etcMm = Math.round(h.et0Mm * kc * 100.0) / 100.0;
                    if (h.tempC >= heatThreshold) {
                        heatHours += (h.periodHours > 0 ? h.periodHours : 1.0);
                    }
                }
                d.heatStressHours = heatHours;
            }
        }
    }

    private void enqueueAgricultureRequest(
            @NonNull String query,
            @NonNull String requestedCrop,
            @NonNull String apiCrop,
            boolean allowCropFallback,
            @NonNull WeatherCallback callback
    ) {
        apiService.getAgricultureForecast(
                WEATHER_API_KEY,
                query,
                DEFAULT_DAYS,
                apiCrop
        ).enqueue(new Callback<WeatherApiModels.AgricultureResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<WeatherApiModels.AgricultureResponse> call,
                    @NonNull Response<WeatherApiModels.AgricultureResponse> response
            ) {
                if (response.isSuccessful() && response.body() != null) {
                    WeatherApiModels.AgricultureResponse body = response.body();
                    applyLocalCropModelIfNeeded(body, requestedCrop);
                    cacheResponse(body, query);
                    callback.onSuccess(body);
                    return;
                }
                if (response.code() == 400 && allowCropFallback && !DEFAULT_CROP.equals(apiCrop)) {
                    enqueueAgricultureRequest(query, requestedCrop, DEFAULT_CROP, false, callback);
                    return;
                }
                callback.onError(formatHttpError(response.code()));
            }

            @Override
            public void onFailure(
                    @NonNull Call<WeatherApiModels.AgricultureResponse> call,
                    @NonNull Throwable t
            ) {
                if (call.isCanceled()) return;
                callback.onError(formatNetworkError(t));
            }
        });
    }

    /**
     * Searches worldwide locations via WeatherAPI /v1/search.json for the location picker.
     */
    @NonNull
    public Call<List<WeatherApiModels.LocationSearchResult>> searchLocations(
            @NonNull String query,
            @NonNull LocationSearchCallback callback
    ) {
        Call<List<WeatherApiModels.LocationSearchResult>> call =
                apiService.searchLocations(WEATHER_API_KEY, query.trim());
        call.enqueue(new Callback<List<WeatherApiModels.LocationSearchResult>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<WeatherApiModels.LocationSearchResult>> call,
                    @NonNull Response<List<WeatherApiModels.LocationSearchResult>> response
            ) {
                if (call.isCanceled()) return;
                if (response.isSuccessful() && response.body() != null) {
                    callback.onResults(response.body());
                } else if (response.isSuccessful()) {
                    callback.onResults(Collections.emptyList());
                } else {
                    callback.onError(formatHttpError(response.code()));
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<WeatherApiModels.LocationSearchResult>> call,
                    @NonNull Throwable t
            ) {
                if (call.isCanceled()) return;
                callback.onError(formatNetworkError(t));
            }
        });
        return call;
    }

    @NonNull
    private static String formatHttpError(int statusCode) {
        if (statusCode == 401 || statusCode == 403) {
            return "Weather service authorization failed.";
        }
        if (statusCode == 429) {
            return "Too many weather requests. Try again shortly.";
        }
        if (statusCode >= 500) {
            return "Weather service is temporarily unavailable.";
        }
        return "Could not load weather for this location.";
    }

    @NonNull
    private static String formatNetworkError(@NonNull Throwable t) {
        if (t instanceof UnknownHostException) {
            return "No internet connection.";
        }
        if (t instanceof SocketTimeoutException) {
            return "Weather request timed out.";
        }
        return "Unable to reach weather service.";
    }

    private void cacheResponse(@NonNull WeatherApiModels.AgricultureResponse data, @NonNull String query) {
        memoryCache = data;
        memoryCacheTimestampMs = System.currentTimeMillis();
        try {
            String json = gson.toJson(data);
            SharedPreferences.Editor ed = prefs.edit()
                    .putString(KEY_CACHED_JSON, json)
                    .putString(KEY_CACHED_QUERY, query)
                    .putLong(KEY_CACHED_AT_MS, memoryCacheTimestampMs);
            if (data.location != null && !isUsingManualLocation() && !prefs.contains(KEY_LAST_LAT)) {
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
