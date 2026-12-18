package com.example.aerocrops.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityOptionsCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;

/**
 * Agricultural Weather & Spray Advisory screen powered by live WeatherAPI /v1/agriculture.json
 * and /v1/search.json endpoints. Supports real GPS tracking, worldwide place search,
 * 10 crop agronomic models, interactive hourly spray windows, and a 7-day forecast.
 */
public class WeatherActivity extends AppCompatActivity {

    private static final String[] CROP_KEYS = {
            "wheat", "maize", "rice", "tomato", "potato",
            "soybean", "barley", "cotton", "sunflower", "grape"
    };

    private static final String[] CROP_LABELS = {
            "Wheat", "Maize", "Rice", "Tomato", "Potato",
            "Soybean", "Barley", "Cotton", "Sunflower", "Grape"
    };

    public static void launch(@NonNull Context context) {
        Intent intent = new Intent(context, WeatherActivity.class);
        Bundle options = ActivityOptionsCompat.makeCustomAnimation(
                context,
                R.anim.weather_enter_left_to_right,
                R.anim.weather_exit_to_right
        ).toBundle();
        context.startActivity(intent, options);
    }

    private WeatherRepository weatherRepository;
    @Nullable
    private WeatherApiModels.AgricultureResponse currentResponse;
    private int selectedDayIndex = 0;
    private String selectedCrop = WeatherRepository.DEFAULT_CROP;
    private int requestGeneration = 0;
    private boolean hasRevealedContent = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private Call<List<WeatherApiModels.LocationSearchResult>> activeSearchCall;
    @Nullable
    private Runnable pendingSearchRunnable;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                if (DeviceLocationProvider.hasLocationPermission(this)) {
                    resolveGpsAndLoadWeather(true);
                } else {
                    loadWeather(true);
                }
            });

    private View rootWeather;
    private View btnBack;
    private View btnLocation;
    private ImageView ivLocationModeIcon;
    private View btnRefresh;
    private ImageView ivRefresh;
    private LinearProgressIndicator progressWeather;

    private View layoutLoading;
    private View layoutEmptyError;
    private TextView tvEmptyErrorMessage;
    private View btnEmptyRetry;
    private View btnEmptyPickLocation;

    private NestedScrollView scrollWeather;
    private View cardError;
    private TextView tvError;
    private View btnRetry;

    private TextView tvTitle;
    private TextView tvSubtitle;

    private View cardHero;
    private TextView tvHeroLocalTime;
    private TextView tvHeroSprayBadge;
    private TextView tvHeroEmoji;
    private TextView tvHeroTemp;
    private TextView tvHeroCondition;
    private TextView tvHeroHighLow;
    private TextView tvHeroRainToday;
    private TextView tvHeroHumidity;
    private TextView tvHeroWind;
    private TextView tvHeroDewpoint;
    private TextView tvHeroDeltaT;
    private TextView tvHeroDeltaTStatus;

    private View cardFieldAdvisory;
    private View viewAdvisoryDot;
    private TextView tvAdvisoryHeadline;
    private TextView tvAdvisoryDetail;
    private TextView tvFieldWatchout;

    private TextView tvCropParamsMeta;
    private HorizontalScrollView scrollCropChips;
    private LinearLayout layoutCropChips;
    private final List<TextView> cropChipViews = new ArrayList<>();

    private TextView tvHourlySpraySummary;
    private RecyclerView rvHourly;
    private HourlyAdapter hourlyAdapter;
    private View cardHourDetail;
    private TextView tvSelectedHourTitle;
    private TextView tvSelectedHourMetrics;

    private TextView tvAgroSelectedDate;
    private TextView tvAgroGddDaily;
    private TextView tvAgroGddCumulative;
    private TextView tvAgroWaterBalance;
    private TextView tvAgroEtDetails;
    private TextView tvAgroDiseaseRisk;
    private TextView tvAgroLeafWet;
    private TextView tvAgroTempStressHeadline;
    private TextView tvAgroTempStressDetail;

    private RecyclerView rvDaily;
    private DailyAdapter dailyAdapter;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_weather);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_CLOSE,
                    R.anim.weather_reenter_from_right,
                    R.anim.weather_exit_right_to_left
            );
        }

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        weatherRepository = WeatherRepository.getInstance(this);
        selectedCrop = weatherRepository.getSelectedCrop();

        bindViews();
        applyInsets();
        setupBackNavigation();
        setupLists();
        buildCropChips();
        wireInteractions();

        // Render cached forecast immediately when available; otherwise show clean loading state (never placeholders)
        WeatherApiModels.AgricultureResponse cached = weatherRepository.getCachedForecast();
        if (cached != null) {
            bindForecast(cached, false);
        } else {
            showInitialLoading();
        }

        if (weatherRepository.isUsingManualLocation()) {
            loadWeather(!weatherRepository.isCacheFresh());
        } else if (DeviceLocationProvider.hasLocationPermission(this)) {
            resolveGpsAndLoadWeather(!weatherRepository.isCacheFresh());
        } else {
            loadWeather(!weatherRepository.isCacheFresh());
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    @Override
    protected void onDestroy() {
        cancelPendingSearch();
        super.onDestroy();
    }

    private void resolveGpsAndLoadWeather(boolean forceRefresh) {
        DeviceLocationProvider.requestFreshCoordinates(this, 3000L, coords -> {
            if (isFinishing() || isDestroyed()) return;
            boolean force = forceRefresh || !weatherRepository.isCacheFresh();
            if (coords != null) {
                force = weatherRepository.updateDeviceCoordinates(coords.latitude, coords.longitude) || force;
            }
            loadWeather(force);
        });
    }

    private void bindViews() {
        rootWeather = findViewById(R.id.rootWeather);
        btnBack = findViewById(R.id.btnWeatherBack);
        btnLocation = findViewById(R.id.btnWeatherLocation);
        ivLocationModeIcon = findViewById(R.id.ivLocationModeIcon);
        btnRefresh = findViewById(R.id.btnWeatherRefresh);
        ivRefresh = findViewById(R.id.ivWeatherRefresh);
        progressWeather = findViewById(R.id.progressWeather);

        layoutLoading = findViewById(R.id.layoutWeatherLoading);
        layoutEmptyError = findViewById(R.id.layoutWeatherEmptyError);
        tvEmptyErrorMessage = findViewById(R.id.tvWeatherEmptyErrorMessage);
        btnEmptyRetry = findViewById(R.id.btnWeatherEmptyRetry);
        btnEmptyPickLocation = findViewById(R.id.btnWeatherEmptyPickLocation);

        scrollWeather = findViewById(R.id.scrollWeather);
        cardError = findViewById(R.id.cardWeatherError);
        tvError = findViewById(R.id.tvWeatherError);
        btnRetry = findViewById(R.id.btnWeatherRetry);

        tvTitle = findViewById(R.id.tvWeatherTitle);
        tvSubtitle = findViewById(R.id.tvWeatherSubtitle);

        cardHero = findViewById(R.id.cardWeatherHero);
        tvHeroLocalTime = findViewById(R.id.tvHeroLocalTime);
        tvHeroSprayBadge = findViewById(R.id.tvHeroSprayBadge);
        tvHeroEmoji = findViewById(R.id.tvHeroEmoji);
        tvHeroTemp = findViewById(R.id.tvHeroTemp);
        tvHeroCondition = findViewById(R.id.tvHeroCondition);
        tvHeroHighLow = findViewById(R.id.tvHeroHighLow);
        tvHeroRainToday = findViewById(R.id.tvHeroRainToday);
        tvHeroHumidity = findViewById(R.id.tvHeroHumidity);
        tvHeroWind = findViewById(R.id.tvHeroWind);
        tvHeroDewpoint = findViewById(R.id.tvHeroDewpoint);
        tvHeroDeltaT = findViewById(R.id.tvHeroDeltaT);
        tvHeroDeltaTStatus = findViewById(R.id.tvHeroDeltaTStatus);

        cardFieldAdvisory = findViewById(R.id.cardFieldAdvisory);
        viewAdvisoryDot = findViewById(R.id.viewAdvisoryDot);
        tvAdvisoryHeadline = findViewById(R.id.tvAdvisoryHeadline);
        tvAdvisoryDetail = findViewById(R.id.tvAdvisoryDetail);
        tvFieldWatchout = findViewById(R.id.tvFieldWatchout);

        tvCropParamsMeta = findViewById(R.id.tvCropParamsMeta);
        scrollCropChips = findViewById(R.id.scrollCropChips);
        layoutCropChips = findViewById(R.id.layoutWeatherCropChips);

        tvHourlySpraySummary = findViewById(R.id.tvHourlySpraySummary);
        rvHourly = findViewById(R.id.rvHourlyWeather);
        cardHourDetail = findViewById(R.id.cardHourDetail);
        tvSelectedHourTitle = findViewById(R.id.tvSelectedHourTitle);
        tvSelectedHourMetrics = findViewById(R.id.tvSelectedHourMetrics);

        tvAgroSelectedDate = findViewById(R.id.tvAgroSelectedDate);
        tvAgroGddDaily = findViewById(R.id.tvAgroGddDaily);
        tvAgroGddCumulative = findViewById(R.id.tvAgroGddCumulative);
        tvAgroWaterBalance = findViewById(R.id.tvAgroWaterBalance);
        tvAgroEtDetails = findViewById(R.id.tvAgroEtDetails);
        tvAgroDiseaseRisk = findViewById(R.id.tvAgroDiseaseRisk);
        tvAgroLeafWet = findViewById(R.id.tvAgroLeafWet);
        tvAgroTempStressHeadline = findViewById(R.id.tvAgroTempStressHeadline);
        tvAgroTempStressDetail = findViewById(R.id.tvAgroTempStressDetail);

        rvDaily = findViewById(R.id.rvDailyWeather);
    }

    private void applyInsets() {
        if (rootWeather == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(rootWeather, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishWithLeftSlide();
            }
        });
    }

    private void finishWithLeftSlide() {
        finish();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overridePendingTransition(
                    R.anim.weather_reenter_from_right,
                    R.anim.weather_exit_right_to_left
            );
        }
    }

    private void setupLists() {
        hourlyAdapter = new HourlyAdapter((hourPoint, isNow) -> bindSelectedHourDetail(hourPoint, isNow));
        if (rvHourly != null) {
            rvHourly.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            rvHourly.setAdapter(hourlyAdapter);
        }

        dailyAdapter = new DailyAdapter(position -> {
            if (currentResponse == null
                    || currentResponse.forecast == null
                    || currentResponse.forecast.forecastday == null
                    || position < 0
                    || position >= currentResponse.forecast.forecastday.size()) {
                return;
            }
            selectedDayIndex = position;
            dailyAdapter.setSelectedIndex(position);
            bindSelectedDayDetails(currentResponse.forecast.forecastday.get(position), position);
            if (scrollWeather != null && cardFieldAdvisory != null) {
                scrollWeather.post(() -> scrollWeather.smoothScrollTo(0, Math.max(0, cardFieldAdvisory.getTop() - UiUtils.dpToPx(this, 8))));
            }
        });

        if (rvDaily != null) {
            rvDaily.setLayoutManager(new LinearLayoutManager(this));
            rvDaily.setAdapter(dailyAdapter);
        }
    }

    private void buildCropChips() {
        if (layoutCropChips == null) return;
        layoutCropChips.removeAllViews();
        cropChipViews.clear();

        int padH = UiUtils.dpToPx(this, 14);
        int padV = UiUtils.dpToPx(this, 8);
        int gap = UiUtils.dpToPx(this, 8);

        for (int i = 0; i < CROP_KEYS.length; i++) {
            final String cropKey = CROP_KEYS[i];
            TextView chip = new TextView(this);
            chip.setText(CROP_LABELS[i]);
            chip.setTextSize(12.5f);
            chip.setPadding(padH, padV, padH, padV);
            chip.setClickable(true);
            chip.setFocusable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) lp.setMarginStart(gap);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (!cropKey.equalsIgnoreCase(selectedCrop)) {
                    selectedCrop = cropKey;
                    refreshCropChipStyles();
                    loadWeather(true);
                }
            });

            layoutCropChips.addView(chip);
            cropChipViews.add(chip);
        }

        refreshCropChipStyles();
    }

    private void refreshCropChipStyles() {
        int radius = UiUtils.dpToPx(this, 20);
        int stroke = UiUtils.dpToPx(this, 1);

        for (int i = 0; i < cropChipViews.size(); i++) {
            TextView chip = cropChipViews.get(i);
            boolean active = CROP_KEYS[i].equalsIgnoreCase(selectedCrop);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(radius);
            if (active) {
                bg.setColor(Color.parseColor("#059669"));
                bg.setStroke(stroke, Color.parseColor("#047857"));
                chip.setTextColor(Color.WHITE);
                chip.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                bg.setColor(Color.WHITE);
                bg.setStroke(stroke, Color.parseColor("#E2E8F0"));
                chip.setTextColor(Color.parseColor("#334155"));
                chip.setTypeface(null, android.graphics.Typeface.NORMAL);
            }
            chip.setBackground(bg);
        }
    }

    private void scrollActiveCropIntoView() {
        if (scrollCropChips == null) return;
        for (int i = 0; i < CROP_KEYS.length && i < cropChipViews.size(); i++) {
            if (CROP_KEYS[i].equalsIgnoreCase(selectedCrop)) {
                final View chip = cropChipViews.get(i);
                scrollCropChips.post(() -> {
                    int targetX = Math.max(0, chip.getLeft() - UiUtils.dpToPx(this, 18));
                    scrollCropChips.smoothScrollTo(targetX, 0);
                });
                break;
            }
        }
    }

    private void wireInteractions() {
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                finishWithLeftSlide();
            });
        }

        if (btnLocation != null) {
            btnLocation.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showLocationPickerSheet();
            });
        }

        if (btnRefresh != null) {
            btnRefresh.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                spinRefreshIcon();
                if (!weatherRepository.isUsingManualLocation() && DeviceLocationProvider.hasLocationPermission(this)) {
                    resolveGpsAndLoadWeather(true);
                } else {
                    loadWeather(true);
                }
            });
        }

        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                loadWeather(true);
            });
        }

        if (btnEmptyRetry != null) {
            btnEmptyRetry.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showInitialLoading();
                if (!weatherRepository.isUsingManualLocation() && DeviceLocationProvider.hasLocationPermission(this)) {
                    resolveGpsAndLoadWeather(true);
                } else {
                    loadWeather(true);
                }
            });
        }

        if (btnEmptyPickLocation != null) {
            btnEmptyPickLocation.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showLocationPickerSheet();
            });
        }
    }

    private void spinRefreshIcon() {
        if (ivRefresh == null) return;
        ivRefresh.animate()
                .rotationBy(360f)
                .setDuration(480L)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();
    }

    private void showInitialLoading() {
        if (layoutLoading != null) layoutLoading.setVisibility(View.VISIBLE);
        if (layoutEmptyError != null) layoutEmptyError.setVisibility(View.GONE);
        if (scrollWeather != null) scrollWeather.setVisibility(View.GONE);
        if (progressWeather != null) progressWeather.setVisibility(View.GONE);
    }

    private void loadWeather(boolean forceRefresh) {
        final int generation = ++requestGeneration;
        if (currentResponse == null) {
            showInitialLoading();
        } else {
            setRefreshing(true);
            hideInlineError();
        }

        weatherRepository.fetchForecastForCrop(selectedCrop, forceRefresh, new WeatherRepository.WeatherCallback() {
            @Override
            public void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data) {
                if (isFinishing() || isDestroyed() || generation != requestGeneration) return;
                setRefreshing(false);
                hideInlineError();
                bindForecast(data, !hasRevealedContent);
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed() || generation != requestGeneration) return;
                setRefreshing(false);
                if (currentResponse == null) {
                    showEmptyError(message);
                } else {
                    showInlineError(message);
                }
            }
        });
    }

    private void setRefreshing(boolean loading) {
        if (progressWeather != null) {
            progressWeather.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void showEmptyError(@NonNull String message) {
        if (layoutLoading != null) layoutLoading.setVisibility(View.GONE);
        if (scrollWeather != null) scrollWeather.setVisibility(View.GONE);
        if (layoutEmptyError != null) layoutEmptyError.setVisibility(View.VISIBLE);
        if (tvEmptyErrorMessage != null) tvEmptyErrorMessage.setText(message);
    }

    private void showInlineError(@NonNull String message) {
        if (cardError != null) cardError.setVisibility(View.VISIBLE);
        if (tvError != null) tvError.setText(message);
    }

    private void hideInlineError() {
        if (cardError != null) cardError.setVisibility(View.GONE);
    }

    private void bindForecast(@NonNull WeatherApiModels.AgricultureResponse data, boolean animateReveal) {
        currentResponse = data;

        if (layoutLoading != null) layoutLoading.setVisibility(View.GONE);
        if (layoutEmptyError != null) layoutEmptyError.setVisibility(View.GONE);
        if (scrollWeather != null && scrollWeather.getVisibility() != View.VISIBLE) {
            scrollWeather.setVisibility(View.VISIBLE);
            if (animateReveal) {
                scrollWeather.setAlpha(0f);
                scrollWeather.animate()
                        .alpha(1f)
                        .setDuration(240L)
                        .setInterpolator(new FastOutSlowInInterpolator())
                        .start();
            } else {
                scrollWeather.setAlpha(1f);
            }
        }
        hasRevealedContent = true;

        // Sync crop preset and real crop parameters
        if (data.crop != null && !TextUtils.isEmpty(data.crop.name)) {
            selectedCrop = data.crop.name.toLowerCase(Locale.US).trim();
            refreshCropChipStyles();
            scrollActiveCropIntoView();
            if (tvCropParamsMeta != null) {
                tvCropParamsMeta.setText(String.format(
                        Locale.US,
                        "Base %.0f°C · Heat %.0f°C",
                        data.crop.gddBase,
                        data.crop.heatThreshold
                ));
                tvCropParamsMeta.setVisibility(View.VISIBLE);
            }
        }

        // Top Bar Location Header
        boolean isManual = weatherRepository.isUsingManualLocation();
        if (ivLocationModeIcon != null) {
            ivLocationModeIcon.setImageResource(isManual ? R.drawable.ic_location_pin : R.drawable.ic_my_location);
        }
        if (data.location != null) {
            String manualLabel = weatherRepository.getManualLocationLabel();
            String city = !TextUtils.isEmpty(manualLabel)
                    ? manualLabel
                    : (!TextUtils.isEmpty(data.location.name) ? data.location.name : "Weather");
            String subtitle = WeatherFormatter.formatLocationSubtitle(data.location);

            if (tvTitle != null) tvTitle.setText(city);
            if (tvSubtitle != null) {
                if (!TextUtils.isEmpty(subtitle)) {
                    tvSubtitle.setText(subtitle);
                    tvSubtitle.setVisibility(View.VISIBLE);
                } else {
                    tvSubtitle.setVisibility(View.GONE);
                }
            }
            if (tvHeroLocalTime != null) {
                String localTime = WeatherFormatter.extractShortTime(data.location.localtime);
                String modeTag = isManual ? "Pinned" : "Live GPS";
                tvHeroLocalTime.setText(!TextUtils.isEmpty(localTime)
                        ? "Local " + localTime + " · " + modeTag
                        : modeTag);
            }
        }

        // Hero Current Conditions
        WeatherApiModels.HourPoint currentHour = WeatherFormatter.findCurrentHour(data);
        WeatherApiModels.ForecastDay today = (data.forecast != null
                && data.forecast.forecastday != null
                && !data.forecast.forecastday.isEmpty())
                ? data.forecast.forecastday.get(0)
                : null;

        if (currentHour != null) {
            WeatherFormatter.WeatherVisual visual = WeatherFormatter.resolveHourVisual(currentHour);
            if (tvHeroEmoji != null) tvHeroEmoji.setText(visual.emoji);
            if (tvHeroTemp != null) {
                tvHeroTemp.setText(String.format(Locale.US, "%d°", Math.round(currentHour.tempC)));
            }
            if (tvHeroCondition != null) {
                String cond = currentHour.gustKph >= currentHour.windKph + 6.0
                        ? String.format(Locale.US, "%s · Gusts %.0f km/h", visual.label, currentHour.gustKph)
                        : visual.label;
                tvHeroCondition.setText(cond);
            }
            if (tvHeroHumidity != null) {
                tvHeroHumidity.setText(String.format(Locale.US, "%.0f%%", currentHour.humidity));
            }
            if (tvHeroWind != null) {
                tvHeroWind.setText(String.format(Locale.US, "%.0f km/h", currentHour.windKph));
            }
            if (tvHeroDewpoint != null) {
                tvHeroDewpoint.setText(String.format(Locale.US, "%.1f°", currentHour.dewpointC));
            }
            if (tvHeroDeltaT != null) {
                tvHeroDeltaT.setText(String.format(Locale.US, "%.1f°", currentHour.deltaT));
            }
            if (tvHeroDeltaTStatus != null) {
                tvHeroDeltaTStatus.setText(WeatherFormatter.formatDeltaTStatus(currentHour.deltaT));
            }

            if (tvHeroSprayBadge != null) {
                String status = WeatherFormatter.formatSprayStatus(currentHour.spray);
                String label = "Poor".equalsIgnoreCase(status) ? "Hold spray" : status + " spray";
                tvHeroSprayBadge.setText(label);
                stylePill(
                        tvHeroSprayBadge,
                        WeatherFormatter.resolveSprayBgColor(currentHour.spray),
                        WeatherFormatter.resolveSprayTextColor(currentHour.spray),
                        12
                );
            }
        }

        if (today != null && today.day != null) {
            if (tvHeroHighLow != null) {
                tvHeroHighLow.setText(String.format(
                        Locale.US,
                        "H %.0f°  L %.0f°",
                        today.day.maxTempC,
                        today.day.minTempC
                ));
            }
            if (tvHeroRainToday != null) {
                tvHeroRainToday.setText(today.day.rainMm >= 0.1
                        ? String.format(Locale.US, "%.1f mm rain", today.day.rainMm)
                        : "Dry today");
            }
        }

        // 7-Day List & Selected Day Details
        if (data.forecast != null && data.forecast.forecastday != null && !data.forecast.forecastday.isEmpty()) {
            List<WeatherApiModels.ForecastDay> days = data.forecast.forecastday;
            if (selectedDayIndex < 0 || selectedDayIndex >= days.size()) {
                selectedDayIndex = 0;
            }
            dailyAdapter.submitList(days, selectedDayIndex);
            bindSelectedDayDetails(days.get(selectedDayIndex), selectedDayIndex);
        }
    }

    private void bindSelectedDayDetails(@NonNull WeatherApiModels.ForecastDay forecastDay, int dayIndex) {
        String dayName = WeatherFormatter.formatDayLabel(forecastDay.date, dayIndex);
        String shortDate = WeatherFormatter.formatShortDate(forecastDay.date);
        int localHour = (dayIndex == 0 && currentResponse != null && currentResponse.location != null)
                ? WeatherFormatter.extractHourOfDay(currentResponse.location.localtime)
                : -1;

        // Actionable Spray & Field Advisory
        WeatherFormatter.SprayAdvisory advisory = WeatherFormatter.buildSprayAdvisory(
                forecastDay,
                dayIndex == 0,
                localHour
        );
        if (tvAdvisoryHeadline != null) tvAdvisoryHeadline.setText(advisory.headline);
        if (tvAdvisoryDetail != null) {
            tvAdvisoryDetail.setText(advisory.detail);
            tvAdvisoryDetail.setVisibility(TextUtils.isEmpty(advisory.detail) ? View.GONE : View.VISIBLE);
        }
        if (viewAdvisoryDot != null) {
            int dotColor;
            if (advisory.tone == WeatherFormatter.SprayAdvisory.TONE_GOOD) {
                dotColor = Color.parseColor("#10B981");
            } else if (advisory.tone == WeatherFormatter.SprayAdvisory.TONE_MARGINAL) {
                dotColor = Color.parseColor("#F59E0B");
            } else {
                dotColor = Color.parseColor("#E11D48");
            }
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(dotColor);
            viewAdvisoryDot.setBackground(dot);
        }

        WeatherApiModels.DaySummary d = forecastDay.day;
        if (tvFieldWatchout != null) {
            String watchout = WeatherFormatter.buildFieldWatchout(d);
            tvFieldWatchout.setText(watchout);
            tvFieldWatchout.setVisibility(TextUtils.isEmpty(watchout) ? View.GONE : View.VISIBLE);
        }

        if (tvAgroSelectedDate != null) {
            tvAgroSelectedDate.setText(!TextUtils.isEmpty(shortDate) ? dayName + " · " + shortDate : dayName);
        }

        if (d != null) {
            if (tvHourlySpraySummary != null) {
                String summary;
                if (d.sprayGoodHours > 0 && d.sprayMarginalHours > 0) {
                    summary = String.format(Locale.US, "%s · %.0fh good, %.0fh marginal", dayName, d.sprayGoodHours, d.sprayMarginalHours);
                } else if (d.sprayGoodHours > 0) {
                    summary = String.format(Locale.US, "%s · %.0fh good", dayName, d.sprayGoodHours);
                } else if (d.sprayMarginalHours > 0) {
                    summary = String.format(Locale.US, "%s · %.0fh marginal", dayName, d.sprayMarginalHours);
                } else {
                    summary = dayName + " · Hold spray";
                }
                tvHourlySpraySummary.setText(summary);
            }

            if (tvAgroGddDaily != null) {
                tvAgroGddDaily.setText(String.format(Locale.US, "%.1f", d.gdd));
            }
            if (tvAgroGddCumulative != null) {
                tvAgroGddCumulative.setText(String.format(Locale.US, "7-day total %.1f", d.gddCumulative));
            }

            if (tvAgroWaterBalance != null) {
                String sign = d.waterBalanceMm > 0 ? "+" : "";
                tvAgroWaterBalance.setText(String.format(Locale.US, "%s%.2f mm", sign, d.waterBalanceMm));
                tvAgroWaterBalance.setTextColor(d.waterBalanceMm >= 0
                        ? Color.parseColor("#047857")
                        : Color.parseColor("#B45309"));
            }
            if (tvAgroEtDetails != null) {
                tvAgroEtDetails.setText(String.format(Locale.US, "ETc %.1f · Rain %.1f mm", d.etcMm, d.rainMm));
            }

            if (tvAgroDiseaseRisk != null) {
                String riskLabel = !TextUtils.isEmpty(d.diseaseRisk)
                        ? WeatherFormatter.capitalizeWords(d.diseaseRisk.replace('_', ' ')) + " risk"
                        : "Low risk";
                tvAgroDiseaseRisk.setText(riskLabel);
                stylePill(
                        tvAgroDiseaseRisk,
                        WeatherFormatter.resolveDiseaseBgColor(d.diseaseRisk),
                        WeatherFormatter.resolveDiseaseTextColor(d.diseaseRisk),
                        10
                );
            }
            if (tvAgroLeafWet != null) {
                String wetText = d.smithPeriod > 0
                        ? String.format(Locale.US, "Leaf wet %.0fh · Smith alert", d.leafWetHours)
                        : String.format(Locale.US, "Leaf wet %.0fh", d.leafWetHours);
                tvAgroLeafWet.setText(wetText);
            }

            if (tvAgroTempStressHeadline != null) {
                String stressHeadline = WeatherFormatter.formatTemperatureStressHeadline(d);
                tvAgroTempStressHeadline.setText(stressHeadline);
                if ("None".equals(stressHeadline)) {
                    tvAgroTempStressHeadline.setTextColor(Color.parseColor("#047857"));
                } else if (d.frostHours + d.hardFrostHours > 0) {
                    tvAgroTempStressHeadline.setTextColor(Color.parseColor("#0369A1"));
                } else {
                    tvAgroTempStressHeadline.setTextColor(Color.parseColor("#B45309"));
                }
            }
            if (tvAgroTempStressDetail != null) {
                tvAgroTempStressDetail.setText(WeatherFormatter.formatTemperatureStressDetail(d));
            }
        }

        // Bind hourly timeline, default-select Now (today) or first good/morning hour (future day)
        List<WeatherApiModels.HourPoint> hours = forecastDay.hour != null ? forecastDay.hour : new ArrayList<>();
        int currentHourPosition = -1;
        if (dayIndex == 0 && localHour >= 0) {
            for (int i = 0; i < hours.size(); i++) {
                if (WeatherFormatter.extractHourOfDay(hours.get(i).time) == localHour) {
                    currentHourPosition = i;
                    break;
                }
            }
        }
        int initialSelected = currentHourPosition >= 0 ? currentHourPosition : findBestPreviewHourIndex(hours);
        hourlyAdapter.submitList(hours, currentHourPosition, initialSelected);

        if (!hours.isEmpty() && initialSelected >= 0 && initialSelected < hours.size()) {
            bindSelectedHourDetail(hours.get(initialSelected), initialSelected == currentHourPosition);
        } else if (cardHourDetail != null) {
            cardHourDetail.setVisibility(View.GONE);
        }

        if (rvHourly != null && initialSelected > 0) {
            final int scrollTo = Math.max(0, initialSelected - 1);
            rvHourly.post(() -> rvHourly.scrollToPosition(scrollTo));
        } else if (rvHourly != null) {
            rvHourly.scrollToPosition(0);
        }
    }

    private int findBestPreviewHourIndex(@NonNull List<WeatherApiModels.HourPoint> hours) {
        if (hours.isEmpty()) return -1;
        for (int i = 0; i < hours.size(); i++) {
            if ("good".equalsIgnoreCase(hours.get(i).spray)) return i;
        }
        for (int i = 0; i < hours.size(); i++) {
            if (WeatherFormatter.extractHourOfDay(hours.get(i).time) == 9) return i;
        }
        return 0;
    }

    private void bindSelectedHourDetail(@NonNull WeatherApiModels.HourPoint h, boolean isNow) {
        if (cardHourDetail == null) return;
        cardHourDetail.setVisibility(View.VISIBLE);
        String timeLabel = isNow ? "Now" : WeatherFormatter.extractShortTime(h.time);
        String sprayLabel = WeatherFormatter.formatSprayStatus(h.spray);
        String sprayPhrase = "Poor".equalsIgnoreCase(sprayLabel) ? "Hold spray" : sprayLabel + " spray";
        if (tvSelectedHourTitle != null) {
            tvSelectedHourTitle.setText(timeLabel + " · " + sprayPhrase);
        }
        if (tvSelectedHourMetrics != null) {
            tvSelectedHourMetrics.setText(WeatherFormatter.formatHourDetailLine(h));
        }
    }

    // ── Location Picker Bottom Sheet (Live GPS + WeatherAPI Search) ───────────────────

    private void showLocationPickerSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.dialog_weather_location, null);
        dialog.setContentView(sheet);

        View cardUseGps = sheet.findViewById(R.id.cardUseCurrentGps);
        TextView tvGpsActivePill = sheet.findViewById(R.id.tvGpsActivePill);
        EditText etSearch = sheet.findViewById(R.id.etWeatherLocationSearch);
        View progressSearch = sheet.findViewById(R.id.progressLocationSearch);
        TextView tvStatus = sheet.findViewById(R.id.tvLocationSearchStatus);
        RecyclerView rvResults = sheet.findViewById(R.id.rvLocationResults);

        boolean usingGps = !weatherRepository.isUsingManualLocation();
        if (tvGpsActivePill != null) {
            tvGpsActivePill.setVisibility(usingGps ? View.VISIBLE : View.GONE);
            if (usingGps) {
                stylePill(tvGpsActivePill, Color.parseColor("#D1FAE5"), Color.parseColor("#065F46"), 10);
            }
        }

        LocationResultAdapter resultAdapter = new LocationResultAdapter(result -> {
            dialog.dismiss();
            selectedDayIndex = 0;
            weatherRepository.setManualLocation(result.lat, result.lon, result.name);
            loadWeather(true);
        });
        rvResults.setLayoutManager(new LinearLayoutManager(this));
        rvResults.setAdapter(resultAdapter);

        cardUseGps.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            dialog.dismiss();
            selectedDayIndex = 0;
            weatherRepository.useLiveGpsLocation();
            if (DeviceLocationProvider.hasLocationPermission(this)) {
                resolveGpsAndLoadWeather(true);
            } else {
                loadWeather(true);
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                cancelPendingSearch();
                String query = s != null ? s.toString().trim() : "";
                if (query.length() < 2) {
                    progressSearch.setVisibility(View.GONE);
                    tvStatus.setVisibility(View.GONE);
                    resultAdapter.submitList(new ArrayList<>());
                    return;
                }

                pendingSearchRunnable = () -> {
                    progressSearch.setVisibility(View.VISIBLE);
                    tvStatus.setVisibility(View.GONE);
                    activeSearchCall = weatherRepository.searchLocations(query, new WeatherRepository.LocationSearchCallback() {
                        @Override
                        public void onResults(@NonNull List<WeatherApiModels.LocationSearchResult> results) {
                            if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                            progressSearch.setVisibility(View.GONE);
                            resultAdapter.submitList(results);
                            if (results.isEmpty()) {
                                tvStatus.setText("No matching places found.");
                                tvStatus.setVisibility(View.VISIBLE);
                            } else {
                                tvStatus.setVisibility(View.GONE);
                            }
                        }

                        @Override
                        public void onError(@NonNull String message) {
                            if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                            progressSearch.setVisibility(View.GONE);
                            tvStatus.setText(message);
                            tvStatus.setVisibility(View.VISIBLE);
                        }
                    });
                };
                mainHandler.postDelayed(pendingSearchRunnable, 320L);
            }
        });

        dialog.setOnDismissListener(d -> cancelPendingSearch());
        dialog.show();
    }

    private void cancelPendingSearch() {
        if (pendingSearchRunnable != null) {
            mainHandler.removeCallbacks(pendingSearchRunnable);
            pendingSearchRunnable = null;
        }
        if (activeSearchCall != null) {
            activeSearchCall.cancel();
            activeSearchCall = null;
        }
    }

    private void stylePill(@NonNull TextView view, int bgColor, int textColor, int radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiUtils.dpToPx(this, radiusDp));
        bg.setColor(bgColor);
        view.setBackground(bg);
        view.setTextColor(textColor);
    }

    // ── Location Search Results Adapter ───────────────────────────────────────────────

    private interface OnLocationPickedListener {
        void onLocationPicked(@NonNull WeatherApiModels.LocationSearchResult result);
    }

    private static class LocationResultAdapter extends RecyclerView.Adapter<LocationResultAdapter.LocVH> {
        private final List<WeatherApiModels.LocationSearchResult> items = new ArrayList<>();
        private final OnLocationPickedListener listener;

        LocationResultAdapter(@NonNull OnLocationPickedListener listener) {
            this.listener = listener;
        }

        void submitList(@NonNull List<WeatherApiModels.LocationSearchResult> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public LocVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_weather_location_result, parent, false);
            return new LocVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull LocVH holder, int position) {
            WeatherApiModels.LocationSearchResult r = items.get(position);
            holder.tvName.setText(!TextUtils.isEmpty(r.name) ? r.name : "");

            String region = r.region != null ? r.region.trim() : "";
            String country = r.country != null ? r.country.trim() : "";
            String sub;
            if (!region.isEmpty() && !country.isEmpty() && !region.equalsIgnoreCase(country)) {
                sub = region + ", " + country;
            } else {
                sub = !region.isEmpty() ? region : country;
            }
            holder.tvRegion.setText(sub);
            holder.tvRegion.setVisibility(TextUtils.isEmpty(sub) ? View.GONE : View.VISIBLE);

            holder.row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                listener.onLocationPicked(r);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class LocVH extends RecyclerView.ViewHolder {
            final View row;
            final TextView tvName;
            final TextView tvRegion;

            LocVH(@NonNull View itemView) {
                super(itemView);
                row = itemView.findViewById(R.id.rowLocationResult);
                tvName = itemView.findViewById(R.id.tvLocResultName);
                tvRegion = itemView.findViewById(R.id.tvLocResultRegion);
            }
        }
    }

    // ── Hourly Spray & Micro-climate Adapter ──────────────────────────────────────────

    private interface OnHourClickListener {
        void onHourSelected(@NonNull WeatherApiModels.HourPoint hourPoint, boolean isNow);
    }

    private class HourlyAdapter extends RecyclerView.Adapter<HourlyAdapter.HourVH> {
        private final List<WeatherApiModels.HourPoint> items = new ArrayList<>();
        private final OnHourClickListener listener;
        private int nowPos = -1;
        private int selectedPos = -1;

        HourlyAdapter(@NonNull OnHourClickListener listener) {
            this.listener = listener;
        }

        void submitList(@NonNull List<WeatherApiModels.HourPoint> list, int nowPos, int selectedPos) {
            items.clear();
            items.addAll(list);
            this.nowPos = nowPos;
            this.selectedPos = selectedPos;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public HourVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_weather_hour, parent, false);
            return new HourVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull HourVH holder, int position) {
            WeatherApiModels.HourPoint h = items.get(position);
            boolean isNow = position == nowPos;
            boolean isSelected = position == selectedPos;

            holder.tvTime.setText(isNow ? "Now" : WeatherFormatter.extractShortTime(h.time));
            holder.tvTime.setTextColor(isNow || isSelected ? Color.parseColor("#059669") : Color.parseColor("#64748B"));

            WeatherFormatter.WeatherVisual visual = WeatherFormatter.resolveHourVisual(h);
            holder.tvEmoji.setText(visual.emoji);
            holder.tvTemp.setText(String.format(Locale.US, "%d°", Math.round(h.tempC)));

            if (h.precipMm > 0.05) {
                holder.tvWindRain.setText(String.format(Locale.US, "%.1f mm", h.precipMm));
                holder.tvWindRain.setTextColor(Color.parseColor("#0369A1"));
            } else {
                holder.tvWindRain.setText(String.format(Locale.US, "%.0f km/h", h.windKph));
                holder.tvWindRain.setTextColor(Color.parseColor("#64748B"));
            }

            holder.tvDeltaT.setText(String.format(Locale.US, "ΔT %.1f°", h.deltaT));

            String sprayText = WeatherFormatter.formatSprayStatus(h.spray);
            holder.tvSprayBadge.setText("Poor".equalsIgnoreCase(sprayText) ? "Hold" : sprayText);
            stylePill(
                    holder.tvSprayBadge,
                    WeatherFormatter.resolveSprayBgColor(h.spray),
                    WeatherFormatter.resolveSprayTextColor(h.spray),
                    9
            );

            holder.card.setStrokeColor(Color.parseColor(isSelected ? "#059669" : (isNow ? "#6EE7B7" : "#E2E8F0")));
            holder.card.setStrokeWidth(UiUtils.dpToPx(WeatherActivity.this, isSelected ? 2 : 1));
            holder.card.setCardBackgroundColor(Color.parseColor(isSelected ? "#F0FDF4" : "#FFFFFF"));

            holder.card.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= items.size()) return;
                int prev = selectedPos;
                selectedPos = pos;
                if (prev >= 0 && prev < items.size()) notifyItemChanged(prev);
                notifyItemChanged(pos);
                listener.onHourSelected(items.get(pos), pos == nowPos);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class HourVH extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final TextView tvTime;
            final TextView tvEmoji;
            final TextView tvTemp;
            final TextView tvWindRain;
            final TextView tvDeltaT;
            final TextView tvSprayBadge;

            HourVH(@NonNull View itemView) {
                super(itemView);
                card = itemView.findViewById(R.id.cardWeatherHour);
                tvTime = itemView.findViewById(R.id.tvHourTime);
                tvEmoji = itemView.findViewById(R.id.tvHourEmoji);
                tvTemp = itemView.findViewById(R.id.tvHourTemp);
                tvWindRain = itemView.findViewById(R.id.tvHourWindRain);
                tvDeltaT = itemView.findViewById(R.id.tvHourDeltaT);
                tvSprayBadge = itemView.findViewById(R.id.tvHourSprayBadge);
            }
        }
    }

    // ── 7-Day Forecast Adapter ────────────────────────────────────────────────────────

    private interface OnDayClickListener {
        void onDaySelected(int position);
    }

    private class DailyAdapter extends RecyclerView.Adapter<DailyAdapter.DayVH> {
        private final List<WeatherApiModels.ForecastDay> items = new ArrayList<>();
        private final OnDayClickListener listener;
        private int selectedIndex = 0;
        private double weekMinTemp = 0.0;
        private double weekMaxTemp = 30.0;

        DailyAdapter(@NonNull OnDayClickListener listener) {
            this.listener = listener;
        }

        void submitList(@NonNull List<WeatherApiModels.ForecastDay> list, int selectedIndex) {
            items.clear();
            items.addAll(list);
            this.selectedIndex = selectedIndex;

            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (WeatherApiModels.ForecastDay f : list) {
                if (f != null && f.day != null) {
                    if (f.day.minTempC < min) min = f.day.minTempC;
                    if (f.day.maxTempC > max) max = f.day.maxTempC;
                }
            }
            if (Double.isFinite(min) && Double.isFinite(max)) {
                weekMinTemp = min;
                weekMaxTemp = max;
            }
            notifyDataSetChanged();
        }

        void setSelectedIndex(int index) {
            int prev = this.selectedIndex;
            this.selectedIndex = index;
            if (prev >= 0 && prev < items.size()) notifyItemChanged(prev);
            if (index >= 0 && index < items.size()) notifyItemChanged(index);
        }

        @NonNull
        @Override
        public DayVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_weather_day, parent, false);
            return new DayVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull DayVH holder, int position) {
            WeatherApiModels.ForecastDay item = items.get(position);
            WeatherApiModels.DaySummary day = item.day;
            boolean selected = position == selectedIndex;

            holder.tvDayName.setText(WeatherFormatter.formatDayLabel(item.date, position));
            holder.tvDayDate.setText(WeatherFormatter.formatShortDate(item.date));

            if (day != null) {
                WeatherFormatter.WeatherVisual visual = WeatherFormatter.resolveDayVisual(day);
                holder.tvEmoji.setText(visual.emoji);

                if (day.rainMm >= 0.1) {
                    holder.tvRain.setText(String.format(Locale.US, "%.1f mm", day.rainMm));
                    holder.tvRain.setTextColor(Color.parseColor("#0369A1"));
                } else {
                    holder.tvRain.setText("Dry");
                    holder.tvRain.setTextColor(Color.parseColor("#94A3B8"));
                }

                holder.tvHigh.setText(String.format(Locale.US, "%.0f°", day.maxTempC));
                holder.tvLow.setText(String.format(Locale.US, "%.0f°", day.minTempC));
                holder.tempRangeBar.setRange(day.minTempC, day.maxTempC, weekMinTemp, weekMaxTemp);

                if (day.sprayGoodHours > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%.0fh good", day.sprayGoodHours));
                    stylePill(holder.tvSprayPill, Color.parseColor("#ECFDF5"), Color.parseColor("#047857"), 9);
                } else if (day.sprayMarginalHours > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%.0fh marg.", day.sprayMarginalHours));
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFFBEB"), Color.parseColor("#B45309"), 9);
                } else {
                    holder.tvSprayPill.setText("Hold");
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFF1F2"), Color.parseColor("#BE123C"), 9);
                }
            }

            holder.card.setStrokeColor(Color.parseColor(selected ? "#059669" : "#E2E8F0"));
            holder.card.setStrokeWidth(UiUtils.dpToPx(WeatherActivity.this, selected ? 2 : 1));
            holder.card.setCardBackgroundColor(Color.parseColor(selected ? "#F0FDF4" : "#FFFFFF"));

            holder.card.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION) {
                    listener.onDaySelected(adapterPos);
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class DayVH extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final TextView tvDayName;
            final TextView tvDayDate;
            final TextView tvEmoji;
            final TextView tvRain;
            final TextView tvSprayPill;
            final TempRangeBarView tempRangeBar;
            final TextView tvHigh;
            final TextView tvLow;

            DayVH(@NonNull View itemView) {
                super(itemView);
                card = itemView.findViewById(R.id.cardWeatherDay);
                tvDayName = itemView.findViewById(R.id.tvDayName);
                tvDayDate = itemView.findViewById(R.id.tvDayDate);
                tvEmoji = itemView.findViewById(R.id.tvDayEmoji);
                tvRain = itemView.findViewById(R.id.tvDayRain);
                tvSprayPill = itemView.findViewById(R.id.tvDaySprayPill);
                tempRangeBar = itemView.findViewById(R.id.tempRangeBar);
                tvHigh = itemView.findViewById(R.id.tvDayHighTemp);
                tvLow = itemView.findViewById(R.id.tvDayLowTemp);
            }
        }
    }
}
