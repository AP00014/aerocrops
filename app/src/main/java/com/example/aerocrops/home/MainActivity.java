package com.example.aerocrops.home;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.aerocrops.R;
import com.example.aerocrops.auth.loginPage;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.crops.CropsCatalogActivity;
import com.example.aerocrops.fields.FieldsActivity;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.profile.ProfileActivity;
import com.example.aerocrops.scanner.DiagnosticReportActivity;
import com.example.aerocrops.scanner.RecentScansActivity;
import com.example.aerocrops.scanner.ScannerActivity;
import com.example.aerocrops.tools.FarmingCalculatorActivity;
import com.example.aerocrops.tools.FertilizerCalculatorActivity;
import com.example.aerocrops.tools.PesticideCalculatorActivity;
import com.example.aerocrops.weather.DeviceLocationProvider;
import com.example.aerocrops.weather.WeatherActivity;
import com.example.aerocrops.weather.WeatherApiModels;
import com.example.aerocrops.weather.WeatherRepository;
import com.google.android.material.card.MaterialCardView;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private AeroCropApiService apiService;
    private SessionManager sessionManager;
    private WeatherRepository weatherRepository;
    private DashboardBinder dashboardBinder;
    private DashboardModeController modeController;
    private DashboardModels.ScanRecord latestLeafScan;
    private final Handler weatherRetryHandler = new Handler(Looper.getMainLooper());
    private Runnable weatherRetryRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = ApiClient.getSessionManager(this);
        apiService = ApiClient.getService(this);
        weatherRepository = WeatherRepository.getInstance(this);

        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        dashboardBinder = new DashboardBinder(this);
        modeController = new DashboardModeController(this);

        dashboardBinder.bindCachedProfile(sessionManager);
        bindCachedWeatherPill();
        DeviceLocationProvider.Coordinates quickCoords = DeviceLocationProvider.getLastBestCoordinates(this);
        if (quickCoords != null) {
            weatherRepository.updateDeviceCoordinates(quickCoords.latitude, quickCoords.longitude);
        }
        fetchLiveWeather(false, true);
        setupDashboardInteractions();
        modeController.attach();

        View bottomNav = findViewById(R.id.bottom_nav_bar);
        if (bottomNav != null) {
            bottomNav.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            bottomNav.setBackground(new NotchedBottomNavBackground(this));
        }

        View fabScan = findViewById(R.id.fab_scan);
        if (fabScan != null) {
            fabScan.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, ScannerActivity.class);
                startActivity(intent);
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionManager != null && sessionManager.isLoggedIn()) {
            if (dashboardBinder != null) {
                dashboardBinder.refreshNameFromCache(sessionManager);
            }
            bindCachedWeatherPill();
            fetchLiveWeather(false, true);
            if (!weatherRepository.isUsingManualLocation() && DeviceLocationProvider.hasLocationPermission(this)) {
                DeviceLocationProvider.requestFreshCoordinates(this, 2500L, coords -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (coords != null && weatherRepository.updateDeviceCoordinates(coords.latitude, coords.longitude)) {
                        fetchLiveWeather(true, false);
                    }
                });
            }
            fetchDashboardData();
        }
    }

    @Override
    protected void onDestroy() {
        if (weatherRetryRunnable != null) {
            weatherRetryHandler.removeCallbacks(weatherRetryRunnable);
            weatherRetryRunnable = null;
        }
        if (dashboardBinder != null) {
            dashboardBinder.detach();
        }
        super.onDestroy();
    }

    private void fetchDashboardData() {
        apiService.getDashboard().enqueue(new Callback<ApiResponse<DashboardModels.DashboardData>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<DashboardModels.DashboardData>> call,
                    @NonNull Response<ApiResponse<DashboardModels.DashboardData>> response
            ) {
                if (isFinishing() || isDestroyed()) return;

                if (response.code() == 401) {
                    sessionManager.clear();
                    Toast.makeText(MainActivity.this, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
                    redirectToLogin();
                    return;
                }

                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    DashboardModels.DashboardData data = response.body().data;
                    latestLeafScan = (data.recentLeafScans != null && !data.recentLeafScans.isEmpty())
                            ? data.recentLeafScans.get(0)
                            : null;
                    dashboardBinder.bindDashboard(data, sessionManager);
                } else {
                    String err = ApiResponse.extractErrorMessage(response, "Failed to load dashboard");
                    Toast.makeText(MainActivity.this, err, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<DashboardModels.DashboardData>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(
                        MainActivity.this,
                        "Offline mode: could not reach Cropvix API",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
    }

    private void setupDashboardInteractions() {
        View.OnClickListener openProfile = v -> ProfileActivity.launch(MainActivity.this);
        View navProfile = findViewById(R.id.nav_profile);
        if (navProfile != null) navProfile.setOnClickListener(openProfile);

        View navFields = findViewById(R.id.nav_fields);
        if (navFields != null) {
            navFields.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                RecentScansActivity.launch(MainActivity.this);
            });
        }

        View navCommunity = findViewById(R.id.nav_community);
        if (navCommunity != null) {
            navCommunity.setOnClickListener(v -> Toast.makeText(
                    MainActivity.this,
                    "Cropvix Community coming soon — connect & share crop insights with growers!",
                    Toast.LENGTH_SHORT
            ).show());
        }

        View cardWeather = findViewById(R.id.card_weather);
        if (cardWeather != null) {
            cardWeather.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                WeatherActivity.launch(MainActivity.this);
            });
        }

        View notifications = findViewById(R.id.card_notifications);
        if (notifications != null) {
            notifications.setOnClickListener(v -> FieldAlertsSheet.show(MainActivity.this));
        }

        setupFarmToolsAndCropsDropdowns();

        View seeAllScans = findViewById(R.id.tv_see_all_scans);
        if (seeAllScans != null) {
            seeAllScans.setOnClickListener(v -> RecentScansActivity.launch(MainActivity.this));
        }

        View layoutLeafScans = findViewById(R.id.layout_leaf_scans);
        if (layoutLeafScans != null) {
            layoutLeafScans.setOnClickListener(v -> {
                if (latestLeafScan != null) {
                    DiagnosticReportActivity.launch(MainActivity.this, latestLeafScan);
                } else {
                    RecentScansActivity.launch(MainActivity.this);
                }
            });
        }
    }

    private void setupFarmToolsAndCropsDropdowns() {
        ViewGroup scrollContent = findViewById(R.id.layout_home_scroll_content);
        ViewGroup transitionRoot = scrollContent != null ? scrollContent : findViewById(R.id.layout_leaf_status);
        FastOutSlowInInterpolator ease = new FastOutSlowInInterpolator();

        // ── Farm Tools Card & Horizontal 3-Card Dropdown ──
        MaterialCardView cardFarmTools = findViewById(R.id.card_farm_tools);
        View farmToolsDropdown = findViewById(R.id.card_farm_tools_dropdown);
        ImageView ivToolsChevron = findViewById(R.id.iv_farm_tools_chevron);
        TextView tvToolsToggleLabel = findViewById(R.id.tv_farm_tools_toggle_label);

        View rowFertilizer = findViewById(R.id.row_tool_fertilizer);
        View rowPesticide = findViewById(R.id.row_tool_pesticide);
        View rowFarming = findViewById(R.id.row_tool_farming);

        // ── Select Crop Card & Full-Width 2x3 Card Dropdown ──
        MaterialCardView cardSelectCrop = findViewById(R.id.card_ai_engine);
        View cropsDropdown = findViewById(R.id.layout_crops_dropdown);
        ImageView ivCropsChevron = findViewById(R.id.iv_crops_chevron);
        TextView tvCropsToggleLabel = findViewById(R.id.tv_crops_toggle_label);
        TextView tvCropSubtitle = findViewById(R.id.tv_ai_model_subtitle);

        View chipMaize = findViewById(R.id.crop_chip_maize);
        View chipOnion = findViewById(R.id.crop_chip_onion);
        View chipCassava = findViewById(R.id.crop_chip_cassava);

        Runnable collapseFarmTools = () -> {
            if (farmToolsDropdown != null) farmToolsDropdown.setVisibility(View.GONE);
            if (cardFarmTools != null) {
                cardFarmTools.setStrokeColor(Color.parseColor("#E2E8F0"));
                cardFarmTools.setStrokeWidth(UiUtils.dpToPx(this, 1));
            }
            if (tvToolsToggleLabel != null) tvToolsToggleLabel.setText("Open Tools");
            if (ivToolsChevron != null) {
                ivToolsChevron.animate().rotation(0f).setDuration(200L).setInterpolator(ease).start();
            }
        };

        Runnable collapseCrops = () -> {
            if (cropsDropdown != null) cropsDropdown.setVisibility(View.GONE);
            if (cardSelectCrop != null) {
                cardSelectCrop.setStrokeColor(Color.parseColor("#E2E8F0"));
                cardSelectCrop.setStrokeWidth(UiUtils.dpToPx(this, 1));
            }
            if (tvCropsToggleLabel != null) tvCropsToggleLabel.setText("Browse");
            if (ivCropsChevron != null) {
                ivCropsChevron.animate().rotation(0f).setDuration(200L).setInterpolator(ease).start();
            }
        };

        if (cardFarmTools != null && farmToolsDropdown != null) {
            cardFarmTools.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                boolean expanding = farmToolsDropdown.getVisibility() != View.VISIBLE;

                if (transitionRoot != null) {
                    TransitionManager.endTransitions(transitionRoot);
                    AutoTransition transition = new AutoTransition();
                    transition.setDuration(220L);
                    transition.setInterpolator(ease);
                    TransitionManager.beginDelayedTransition(transitionRoot, transition);
                }

                if (expanding) {
                    collapseCrops.run();
                }

                farmToolsDropdown.setAlpha(1f);
                farmToolsDropdown.setVisibility(expanding ? View.VISIBLE : View.GONE);
                cardFarmTools.setStrokeColor(Color.parseColor(expanding ? "#10B981" : "#E2E8F0"));
                cardFarmTools.setStrokeWidth(UiUtils.dpToPx(this, expanding ? 2 : 1));

                if (tvToolsToggleLabel != null) {
                    tvToolsToggleLabel.setText(expanding ? "Hide Tools" : "Open Tools");
                }
                if (ivToolsChevron != null) {
                    ivToolsChevron.animate()
                            .rotation(expanding ? 180f : 0f)
                            .setDuration(220L)
                            .setInterpolator(ease)
                            .start();
                }
            });
        }

        if (cardSelectCrop != null && cropsDropdown != null) {
            cardSelectCrop.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                boolean expanding = cropsDropdown.getVisibility() != View.VISIBLE;

                if (transitionRoot != null) {
                    TransitionManager.endTransitions(transitionRoot);
                    AutoTransition transition = new AutoTransition();
                    transition.setDuration(220L);
                    transition.setInterpolator(ease);
                    TransitionManager.beginDelayedTransition(transitionRoot, transition);
                }

                if (expanding) {
                    collapseFarmTools.run();
                }

                cropsDropdown.setAlpha(1f);
                cropsDropdown.setVisibility(expanding ? View.VISIBLE : View.GONE);
                cardSelectCrop.setStrokeColor(Color.parseColor(expanding ? "#10B981" : "#E2E8F0"));
                cardSelectCrop.setStrokeWidth(UiUtils.dpToPx(this, expanding ? 2 : 1));

                if (tvCropsToggleLabel != null) {
                    tvCropsToggleLabel.setText(expanding ? "Hide Crops" : "Browse");
                }
                if (ivCropsChevron != null) {
                    ivCropsChevron.animate()
                            .rotation(expanding ? 180f : 0f)
                            .setDuration(220L)
                            .setInterpolator(ease)
                            .start();
                }
            });
        }

        if (rowFertilizer != null) {
            rowFertilizer.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                FertilizerCalculatorActivity.launch(MainActivity.this);
            });
        }

        if (rowPesticide != null) {
            rowPesticide.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                PesticideCalculatorActivity.launch(MainActivity.this);
            });
        }

        if (rowFarming != null) {
            rowFarming.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                FarmingCalculatorActivity.launch(MainActivity.this);
            });
        }

        bindCropCardAction(chipMaize, "Maize", tvCropSubtitle);
        bindCropCardAction(chipOnion, "Onion", tvCropSubtitle);
        bindCropCardAction(chipCassava, "Cassava", tvCropSubtitle);

        View btnSeeMoreCrops = findViewById(R.id.btn_see_more_crops);
        if (btnSeeMoreCrops != null) {
            btnSeeMoreCrops.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                CropsCatalogActivity.launch(MainActivity.this);
            });
        }
    }

    private void bindCropCardAction(View cropCard, String cropName, TextView tvCropSubtitle) {
        if (cropCard == null) return;
        cropCard.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (tvCropSubtitle != null) {
                tvCropSubtitle.setText("Selected: " + cropName);
            }
            ScannerActivity.launchForTargetCrop(MainActivity.this, cropName);
        });
    }

    private void bindCachedWeatherPill() {
        if (weatherRepository == null || dashboardBinder == null) return;
        WeatherApiModels.AgricultureResponse cached = weatherRepository.getCachedForecast();
        if (cached != null) {
            dashboardBinder.bindAgricultureWeatherPill(cached);
        } else {
            dashboardBinder.showWeatherPillLoading();
        }
    }

    private void fetchLiveWeather(boolean forceRefresh, boolean allowRetry) {
        if (weatherRepository == null) return;
        if (weatherRepository.getCachedForecast() == null && dashboardBinder != null) {
            dashboardBinder.showWeatherPillLoading();
        }
        weatherRepository.fetchForecast(forceRefresh, new WeatherRepository.WeatherCallback() {
            @Override
            public void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data) {
                if (isFinishing() || isDestroyed()) return;
                if (dashboardBinder != null) {
                    dashboardBinder.bindAgricultureWeatherPill(data);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) return;
                if (weatherRepository.getCachedForecast() != null) return;
                if (allowRetry) {
                    if (weatherRetryRunnable != null) {
                        weatherRetryHandler.removeCallbacks(weatherRetryRunnable);
                    }
                    weatherRetryRunnable = () -> {
                        weatherRetryRunnable = null;
                        if (!isFinishing() && !isDestroyed()) {
                            fetchLiveWeather(true, false);
                        }
                    };
                    weatherRetryHandler.postDelayed(weatherRetryRunnable, 2000L);
                } else if (dashboardBinder != null) {
                    dashboardBinder.bindWeatherPillOffline();
                }
            }
        });
    }

    private void redirectToLogin() {
        Intent intent = new Intent(MainActivity.this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
