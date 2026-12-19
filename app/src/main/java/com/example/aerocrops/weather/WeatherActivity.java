package com.example.aerocrops.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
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
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;

/**
 * Sunlit Botanical Agricultural Weather & Spray Advisory screen powered by live WeatherAPI
 * /v1/agriculture.json and /v1/search.json endpoints.
 */
public class WeatherActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        Intent intent = new Intent(context, WeatherActivity.class);
        Bundle options = ActivityOptionsCompat.makeCustomAnimation(
                context,
                R.anim.weather_enter_left_to_right,
                R.anim.weather_exit_to_right
        ).toBundle();
        context.startActivity(intent, options);
    }

    private static final class CropMedallionHolder {
        final String cropKey;
        final View root;
        final View circle;
        final TextView emoji;
        final TextView label;

        CropMedallionHolder(String cropKey, View root, View circle, TextView emoji, TextView label) {
            this.cropKey = cropKey;
            this.root = root;
            this.circle = circle;
            this.emoji = emoji;
            this.label = label;
        }
    }

    private WeatherRepository weatherRepository;
    private SessionManager sessionManager;
    @Nullable
    private WeatherApiModels.AgricultureResponse currentResponse;
    private int selectedDayIndex = 0;
    private String selectedCrop = WeatherRepository.DEFAULT_CROP;
    private final List<String> activeCropKeys = new ArrayList<>();
    private CropWeatherTheme activeTheme = CropWeatherTheme.forKey(WeatherRepository.DEFAULT_CROP);
    private int requestGeneration = 0;
    private boolean hasRevealedContent = false;
    private boolean isCropDrawerOpen = false;
    private boolean drawerFilterAddedOnly = false;
    private String drawerSearchQuery = "";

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
    private View viewWeatherBackdrop;
    private View layoutWeatherForeground;
    @Nullable
    private WeatherBackdropDrawable backdropDrawable;
    private View btnBack;
    private View btnLocation;
    private ImageView ivLocationModeIcon;
    private TextView tvGreeting;
    private TextView tvTitle;
    private View btnRefresh;
    private ImageView ivRefresh;
    private LinearProgressIndicator progressWeather;
    private CircularProgressIndicator progressWeatherCircular;

    private View layoutLoading;
    private View layoutEmptyError;
    private View cardEmptyError;
    private TextView tvEmptyErrorMessage;
    private View btnEmptyRetry;
    private View btnEmptyPickLocation;

    private NestedScrollView scrollWeather;
    private View cardError;
    private View layoutWeatherErrorInner;
    private TextView tvError;
    private View btnRetry;

    private ImageView ivHeroCropArtwork;
    private TextView tvHeroTemp;
    private TextView tvHeroEmoji;
    private TextView tvHeroRegion;
    private TextView tvHeroConditionAndHl;

    private View[] metricPills;
    private View[] metricIconCircles;
    private TextView[] metricLabels;
    private TextView tvHeroDewpoint;
    private TextView tvHeroHumidity;
    private TextView tvHeroWind;
    private TextView tvHeroRainToday;

    private TextView tvCropParamsMeta;
    private HorizontalScrollView scrollCropChips;
    private LinearLayout layoutCropChips;
    private final List<CropMedallionHolder> cropMedallions = new ArrayList<>();
    @Nullable
    private View seeMoreCircleView;
    @Nullable
    private TextView seeMoreIconView;
    @Nullable
    private TextView seeMoreLabelView;

    // Right-half slide-in crop catalog & editor drawer
    private View overlayCropDrawer;
    private View viewCropDrawerScrim;
    private View panelCropDrawer;
    private TextView tvDrawerActiveCount;
    private View btnCloseCropDrawer;
    private View layoutDrawerSearch;
    private EditText etDrawerCropSearch;
    private View btnClearDrawerSearch;
    private TextView tabDrawerAll;
    private TextView tabDrawerAdded;
    private RecyclerView rvDrawerCrops;
    private TextView btnDrawerDone;
    private CropDrawerAdapter cropDrawerAdapter;

    private View cardFieldAdvisory;
    private View viewAdvisoryDivider;
    private View viewAdvisoryDot;
    private TextView tvAdvisoryHeadline;
    private TextView tvAdvisoryDetail;
    private TextView tvHeroSprayBadge;
    private TextView tvFieldWatchout;
    private TextView tvHeroDeltaT;

    private TextView tvHourlySpraySummary;
    private RecyclerView rvHourly;
    private HourlyAdapter hourlyAdapter;
    private View cardHourDetail;
    private TextView tvSelectedHourTitle;
    private TextView tvSelectedHourMetrics;

    private View[] agroCards;
    private TextView[] agroLabels;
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
        sessionManager = ApiClient.getSessionManager(this);
        activeCropKeys.clear();
        activeCropKeys.addAll(weatherRepository.getActiveCropKeys());
        selectedCrop = weatherRepository.getSelectedCrop();
        if (!activeCropKeys.contains(selectedCrop)) {
            if (CropWeatherTheme.exists(selectedCrop)) {
                activeCropKeys.add(0, selectedCrop);
                weatherRepository.saveActiveCropKeys(activeCropKeys);
            } else {
                selectedCrop = activeCropKeys.get(0);
                weatherRepository.setSelectedCrop(selectedCrop);
            }
        }

        bindViews();
        bindGreetingHeader();
        applyInsets();
        setupBackNavigation();
        setupLists();
        setupCropDrawer();
        buildCropMedallions();
        applyCropTheme(CropWeatherTheme.forKey(selectedCrop), false);
        scrollActiveCropIntoView();
        wireInteractions();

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
        setForegroundBlur(false);
        super.onDestroy();
    }

    private void bindGreetingHeader() {
        if (tvGreeting == null) return;
        String fullName = sessionManager != null ? sessionManager.getFullName() : null;
        String firstName = "";
        if (!TextUtils.isEmpty(fullName)) {
            String trimmed = fullName.trim();
            if (!"AeroCrop Pilot".equalsIgnoreCase(trimmed)
                    && !"Cropvix Pilot".equalsIgnoreCase(trimmed)
                    && !"Farmvix Pilot".equalsIgnoreCase(trimmed)) {
                int sp = trimmed.indexOf(' ');
                firstName = sp > 0 ? trimmed.substring(0, sp) : trimmed;
            }
        }
        if (!firstName.isEmpty()) {
            SpannableStringBuilder ssb = new SpannableStringBuilder("Hello, ");
            ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#6B655D")), 0, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int start = ssb.length();
            ssb.append(firstName);
            ssb.setSpan(new StyleSpan(Typeface.BOLD), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#111827")), start, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvGreeting.setText(ssb);
        } else {
            tvGreeting.setText("Field Weather");
            tvGreeting.setTypeface(null, Typeface.BOLD);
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
        viewWeatherBackdrop = findViewById(R.id.viewWeatherBackdrop);
        layoutWeatherForeground = findViewById(R.id.layoutWeatherForeground);
        btnBack = findViewById(R.id.btnWeatherBack);
        btnLocation = findViewById(R.id.btnWeatherLocation);
        ivLocationModeIcon = findViewById(R.id.ivLocationModeIcon);
        tvGreeting = findViewById(R.id.tvWeatherGreeting);
        tvTitle = findViewById(R.id.tvWeatherTitle);
        btnRefresh = findViewById(R.id.btnWeatherRefresh);
        ivRefresh = findViewById(R.id.ivWeatherRefresh);
        progressWeather = findViewById(R.id.progressWeather);
        progressWeatherCircular = findViewById(R.id.progressWeatherCircular);

        layoutLoading = findViewById(R.id.layoutWeatherLoading);
        layoutEmptyError = findViewById(R.id.layoutWeatherEmptyError);
        cardEmptyError = findViewById(R.id.cardWeatherEmptyError);
        tvEmptyErrorMessage = findViewById(R.id.tvWeatherEmptyErrorMessage);
        btnEmptyRetry = findViewById(R.id.btnWeatherEmptyRetry);
        btnEmptyPickLocation = findViewById(R.id.btnWeatherEmptyPickLocation);

        scrollWeather = findViewById(R.id.scrollWeather);
        cardError = findViewById(R.id.cardWeatherError);
        layoutWeatherErrorInner = findViewById(R.id.layoutWeatherErrorInner);
        tvError = findViewById(R.id.tvWeatherError);
        btnRetry = findViewById(R.id.btnWeatherRetry);

        ivHeroCropArtwork = findViewById(R.id.ivHeroWheatArtwork);
        tvHeroTemp = findViewById(R.id.tvHeroTemp);
        tvHeroEmoji = findViewById(R.id.tvHeroEmoji);
        tvHeroRegion = findViewById(R.id.tvHeroRegion);
        tvHeroConditionAndHl = findViewById(R.id.tvHeroConditionAndHl);

        metricPills = new View[]{
                findViewById(R.id.pillWeatherDewpoint),
                findViewById(R.id.pillWeatherHumidity),
                findViewById(R.id.pillWeatherWind),
                findViewById(R.id.pillWeatherRain)
        };
        metricIconCircles = new View[]{
                findViewById(R.id.iconCircleDewpoint),
                findViewById(R.id.iconCircleHumidity),
                findViewById(R.id.iconCircleWind),
                findViewById(R.id.iconCircleRain)
        };
        metricLabels = new TextView[]{
                findViewById(R.id.tvLabelDewpoint),
                findViewById(R.id.tvLabelHumidity),
                findViewById(R.id.tvLabelWind),
                findViewById(R.id.tvLabelRain)
        };
        tvHeroDewpoint = findViewById(R.id.tvHeroDewpoint);
        tvHeroHumidity = findViewById(R.id.tvHeroHumidity);
        tvHeroWind = findViewById(R.id.tvHeroWind);
        tvHeroRainToday = findViewById(R.id.tvHeroRainToday);

        tvCropParamsMeta = findViewById(R.id.tvCropParamsMeta);
        scrollCropChips = findViewById(R.id.scrollCropChips);
        layoutCropChips = findViewById(R.id.layoutWeatherCropChips);

        cardFieldAdvisory = findViewById(R.id.cardFieldAdvisory);
        viewAdvisoryDivider = findViewById(R.id.viewAdvisoryDivider);
        viewAdvisoryDot = findViewById(R.id.viewAdvisoryDot);
        tvAdvisoryHeadline = findViewById(R.id.tvAdvisoryHeadline);
        tvAdvisoryDetail = findViewById(R.id.tvAdvisoryDetail);
        tvHeroSprayBadge = findViewById(R.id.tvHeroSprayBadge);
        tvFieldWatchout = findViewById(R.id.tvFieldWatchout);
        tvHeroDeltaT = findViewById(R.id.tvHeroDeltaT);

        tvHourlySpraySummary = findViewById(R.id.tvHourlySpraySummary);
        rvHourly = findViewById(R.id.rvHourlyWeather);
        cardHourDetail = findViewById(R.id.cardHourDetail);
        tvSelectedHourTitle = findViewById(R.id.tvSelectedHourTitle);
        tvSelectedHourMetrics = findViewById(R.id.tvSelectedHourMetrics);

        agroCards = new View[]{
                findViewById(R.id.cardAgroGdd),
                findViewById(R.id.cardAgroWater),
                findViewById(R.id.cardAgroDisease),
                findViewById(R.id.cardAgroStress)
        };
        agroLabels = new TextView[]{
                findViewById(R.id.tvLabelAgroGdd),
                findViewById(R.id.tvLabelAgroWater),
                findViewById(R.id.tvLabelAgroDisease),
                findViewById(R.id.tvLabelAgroStress)
        };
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

        overlayCropDrawer = findViewById(R.id.overlayCropDrawer);
        viewCropDrawerScrim = findViewById(R.id.viewCropDrawerScrim);
        panelCropDrawer = findViewById(R.id.panelCropDrawer);
        tvDrawerActiveCount = findViewById(R.id.tvDrawerActiveCount);
        btnCloseCropDrawer = findViewById(R.id.btnCloseCropDrawer);
        layoutDrawerSearch = findViewById(R.id.layoutDrawerSearch);
        etDrawerCropSearch = findViewById(R.id.etDrawerCropSearch);
        btnClearDrawerSearch = findViewById(R.id.btnClearDrawerSearch);
        tabDrawerAll = findViewById(R.id.tabDrawerAll);
        tabDrawerAdded = findViewById(R.id.tabDrawerAdded);
        rvDrawerCrops = findViewById(R.id.rvDrawerCrops);
        btnDrawerDone = findViewById(R.id.btnDrawerDone);
    }

    private void applyInsets() {
        if (rootWeather == null) return;
        final int drawerPadH = UiUtils.dpToPx(this, 14);
        final int drawerPadV = UiUtils.dpToPx(this, 16);
        ViewCompat.setOnApplyWindowInsetsListener(rootWeather, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            if (layoutWeatherForeground != null) {
                layoutWeatherForeground.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            if (panelCropDrawer != null) {
                panelCropDrawer.setPadding(
                        drawerPadH,
                        drawerPadV + bars.top,
                        drawerPadH + bars.right,
                        drawerPadV + bars.bottom
                );
            }
            return insets;
        });
    }

    private void setForegroundBlur(boolean blurred) {
        if (layoutWeatherForeground == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (blurred) {
                float radius = 16f * getResources().getDisplayMetrics().density;
                layoutWeatherForeground.setRenderEffect(
                        RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                );
            } else {
                layoutWeatherForeground.setRenderEffect(null);
            }
        }
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isCropDrawerOpen) {
                    closeCropDrawer();
                    return;
                }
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

    private void buildCropMedallions() {
        if (layoutCropChips == null) return;
        layoutCropChips.removeAllViews();
        cropMedallions.clear();
        seeMoreCircleView = null;
        seeMoreIconView = null;
        seeMoreLabelView = null;

        LayoutInflater inflater = LayoutInflater.from(this);
        for (String cropKey : activeCropKeys) {
            final CropWeatherTheme theme = CropWeatherTheme.forKey(cropKey);
            View item = inflater.inflate(R.layout.item_weather_crop_medallion, layoutCropChips, false);
            View circle = item.findViewById(R.id.frameCropMedallionCircle);
            TextView emoji = item.findViewById(R.id.tvCropMedallionEmoji);
            TextView label = item.findViewById(R.id.tvCropMedallionLabel);

            emoji.setText(theme.catalogEmoji);
            label.setText(theme.label);

            item.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                selectCropAndAnalyze(theme);
            });

            layoutCropChips.addView(item);
            cropMedallions.add(new CropMedallionHolder(theme.key, item, circle, emoji, label));
        }

        // Append "See more" circular medallion at the end to slide open the right-half catalog drawer
        View seeMoreItem = inflater.inflate(R.layout.item_weather_crop_medallion, layoutCropChips, false);
        seeMoreCircleView = seeMoreItem.findViewById(R.id.frameCropMedallionCircle);
        seeMoreIconView = seeMoreItem.findViewById(R.id.tvCropMedallionEmoji);
        seeMoreLabelView = seeMoreItem.findViewById(R.id.tvCropMedallionLabel);

        if (seeMoreIconView != null) {
            seeMoreIconView.setText("+");
            seeMoreIconView.setTextSize(24f);
            seeMoreIconView.setTypeface(null, Typeface.BOLD);
        }
        if (seeMoreLabelView != null) {
            seeMoreLabelView.setText("See more");
            seeMoreLabelView.setTypeface(null, Typeface.BOLD);
        }
        seeMoreItem.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            openCropDrawer();
        });
        layoutCropChips.addView(seeMoreItem);

        refreshCropMedallionStyles();
    }

    private void selectCropAndAnalyze(@NonNull CropWeatherTheme theme) {
        if (!activeCropKeys.contains(theme.key)) {
            activeCropKeys.add(theme.key);
            weatherRepository.saveActiveCropKeys(activeCropKeys);
            buildCropMedallions();
        }
        if (!theme.key.equalsIgnoreCase(selectedCrop)) {
            selectedCrop = theme.key;
            weatherRepository.setSelectedCrop(selectedCrop);
            applyCropTheme(theme, true);
            scrollActiveCropIntoView();
            loadWeather(true);
        } else {
            scrollActiveCropIntoView();
        }
    }

    private void setupCropDrawer() {
        if (panelCropDrawer != null) {
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int drawerW = Math.max(UiUtils.dpToPx(this, 200), Math.round(screenW * 0.54f));
            ViewGroup.LayoutParams lp = panelCropDrawer.getLayoutParams();
            if (lp != null) {
                lp.width = drawerW;
                panelCropDrawer.setLayoutParams(lp);
            }
        }

        cropDrawerAdapter = new CropDrawerAdapter(
                theme -> {
                    selectCropAndAnalyze(theme);
                    closeCropDrawer();
                },
                this::toggleCropInActiveStrip
        );
        if (rvDrawerCrops != null) {
            rvDrawerCrops.setLayoutManager(new LinearLayoutManager(this));
            rvDrawerCrops.setAdapter(cropDrawerAdapter);
        }

        if (viewCropDrawerScrim != null) {
            viewCropDrawerScrim.setOnClickListener(v -> closeCropDrawer());
        }
        if (btnCloseCropDrawer != null) {
            btnCloseCropDrawer.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                closeCropDrawer();
            });
        }
        if (btnDrawerDone != null) {
            btnDrawerDone.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                closeCropDrawer();
            });
        }
        if (tabDrawerAll != null) {
            tabDrawerAll.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                drawerFilterAddedOnly = false;
                refreshDrawerUi();
            });
        }
        if (tabDrawerAdded != null) {
            tabDrawerAdded.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                drawerFilterAddedOnly = true;
                refreshDrawerUi();
            });
        }
        if (btnClearDrawerSearch != null) {
            btnClearDrawerSearch.setOnClickListener(v -> {
                if (etDrawerCropSearch != null) etDrawerCropSearch.setText("");
            });
        }
        if (etDrawerCropSearch != null) {
            etDrawerCropSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    drawerSearchQuery = s != null ? s.toString().trim() : "";
                    if (btnClearDrawerSearch != null) {
                        btnClearDrawerSearch.setVisibility(TextUtils.isEmpty(drawerSearchQuery) ? View.GONE : View.VISIBLE);
                    }
                    refreshDrawerUi();
                }
            });
        }
        refreshDrawerUi();
    }

    private void toggleCropInActiveStrip(@NonNull CropWeatherTheme theme) {
        if (activeCropKeys.contains(theme.key)) {
            if (activeCropKeys.size() <= 1) {
                Toast.makeText(this, "Keep at least one crop model", Toast.LENGTH_SHORT).show();
                return;
            }
            activeCropKeys.remove(theme.key);
            weatherRepository.saveActiveCropKeys(activeCropKeys);
            boolean removedSelected = theme.key.equalsIgnoreCase(selectedCrop);
            if (removedSelected) {
                selectedCrop = activeCropKeys.get(0);
                weatherRepository.setSelectedCrop(selectedCrop);
                CropWeatherTheme nextTheme = CropWeatherTheme.forKey(selectedCrop);
                buildCropMedallions();
                applyCropTheme(nextTheme, true);
                loadWeather(true);
            } else {
                buildCropMedallions();
            }
        } else {
            activeCropKeys.add(theme.key);
            weatherRepository.saveActiveCropKeys(activeCropKeys);
            buildCropMedallions();
        }
        refreshDrawerUi();
    }

    private void openCropDrawer() {
        if (overlayCropDrawer == null || panelCropDrawer == null || isCropDrawerOpen) return;
        isCropDrawerOpen = true;
        refreshDrawerUi();
        styleDrawerSurface();

        int drawerW = panelCropDrawer.getLayoutParams() != null && panelCropDrawer.getLayoutParams().width > 0
                ? panelCropDrawer.getLayoutParams().width
                : Math.round(getResources().getDisplayMetrics().widthPixels * 0.54f);

        overlayCropDrawer.setVisibility(View.VISIBLE);
        setForegroundBlur(true);
        if (viewCropDrawerScrim != null) {
            viewCropDrawerScrim.animate().cancel();
            viewCropDrawerScrim.setAlpha(0f);
            viewCropDrawerScrim.animate()
                    .alpha(1f)
                    .setDuration(240L)
                    .start();
        }
        panelCropDrawer.animate().cancel();
        panelCropDrawer.setTranslationX(drawerW);
        panelCropDrawer.animate()
                .translationX(0f)
                .setDuration(280L)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();
    }

    private void closeCropDrawer() {
        if (overlayCropDrawer == null || panelCropDrawer == null || !isCropDrawerOpen) return;
        isCropDrawerOpen = false;
        hideDrawerKeyboard();
        setForegroundBlur(false);

        int drawerW = panelCropDrawer.getWidth() > 0
                ? panelCropDrawer.getWidth()
                : Math.round(getResources().getDisplayMetrics().widthPixels * 0.54f);

        if (viewCropDrawerScrim != null) {
            viewCropDrawerScrim.animate().cancel();
            viewCropDrawerScrim.animate()
                    .alpha(0f)
                    .setDuration(200L)
                    .start();
        }
        panelCropDrawer.animate().cancel();
        panelCropDrawer.animate()
                .translationX(drawerW)
                .setDuration(230L)
                .setInterpolator(new FastOutSlowInInterpolator())
                .withEndAction(() -> {
                    if (!isCropDrawerOpen && overlayCropDrawer != null) {
                        overlayCropDrawer.setVisibility(View.GONE);
                    }
                })
                .start();
    }

    private void hideDrawerKeyboard() {
        if (etDrawerCropSearch == null) return;
        etDrawerCropSearch.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etDrawerCropSearch.getWindowToken(), 0);
        }
    }

    private void styleDrawerSurface() {
        float density = getResources().getDisplayMetrics().density;
        float leftRadius = UiUtils.dpToPx(this, 28);

        if (panelCropDrawer != null) {
            panelCropDrawer.setBackground(GlassSurfaceDrawable.drawerPanel(
                    activeTheme.cardBg,
                    activeTheme.cardStroke,
                    leftRadius,
                    density
            ));
        }

        if (layoutDrawerSearch != null) {
            layoutDrawerSearch.setBackground(GlassSurfaceDrawable.secondaryTile(
                    Color.WHITE,
                    activeTheme.cardStroke,
                    UiUtils.dpToPx(this, 20),
                    density
            ));
        }

        if (btnDrawerDone != null) {
            GlassSurfaceDrawable doneBg = new GlassSurfaceDrawable.Builder(GlassSurfaceDrawable.Shape.ROUNDED_RECT)
                    .cornerRadius(UiUtils.dpToPx(this, 20))
                    .fillGradient(
                            GlassSurfaceDrawable.blendTowardsWhite(activeTheme.accentPrimary, 0.08f),
                            activeTheme.accentPrimary
                    )
                    .sheenTop(GlassSurfaceDrawable.withAlpha(Color.WHITE, 44))
                    .specularRim(
                            GlassSurfaceDrawable.withAlpha(Color.WHITE, 145),
                            GlassSurfaceDrawable.withAlpha(Color.WHITE, 36),
                            Color.TRANSPARENT,
                            Math.max(1f, density * 0.9f)
                    )
                    .build();
            btnDrawerDone.setBackground(GlassSurfaceDrawable.wrapWithRipple(
                    doneBg,
                    GlassSurfaceDrawable.withAlpha(Color.WHITE, 52)
            ));
        }

        styleDrawerFilterTabs();
    }

    private void styleDrawerFilterTabs() {
        float density = getResources().getDisplayMetrics().density;
        float radius = UiUtils.dpToPx(this, 16);
        if (tabDrawerAll != null) {
            tabDrawerAll.setText("All (" + CropWeatherTheme.ALL.length + ")");
            GlassSurfaceDrawable bg;
            if (!drawerFilterAddedOnly) {
                bg = GlassSurfaceDrawable.selectedCard(
                        activeTheme.iconCircleBg,
                        activeTheme.accentPrimary,
                        activeTheme.cardStroke,
                        radius,
                        density
                );
                tabDrawerAll.setTextColor(activeTheme.accentDeep);
                tabDrawerAll.setTypeface(null, Typeface.BOLD);
            } else {
                bg = GlassSurfaceDrawable.secondaryTile(
                        Color.WHITE,
                        activeTheme.cardStroke,
                        radius,
                        density
                );
                tabDrawerAll.setTextColor(activeTheme.mutedText);
                tabDrawerAll.setTypeface(null, Typeface.NORMAL);
            }
            tabDrawerAll.setBackground(GlassSurfaceDrawable.wrapWithRipple(bg, activeTheme.rippleColor));
        }
        if (tabDrawerAdded != null) {
            tabDrawerAdded.setText("My (" + activeCropKeys.size() + ")");
            GlassSurfaceDrawable bg;
            if (drawerFilterAddedOnly) {
                bg = GlassSurfaceDrawable.selectedCard(
                        activeTheme.iconCircleBg,
                        activeTheme.accentPrimary,
                        activeTheme.cardStroke,
                        radius,
                        density
                );
                tabDrawerAdded.setTextColor(activeTheme.accentDeep);
                tabDrawerAdded.setTypeface(null, Typeface.BOLD);
            } else {
                bg = GlassSurfaceDrawable.secondaryTile(
                        Color.WHITE,
                        activeTheme.cardStroke,
                        radius,
                        density
                );
                tabDrawerAdded.setTextColor(activeTheme.mutedText);
                tabDrawerAdded.setTypeface(null, Typeface.NORMAL);
            }
            tabDrawerAdded.setBackground(GlassSurfaceDrawable.wrapWithRipple(bg, activeTheme.rippleColor));
        }
    }

    private void refreshDrawerUi() {
        if (tvDrawerActiveCount != null) {
            tvDrawerActiveCount.setText(activeCropKeys.size() + " active · " + CropWeatherTheme.ALL.length + " catalog");
            tvDrawerActiveCount.setTextColor(activeTheme.mutedText);
        }
        styleDrawerFilterTabs();
        if (cropDrawerAdapter == null) return;

        String q = drawerSearchQuery.toLowerCase(Locale.US);
        List<CropWeatherTheme> filtered = new ArrayList<>();
        if (drawerFilterAddedOnly) {
            for (String key : activeCropKeys) {
                CropWeatherTheme t = CropWeatherTheme.forKey(key);
                if (q.isEmpty() || t.label.toLowerCase(Locale.US).contains(q) || t.key.contains(q)) {
                    filtered.add(t);
                }
            }
        } else {
            // Show active crops first when not searching so editing is super quick, followed by remaining catalog
            for (CropWeatherTheme t : CropWeatherTheme.ALL) {
                if (q.isEmpty() || t.label.toLowerCase(Locale.US).contains(q) || t.key.contains(q)) {
                    filtered.add(t);
                }
            }
        }
        cropDrawerAdapter.submitList(filtered);
    }

    private void applyCropTheme(@NonNull CropWeatherTheme theme, boolean animateHero) {
        activeTheme = theme;
        float density = getResources().getDisplayMetrics().density;

        // 1. Top-to-bottom sunlit botanical canvas with diffused ambient light washes
        backdropDrawable = new WeatherBackdropDrawable(theme);
        if (scrollWeather != null) {
            backdropDrawable.setParallaxOffsetPx(scrollWeather.getScrollY());
        }
        if (viewWeatherBackdrop != null) {
            viewWeatherBackdrop.setBackground(backdropDrawable);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                float diffusionRadius = 18f * density;
                viewWeatherBackdrop.setRenderEffect(
                        RenderEffect.createBlurEffect(diffusionRadius, diffusionRadius, Shader.TileMode.CLAMP)
                );
            }
            if (rootWeather != null) {
                rootWeather.setBackgroundColor(theme.canvasCenter);
            }
        } else if (rootWeather != null) {
            rootWeather.setBackground(backdropDrawable);
        }

        // 2. Hero botanical crop illustration with smooth tactile crossfade
        if (ivHeroCropArtwork != null) {
            if (animateHero) {
                ivHeroCropArtwork.animate().cancel();
                ivHeroCropArtwork.animate()
                        .alpha(0f)
                        .scaleX(0.92f)
                        .scaleY(0.92f)
                        .setDuration(120L)
                        .withEndAction(() -> {
                            ivHeroCropArtwork.setImageResource(theme.heroImageRes);
                            ivHeroCropArtwork.animate()
                                    .alpha(1f)
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(240L)
                                    .setInterpolator(new FastOutSlowInInterpolator())
                                    .start();
                        })
                        .start();
            } else {
                ivHeroCropArtwork.setImageResource(theme.heroImageRes);
                ivHeroCropArtwork.setAlpha(1f);
                ivHeroCropArtwork.setScaleX(1f);
                ivHeroCropArtwork.setScaleY(1f);
            }
        }

        // 3. Top frosted circular buttons & progress indicators
        applyCircleButtonBg(btnBack, theme.cardStroke, theme.rippleColor, density);
        applyCircleButtonBg(btnRefresh, theme.cardStroke, theme.rippleColor, density);

        if (progressWeather != null) {
            progressWeather.setIndicatorColor(theme.accentPrimary);
            progressWeather.setTrackColor(theme.progressTrack);
        }
        if (progressWeatherCircular != null) {
            progressWeatherCircular.setIndicatorColor(theme.accentPrimary);
            progressWeatherCircular.setTrackColor(theme.progressTrack);
        }

        // 4. Secondary translucent 2x2 metric capsules & tinted frosted icon wells
        float pillRadius = UiUtils.dpToPx(this, 30);
        if (metricPills != null) {
            for (View pill : metricPills) {
                if (pill == null) continue;
                pill.setBackground(GlassSurfaceDrawable.secondaryTile(
                        theme.pillBg,
                        theme.cardStroke,
                        pillRadius,
                        density
                ));
            }
        }
        if (metricIconCircles != null) {
            for (View circle : metricIconCircles) {
                if (circle == null) continue;
                circle.setBackground(GlassSurfaceDrawable.circleTintedGlass(
                        theme.iconCircleBg,
                        theme.cardStroke,
                        density,
                        0.75f,
                        false
                ));
            }
        }
        if (metricLabels != null) {
            for (TextView label : metricLabels) {
                if (label != null) label.setTextColor(theme.mutedText);
            }
        }

        // 5. Crop medallions ring & frosted highlights
        refreshCropMedallionStyles();

        // 6. Layered elevation glass surfaces:
        //    - Primary focal glass (higher frost clarity): Field Advisory & Empty Error
        //    - Secondary translucent glass (lighter airy frost): Selected Hour strip & 2x2 Field Conditions
        float primaryRadius = UiUtils.dpToPx(this, 24);
        float stripRadius = UiUtils.dpToPx(this, 20);
        applyPrimaryGlassCard(cardFieldAdvisory, theme.cardBg, theme.cardStroke, primaryRadius, density);
        applyPrimaryGlassCard(cardEmptyError, theme.cardBg, theme.cardStroke, primaryRadius, density);
        applySecondaryGlassTile(cardHourDetail, theme.cardBg, theme.cardStroke, stripRadius, density);
        if (layoutWeatherErrorInner != null) {
            layoutWeatherErrorInner.setBackground(GlassSurfaceDrawable.primaryCard(
                    Color.parseColor("#FFF1F2"),
                    Color.parseColor("#FECDD3"),
                    stripRadius,
                    density
            ));
        }
        if (agroCards != null) {
            for (View card : agroCards) {
                applySecondaryGlassTile(card, theme.cardBg, theme.cardStroke, primaryRadius, density);
            }
        }
        if (agroLabels != null) {
            for (TextView label : agroLabels) {
                if (label != null) label.setTextColor(theme.mutedText);
            }
        }
        if (viewAdvisoryDivider != null) {
            viewAdvisoryDivider.setBackgroundColor(GlassSurfaceDrawable.withAlpha(theme.dividerColor, 175));
        }

        // 7. Accent typography
        if (tvCropParamsMeta != null) tvCropParamsMeta.setTextColor(theme.accentDeep);
        if (tvHeroDeltaT != null) tvHeroDeltaT.setTextColor(theme.accentDeep);
        if (tvSelectedHourTitle != null) tvSelectedHourTitle.setTextColor(theme.accentDeep);
        if (tvHourlySpraySummary != null) tvHourlySpraySummary.setTextColor(theme.mutedText);
        if (tvAgroSelectedDate != null) tvAgroSelectedDate.setTextColor(theme.mutedText);
        if (tvHeroConditionAndHl != null) tvHeroConditionAndHl.setTextColor(theme.mutedText);

        // 8. Refresh hourly, 7-day forecast cards, and right-half crop drawer surface
        if (hourlyAdapter != null) hourlyAdapter.notifyDataSetChanged();
        if (dailyAdapter != null) dailyAdapter.notifyDataSetChanged();
        styleDrawerSurface();
        if (cropDrawerAdapter != null) cropDrawerAdapter.notifyDataSetChanged();
    }

    private void applyCircleButtonBg(@Nullable View view, int strokeColor, int rippleColor, float density) {
        if (view == null) return;
        GlassSurfaceDrawable glass = GlassSurfaceDrawable.circleGlass(
                Color.WHITE,
                strokeColor,
                density,
                204,
                168
        );
        view.setBackground(GlassSurfaceDrawable.wrapWithRipple(glass, rippleColor));
    }

    private void applyPrimaryGlassCard(@Nullable View view, int fillColor, int strokeColor, float radiusPx, float density) {
        if (view == null) return;
        view.setBackground(GlassSurfaceDrawable.primaryCard(fillColor, strokeColor, radiusPx, density));
    }

    private void applySecondaryGlassTile(@Nullable View view, int fillColor, int strokeColor, float radiusPx, float density) {
        if (view == null) return;
        view.setBackground(GlassSurfaceDrawable.secondaryTile(fillColor, strokeColor, radiusPx, density));
    }

    private void refreshCropMedallionStyles() {
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < cropMedallions.size(); i++) {
            CropMedallionHolder h = cropMedallions.get(i);
            boolean active = h.cropKey.equalsIgnoreCase(selectedCrop);
            GlassSurfaceDrawable glass;
            if (active) {
                glass = GlassSurfaceDrawable.circleTintedGlass(
                        activeTheme.iconCircleBg,
                        activeTheme.accentPrimary,
                        density,
                        1.5f,
                        false
                );
                h.label.setTextColor(Color.parseColor("#111827"));
                h.label.setTypeface(null, Typeface.BOLD);
                h.circle.animate().scaleX(1.06f).scaleY(1.06f).setDuration(180L).start();
            } else {
                glass = GlassSurfaceDrawable.circleGlass(
                        activeTheme.cardBg,
                        activeTheme.cardStroke,
                        density,
                        190,
                        152
                );
                h.label.setTextColor(activeTheme.mutedText);
                h.label.setTypeface(null, Typeface.NORMAL);
                h.circle.animate().scaleX(1f).scaleY(1f).setDuration(180L).start();
            }
            h.circle.setBackground(GlassSurfaceDrawable.wrapWithRipple(glass, activeTheme.rippleColor));
        }

        if (seeMoreCircleView != null) {
            GlassSurfaceDrawable moreGlass = GlassSurfaceDrawable.circleTintedGlass(
                    activeTheme.cardSelectedBg,
                    activeTheme.accentPrimary,
                    density,
                    1.5f,
                    true
            );
            seeMoreCircleView.setBackground(GlassSurfaceDrawable.wrapWithRipple(moreGlass, activeTheme.rippleColor));
        }
        if (seeMoreIconView != null) {
            seeMoreIconView.setTextColor(activeTheme.accentDeep);
        }
        if (seeMoreLabelView != null) {
            seeMoreLabelView.setTextColor(activeTheme.accentDeep);
        }
    }

    private void scrollActiveCropIntoView() {
        if (scrollCropChips == null) return;
        for (int i = 0; i < cropMedallions.size(); i++) {
            if (cropMedallions.get(i).cropKey.equalsIgnoreCase(selectedCrop)) {
                final View chip = cropMedallions.get(i).root;
                scrollCropChips.post(() -> {
                    int containerWidth = scrollCropChips.getWidth();
                    if (containerWidth <= 0) return;
                    int chipCenter = chip.getLeft() + (chip.getWidth() / 2);
                    int targetX = Math.max(0, chipCenter - (containerWidth / 2));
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

        if (scrollWeather != null) {
            scrollWeather.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                if (backdropDrawable != null) {
                    backdropDrawable.setParallaxOffsetPx(scrollY);
                }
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

        // Crop model metadata — always honor the user's selectedCrop and never jump back to wheat
        if (data.crop != null) {
            refreshCropMedallionStyles();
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

        // Top Bar Location & Hero Region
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
            if (tvHeroRegion != null) {
                if (!TextUtils.isEmpty(subtitle)) {
                    tvHeroRegion.setText(subtitle);
                    tvHeroRegion.setVisibility(View.VISIBLE);
                } else {
                    tvHeroRegion.setVisibility(View.GONE);
                }
            }
        }

        // Hero Current Conditions + 2x2 Capsule Metrics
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
            if (tvHeroConditionAndHl != null) {
                String hl = (today != null && today.day != null)
                        ? String.format(Locale.US, " · H %.0f° L %.0f°", today.day.maxTempC, today.day.minTempC)
                        : "";
                String localTime = data.location != null ? WeatherFormatter.extractShortTime(data.location.localtime) : "";
                String timePart = !TextUtils.isEmpty(localTime) ? " · " + localTime : "";
                tvHeroConditionAndHl.setText(visual.label + hl + timePart);
            }
            if (tvHeroDewpoint != null) {
                tvHeroDewpoint.setText(String.format(Locale.US, "%.1f°C", currentHour.dewpointC));
            }
            if (tvHeroHumidity != null) {
                tvHeroHumidity.setText(String.format(Locale.US, "%.0f%%", currentHour.humidity));
            }
            if (tvHeroWind != null) {
                tvHeroWind.setText(String.format(Locale.US, "%.0f km/h", currentHour.windKph));
            }
            if (tvHeroDeltaT != null) {
                int nowHr = WeatherFormatter.extractHourOfDay(currentHour.time);
                boolean isNight = nowHr >= 0 && !WeatherFormatter.isDaylightHour(nowHr);
                String deltaStatus = isNight
                        ? (currentHour.deltaT < 2.0 ? "Night dew" : "Overnight")
                        : WeatherFormatter.formatDeltaTStatus(currentHour.deltaT);
                tvHeroDeltaT.setText(String.format(
                        Locale.US,
                        "ΔT %.1f° · %s",
                        currentHour.deltaT,
                        deltaStatus
                ));
            }
        }

        if (today != null && today.day != null && tvHeroRainToday != null) {
            tvHeroRainToday.setText(String.format(Locale.US, "%.1f mm", today.day.rainMm));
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

        WeatherApiModels.ForecastDay nextDay = null;
        if (currentResponse != null
                && currentResponse.forecast != null
                && currentResponse.forecast.forecastday != null
                && dayIndex + 1 < currentResponse.forecast.forecastday.size()) {
            nextDay = currentResponse.forecast.forecastday.get(dayIndex + 1);
        }

        String cropLabel = activeTheme != null ? activeTheme.label : "crop";
        double heatThreshold = (currentResponse != null && currentResponse.crop != null && currentResponse.crop.heatThreshold > 0)
                ? currentResponse.crop.heatThreshold
                : (activeTheme != null ? activeTheme.heatThreshold : 35.0);

        WeatherFormatter.FieldAdvisory advisory = WeatherFormatter.buildFieldIntelligence(
                forecastDay,
                nextDay,
                cropLabel,
                heatThreshold,
                dayIndex == 0,
                localHour
        );
        if (tvAdvisoryHeadline != null) tvAdvisoryHeadline.setText(advisory.headline);
        if (tvAdvisoryDetail != null) {
            tvAdvisoryDetail.setText(advisory.detail);
            tvAdvisoryDetail.setVisibility(TextUtils.isEmpty(advisory.detail) ? View.GONE : View.VISIBLE);
        }
        if (tvHeroSprayBadge != null) {
            tvHeroSprayBadge.setText(advisory.badgeLabel);
            stylePill(
                    tvHeroSprayBadge,
                    WeatherFormatter.resolveAdvisoryBadgeBgColor(advisory.tone),
                    WeatherFormatter.resolveAdvisoryBadgeTextColor(advisory.tone),
                    14
            );
        }
        if (viewAdvisoryDot != null) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(WeatherFormatter.resolveAdvisoryDotColor(advisory.tone));
            viewAdvisoryDot.setBackground(dot);
        }

        WeatherApiModels.DaySummary d = forecastDay.day;
        if (tvFieldWatchout != null) {
            String watchout = !TextUtils.isEmpty(advisory.secondaryInsight)
                    ? advisory.secondaryInsight
                    : WeatherFormatter.buildFieldWatchout(d);
            tvFieldWatchout.setText(watchout);
            tvFieldWatchout.setVisibility(TextUtils.isEmpty(watchout) ? View.GONE : View.VISIBLE);
        }

        if (tvAgroSelectedDate != null) {
            tvAgroSelectedDate.setText(!TextUtils.isEmpty(shortDate) ? dayName + " · " + shortDate : dayName);
        }

        if (d != null) {
            if (tvHourlySpraySummary != null) {
                boolean hasHourly = forecastDay.hour != null && !forecastDay.hour.isEmpty();
                int goodDaylight = hasHourly
                        ? WeatherFormatter.countDaylightSprayHours(forecastDay, "good")
                        : (int) Math.round(d.sprayGoodHours);
                int margDaylight = hasHourly
                        ? WeatherFormatter.countDaylightSprayHours(forecastDay, "marginal")
                        : (int) Math.round(d.sprayMarginalHours);
                String summary;
                if (goodDaylight > 0 && margDaylight > 0) {
                    summary = String.format(Locale.US, "%s · %dh good, %dh marg. (day)", dayName, goodDaylight, margDaylight);
                } else if (goodDaylight > 0) {
                    summary = String.format(Locale.US, "%s · %dh daylight good", dayName, goodDaylight);
                } else if (margDaylight > 0) {
                    summary = String.format(Locale.US, "%s · %dh daylight marg.", dayName, margDaylight);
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
            int hr = WeatherFormatter.extractHourOfDay(hours.get(i).time);
            if (WeatherFormatter.isDaylightHour(hr) && "good".equalsIgnoreCase(hours.get(i).spray)) return i;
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
        int hr = WeatherFormatter.extractHourOfDay(h.time);
        String phrase;
        if (hr >= 0 && !WeatherFormatter.isDaylightHour(hr)) {
            phrase = "Overnight (hold spray)";
        } else {
            String sprayLabel = WeatherFormatter.formatSprayStatus(h.spray);
            phrase = "Poor".equalsIgnoreCase(sprayLabel) ? "Hold spray" : sprayLabel + " spray";
        }
        if (tvSelectedHourTitle != null) {
            tvSelectedHourTitle.setText(timeLabel + " · " + phrase);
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

        float density = getResources().getDisplayMetrics().density;
        View sheetRoot = sheet.findViewById(R.id.layoutWeatherLocationSheet);
        if (sheetRoot != null) {
            sheetRoot.setBackground(GlassSurfaceDrawable.bottomSheetPanel(
                    Color.WHITE,
                    Color.parseColor("#E2E8F0"),
                    UiUtils.dpToPx(this, 28),
                    density
            ));
        }
        View gpsGlassInner = sheet.findViewById(R.id.layoutGpsGlassInner);
        if (gpsGlassInner != null) {
            gpsGlassInner.setBackground(GlassSurfaceDrawable.secondaryTile(
                    Color.parseColor("#F0FDF4"),
                    Color.parseColor("#BBF7D0"),
                    UiUtils.dpToPx(this, 18),
                    density
            ));
        }
        View searchGlassInner = sheet.findViewById(R.id.layoutLocationSearchInner);
        if (searchGlassInner != null) {
            searchGlassInner.setBackground(GlassSurfaceDrawable.secondaryTile(
                    Color.parseColor("#F8FAFC"),
                    Color.parseColor("#E2E8F0"),
                    UiUtils.dpToPx(this, 16),
                    density
            ));
        }
        dialog.setOnShowListener(d -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
            setForegroundBlur(true);
        });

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

        dialog.setOnDismissListener(d -> {
            cancelPendingSearch();
            if (!isCropDrawerOpen) {
                setForegroundBlur(false);
            }
        });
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
        float density = getResources().getDisplayMetrics().density;
        view.setBackground(GlassSurfaceDrawable.statusPill(
                bgColor,
                textColor,
                UiUtils.dpToPx(this, radiusDp),
                density
        ));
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
            holder.tvTime.setTextColor(isNow || isSelected ? activeTheme.accentDeep : activeTheme.mutedText);

            WeatherFormatter.WeatherVisual visual = WeatherFormatter.resolveHourVisual(h);
            holder.tvEmoji.setText(visual.emoji);
            holder.tvTemp.setText(String.format(Locale.US, "%d°", Math.round(h.tempC)));

            if (h.precipMm > 0.05) {
                holder.tvWindRain.setText(String.format(Locale.US, "%.1f mm", h.precipMm));
                holder.tvWindRain.setTextColor(Color.parseColor("#0369A1"));
            } else {
                holder.tvWindRain.setText(String.format(Locale.US, "%.0f km/h", h.windKph));
                holder.tvWindRain.setTextColor(Color.parseColor("#7A7267"));
            }

            holder.tvDeltaT.setText(String.format(Locale.US, "ΔT %.1f°", h.deltaT));

            int hr = WeatherFormatter.extractHourOfDay(h.time);
            if (hr >= 0 && !WeatherFormatter.isDaylightHour(hr)) {
                holder.tvSprayBadge.setText("Night");
                stylePill(
                        holder.tvSprayBadge,
                        Color.parseColor("#F1F5F9"),
                        Color.parseColor("#64748B"),
                        10
                );
            } else {
                String sprayText = WeatherFormatter.formatSprayStatus(h.spray);
                holder.tvSprayBadge.setText("Poor".equalsIgnoreCase(sprayText) ? "Hold" : sprayText);
                stylePill(
                        holder.tvSprayBadge,
                        WeatherFormatter.resolveSprayBgColor(h.spray),
                        WeatherFormatter.resolveSprayTextColor(h.spray),
                        10
                );
            }

            float density = getResources().getDisplayMetrics().density;
            float cornerPx = UiUtils.dpToPx(WeatherActivity.this, 22);
            Drawable hourGlass;
            if (isSelected) {
                hourGlass = GlassSurfaceDrawable.selectedCard(
                        activeTheme.cardSelectedBg,
                        activeTheme.accentPrimary,
                        activeTheme.cardStroke,
                        cornerPx,
                        density
                );
            } else if (isNow) {
                hourGlass = GlassSurfaceDrawable.nowCard(
                        activeTheme.cardBg,
                        activeTheme.accentDeep,
                        activeTheme.cardStroke,
                        cornerPx,
                        density
                );
            } else {
                hourGlass = GlassSurfaceDrawable.secondaryTile(
                        activeTheme.cardBg,
                        activeTheme.cardStroke,
                        cornerPx,
                        density
                );
            }
            if (holder.glassContainer != null) {
                holder.glassContainer.setBackground(hourGlass);
            }
            holder.card.setStrokeWidth(0);
            holder.card.setCardBackgroundColor(Color.TRANSPARENT);
            holder.card.setRippleColor(ColorStateList.valueOf(activeTheme.rippleColor));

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
            final View glassContainer;
            final TextView tvTime;
            final TextView tvEmoji;
            final TextView tvTemp;
            final TextView tvWindRain;
            final TextView tvDeltaT;
            final TextView tvSprayBadge;

            HourVH(@NonNull View itemView) {
                super(itemView);
                card = itemView.findViewById(R.id.cardWeatherHour);
                glassContainer = itemView.findViewById(R.id.layoutWeatherHourGlass);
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
                    holder.tvRain.setTextColor(Color.parseColor("#9C9286"));
                }

                holder.tvHigh.setText(String.format(Locale.US, "%.0f°", day.maxTempC));
                holder.tvLow.setText(String.format(Locale.US, "%.0f°", day.minTempC));
                holder.tempRangeBar.setThemeColors(activeTheme.dividerColor, activeTheme.accentPrimary, activeTheme.accentDeep);
                holder.tempRangeBar.setRange(day.minTempC, day.maxTempC, weekMinTemp, weekMaxTemp);

                boolean hasHourly = item.hour != null && !item.hour.isEmpty();
                int goodDaylight = hasHourly
                        ? WeatherFormatter.countDaylightSprayHours(item, "good")
                        : (int) Math.round(day.sprayGoodHours);
                int margDaylight = hasHourly
                        ? WeatherFormatter.countDaylightSprayHours(item, "marginal")
                        : (int) Math.round(day.sprayMarginalHours);
                if (goodDaylight > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%dh good", goodDaylight));
                    stylePill(holder.tvSprayPill, Color.parseColor("#ECFDF5"), Color.parseColor("#047857"), 10);
                } else if (margDaylight > 0) {
                    holder.tvSprayPill.setText(String.format(Locale.US, "%dh marg.", margDaylight));
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFFBEB"), Color.parseColor("#B45309"), 10);
                } else {
                    holder.tvSprayPill.setText("Hold");
                    stylePill(holder.tvSprayPill, Color.parseColor("#FFF1F2"), Color.parseColor("#BE123C"), 10);
                }
            }

            float density = getResources().getDisplayMetrics().density;
            float cornerPx = UiUtils.dpToPx(WeatherActivity.this, 22);
            Drawable dayGlass = selected
                    ? GlassSurfaceDrawable.selectedCard(
                            activeTheme.cardSelectedBg,
                            activeTheme.accentPrimary,
                            activeTheme.cardStroke,
                            cornerPx,
                            density
                    )
                    : GlassSurfaceDrawable.secondaryTile(
                            activeTheme.cardBg,
                            activeTheme.cardStroke,
                            cornerPx,
                            density
                    );
            if (holder.glassContainer != null) {
                holder.glassContainer.setBackground(dayGlass);
            }
            holder.card.setStrokeWidth(0);
            holder.card.setCardBackgroundColor(Color.TRANSPARENT);
            holder.card.setRippleColor(ColorStateList.valueOf(activeTheme.rippleColor));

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
            final View glassContainer;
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
                glassContainer = itemView.findViewById(R.id.layoutWeatherDayGlass);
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

    // ── Right-Half Crop Catalog & Editor Adapter ──────────────────────────────────────

    private interface OnDrawerCropSelectListener {
        void onSelect(@NonNull CropWeatherTheme theme);
    }

    private interface OnDrawerCropToggleListener {
        void onToggle(@NonNull CropWeatherTheme theme);
    }

    private class CropDrawerAdapter extends RecyclerView.Adapter<CropDrawerAdapter.DrawerCropVH> {
        private final List<CropWeatherTheme> items = new ArrayList<>();
        private final OnDrawerCropSelectListener selectListener;
        private final OnDrawerCropToggleListener toggleListener;

        CropDrawerAdapter(
                @NonNull OnDrawerCropSelectListener selectListener,
                @NonNull OnDrawerCropToggleListener toggleListener
        ) {
            this.selectListener = selectListener;
            this.toggleListener = toggleListener;
        }

        void submitList(@NonNull List<CropWeatherTheme> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public DrawerCropVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_weather_crop_drawer, parent, false);
            return new DrawerCropVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull DrawerCropVH holder, int position) {
            CropWeatherTheme item = items.get(position);
            boolean isAdded = activeCropKeys.contains(item.key);
            boolean isSelected = item.key.equalsIgnoreCase(selectedCrop);
            float density = getResources().getDisplayMetrics().density;
            float rowRadius = UiUtils.dpToPx(WeatherActivity.this, 18);

            // Frosted row surface highlight when currently active on the weather screen
            GlassSurfaceDrawable rowGlass = isSelected
                    ? GlassSurfaceDrawable.selectedCard(
                            item.cardSelectedBg,
                            item.accentPrimary,
                            item.cardStroke,
                            rowRadius,
                            density
                    )
                    : GlassSurfaceDrawable.secondaryTile(
                            Color.WHITE,
                            activeTheme.cardStroke,
                            rowRadius,
                            density
                    );
            holder.row.setBackground(GlassSurfaceDrawable.wrapWithRipple(rowGlass, item.rippleColor));

            // Bespoke tinted frosted circular emoji badge for each crop
            holder.iconFrame.setBackground(GlassSurfaceDrawable.circleTintedGlass(
                    item.iconCircleBg,
                    item.cardStroke,
                    density,
                    0.75f,
                    false
            ));

            holder.tvEmoji.setText(item.catalogEmoji);
            holder.tvName.setText(item.label);
            holder.tvName.setTextColor(isSelected ? item.accentDeep : Color.parseColor("#111827"));
            holder.tvMeta.setText(String.format(Locale.US, "Base %.0f° · Heat %.0f°", item.gddBase, item.heatThreshold));

            // Frosted Add (+) / Remove (−) toggle button
            GlassSurfaceDrawable toggleGlass;
            if (isAdded) {
                holder.btnToggle.setText("−");
                toggleGlass = GlassSurfaceDrawable.circleTintedGlass(
                        Color.parseColor("#FEE2E2"),
                        Color.parseColor("#FCA5A5"),
                        density,
                        0.75f,
                        false
                );
                holder.btnToggle.setTextColor(Color.parseColor("#DC2626"));
            } else {
                holder.btnToggle.setText("+");
                toggleGlass = GlassSurfaceDrawable.circleTintedGlass(
                        item.iconCircleBg,
                        item.cardStroke,
                        density,
                        0.75f,
                        false
                );
                holder.btnToggle.setTextColor(item.accentDeep);
            }
            holder.btnToggle.setBackground(GlassSurfaceDrawable.wrapWithRipple(toggleGlass, item.rippleColor));

            holder.row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                selectListener.onSelect(item);
            });
            holder.btnToggle.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                toggleListener.onToggle(item);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class DrawerCropVH extends RecyclerView.ViewHolder {
            final View row;
            final View iconFrame;
            final TextView tvEmoji;
            final TextView tvName;
            final TextView tvMeta;
            final TextView btnToggle;

            DrawerCropVH(@NonNull View itemView) {
                super(itemView);
                row = itemView.findViewById(R.id.rowDrawerCrop);
                iconFrame = itemView.findViewById(R.id.frameDrawerCropIcon);
                tvEmoji = itemView.findViewById(R.id.tvDrawerCropEmoji);
                tvName = itemView.findViewById(R.id.tvDrawerCropName);
                tvMeta = itemView.findViewById(R.id.tvDrawerCropMeta);
                btnToggle = itemView.findViewById(R.id.btnDrawerCropToggle);
            }
        }
    }
}
