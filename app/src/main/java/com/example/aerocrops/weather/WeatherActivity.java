package com.example.aerocrops.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated Agricultural Weather & Spray Advisory screen powered by WeatherAPI's
 * /v1/agriculture.json endpoint. Enters smoothly from left to right when launched
 * from the top-left weather pill on the Home dashboard.
 */
public class WeatherActivity extends AppCompatActivity {

    private static final String[] CROP_KEYS = {
            "wheat", "maize", "rice", "tomato", "potato",
            "soybean", "barley", "cotton", "sunflower", "grape"
    };

    private static final String[] CROP_LABELS = {
            "🌾 Wheat", "🌽 Maize", "🌾 Rice", "🍅 Tomato", "🥔 Potato",
            "🫘 Soybean", "🌾 Barley", "☁️ Cotton", "🌻 Sunflower", "🍇 Grape"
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
    private boolean hasPlayedEntrance = false;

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
    private View btnRefresh;
    private ImageView ivRefresh;
    private LinearProgressIndicator progressWeather;
    private View cardError;
    private TextView tvError;
    private View btnRetry;

    private TextView tvTitle;
    private TextView tvSubtitle;

    private View cardHero;
    private TextView tvHeroLocation;
    private TextView tvHeroCoordsAndTime;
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

    private TextView tvCropParamsMeta;
    private LinearLayout layoutCropChips;
    private final List<TextView> cropChipViews = new ArrayList<>();

    private TextView tvHourlySectionTitle;
    private TextView tvHourlySpraySummary;
    private RecyclerView rvHourly;
    private HourlyAdapter hourlyAdapter;

    private TextView tvAgroSectionTitle;
    private TextView tvAgroSelectedDate;
    private TextView tvAgroGddDaily;
    private TextView tvAgroGddCumulative;
    private TextView tvAgroWaterBalance;
    private TextView tvAgroEtDetails;
    private TextView tvAgroDiseaseRisk;
    private TextView tvAgroLeafWet;
    private TextView tvAgroChillFrost;
    private TextView tvAgroHeatStress;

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

        // Render cached forecast immediately for zero-jank opening during the left-to-right transition
        WeatherApiModels.AgricultureResponse cached = weatherRepository.getCachedForecast();
        if (cached != null) {
            bindForecast(cached);
        }
        playSubtleContentEntrance();

        if (DeviceLocationProvider.hasLocationPermission(this)) {
            resolveGpsAndLoadWeather(!weatherRepository.isCacheFresh());
        } else {
            loadWeather(!weatherRepository.isCacheFresh());
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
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
        btnRefresh = findViewById(R.id.btnWeatherRefresh);
        ivRefresh = findViewById(R.id.ivWeatherRefresh);
        progressWeather = findViewById(R.id.progressWeather);
        cardError = findViewById(R.id.cardWeatherError);
        tvError = findViewById(R.id.tvWeatherError);
        btnRetry = findViewById(R.id.btnWeatherRetry);

        tvTitle = findViewById(R.id.tvWeatherTitle);
        tvSubtitle = findViewById(R.id.tvWeatherSubtitle);

        cardHero = findViewById(R.id.cardWeatherHero);
        tvHeroLocation = findViewById(R.id.tvHeroLocation);
        tvHeroCoordsAndTime = findViewById(R.id.tvHeroCoordsAndTime);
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

        tvCropParamsMeta = findViewById(R.id.tvCropParamsMeta);
        layoutCropChips = findViewById(R.id.layoutWeatherCropChips);

        tvHourlySectionTitle = findViewById(R.id.tvHourlySectionTitle);
        tvHourlySpraySummary = findViewById(R.id.tvHourlySpraySummary);
        rvHourly = findViewById(R.id.rvHourlyWeather);

        tvAgroSectionTitle = findViewById(R.id.tvAgroSectionTitle);
        tvAgroSelectedDate = findViewById(R.id.tvAgroSelectedDate);
        tvAgroGddDaily = findViewById(R.id.tvAgroGddDaily);
        tvAgroGddCumulative = findViewById(R.id.tvAgroGddCumulative);
        tvAgroWaterBalance = findViewById(R.id.tvAgroWaterBalance);
        tvAgroEtDetails = findViewById(R.id.tvAgroEtDetails);
        tvAgroDiseaseRisk = findViewById(R.id.tvAgroDiseaseRisk);
        tvAgroLeafWet = findViewById(R.id.tvAgroLeafWet);
        tvAgroChillFrost = findViewById(R.id.tvAgroChillFrost);
        tvAgroHeatStress = findViewById(R.id.tvAgroHeatStress);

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
        hourlyAdapter = new HourlyAdapter();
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

        int padH = UiUtils.dpToPx(this, 13);
        int padV = UiUtils.dpToPx(this, 8);
        int gap = UiUtils.dpToPx(this, 8);

        for (int i = 0; i < CROP_KEYS.length; i++) {
            final String cropKey = CROP_KEYS[i];
            TextView chip = new TextView(this);
            chip.setText(CROP_LABELS[i]);
            chip.setTextSize(12f);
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
            } else {
                bg.setColor(Color.WHITE);
                bg.setStroke(stroke, Color.parseColor("#E2E8F0"));
                chip.setTextColor(Color.parseColor("#334155"));
            }
            chip.setBackground(bg);
        }
    }

    private void wireInteractions() {
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                finishWithLeftSlide();
            });
        }

        if (btnRefresh != null) {
            btnRefresh.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (ivRefresh != null) {
                    ivRefresh.animate()
                            .rotationBy(360f)
                            .setDuration(480L)
                            .setInterpolator(new FastOutSlowInInterpolator())
                            .start();
                }
                loadWeather(true);
            });
        }

        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                loadWeather(true);
            });
        }
    }

    private void playSubtleContentEntrance() {
        if (hasPlayedEntrance || cardHero == null) return;
        hasPlayedEntrance = true;
        float shiftPx = UiUtils.dpToPx(this, 10);
        cardHero.setAlpha(0.92f);
        cardHero.setTranslationX(-shiftPx);
        cardHero.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(300L)
                .setStartDelay(90L)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();
    }

    private void loadWeather(boolean forceRefresh) {
        setLoading(true);
        hideError();

        weatherRepository.fetchForecastForCrop(selectedCrop, forceRefresh, new WeatherRepository.WeatherCallback() {
            @Override
            public void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
                hideError();
                bindForecast(data);
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
                showError("Could not refresh weather: " + message);
                if (currentResponse == null) {
                    Toast.makeText(WeatherActivity.this, "Check your connection and try again", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void setLoading(boolean loading) {
        if (progressWeather != null) {
            progressWeather.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void showError(@NonNull String message) {
        if (cardError != null) cardError.setVisibility(View.VISIBLE);
        if (tvError != null) tvError.setText(message);
    }

    private void hideError() {
        if (cardError != null) cardError.setVisibility(View.GONE);
    }

    private void bindForecast(@NonNull WeatherApiModels.AgricultureResponse data) {
        currentResponse = data;

        // Sync selected crop label if API returned crop metadata
        if (data.crop != null && !TextUtils.isEmpty(data.crop.name)) {
            selectedCrop = data.crop.name.toLowerCase(Locale.US).trim();
            refreshCropChipStyles();
            if (tvCropParamsMeta != null) {
                tvCropParamsMeta.setText(String.format(
                        Locale.US,
                        "Kc %.2f • Base %.0f°C • Heat %.0f°C",
                        data.crop.kc,
                        data.crop.gddBase,
                        data.crop.heatThreshold
                ));
            }
        }

        // Top Bar & Hero Location
        if (data.location != null) {
            String city = !TextUtils.isEmpty(data.location.name) ? data.location.name : "Field Station";
            String region = !TextUtils.isEmpty(data.location.region) ? data.location.region : data.location.country;
            String fullPlace = !TextUtils.isEmpty(region) ? city + ", " + region : city;

            if (tvTitle != null) tvTitle.setText(city);
            if (tvSubtitle != null) {
                tvSubtitle.setText(!TextUtils.isEmpty(data.location.country)
                        ? region + " • " + data.location.country
                        : "Agricultural Weather • 7 Days");
            }
            if (tvHeroLocation != null) tvHeroLocation.setText(fullPlace);
            if (tvHeroCoordsAndTime != null) {
                String latDir = data.location.lat >= 0 ? "N" : "S";
                String lonDir = data.location.lon >= 0 ? "E" : "W";
                String localTime = WeatherFormatter.extractShortTime(data.location.localtime);
                tvHeroCoordsAndTime.setText(String.format(
                        Locale.US,
                        "%.2f°%s, %.2f°%s • Local %s",
                        Math.abs(data.location.lat), latDir,
                        Math.abs(data.location.lon), lonDir,
                        localTime
                ));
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
                tvHeroTemp.setText(String.format(Locale.US, "%d°C", Math.round(currentHour.tempC)));
            }
            if (tvHeroCondition != null) {
                String windNote = String.format(Locale.US, "%s • Gusts %.0f km/h", visual.label, currentHour.gustKph);
                tvHeroCondition.setText(windNote);
            }
            if (tvHeroHumidity != null) {
                tvHeroHumidity.setText(String.format(Locale.US, "%.0f%%", currentHour.humidity));
            }
            if (tvHeroWind != null) {
                tvHeroWind.setText(String.format(Locale.US, "%.0f km/h", currentHour.windKph));
            }
            if (tvHeroDewpoint != null) {
                tvHeroDewpoint.setText(String.format(Locale.US, "%.1f°C", currentHour.dewpointC));
            }
            if (tvHeroDeltaT != null) {
                tvHeroDeltaT.setText(String.format(Locale.US, "%.1f°C", currentHour.deltaT));
            }

            if (tvHeroSprayBadge != null) {
                String sprayStatus = WeatherFormatter.formatSprayStatus(currentHour.spray);
                String reason = !TextUtils.isEmpty(currentHour.sprayReason)
                        ? " (" + WeatherFormatter.formatSprayReason(currentHour.sprayReason) + ")"
                        : "";
                tvHeroSprayBadge.setText("Spray: " + sprayStatus + reason);
                stylePill(
                        tvHeroSprayBadge,
                        WeatherFormatter.resolveSprayBgColor(currentHour.spray),
                        WeatherFormatter.resolveSprayTextColor(currentHour.spray)
                );
            }
        }

        if (today != null && today.day != null) {
            if (tvHeroHighLow != null) {
                tvHeroHighLow.setText(String.format(
                        Locale.US,
                        "H: %.0f°  L: %.0f°",
                        today.day.maxTempC,
                        today.day.minTempC
                ));
            }
            if (tvHeroRainToday != null) {
                tvHeroRainToday.setText(String.format(Locale.US, "Rain: %.1f mm", today.day.rainMm));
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

        if (tvHourlySectionTitle != null) {
            tvHourlySectionTitle.setText("SPRAY WINDOWS • " + dayName.toUpperCase(Locale.US));
        }
        if (tvAgroSectionTitle != null) {
            tvAgroSectionTitle.setText("AGRONOMIC INSIGHTS • " + dayName.toUpperCase(Locale.US));
        }
        if (tvAgroSelectedDate != null) {
            tvAgroSelectedDate.setText(shortDate);
        }

        WeatherApiModels.DaySummary d = forecastDay.day;
        if (d != null) {
            if (tvHourlySpraySummary != null) {
                tvHourlySpraySummary.setText(String.format(
                        Locale.US,
                        "Good: %.0fh • Marginal: %.0fh",
                        d.sprayGoodHours,
                        d.sprayMarginalHours
                ));
            }

            if (tvAgroGddDaily != null) {
                tvAgroGddDaily.setText(String.format(Locale.US, "%.1f", d.gdd));
            }
            if (tvAgroGddCumulative != null) {
                tvAgroGddCumulative.setText(String.format(Locale.US, "Cumulative: %.1f", d.gddCumulative));
            }

            if (tvAgroWaterBalance != null) {
                String sign = d.waterBalanceMm > 0 ? "+" : "";
                tvAgroWaterBalance.setText(String.format(Locale.US, "%s%.2f mm", sign, d.waterBalanceMm));
                tvAgroWaterBalance.setTextColor(d.waterBalanceMm >= 0
                        ? Color.parseColor("#047857")
                        : Color.parseColor("#B45309"));
            }
            if (tvAgroEtDetails != null) {
                tvAgroEtDetails.setText(String.format(
                        Locale.US,
                        "ETc %.2f • ET0 %.2f • Rain %.1f",
                        d.etcMm,
                        d.et0Mm,
                        d.rainMm
                ));
            }

            if (tvAgroDiseaseRisk != null) {
                String risk = !TextUtils.isEmpty(d.diseaseRisk)
                        ? d.diseaseRisk.replace('_', ' ').toUpperCase(Locale.US)
                        : "LOW";
                tvAgroDiseaseRisk.setText(risk + " RISK");
                stylePill(
                        tvAgroDiseaseRisk,
                        WeatherFormatter.resolveDiseaseBgColor(d.diseaseRisk),
                        WeatherFormatter.resolveDiseaseTextColor(d.diseaseRisk)
                );
            }
            if (tvAgroLeafWet != null) {
                String smithLabel = d.smithPeriod > 0 ? "Alert" : "None";
                tvAgroLeafWet.setText(String.format(
                        Locale.US,
                        "Leaf wet: %.0fh • Smith: %s",
                        d.leafWetHours,
                        smithLabel
                ));
            }

            if (tvAgroChillFrost != null) {
                tvAgroChillFrost.setText(String.format(
                        Locale.US,
                        "Chill %.0fh • Frost %.0fh",
                        d.chillHours,
                        d.frostHours + d.hardFrostHours
                ));
            }
            if (tvAgroHeatStress != null) {
                tvAgroHeatStress.setText(String.format(
                        Locale.US,
                        "Heat stress: %.0fh • Hard frost: %.0fh",
                        d.heatStressHours,
                        d.hardFrostHours
                ));
            }
        }

        // Bind hourly timeline and auto-scroll to current hour when inspecting Today
        List<WeatherApiModels.HourPoint> hours = forecastDay.hour != null ? forecastDay.hour : new ArrayList<>();
        int currentHourPosition = -1;
        if (dayIndex == 0 && currentResponse != null && currentResponse.location != null) {
            int localHour = WeatherFormatter.extractHourOfDay(currentResponse.location.localtime);
            for (int i = 0; i < hours.size(); i++) {
                if (WeatherFormatter.extractHourOfDay(hours.get(i).time) == localHour) {
                    currentHourPosition = i;
                    break;
                }
            }
        }
        hourlyAdapter.submitList(hours, currentHourPosition);
        if (rvHourly != null && currentHourPosition > 0) {
            final int scrollTo = Math.max(0, currentHourPosition - 1);
            rvHourly.post(() -> rvHourly.scrollToPosition(scrollTo));
        } else if (rvHourly != null) {
            rvHourly.scrollToPosition(0);
        }
    }

    private void stylePill(@NonNull TextView view, int bgColor, int textColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiUtils.dpToPx(this, 10));
        bg.setColor(bgColor);
        view.setBackground(bg);
        view.setTextColor(textColor);
    }

    // ── Hourly Spray & Micro-climate Adapter ──────────────────────────────────────────

    private class HourlyAdapter extends RecyclerView.Adapter<HourlyAdapter.HourVH> {
        private final List<WeatherApiModels.HourPoint> items = new ArrayList<>();
        private int highlightPos = -1;

        void submitList(@NonNull List<WeatherApiModels.HourPoint> list, int highlightPos) {
            items.clear();
            items.addAll(list);
            this.highlightPos = highlightPos;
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
            boolean isNow = position == highlightPos;

            holder.tvTime.setText(isNow ? "Now" : WeatherFormatter.extractShortTime(h.time));
            holder.tvTime.setTextColor(isNow ? Color.parseColor("#059669") : Color.parseColor("#64748B"));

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
            holder.tvSprayBadge.setText(sprayText);
            stylePill(
                    holder.tvSprayBadge,
                    WeatherFormatter.resolveSprayBgColor(h.spray),
                    WeatherFormatter.resolveSprayTextColor(h.spray)
            );

            holder.card.setStrokeColor(Color.parseColor(isNow ? "#10B981" : "#E2E8F0"));
            holder.card.setStrokeWidth(UiUtils.dpToPx(WeatherActivity.this, isNow ? 2 : 1));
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

        DailyAdapter(@NonNull OnDayClickListener listener) {
            this.listener = listener;
        }

        void submitList(@NonNull List<WeatherApiModels.ForecastDay> list, int selectedIndex) {
            items.clear();
            items.addAll(list);
            this.selectedIndex = selectedIndex;
            notifyDataSetChanged();
        }

        void setSelectedIndex(int index) {
            this.selectedIndex = index;
            notifyDataSetChanged();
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
                holder.tvRain.setText(String.format(Locale.US, "%.1f mm", day.rainMm));
                holder.tvGdd.setText(String.format(Locale.US, "GDD %.1f", day.gdd));
                holder.tvHigh.setText(String.format(Locale.US, "%.0f°", day.maxTempC));
                holder.tvLow.setText(String.format(Locale.US, "%.0f°", day.minTempC));

                double totalUsable = day.sprayGoodHours + day.sprayMarginalHours;
                if (day.sprayGoodHours > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%.0fh good", day.sprayGoodHours));
                    stylePill(holder.tvSprayPill, Color.parseColor("#ECFDF5"), Color.parseColor("#047857"));
                } else if (day.sprayMarginalHours > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%.0fh marg.", day.sprayMarginalHours));
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFFBEB"), Color.parseColor("#B45309"));
                } else {
                    holder.tvSprayPill.setText(totalUsable <= 0 ? "No spray" : "Poor");
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFF1F2"), Color.parseColor("#BE123C"));
                }
            }

            holder.card.setStrokeColor(Color.parseColor(selected ? "#10B981" : "#E2E8F0"));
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
            final TextView tvGdd;
            final TextView tvSprayPill;
            final TextView tvHigh;
            final TextView tvLow;

            DayVH(@NonNull View itemView) {
                super(itemView);
                card = itemView.findViewById(R.id.cardWeatherDay);
                tvDayName = itemView.findViewById(R.id.tvDayName);
                tvDayDate = itemView.findViewById(R.id.tvDayDate);
                tvEmoji = itemView.findViewById(R.id.tvDayEmoji);
                tvRain = itemView.findViewById(R.id.tvDayRain);
                tvGdd = itemView.findViewById(R.id.tvDayGdd);
                tvSprayPill = itemView.findViewById(R.id.tvDaySprayPill);
                tvHigh = itemView.findViewById(R.id.tvDayHighTemp);
                tvLow = itemView.findViewById(R.id.tvDayLowTemp);
            }
        }
    }
}
