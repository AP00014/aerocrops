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
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.ui.AiAgronomistSheetController;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DiagnosticReportActivity extends AppCompatActivity {

    public static final String EXTRA_CONDITION = "extra_condition";
    public static final String EXTRA_PATHOGEN = "extra_pathogen";
    public static final String EXTRA_CROP = "extra_crop";
    public static final String EXTRA_SECTOR = "extra_sector";
    public static final String EXTRA_SEVERITY = "extra_severity";
    public static final String EXTRA_CONFIDENCE = "extra_confidence";
    public static final String EXTRA_NDVI = "extra_ndvi";
    public static final String EXTRA_AFFECTED_AREA = "extra_affected_area";
    public static final String EXTRA_STAGE = "extra_stage";
    public static final String EXTRA_SUMMARY = "extra_summary";
    public static final String EXTRA_RECOMMENDATIONS = "extra_recommendations";
    public static final String EXTRA_TIMESTAMP = "extra_timestamp";
    public static final String EXTRA_IMAGE_URL = "extra_image_url";

    private AeroCropApiService apiService;
    @Nullable
    private DiagnosticReportBinder.BindingHandle bindingHandle;
    private View layoutLoading;
    private View scrollContent;
    private View layoutAiDock;

    public static void launch(Context context, @Nullable DashboardModels.ScanRecord scan) {
        Intent intent = new Intent(context, DiagnosticReportActivity.class);
        if (scan != null) {
            DashboardModels.ScanDiagnosis d = scan.diagnosis;
            if (d != null) {
                if (!TextUtils.isEmpty(d.condition)) intent.putExtra(EXTRA_CONDITION, d.condition);
                if (!TextUtils.isEmpty(d.pathogen)) intent.putExtra(EXTRA_PATHOGEN, d.pathogen);
                if (!TextUtils.isEmpty(d.detectedCrop)) {
                    intent.putExtra(EXTRA_CROP, d.detectedCrop);
                } else if (!TextUtils.isEmpty(scan.cropType)) {
                    intent.putExtra(EXTRA_CROP, scan.cropType);
                }
                if (!TextUtils.isEmpty(d.severity)) intent.putExtra(EXTRA_SEVERITY, d.severity);
                intent.putExtra(EXTRA_CONFIDENCE, d.confidence);
                intent.putExtra(EXTRA_NDVI, d.ndviEstimate);

                double affected = d.affectedAreaPercent != null
                        ? d.affectedAreaPercent
                        : (d.visualMetrics != null ? d.visualMetrics.lesionPercent + d.visualMetrics.chlorosisPercent : 0.0);
                intent.putExtra(EXTRA_AFFECTED_AREA, affected);

                if (!TextUtils.isEmpty(d.vigourLabel)) intent.putExtra(EXTRA_STAGE, d.vigourLabel);
                if (!TextUtils.isEmpty(d.summary)) intent.putExtra(EXTRA_SUMMARY, d.summary);

                if (d.recommendations != null && !d.recommendations.isEmpty()) {
                    intent.putStringArrayListExtra(EXTRA_RECOMMENDATIONS, new ArrayList<>(d.recommendations));
                }
            } else {
                if (!TextUtils.isEmpty(scan.cropType)) intent.putExtra(EXTRA_CROP, scan.cropType);
                if (!TextUtils.isEmpty(scan.notes)) intent.putExtra(EXTRA_SUMMARY, scan.notes);
            }

            if (!TextUtils.isEmpty(scan.sectorName)) intent.putExtra(EXTRA_SECTOR, scan.sectorName);
            if (!TextUtils.isEmpty(scan.createdAt)) intent.putExtra(EXTRA_TIMESTAMP, scan.createdAt);
            if (!TextUtils.isEmpty(scan.imageUrl)) intent.putExtra(EXTRA_IMAGE_URL, scan.imageUrl);
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.bottom_sheet_diagnosis);

        apiService = ApiClient.getService(this);
        layoutLoading = findViewById(R.id.layoutDiagLoading);
        scrollContent = findViewById(R.id.scrollDiagnosisSheet);
        layoutAiDock = findViewById(R.id.layoutAiDockContainer);

        View mainView = findViewById(R.id.btnDiagBack);
        if (mainView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainView.getRootView(), (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        if (getIntent().hasExtra(EXTRA_CONDITION)
                || getIntent().hasExtra(EXTRA_CROP)
                || getIntent().hasExtra(EXTRA_IMAGE_URL)) {
            setLoadingVisible(false);
            renderFromIntent(getIntent());
        } else {
            setLoadingVisible(true);
            fetchLatestScanFromBackend();
        }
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
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "AeroCrop Diagnostic Report");
                shareIntent.putExtra(Intent.EXTRA_TEXT, DiagnosticReportBinder.buildShareText(scan));
                startActivity(Intent.createChooser(shareIntent, "Share Diagnostic Report"));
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

    private void renderFromIntent(@NonNull Intent intent) {
        DashboardModels.ScanRecord scan = new DashboardModels.ScanRecord();
        DashboardModels.ScanDiagnosis d = new DashboardModels.ScanDiagnosis();

        d.condition = intent.getStringExtra(EXTRA_CONDITION);
        d.pathogen = intent.getStringExtra(EXTRA_PATHOGEN);
        d.detectedCrop = intent.getStringExtra(EXTRA_CROP);
        d.severity = intent.getStringExtra(EXTRA_SEVERITY);
        d.confidence = intent.getDoubleExtra(EXTRA_CONFIDENCE, 0.0);
        d.ndviEstimate = intent.getDoubleExtra(EXTRA_NDVI, 0.0);
        d.affectedAreaPercent = intent.getDoubleExtra(EXTRA_AFFECTED_AREA, 0.0);
        d.vigourLabel = intent.getStringExtra(EXTRA_STAGE);
        d.summary = intent.getStringExtra(EXTRA_SUMMARY);
        d.recommendations = intent.getStringArrayListExtra(EXTRA_RECOMMENDATIONS);

        scan.diagnosis = d;
        scan.sectorName = intent.getStringExtra(EXTRA_SECTOR);
        scan.createdAt = intent.getStringExtra(EXTRA_TIMESTAMP);
        scan.imageUrl = intent.getStringExtra(EXTRA_IMAGE_URL);

        bindScanRecord(scan);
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
