package com.example.aerocrops.home;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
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
import com.google.android.material.card.MaterialCardView;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private AeroCropApiService apiService;
    private SessionManager sessionManager;
    private DashboardBinder dashboardBinder;
    private DashboardModeController modeController;
    private DashboardModels.ScanRecord latestLeafScan;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = ApiClient.getSessionManager(this);
        apiService = ApiClient.getService(this);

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
            fetchDashboardData();
        }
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
                        "Offline mode: could not reach AeroCrop API",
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
            navFields.setOnClickListener(v -> FieldsActivity.launch(MainActivity.this));
        }

        View navCommunity = findViewById(R.id.nav_community);
        if (navCommunity != null) {
            navCommunity.setOnClickListener(v -> Toast.makeText(
                    MainActivity.this,
                    "AeroCrop Community coming soon — connect & share crop insights with growers!",
                    Toast.LENGTH_SHORT
            ).show());
        }

        View notifications = findViewById(R.id.card_notifications);
        if (notifications != null) {
            notifications.setOnClickListener(v -> FieldAlertsSheet.show(MainActivity.this));
        }

        setupFarmToolsDropdown();

        View cardAiEngine = findViewById(R.id.card_ai_engine);
        if (cardAiEngine != null) {
            cardAiEngine.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, ScannerActivity.class)));
        }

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

    private void setupFarmToolsDropdown() {
        MaterialCardView cardFarmTools = findViewById(R.id.card_farm_tools);
        View dropdownCard = findViewById(R.id.card_farm_tools_dropdown);
        ImageView ivChevron = findViewById(R.id.iv_farm_tools_chevron);
        TextView tvToggleLabel = findViewById(R.id.tv_farm_tools_toggle_label);
        ViewGroup transitionRoot = findViewById(R.id.layout_leaf_status);

        View rowFertilizer = findViewById(R.id.row_tool_fertilizer);
        View rowPesticide = findViewById(R.id.row_tool_pesticide);
        View rowFarming = findViewById(R.id.row_tool_farming);

        if (cardFarmTools != null && dropdownCard != null) {
            FastOutSlowInInterpolator ease = new FastOutSlowInInterpolator();
            View[] toolCards = new View[]{rowFertilizer, rowPesticide, rowFarming};
            float slideOffsetPx = UiUtils.dpToPx(this, 8);

            cardFarmTools.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                boolean expanding = dropdownCard.getVisibility() != View.VISIBLE;

                if (transitionRoot != null) {
                    AutoTransition transition = new AutoTransition();
                    transition.setDuration(240L);
                    transition.setInterpolator(ease);
                    TransitionManager.beginDelayedTransition(transitionRoot, transition);
                }

                dropdownCard.setVisibility(expanding ? View.VISIBLE : View.GONE);
                cardFarmTools.setStrokeColor(Color.parseColor(expanding ? "#10B981" : "#E2E8F0"));
                cardFarmTools.setStrokeWidth(UiUtils.dpToPx(this, expanding ? 2 : 1));

                if (expanding) {
                    for (int i = 0; i < toolCards.length; i++) {
                        View card = toolCards[i];
                        if (card == null) continue;
                        card.animate().cancel();
                        card.setAlpha(0f);
                        card.setTranslationY(slideOffsetPx);
                        card.animate()
                                .alpha(1f)
                                .translationY(0f)
                                .setStartDelay(i * 45L)
                                .setDuration(220L)
                                .setInterpolator(ease)
                                .start();
                    }
                }

                if (tvToggleLabel != null) {
                    tvToggleLabel.setText(expanding ? "Hide Tools" : "Open Tools");
                }
                if (ivChevron != null) {
                    ivChevron.animate()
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
                FarmToolsBottomSheet.show(MainActivity.this, FarmToolsBottomSheet.ToolType.FERTILIZER);
            });
        }

        if (rowPesticide != null) {
            rowPesticide.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                FarmToolsBottomSheet.show(MainActivity.this, FarmToolsBottomSheet.ToolType.PESTICIDE);
            });
        }

        if (rowFarming != null) {
            rowFarming.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                FarmToolsBottomSheet.show(MainActivity.this, FarmToolsBottomSheet.ToolType.FARMING);
            });
        }
    }

    private void redirectToLogin() {
        Intent intent = new Intent(MainActivity.this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
