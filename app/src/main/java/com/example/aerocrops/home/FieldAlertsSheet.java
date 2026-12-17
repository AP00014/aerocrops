package com.example.aerocrops.home;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.DiagnosticReportActivity;
import com.example.aerocrops.scanner.DiagnosticReportBinder;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Bottom sheet surfacing recent leaf health alerts (non-healthy phone camera scans).
 */
public final class FieldAlertsSheet {

    private FieldAlertsSheet() {}

    public static void show(@NonNull Context context) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        int pad = UiUtils.dpToPx(context, 20);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_obsidian);
        root.setPadding(pad, UiUtils.dpToPx(context, 14), pad, UiUtils.dpToPx(context, 24));

        // Drag handle
        View handle = new View(context);
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 36),
                UiUtils.dpToPx(context, 4)
        );
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = UiUtils.dpToPx(context, 14);
        handle.setLayoutParams(handleParams);
        handle.setBackgroundResource(R.drawable.bg_drag_handle_pill);
        root.addView(handle);

        TextView title = new TextView(context);
        title.setText("Leaf Health Alerts");
        title.setTextColor(Color.parseColor("#0F172A"));
        title.setTextSize(18f);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Recent phone scans flagged for attention");
        subtitle.setTextColor(Color.parseColor("#64748B"));
        subtitle.setTextSize(12.5f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subParams.topMargin = UiUtils.dpToPx(context, 2);
        subParams.bottomMargin = UiUtils.dpToPx(context, 14);
        subtitle.setLayoutParams(subParams);
        root.addView(subtitle);

        ProgressBar progress = new ProgressBar(context);
        LinearLayout.LayoutParams progParams = new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 30),
                UiUtils.dpToPx(context, 30)
        );
        progParams.gravity = Gravity.CENTER_HORIZONTAL;
        progParams.topMargin = UiUtils.dpToPx(context, 16);
        progParams.bottomMargin = UiUtils.dpToPx(context, 16);
        progress.setLayoutParams(progParams);
        root.addView(progress);

        ScrollView scroll = new ScrollView(context);
        LinearLayout listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        root.addView(scroll);

        dialog.setContentView(root);
        dialog.show();

        AeroCropApiService api = ApiClient.getService(context);
        api.listScans("leaf", 25, null).enqueue(new Callback<ApiResponse<List<DashboardModels.ScanRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.ScanRecord>>> response
            ) {
                if (!dialog.isShowing()) return;
                progress.setVisibility(View.GONE);
                listContainer.removeAllViews();

                List<DashboardModels.ScanRecord> alerts = new ArrayList<>();
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    for (DashboardModels.ScanRecord scan : response.body().data) {
                        if (!isHealthy(scan)) {
                            alerts.add(scan);
                        }
                    }
                }

                if (alerts.isEmpty()) {
                    TextView empty = new TextView(context);
                    empty.setText("All Clear — no active leaf pathology alerts across your recent scans.");
                    empty.setTextColor(Color.parseColor("#64748B"));
                    empty.setTextSize(13.5f);
                    empty.setPadding(0, UiUtils.dpToPx(context, 12), 0, UiUtils.dpToPx(context, 12));
                    listContainer.addView(empty);
                    return;
                }

                for (DashboardModels.ScanRecord scan : alerts) {
                    listContainer.addView(buildAlertRow(context, scan, dialog));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call, @NonNull Throwable t) {
                if (!dialog.isShowing()) return;
                progress.setVisibility(View.GONE);
                TextView err = new TextView(context);
                err.setText("Unable to load alerts while offline.");
                err.setTextColor(Color.parseColor("#DC2626"));
                err.setTextSize(13f);
                listContainer.addView(err);
            }
        });
    }

    private static View buildAlertRow(
            @NonNull Context context,
            @NonNull DashboardModels.ScanRecord scan,
            @NonNull BottomSheetDialog dialog
    ) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_pinedepth_card);
        int pad = UiUtils.dpToPx(context, 13);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = UiUtils.dpToPx(context, 8);
        card.setLayoutParams(params);

        String condition = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.condition)
                ? scan.diagnosis.condition
                : "Attention Required";
        String severity = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)
                ? scan.diagnosis.severity
                : (!TextUtils.isEmpty(scan.severity) ? scan.severity : "moderate");
        String crop = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                ? scan.diagnosis.detectedCrop
                : (!TextUtils.isEmpty(scan.cropType) ? scan.cropType : "Crop Specimen");
        String sector = !TextUtils.isEmpty(scan.sectorName) ? scan.sectorName : "Field";
        String when = TimeFormatUtils.formatRelativeTime(scan.createdAt);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(condition);
        tvTitle.setTextColor(UiUtils.getSeverityColor(severity));
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        card.addView(tvTitle);

        TextView tvSub = new TextView(context);
        tvSub.setText(crop + " • " + sector + (TextUtils.isEmpty(when) ? "" : " • " + when));
        tvSub.setTextColor(Color.parseColor("#64748B"));
        tvSub.setTextSize(12f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subParams.topMargin = UiUtils.dpToPx(context, 3);
        tvSub.setLayoutParams(subParams);
        card.addView(tvSub);

        DiagnosticReportBinder.attachTactileSpring(card, () -> {
            dialog.dismiss();
            DiagnosticReportActivity.launch(context, scan);
        });
        return card;
    }

    private static boolean isHealthy(@NonNull DashboardModels.ScanRecord scan) {
        String sev = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)
                ? scan.diagnosis.severity.trim().toLowerCase(Locale.US)
                : (!TextUtils.isEmpty(scan.severity) ? scan.severity.trim().toLowerCase(Locale.US) : "healthy");
        return "healthy".equals(sev) || "none".equals(sev);
    }
}
