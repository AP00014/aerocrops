package com.example.aerocrops.scanner;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.common.KeyboardInsetsHelper;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.ui.AiAgronomistSheetController;
import com.google.gson.Gson;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DiagnosticReportActivity extends AppCompatActivity {

    public static final String EXTRA_SCAN_JSON = "extra_scan_json";
    private static final Gson GSON = new Gson();

    private AeroCropApiService apiService;
    @Nullable
    private DiagnosticReportBinder.BindingHandle bindingHandle;
    private View layoutLoading;
    private View scrollContent;
    private View layoutAiDock;

    public static void launch(@NonNull Context context, @Nullable DashboardModels.ScanRecord scan) {
        Intent intent = new Intent(context, DiagnosticReportActivity.class);
        if (scan != null) {
            intent.putExtra(EXTRA_SCAN_JSON, GSON.toJson(scan));
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.bottom_sheet_diagnosis);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        apiService = ApiClient.getService(this);
        layoutLoading = findViewById(R.id.layoutDiagLoading);
        scrollContent = findViewById(R.id.scrollDiagnosisSheet);
        layoutAiDock = findViewById(R.id.layoutAiDockContainer);

        View contentRoot = findViewById(android.R.id.content);
        if (contentRoot instanceof android.view.ViewGroup) {
            ViewCompat.setOnApplyWindowInsetsListener(contentRoot, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
                return insets;
            });
            View rootSheet = ((android.view.ViewGroup) contentRoot).getChildAt(0);
            if (rootSheet != null && layoutAiDock != null) {
                KeyboardInsetsHelper.bind(rootSheet, layoutAiDock);
            }
        }

        String scanJson = getIntent().getStringExtra(EXTRA_SCAN_JSON);
        if (!TextUtils.isEmpty(scanJson)) {
            try {
                DashboardModels.ScanRecord scan = GSON.fromJson(scanJson, DashboardModels.ScanRecord.class);
                if (scan != null) {
                    setLoadingVisible(false);
                    bindScanRecord(scan);
                    return;
                }
            } catch (Exception ignored) {
                // Fall back to cloud fetch
            }
        }

        setLoadingVisible(true);
        fetchLatestScanFromBackend();
    }

    private void setLoadingVisible(boolean loading) {
        if (layoutLoading != null) layoutLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (scrollContent != null) scrollContent.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        if (layoutAiDock != null) layoutAiDock.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
    }

    private void fetchLatestScanFromBackend() {
        apiService.listScans("leaf", 1, null).enqueue(new Callback<ApiResponse<List<DashboardModels.ScanRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.ScanRecord>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null
                        && !response.body().data.isEmpty()) {
                    setLoadingVisible(false);
                    bindScanRecord(response.body().data.get(0));
                } else {
                    Toast.makeText(DiagnosticReportActivity.this,
                            "No saved leaf scans found yet.",
                            Toast.LENGTH_SHORT).show();
                    finish();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(DiagnosticReportActivity.this,
                        "Unable to load diagnostic report while offline.",
                        Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void bindScanRecord(@NonNull DashboardModels.ScanRecord scan) {
        if (bindingHandle != null) {
            bindingHandle.release();
        }
        View rootView = findViewById(android.R.id.content);
        if (rootView == null) rootView = getWindow().getDecorView();

        bindingHandle = DiagnosticReportBinder.bind(this, rootView, scan, new DiagnosticReportBinder.ReportActions() {
            @Override
            public void onBack() {
                finish();
            }

            @Override
            public void onShare() {
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("text/plain");
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "AeroCrop Pathology Report");
                shareIntent.putExtra(Intent.EXTRA_TEXT, DiagnosticReportBinder.buildShareText(scan));
                startActivity(Intent.createChooser(shareIntent, "Share Pathology Report"));
            }

            @Override
            public void onOpenAiAgronomistVoice() {
                AiAgronomistSheetController.show(DiagnosticReportActivity.this, scan, null, true);
            }

            @Override
            public void onSendAiAgronomistQuery(String query) {
                AiAgronomistSheetController.show(DiagnosticReportActivity.this, scan, query, false);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (bindingHandle != null) {
            bindingHandle.release();
            bindingHandle = null;
        }
        super.onDestroy();
    }
}
