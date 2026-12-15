package com.example.aerocrops.home;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.auth.loginPage;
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
        View layoutWelcome = findViewById(R.id.layout_welcome);
        if (layoutWelcome != null) {
            layoutWelcome.postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                layoutWelcome.animate()
                        .alpha(0f)
                        .setDuration(500)
                        .withEndAction(() -> layoutWelcome.setVisibility(View.GONE))
                        .start();
            }, 3500);
        }

        View.OnClickListener openProfile = v -> ProfileActivity.launch(MainActivity.this);
        View avatar = findViewById(R.id.card_profile_avatar);
        View navProfile = findViewById(R.id.nav_profile);
        if (avatar != null) avatar.setOnClickListener(openProfile);
        if (navProfile != null) navProfile.setOnClickListener(openProfile);

        View navFields = findViewById(R.id.nav_fields);
        if (navFields != null) {
            navFields.setOnClickListener(v -> FieldsActivity.launch(MainActivity.this));
        }

        View navMissions = findViewById(R.id.nav_missions);
        if (navMissions != null) {
            navMissions.setOnClickListener(v -> Toast.makeText(
                    MainActivity.this,
                    "Drone missions will be added later — use Scan for phone camera leaf checks.",
                    Toast.LENGTH_SHORT
            ).show());
        }

        View notifications = findViewById(R.id.card_notifications);
        if (notifications != null) {
            notifications.setOnClickListener(v -> FieldAlertsSheet.show(MainActivity.this));
        }

        View cardFarmHealth = findViewById(R.id.card_farm_health);
        if (cardFarmHealth != null) {
            cardFarmHealth.setOnClickListener(v -> FieldsActivity.launch(MainActivity.this));
        }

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

    private void redirectToLogin() {
        Intent intent = new Intent(MainActivity.this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
