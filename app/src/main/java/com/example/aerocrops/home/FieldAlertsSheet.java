package com.example.aerocrops.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.crops.CropsCatalogActivity;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.DiagnosticReportActivity;
import com.example.aerocrops.scanner.DiagnosticReportBinder;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Modern Material 3 bottom sheet surfacing field health alerts.
 */
public final class FieldAlertsSheet {

    private FieldAlertsSheet() {}

    public static void show(@NonNull Context context) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        int pad = UiUtils.dpToPx(context, 20);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_obsidian);
        root.setPadding(pad, UiUtils.dpToPx(context, 12), pad, UiUtils.dpToPx(context, 24));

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

        // Header RelativeLayout (Title + Close Button)
        RelativeLayout header = new RelativeLayout(context);
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        headerParams.bottomMargin = UiUtils.dpToPx(context, 16);
        header.setLayoutParams(headerParams);

        LinearLayout titleBox = new LinearLayout(context);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        RelativeLayout.LayoutParams titleBoxParams = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
        );
        titleBoxParams.addRule(RelativeLayout.ALIGN_PARENT_START);
        titleBoxParams.addRule(RelativeLayout.CENTER_VERTICAL);
        titleBox.setLayoutParams(titleBoxParams);

        TextView title = new TextView(context);
        title.setText("Field Pathology Alerts");
        title.setTextColor(Color.parseColor("#0F172A"));
        title.setTextSize(18f);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);

        TextView subtitle = new TextView(context);
        subtitle.setText("Active leaf scans flagged for crop attention");
        subtitle.setTextColor(Color.parseColor("#64748B"));
        subtitle.setTextSize(12.5f);

        titleBox.addView(title);
        titleBox.addView(subtitle);
        header.addView(titleBox);

        // Close Button
        ImageView btnClose = new ImageView(context);
        RelativeLayout.LayoutParams closeParams = new RelativeLayout.LayoutParams(
                UiUtils.dpToPx(context, 36),
                UiUtils.dpToPx(context, 36)
        );
        closeParams.addRule(RelativeLayout.ALIGN_PARENT_END);
        closeParams.addRule(RelativeLayout.CENTER_VERTICAL);
        btnClose.setLayoutParams(closeParams);
        btnClose.setImageResource(R.drawable.ic_close);
        btnClose.setColorFilter(Color.parseColor("#64748B"));
        btnClose.setBackgroundResource(R.drawable.bg_icon_button);
        btnClose.setPadding(
                UiUtils.dpToPx(context, 8),
                UiUtils.dpToPx(context, 8),
                UiUtils.dpToPx(context, 8),
                UiUtils.dpToPx(context, 8)
        );
        btnClose.setOnClickListener(v -> dialog.dismiss());
        header.addView(btnClose);

        root.addView(header);

        ProgressBar progress = new ProgressBar(context);
        LinearLayout.LayoutParams progParams = new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 28),
                UiUtils.dpToPx(context, 28)
        );
        progParams.gravity = Gravity.CENTER_HORIZONTAL;
        progParams.topMargin = UiUtils.dpToPx(context, 16);
        progParams.bottomMargin = UiUtils.dpToPx(context, 16);
        progress.setLayoutParams(progParams);
        root.addView(progress);

        ScrollView scroll = new ScrollView(context);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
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
                    listContainer.addView(buildEmptyState(context));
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
                err.setPadding(0, UiUtils.dpToPx(context, 12), 0, UiUtils.dpToPx(context, 12));
                listContainer.addView(err);
            }
        });
    }

    private static View buildEmptyState(@NonNull Context context) {
        LinearLayout emptyBox = new LinearLayout(context);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setPadding(0, UiUtils.dpToPx(context, 20), 0, UiUtils.dpToPx(context, 16));

        ImageView icon = new ImageView(context);
        icon.setLayoutParams(new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 48),
                UiUtils.dpToPx(context, 48)
        ));
        icon.setImageResource(R.drawable.ic_check_circle);
        icon.setColorFilter(Color.parseColor("#10B981"));

        TextView text = new TextView(context);
        text.setText("All Fields Healthy");
        text.setTextColor(Color.parseColor("#0F172A"));
        text.setTextSize(16f);
        text.setTypeface(text.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        textParams.topMargin = UiUtils.dpToPx(context, 10);
        text.setLayoutParams(textParams);

        TextView sub = new TextView(context);
        sub.setText("No active pathology risks detected across recent leaf scans.");
        sub.setTextColor(Color.parseColor("#64748B"));
        sub.setTextSize(12.5f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subParams.topMargin = UiUtils.dpToPx(context, 4);
        sub.setLayoutParams(subParams);

        emptyBox.addView(icon);
        emptyBox.addView(text);
        emptyBox.addView(sub);
        return emptyBox;
    }

    private static View buildAlertRow(
            @NonNull Context context,
            @NonNull DashboardModels.ScanRecord scan,
            @NonNull BottomSheetDialog dialog
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(Color.parseColor("#FFFFFF"));
        card.setRadius(UiUtils.dpToPx(context, 16));
        card.setStrokeColor(Color.parseColor("#E2E8F0"));
        card.setStrokeWidth(UiUtils.dpToPx(context, 1));
        card.setCardElevation(0f);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = UiUtils.dpToPx(context, 10);
        card.setLayoutParams(cardParams);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiUtils.dpToPx(context, 14);
        row.setPadding(pad, pad, pad, pad);

        String condition = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.condition)
                ? scan.diagnosis.condition
                : "Attention Required";
        String severity = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)
                ? scan.diagnosis.severity
                : (!TextUtils.isEmpty(scan.severity) ? scan.severity : "moderate");
        String crop = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                ? scan.diagnosis.detectedCrop
                : (!TextUtils.isEmpty(scan.cropType) ? scan.cropType : "Crop Specimen");
        String sector = !TextUtils.isEmpty(scan.sectorName) ? scan.sectorName : "Field Sector";
        String when = TimeFormatUtils.formatRelativeTime(scan.createdAt);

        // Circular Icon Badge
        MaterialCardView badge = new MaterialCardView(context);
        int badgeSize = UiUtils.dpToPx(context, 44);
        badge.setLayoutParams(new LinearLayout.LayoutParams(badgeSize, badgeSize));
        badge.setRadius(badgeSize / 2f);
        badge.setCardElevation(0f);
        badge.setStrokeWidth(UiUtils.dpToPx(context, 1));

        int sevColor = UiUtils.getSeverityColor(severity);
        String sevLower = severity.toLowerCase(Locale.US);
        if (sevLower.contains("critical") || sevLower.contains("high")) {
            badge.setCardBackgroundColor(Color.parseColor("#FEF2F2"));
            badge.setStrokeColor(Color.parseColor("#FECACA"));
        } else if (sevLower.contains("moderate") || sevLower.contains("medium")) {
            badge.setCardBackgroundColor(Color.parseColor("#FEF3C7"));
            badge.setStrokeColor(Color.parseColor("#FDE68A"));
        } else {
            badge.setCardBackgroundColor(Color.parseColor("#ECFDF5"));
            badge.setStrokeColor(Color.parseColor("#A7F3D0"));
        }

        ImageView cropIcon = new ImageView(context);
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(
                UiUtils.dpToPx(context, 24),
                UiUtils.dpToPx(context, 24)
        );
        iconParams.gravity = Gravity.CENTER;
        cropIcon.setLayoutParams(iconParams);
        cropIcon.setImageResource(CropsCatalogActivity.resolveCropDrawableRes(crop));
        badge.addView(cropIcon);

        // Center Content Box
        LinearLayout contentBox = new LinearLayout(context);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        );
        contentParams.leftMargin = UiUtils.dpToPx(context, 12);
        contentParams.rightMargin = UiUtils.dpToPx(context, 8);
        contentBox.setLayoutParams(contentParams);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(condition);
        tvTitle.setTextColor(Color.parseColor("#0F172A"));
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(tvTitle.getTypeface(), Typeface.BOLD);

        TextView tvSub = new TextView(context);
        tvSub.setText(crop + " • " + sector + (TextUtils.isEmpty(when) ? "" : " • " + when));
        tvSub.setTextColor(Color.parseColor("#64748B"));
        tvSub.setTextSize(12f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subParams.topMargin = UiUtils.dpToPx(context, 2);
        tvSub.setLayoutParams(subParams);

        contentBox.addView(tvTitle);
        contentBox.addView(tvSub);

        // Right Chevron
        ImageView chevron = new ImageView(context);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 16),
                UiUtils.dpToPx(context, 16)
        ));
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(sevColor);

        row.addView(badge);
        row.addView(contentBox);
        row.addView(chevron);
        card.addView(row);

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
