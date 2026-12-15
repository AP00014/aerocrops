package com.example.aerocrops.fields;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.DiagnosticReportBinder;
import com.example.aerocrops.scanner.ScannerActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FieldsActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, FieldsActivity.class));
    }

    private AeroCropApiService apiService;
    private SessionManager sessionManager;
    private SectorAdapter adapter;

    private TextView tvFarmTitle;
    private TextView tvStatSectors;
    private TextView tvStatNdvi;
    private TextView tvStatAttention;
    private RecyclerView rvSectors;
    private View layoutLoading;
    private View layoutEmpty;
    private View layoutError;
    private TextView tvError;

    @Nullable
    private String activeFarmId;
    private final List<DashboardModels.SectorRecord> currentSectors = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_fields);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(false);
            insetsController.setAppearanceLightNavigationBars(false);
        }

        View root = findViewById(R.id.rootFields);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        apiService = ApiClient.getService(this);
        sessionManager = ApiClient.getSessionManager(this);

        tvFarmTitle = findViewById(R.id.tvFarmTitle);
        tvStatSectors = findViewById(R.id.tvFieldsStatSectors);
        tvStatNdvi = findViewById(R.id.tvFieldsStatNdvi);
        tvStatAttention = findViewById(R.id.tvFieldsStatAttention);
        rvSectors = findViewById(R.id.rvSectors);
        layoutLoading = findViewById(R.id.layoutFieldsLoading);
        layoutEmpty = findViewById(R.id.layoutFieldsEmpty);
        layoutError = findViewById(R.id.layoutFieldsError);
        tvError = findViewById(R.id.tvFieldsError);

        String cachedFarm = sessionManager.getFarmName();
        if (!TextUtils.isEmpty(cachedFarm) && tvFarmTitle != null) {
            tvFarmTitle.setText(cachedFarm);
        }

        adapter = new SectorAdapter(this, new SectorAdapter.SectorListener() {
            @Override
            public void onScanSector(@NonNull DashboardModels.SectorRecord sector) {
                ScannerActivity.launchForSector(
                        FieldsActivity.this,
                        activeFarmId != null ? activeFarmId : sector.farmId,
                        sector.id,
                        sector.name,
                        sector.cropType
                );
            }

            @Override
            public void onDeleteSector(@NonNull DashboardModels.SectorRecord sector) {
                confirmDeleteSector(sector);
            }
        });
        rvSectors.setLayoutManager(new LinearLayoutManager(this));
        rvSectors.setAdapter(adapter);

        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnFieldsBack), this::finish);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnAddSector), this::showAddSectorDialog);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnEmptyAddSector), this::showAddSectorDialog);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnFieldsRetry), this::loadFarmAndSectors);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadFarmAndSectors();
    }

    private void loadFarmAndSectors() {
        if (currentSectors.isEmpty()) {
            showState(true, false, false);
        }

        activeFarmId = sessionManager.getPrimaryFarmId();
        if (!TextUtils.isEmpty(activeFarmId)) {
            fetchSectors(activeFarmId);
            return;
        }

        apiService.listFarms().enqueue(new Callback<ApiResponse<List<DashboardModels.FarmRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.FarmRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.FarmRecord>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null
                        && !response.body().data.isEmpty()) {
                    DashboardModels.FarmRecord farm = response.body().data.get(0);
                    activeFarmId = farm.id;
                    if (!TextUtils.isEmpty(farm.name) && tvFarmTitle != null) {
                        tvFarmTitle.setText(farm.name);
                    }
                    fetchSectors(farm.id);
                } else {
                    showError(ApiResponse.extractErrorMessage(response, "No farm found for this account."));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<DashboardModels.FarmRecord>>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                showError("Unable to reach AeroCrop Cloud. Check your connection.");
            }
        });
    }

    private void fetchSectors(@NonNull String farmId) {
        apiService.listSectors(farmId).enqueue(new Callback<ApiResponse<List<DashboardModels.SectorRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.SectorRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.SectorRecord>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().success) {
                    currentSectors.clear();
                    if (response.body().data != null) {
                        currentSectors.addAll(response.body().data);
                    }
                    renderSectors();
                } else {
                    showError(ApiResponse.extractErrorMessage(response, "Unable to load field sectors."));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<DashboardModels.SectorRecord>>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                showError("Unable to reach AeroCrop Cloud. Check your connection.");
            }
        });
    }

    private void renderSectors() {
        adapter.setSectors(currentSectors);
        int total = currentSectors.size();
        int attention = 0;
        double ndviSum = 0.0;
        int ndviCount = 0;

        for (DashboardModels.SectorRecord s : currentSectors) {
            if ("attention".equalsIgnoreCase(s.healthStatus) || "critical".equalsIgnoreCase(s.healthStatus)) {
                attention++;
            }
            if (s.latestNdvi != null && s.latestNdvi > 0) {
                ndviSum += s.latestNdvi;
                ndviCount++;
            }
        }

        if (tvStatSectors != null) tvStatSectors.setText(String.valueOf(total));
        if (tvStatAttention != null) tvStatAttention.setText(String.valueOf(attention));
        if (tvStatNdvi != null) {
            tvStatNdvi.setText(ndviCount > 0
                    ? String.format(Locale.US, "%.2f", ndviSum / ndviCount)
                    : "--");
        }

        showState(false, currentSectors.isEmpty(), false);
    }

    private void showAddSectorDialog() {
        if (TextUtils.isEmpty(activeFarmId)) {
            Toast.makeText(this, "Farm details are still loading...", Toast.LENGTH_SHORT).show();
            return;
        }

        int pad = UiUtils.dpToPx(this, 20);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Sector name (e.g., Greenhouse Row 3)");
        etName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        layout.addView(etName);

        EditText etCrop = new EditText(this);
        etCrop.setHint("Crop type (e.g., Tomato, Corn)");
        etCrop.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        layout.addView(etCrop);

        EditText etArea = new EditText(this);
        etArea.setHint("Area in hectares (e.g., 2.5)");
        etArea.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etArea.setText("5.0");
        layout.addView(etArea);

        EditText etGrid = new EditText(this);
        etGrid.setHint("Grid code (optional, e.g., B4)");
        etGrid.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        layout.addView(etGrid);

        new AlertDialog.Builder(this)
                .setTitle("Add Field Sector")
                .setView(layout)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String crop = etCrop.getText().toString().trim();
                    String areaStr = etArea.getText().toString().trim();
                    String grid = etGrid.getText().toString().trim();

                    if (name.length() < 2) {
                        Toast.makeText(this, "Enter a sector name (at least 2 characters)", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double areaHa = 1.0;
                    try {
                        areaHa = Double.parseDouble(areaStr);
                        if (areaHa <= 0) areaHa = 1.0;
                    } catch (NumberFormatException ignored) {
                    }

                    createSector(name, grid, areaHa, TextUtils.isEmpty(crop) ? "General Crop" : crop);
                })
                .show();
    }

    private void createSector(@NonNull String name, @NonNull String gridCode, double areaHa, @NonNull String cropType) {
        if (TextUtils.isEmpty(activeFarmId)) return;
        DashboardModels.CreateSectorRequest req = new DashboardModels.CreateSectorRequest(name, gridCode, areaHa, cropType);
        apiService.createSector(activeFarmId, req).enqueue(new Callback<ApiResponse<DashboardModels.SectorRecord>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<DashboardModels.SectorRecord>> call,
                    @NonNull Response<ApiResponse<DashboardModels.SectorRecord>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().success && response.body().data != null) {
                    currentSectors.add(0, response.body().data);
                    renderSectors();
                    Toast.makeText(FieldsActivity.this, "Sector created", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(FieldsActivity.this,
                            ApiResponse.extractErrorMessage(response, "Could not create sector"),
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<DashboardModels.SectorRecord>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(FieldsActivity.this, "Network error creating sector", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmDeleteSector(@NonNull DashboardModels.SectorRecord sector) {
        if (TextUtils.isEmpty(activeFarmId) || TextUtils.isEmpty(sector.id)) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete Sector?")
                .setMessage("Remove \"" + sector.name + "\" from your farm? Existing saved scans will remain in your library.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> deleteSector(sector))
                .show();
    }

    private void deleteSector(@NonNull DashboardModels.SectorRecord sector) {
        if (TextUtils.isEmpty(activeFarmId) || TextUtils.isEmpty(sector.id)) return;
        apiService.deleteSector(activeFarmId, sector.id).enqueue(new Callback<ApiResponse<Object>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<Object>> call,
                    @NonNull Response<ApiResponse<Object>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() || response.code() == 404) {
                    currentSectors.remove(sector);
                    renderSectors();
                    Toast.makeText(FieldsActivity.this, "Sector removed", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(FieldsActivity.this,
                            ApiResponse.extractErrorMessage(response, "Failed to delete sector"),
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<Object>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(FieldsActivity.this, "Network error deleting sector", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showState(boolean loading, boolean empty, boolean error) {
        if (layoutLoading != null) layoutLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (layoutEmpty != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (layoutError != null) layoutError.setVisibility(error ? View.VISIBLE : View.GONE);
        if (rvSectors != null) rvSectors.setVisibility(!loading && !empty && !error ? View.VISIBLE : View.GONE);
    }

    private void showError(@NonNull String message) {
        if (currentSectors.isEmpty()) {
            if (tvError != null) tvError.setText(message);
            showState(false, false, true);
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }
}
