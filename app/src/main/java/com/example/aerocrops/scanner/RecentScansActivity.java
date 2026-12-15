package com.example.aerocrops.scanner;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.aerocrops.R;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.ui.RecentScansAdapter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RecentScansActivity extends AppCompatActivity {

    private static final FastOutSlowInInterpolator FAST_OUT_SLOW_IN = new FastOutSlowInInterpolator();

    private enum FilterMode {
        ALL,
        HEALTHY,
        ATTENTION
    }

    public static void launch(@NonNull Context context) {
        Intent intent = new Intent(context, RecentScansActivity.class);
        context.startActivity(intent);
    }

    private ViewGroup rootRecentScans;
    private View btnBack;
    private TextView tvGalleryTitle;
    private TextView tvGallerySubtitle;
    private TextView btnSelectToggle;
    private View btnQuickScan;

    private View layoutSummaryBento;
    private TextView tvStatTotal;
    private TextView tvStatHealthy;
    private TextView tvStatAttention;

    private View layoutSearchBar;
    private EditText etSearchScans;
    private View btnClearSearch;

    private View scrollFilterChips;
    private View chipAll;
    private View chipHealthy;
    private View chipAttention;
    private TextView tvChipAllLabel;
    private TextView tvChipHealthyLabel;
    private TextView tvChipAttentionLabel;

    private RecyclerView rvRecentScans;

    private View layoutLoadingState;
    private View layoutEmptyState;
    private TextView tvEmptyTitle;
    private TextView tvEmptySubtitle;
    private View btnEmptyScanNow;
    private ImageView ivEmptyCtaIcon;
    private TextView tvEmptyCtaLabel;
    private View layoutErrorState;
    private TextView tvErrorMessage;
    private View btnRetryLoad;

    private View layoutSelectionDock;
    private TextView tvDockSelectionCount;
    private TextView btnSelectAllToggle;
    private View btnExportSelected;
    private TextView tvExportLabel;
    private View btnDeleteSelected;
    private TextView tvDeleteLabel;

    private static final int PAGE_SIZE = 30;

    private RecentScansAdapter adapter;
    private AeroCropApiService apiService;
    private final List<DashboardModels.ScanRecord> allScans = new ArrayList<>();
    private FilterMode currentFilter = FilterMode.ALL;
    private String searchQuery = "";
    private boolean isDeleting = false;
    private boolean isLoadingMore = false;
    private boolean hasMoreScans = false;
    @Nullable
    private String nextCursor = null;
    private Call<ApiResponse<List<DashboardModels.ScanRecord>>> activeFetchCall;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_recent_scans);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(false);
            insetsController.setAppearanceLightNavigationBars(false);
        }

        apiService = ApiClient.getService(this);
        bindViews();
        applyInsets();
        setupRecyclerView();
        setupInteractions();
        setupBackNavigation();
        updateFilterChipStyles();
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter != null && adapter.isSelectionMode()) {
                    adapter.setSelectionMode(false);
                    updateSelectionState(false, 0);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void bindViews() {
        rootRecentScans = findViewById(R.id.rootRecentScans);
        btnBack = findViewById(R.id.btnBack);
        tvGalleryTitle = findViewById(R.id.tvGalleryTitle);
        tvGallerySubtitle = findViewById(R.id.tvGallerySubtitle);
        btnSelectToggle = findViewById(R.id.btnSelectToggle);
        btnQuickScan = findViewById(R.id.btnQuickScan);

        layoutSummaryBento = findViewById(R.id.layoutSummaryBento);
        tvStatTotal = findViewById(R.id.tvStatTotal);
        tvStatHealthy = findViewById(R.id.tvStatHealthy);
        tvStatAttention = findViewById(R.id.tvStatAttention);

        layoutSearchBar = findViewById(R.id.layoutSearchBar);
        etSearchScans = findViewById(R.id.etSearchScans);
        btnClearSearch = findViewById(R.id.btnClearSearch);

        scrollFilterChips = findViewById(R.id.scrollFilterChips);
        chipAll = findViewById(R.id.chipAll);
        chipHealthy = findViewById(R.id.chipHealthy);
        chipAttention = findViewById(R.id.chipAttention);
        tvChipAllLabel = findViewById(R.id.tvChipAllLabel);
        tvChipHealthyLabel = findViewById(R.id.tvChipHealthyLabel);
        tvChipAttentionLabel = findViewById(R.id.tvChipAttentionLabel);

        rvRecentScans = findViewById(R.id.rvRecentScans);

        layoutLoadingState = findViewById(R.id.layoutLoadingState);
        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle);
        tvEmptySubtitle = findViewById(R.id.tvEmptySubtitle);
        btnEmptyScanNow = findViewById(R.id.btnEmptyScanNow);
        ivEmptyCtaIcon = findViewById(R.id.ivEmptyCtaIcon);
        tvEmptyCtaLabel = findViewById(R.id.tvEmptyCtaLabel);
        layoutErrorState = findViewById(R.id.layoutErrorState);
        tvErrorMessage = findViewById(R.id.tvErrorMessage);
        btnRetryLoad = findViewById(R.id.btnRetryLoad);

        layoutSelectionDock = findViewById(R.id.layoutSelectionDock);
        tvDockSelectionCount = findViewById(R.id.tvDockSelectionCount);
        btnSelectAllToggle = findViewById(R.id.btnSelectAllToggle);
        btnExportSelected = findViewById(R.id.btnExportSelected);
        tvExportLabel = findViewById(R.id.tvExportLabel);
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected);
        tvDeleteLabel = findViewById(R.id.tvDeleteLabel);
    }

    private void applyInsets() {
        if (rootRecentScans != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootRecentScans, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isDeleting) {
            loadScansFromBackend();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (activeFetchCall != null) {
            activeFetchCall.cancel();
            activeFetchCall = null;
        }
    }

    private void setupRecyclerView() {
        adapter = new RecentScansAdapter(this, new RecentScansAdapter.ScanClickListener() {
            @Override
            public void onScanClick(@NonNull DashboardModels.ScanRecord scan) {
                DiagnosticReportActivity.launch(RecentScansActivity.this, scan);
            }

            @Override
            public void onScanLongClick(@NonNull DashboardModels.ScanRecord scan) {
                updateSelectionState(true, adapter.getSelectedCount());
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
                updateSelectionState(adapter.isSelectionMode(), selectedCount);
            }
        });

        GridLayoutManager layoutManager = new GridLayoutManager(this, 2);
        rvRecentScans.setLayoutManager(layoutManager);
        rvRecentScans.setAdapter(adapter);
        rvRecentScans.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy <= 0 || isLoadingMore || !hasMoreScans || TextUtils.isEmpty(nextCursor)) return;
                int visibleItemCount = layoutManager.getChildCount();
                int totalItemCount = layoutManager.getItemCount();
                int lastVisible = layoutManager.findLastVisibleItemPosition();
                if (visibleItemCount > 0 && lastVisible >= totalItemCount - 4) {
                    loadMoreScansFromBackend();
                }
            }
        });
    }

    private void setupInteractions() {
        DiagnosticReportBinder.attachTactileSpring(btnBack, () -> {
            if (adapter != null && adapter.isSelectionMode()) {
                adapter.setSelectionMode(false);
                updateSelectionState(false, 0);
            } else {
                finish();
            }
        });

        DiagnosticReportBinder.attachTactileSpring(btnQuickScan, this::openScannerCamera);

        DiagnosticReportBinder.attachTactileSpring(btnSelectToggle, () -> {
            if (adapter == null || isDeleting) return;
            boolean targetMode = !adapter.isSelectionMode();
            adapter.setSelectionMode(targetMode);
            updateSelectionState(targetMode, adapter.getSelectedCount());
        });

        DiagnosticReportBinder.attachTactileSpring(chipAll, () -> selectFilter(FilterMode.ALL));
        DiagnosticReportBinder.attachTactileSpring(chipHealthy, () -> selectFilter(FilterMode.HEALTHY));
        DiagnosticReportBinder.attachTactileSpring(chipAttention, () -> selectFilter(FilterMode.ATTENTION));

        if (etSearchScans != null) {
            etSearchScans.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s != null ? s.toString().trim() : "";
                    if (btnClearSearch != null) {
                        btnClearSearch.setVisibility(TextUtils.isEmpty(searchQuery) ? View.GONE : View.VISIBLE);
                    }
                    applyFilterAndRender();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnClearSearch != null) {
            btnClearSearch.setOnClickListener(v -> {
                if (etSearchScans != null) {
                    etSearchScans.setText("");
                }
            });
        }

        DiagnosticReportBinder.attachTactileSpring(btnRetryLoad, this::loadScansFromBackend);

        DiagnosticReportBinder.attachTactileSpring(btnEmptyScanNow, () -> {
            if (!allScans.isEmpty() && (currentFilter != FilterMode.ALL || !TextUtils.isEmpty(searchQuery))) {
                currentFilter = FilterMode.ALL;
                if (etSearchScans != null && !TextUtils.isEmpty(searchQuery)) {
                    etSearchScans.setText("");
                }
                updateFilterChipStyles();
                applyFilterAndRender();
            } else {
                openScannerCamera();
            }
        });

        if (btnSelectAllToggle != null) {
            btnSelectAllToggle.setOnClickListener(v -> {
                if (adapter == null || isDeleting) return;
                if (adapter.isAllSelected()) {
                    adapter.clearSelection();
                } else {
                    adapter.selectAll();
                }
            });
        }

        DiagnosticReportBinder.attachTactileSpring(btnExportSelected, this::exportSelectedScans);
        DiagnosticReportBinder.attachTactileSpring(btnDeleteSelected, this::confirmAndDeleteSelected);
    }

    private void openScannerCamera() {
        Intent cameraIntent = new Intent(this, ScannerActivity.class);
        cameraIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(cameraIntent);
        finish();
    }

    private void selectFilter(@NonNull FilterMode mode) {
        if (currentFilter == mode) return;
        currentFilter = mode;
        updateFilterChipStyles();
        applyFilterAndRender();
    }

    private void updateSummaryAndHeader() {
        int total = allScans.size();
        int healthy = 0;
        int attention = 0;
        for (DashboardModels.ScanRecord scan : allScans) {
            if (isHealthyScan(scan)) {
                healthy++;
            } else {
                attention++;
            }
        }

        if (tvStatTotal != null) {
            tvStatTotal.setText(String.valueOf(total));
        }
        if (tvStatHealthy != null) {
            int pct = total > 0 ? Math.round((healthy * 100f) / total) : 0;
            tvStatHealthy.setText(pct + "%");
        }
        if (tvStatAttention != null) {
            tvStatAttention.setText(String.valueOf(attention));
            tvStatAttention.setTextColor(Color.parseColor(attention > 0 ? "#F59E0B" : "#8A9E94"));
        }

        if (adapter == null || !adapter.isSelectionMode()) {
            if (tvGallerySubtitle != null) {
                if (total == 0) {
                    tvGallerySubtitle.setText("Field Specimens");
                } else {
                    tvGallerySubtitle.setText(total + (total == 1 ? " Specimen" : " Specimens"));
                }
            }
        }
    }

    private void updateFilterChipStyles() {
        int healthyCount = 0;
        int attentionCount = 0;
        for (DashboardModels.ScanRecord scan : allScans) {
            if (isHealthyScan(scan)) {
                healthyCount++;
            } else {
                attentionCount++;
            }
        }

        if (chipAll != null && tvChipAllLabel != null) {
            tvChipAllLabel.setText("All  " + allScans.size());
            boolean active = currentFilter == FilterMode.ALL;
            chipAll.setBackgroundResource(active ? R.drawable.bg_pill_emerald_risk : R.drawable.bg_gallery_chip_inactive);
            tvChipAllLabel.setTextColor(Color.parseColor(active ? "#34D399" : "#8A9E94"));
        }

        if (chipHealthy != null && tvChipHealthyLabel != null) {
            tvChipHealthyLabel.setText("Healthy  " + healthyCount);
            boolean active = currentFilter == FilterMode.HEALTHY;
            chipHealthy.setBackgroundResource(active ? R.drawable.bg_pill_emerald_risk : R.drawable.bg_gallery_chip_inactive);
            tvChipHealthyLabel.setTextColor(Color.parseColor(active ? "#34D399" : "#8A9E94"));
        }

        if (chipAttention != null && tvChipAttentionLabel != null) {
            tvChipAttentionLabel.setText("Attention  " + attentionCount);
            boolean active = currentFilter == FilterMode.ATTENTION;
            chipAttention.setBackgroundResource(active ? R.drawable.bg_pill_amber_risk : R.drawable.bg_gallery_chip_inactive);
            tvChipAttentionLabel.setTextColor(Color.parseColor(active ? "#F59E0B" : "#8A9E94"));
        }
    }

    private void applyFilterAndRender() {
        updateSummaryAndHeader();

        boolean hasAnyScans = !allScans.isEmpty();
        if (layoutSummaryBento != null) layoutSummaryBento.setVisibility(hasAnyScans ? View.VISIBLE : View.GONE);
        if (layoutSearchBar != null) layoutSearchBar.setVisibility(hasAnyScans ? View.VISIBLE : View.GONE);
        if (scrollFilterChips != null) scrollFilterChips.setVisibility(hasAnyScans ? View.VISIBLE : View.GONE);

        List<DashboardModels.ScanRecord> filtered = new ArrayList<>();
        String q = searchQuery.toLowerCase(Locale.US);

        for (DashboardModels.ScanRecord scan : allScans) {
            boolean passesFilter = currentFilter == FilterMode.ALL
                    || (currentFilter == FilterMode.HEALTHY && isHealthyScan(scan))
                    || (currentFilter == FilterMode.ATTENTION && !isHealthyScan(scan));
            if (!passesFilter) continue;

            if (!TextUtils.isEmpty(q) && !matchesSearch(scan, q)) {
                continue;
            }
            filtered.add(scan);
        }

        adapter.setScanList(filtered);

        if (layoutLoadingState != null) layoutLoadingState.setVisibility(View.GONE);
        if (layoutErrorState != null) layoutErrorState.setVisibility(View.GONE);

        if (filtered.isEmpty()) {
            rvRecentScans.setVisibility(View.GONE);
            if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.VISIBLE);
            if (btnSelectToggle != null) btnSelectToggle.setVisibility(View.GONE);

            if (adapter.isSelectionMode()) {
                adapter.setSelectionMode(false);
                updateSelectionState(false, 0);
            }

            if (!hasAnyScans) {
                if (tvEmptyTitle != null) tvEmptyTitle.setText("No Scans Yet");
                if (tvEmptySubtitle != null) {
                    tvEmptySubtitle.setText("Capture a leaf or import a specimen photo to start building your agronomic scan library.");
                }
                if (tvEmptyCtaLabel != null) tvEmptyCtaLabel.setText("Scan a Leaf");
                if (ivEmptyCtaIcon != null) ivEmptyCtaIcon.setVisibility(View.VISIBLE);
            } else {
                if (tvEmptyTitle != null) tvEmptyTitle.setText("No Matching Specimens");
                if (tvEmptySubtitle != null) {
                    if (!TextUtils.isEmpty(searchQuery)) {
                        tvEmptySubtitle.setText("No saved scans matched \"" + searchQuery + "\".");
                    } else {
                        tvEmptySubtitle.setText(currentFilter == FilterMode.HEALTHY
                                ? "None of your saved scans are marked healthy yet."
                                : "All of your saved scans look healthy with zero alerts.");
                    }
                }
                if (tvEmptyCtaLabel != null) tvEmptyCtaLabel.setText("Reset Filters");
                if (ivEmptyCtaIcon != null) ivEmptyCtaIcon.setVisibility(View.GONE);
            }
        } else {
            if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.GONE);
            rvRecentScans.setVisibility(View.VISIBLE);
            if (btnSelectToggle != null) btnSelectToggle.setVisibility(View.VISIBLE);
        }
    }

    private boolean matchesSearch(@NonNull DashboardModels.ScanRecord scan, @NonNull String query) {
        if (containsIgnoreCase(scan.cropType, query)) return true;
        if (containsIgnoreCase(scan.sectorName, query)) return true;
        if (containsIgnoreCase(scan.notes, query)) return true;
        if (containsIgnoreCase(scan.mode, query)) return true;
        if (scan.diagnosis != null) {
            if (containsIgnoreCase(scan.diagnosis.detectedCrop, query)) return true;
            if (containsIgnoreCase(scan.diagnosis.condition, query)) return true;
            if (containsIgnoreCase(scan.diagnosis.pathogen, query)) return true;
            if (containsIgnoreCase(scan.diagnosis.severity, query)) return true;
        }
        return false;
    }

    private boolean containsIgnoreCase(@Nullable String source, @NonNull String lowerQuery) {
        return source != null && source.toLowerCase(Locale.US).contains(lowerQuery);
    }

    private boolean isHealthyScan(@Nullable DashboardModels.ScanRecord scan) {
        if (scan == null) return true;
        String severity = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)
                ? scan.diagnosis.severity.trim()
                : (!TextUtils.isEmpty(scan.severity) ? scan.severity.trim() : "healthy");
        String condition = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.condition)
                ? scan.diagnosis.condition.trim()
                : "Healthy";

        String lowerSev = severity.toLowerCase(Locale.US);
        return "healthy".equals(lowerSev)
                || "none".equals(lowerSev)
                || "healthy".equalsIgnoreCase(condition)
                || "healthy foliage".equalsIgnoreCase(condition);
    }

    private void updateSelectionState(boolean selectionMode, int count) {
        if (rootRecentScans != null) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(220L);
            transition.setInterpolator(FAST_OUT_SLOW_IN);
            TransitionManager.beginDelayedTransition(rootRecentScans, transition);
        }

        if (tvGalleryTitle != null) {
            tvGalleryTitle.setText(selectionMode ? "Select Specimens" : "Scan Library");
        }
        if (tvGallerySubtitle != null) {
            if (selectionMode) {
                tvGallerySubtitle.setText(count + " Selected");
            } else {
                int total = allScans.size();
                tvGallerySubtitle.setText(total == 0
                        ? "Field Specimens"
                        : total + (total == 1 ? " Specimen" : " Specimens"));
            }
        }

        if (btnSelectToggle != null) {
            btnSelectToggle.setText(selectionMode ? "Done" : "Select");
            btnSelectToggle.setBackgroundResource(selectionMode
                    ? R.drawable.bg_pill_emerald_risk
                    : R.drawable.bg_gallery_chip_inactive);
            btnSelectToggle.setTextColor(Color.parseColor("#34D399"));
        }

        if (btnQuickScan != null) {
            btnQuickScan.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        }

        if (layoutSelectionDock != null) {
            layoutSelectionDock.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        }

        if (tvDockSelectionCount != null) {
            tvDockSelectionCount.setText(count + (count == 1 ? " specimen selected" : " specimens selected"));
        }

        if (btnSelectAllToggle != null && adapter != null) {
            btnSelectAllToggle.setText(adapter.isAllSelected() ? "Clear All" : "Select All");
        }

        if (tvExportLabel != null) {
            tvExportLabel.setText("Export (" + count + ")");
        }

        if (tvDeleteLabel != null) {
            tvDeleteLabel.setText(isDeleting ? "Deleting..." : "Delete");
        }

        boolean hasSelection = count > 0 && !isDeleting;
        if (btnExportSelected != null) {
            btnExportSelected.setAlpha(hasSelection ? 1f : 0.42f);
            btnExportSelected.setEnabled(hasSelection);
        }
        if (btnDeleteSelected != null) {
            btnDeleteSelected.setAlpha(hasSelection ? 1f : 0.42f);
            btnDeleteSelected.setEnabled(hasSelection);
        }
    }

    private void loadScansFromBackend() {
        if (activeFetchCall != null) {
            activeFetchCall.cancel();
        }
        isLoadingMore = false;
        hasMoreScans = false;
        nextCursor = null;

        if (allScans.isEmpty()) {
            if (layoutLoadingState != null) layoutLoadingState.setVisibility(View.VISIBLE);
            if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.GONE);
            if (layoutErrorState != null) layoutErrorState.setVisibility(View.GONE);
            if (rvRecentScans != null) rvRecentScans.setVisibility(View.GONE);
            if (layoutSummaryBento != null) layoutSummaryBento.setVisibility(View.GONE);
            if (layoutSearchBar != null) layoutSearchBar.setVisibility(View.GONE);
            if (scrollFilterChips != null) scrollFilterChips.setVisibility(View.GONE);
            if (btnSelectToggle != null) btnSelectToggle.setVisibility(View.GONE);
        }

        activeFetchCall = apiService.listScans("leaf", PAGE_SIZE, null);
        activeFetchCall.enqueue(new Callback<ApiResponse<List<DashboardModels.ScanRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.ScanRecord>>> response
            ) {
                if (isFinishing() || isDestroyed()) return;

                if (response.isSuccessful() && response.body() != null && response.body().success) {
                    allScans.clear();
                    if (response.body().data != null) {
                        allScans.addAll(response.body().data);
                    }
                    if (response.body().meta != null) {
                        hasMoreScans = response.body().meta.hasMore;
                        nextCursor = response.body().meta.nextCursor;
                    }
                    updateFilterChipStyles();
                    applyFilterAndRender();
                } else {
                    String msg = response.code() == 401
                            ? "Your session expired. Sign in again to view your scan library."
                            : "Unable to load your cloud scans (HTTP " + response.code() + ").";
                    showLoadError(msg);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Throwable t
            ) {
                if (call.isCanceled() || isFinishing() || isDestroyed()) return;
                showLoadError("Unable to reach AeroCrop Cloud. Check your connection and try again.");
            }
        });
    }

    private void loadMoreScansFromBackend() {
        if (isLoadingMore || !hasMoreScans || TextUtils.isEmpty(nextCursor)) return;
        isLoadingMore = true;

        apiService.listScans("leaf", PAGE_SIZE, nextCursor)
                .enqueue(new Callback<ApiResponse<List<DashboardModels.ScanRecord>>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                            @NonNull Response<ApiResponse<List<DashboardModels.ScanRecord>>> response
                    ) {
                        isLoadingMore = false;
                        if (isFinishing() || isDestroyed()) return;

                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            List<DashboardModels.ScanRecord> page = response.body().data;
                            if (page != null && !page.isEmpty()) {
                                Set<String> existingIds = new HashSet<>();
                                for (DashboardModels.ScanRecord existing : allScans) {
                                    if (existing != null && existing.id != null) existingIds.add(existing.id);
                                }
                                for (DashboardModels.ScanRecord item : page) {
                                    if (item != null && (item.id == null || !existingIds.contains(item.id))) {
                                        allScans.add(item);
                                    }
                                }
                            }
                            if (response.body().meta != null) {
                                hasMoreScans = response.body().meta.hasMore;
                                nextCursor = response.body().meta.nextCursor;
                            } else {
                                hasMoreScans = false;
                                nextCursor = null;
                            }
                            updateFilterChipStyles();
                            applyFilterAndRender();
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                            @NonNull Throwable t
                    ) {
                        isLoadingMore = false;
                    }
                });
    }

    private void showLoadError(@NonNull String message) {
        if (layoutLoadingState != null) layoutLoadingState.setVisibility(View.GONE);

        if (allScans.isEmpty()) {
            if (rvRecentScans != null) rvRecentScans.setVisibility(View.GONE);
            if (layoutEmptyState != null) layoutEmptyState.setVisibility(View.GONE);
            if (btnSelectToggle != null) btnSelectToggle.setVisibility(View.GONE);
            if (layoutErrorState != null) layoutErrorState.setVisibility(View.VISIBLE);
            if (tvErrorMessage != null) tvErrorMessage.setText(message);
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }

    private void exportSelectedScans() {
        if (adapter == null) return;
        List<DashboardModels.ScanRecord> selected = adapter.getSelectedScans();
        if (selected.isEmpty()) return;

        StringBuilder report = new StringBuilder();
        report.append("AeroCrop Field Diagnostic Export (")
                .append(selected.size())
                .append(selected.size() == 1 ? " scan" : " scans")
                .append(")\n\n");

        for (int i = 0; i < selected.size(); i++) {
            DashboardModels.ScanRecord scan = selected.get(i);
            String crop = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                    ? scan.diagnosis.detectedCrop
                    : (!TextUtils.isEmpty(scan.cropType) ? scan.cropType : "Crop Specimen");
            String condition = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.condition)
                    ? scan.diagnosis.condition
                    : "Healthy";
            String severity = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)
                    ? UiUtils.capitalizeWords(scan.diagnosis.severity)
                    : "Healthy";
            String sector = !TextUtils.isEmpty(scan.sectorName)
                    ? scan.sectorName
                    : (!TextUtils.isEmpty(scan.mode) ? UiUtils.capitalizeWords(scan.mode.replace('_', ' ')) : "Field");
            String when = TimeFormatUtils.formatRelativeTime(scan.createdAt);

            report.append(i + 1).append(". ").append(crop).append(" — ").append(sector).append("\n");
            report.append("   Condition: ").append(condition).append(" (").append(severity).append(")");
            if (scan.diagnosis != null && scan.diagnosis.confidence > 0) {
                report.append(" • ").append(Math.round(scan.diagnosis.confidence * 100)).append("% match");
            }
            report.append("\n");
            if (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.pathogen)) {
                report.append("   Pathogen: ").append(scan.diagnosis.pathogen).append("\n");
            }
            if (scan.diagnosis != null && scan.diagnosis.ndviEstimate > 0) {
                report.append("   NDVI: ").append(String.format(Locale.US, "%.2f", scan.diagnosis.ndviEstimate)).append("\n");
            }
            if (!TextUtils.isEmpty(when)) {
                report.append("   Scanned: ").append(when).append("\n");
            }
            if (!TextUtils.isEmpty(scan.imageUrl)) {
                report.append("   Image: ").append(scan.imageUrl).append("\n");
            }
            report.append("\n");
        }

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "AeroCrop Diagnostic Export");
        shareIntent.putExtra(Intent.EXTRA_TEXT, report.toString().trim());
        startActivity(Intent.createChooser(shareIntent, "Export Recent Scans"));
    }

    private void confirmAndDeleteSelected() {
        if (adapter == null || isDeleting) return;
        List<DashboardModels.ScanRecord> selected = adapter.getSelectedScans();
        if (selected.isEmpty()) return;

        int count = selected.size();
        new AlertDialog.Builder(this)
                .setTitle("Delete " + count + (count == 1 ? " Specimen?" : " Specimens?"))
                .setMessage("Selected scans and their stored photos will be permanently deleted from your AeroCrop account.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> deleteScansFromBackend(selected))
                .show();
    }

    private void deleteScansFromBackend(@NonNull List<DashboardModels.ScanRecord> selected) {
        isDeleting = true;
        updateSelectionState(true, selected.size());

        final Set<String> deletedIds = Collections.synchronizedSet(new HashSet<>());
        final AtomicInteger remaining = new AtomicInteger(selected.size());
        final AtomicInteger failedCount = new AtomicInteger(0);

        for (DashboardModels.ScanRecord scan : selected) {
            if (TextUtils.isEmpty(scan.id)) {
                failedCount.incrementAndGet();
                if (remaining.decrementAndGet() == 0) {
                    runOnUiThread(() -> finishDeleteBatch(deletedIds, failedCount.get()));
                }
                continue;
            }

            apiService.deleteScan(scan.id).enqueue(new Callback<ApiResponse<Object>>() {
                @Override
                public void onResponse(
                        @NonNull Call<ApiResponse<Object>> call,
                        @NonNull Response<ApiResponse<Object>> response
                ) {
                    if (response.isSuccessful() || response.code() == 404) {
                        deletedIds.add(scan.id);
                    } else {
                        failedCount.incrementAndGet();
                    }
                    if (remaining.decrementAndGet() == 0) {
                        runOnUiThread(() -> finishDeleteBatch(deletedIds, failedCount.get()));
                    }
                }

                @Override
                public void onFailure(@NonNull Call<ApiResponse<Object>> call, @NonNull Throwable t) {
                    failedCount.incrementAndGet();
                    if (remaining.decrementAndGet() == 0) {
                        runOnUiThread(() -> finishDeleteBatch(deletedIds, failedCount.get()));
                    }
                }
            });
        }
    }

    private void finishDeleteBatch(@NonNull Set<String> deletedIds, int failedCount) {
        if (isFinishing() || isDestroyed()) return;
        isDeleting = false;

        if (!deletedIds.isEmpty()) {
            Iterator<DashboardModels.ScanRecord> it = allScans.iterator();
            while (it.hasNext()) {
                DashboardModels.ScanRecord record = it.next();
                if (record != null && record.id != null && deletedIds.contains(record.id)) {
                    it.remove();
                }
            }
        }

        adapter.setSelectionMode(false);
        updateSelectionState(false, 0);
        updateFilterChipStyles();
        applyFilterAndRender();

        int deletedCount = deletedIds.size();
        if (failedCount == 0 && deletedCount > 0) {
            Toast.makeText(this,
                    deletedCount + (deletedCount == 1 ? " scan deleted" : " scans deleted"),
                    Toast.LENGTH_SHORT).show();
        } else if (deletedCount > 0) {
            Toast.makeText(this,
                    "Deleted " + deletedCount + ", failed to delete " + failedCount,
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this,
                    "Could not delete selected scans. Please try again.",
                    Toast.LENGTH_LONG).show();
        }
    }
}
