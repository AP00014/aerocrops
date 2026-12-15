package com.example.aerocrops.scanner.ui;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.models.DashboardModels;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dialog builders for scanner metadata selection, gallery import vs cloud history, and scan picking.
 */
public final class ScannerDialogs {

    private static final String[] CROP_OPTIONS = new String[]{
            "Auto Detect", "Corn", "Tomato", "Wheat", "Soybean", "Potato", "Rice", "Coffee", "Apple", "Cotton"
    };

    public interface CropSectorListener {
        void onSelected(@NonNull String cropType, @NonNull String sectorName);
    }

    public interface ScanLibraryListener {
        void onImportFromGallery();
        void onViewRecentCloudScans();
    }

    public interface RecentScanSelectedListener {
        void onScanSelected(@NonNull DashboardModels.ScanRecord scan);
    }

    private ScannerDialogs() {}

    public static void showCropAndSectorDialog(
            @NonNull Context context,
            @NonNull String currentCropType,
            @NonNull String currentSectorName,
            @NonNull CropSectorListener listener
    ) {
        int currentIdx = 0;
        for (int i = 0; i < CROP_OPTIONS.length; i++) {
            if (CROP_OPTIONS[i].equalsIgnoreCase(currentCropType)) {
                currentIdx = i;
                break;
            }
        }

        final int[] chosenIndex = {currentIdx};
        final EditText sectorInput = new EditText(context);
        sectorInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        sectorInput.setHint("Sector name (e.g., North Sector 4)");
        sectorInput.setText(currentSectorName);

        int pad = UiUtils.dpToPx(context, 20);
        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(pad, pad / 2, pad, 0);
        wrapper.addView(sectorInput);

        new AlertDialog.Builder(context)
                .setTitle("Select Crop & Field Sector")
                .setSingleChoiceItems(CROP_OPTIONS, currentIdx, (dialog, which) -> chosenIndex[0] = which)
                .setView(wrapper)
                .setPositiveButton("Apply", (dialog, which) -> {
                    String crop = CROP_OPTIONS[chosenIndex[0]];
                    String resolvedCrop = "Auto Detect".equals(crop) ? "Unknown Crop" : crop;
                    String sector = sectorInput.getText().toString().trim();
                    listener.onSelected(
                            resolvedCrop,
                            TextUtils.isEmpty(sector) ? currentSectorName : sector
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void showScanLibraryMenu(
            @NonNull Context context,
            @NonNull ScanLibraryListener listener
    ) {
        String[] options = new String[]{
                "Import Leaf Photo from Gallery",
                "View Recent Cloud Scans"
        };
        new AlertDialog.Builder(context)
                .setTitle("Scan Library")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        listener.onImportFromGallery();
                    } else {
                        listener.onViewRecentCloudScans();
                    }
                })
                .show();
    }

    public static void showRecentScansPicker(
            @NonNull Context context,
            @NonNull List<DashboardModels.ScanRecord> scans,
            @NonNull RecentScanSelectedListener listener
    ) {
        List<String> labels = new ArrayList<>();
        for (DashboardModels.ScanRecord s : scans) {
            String cond = (s.diagnosis != null && !TextUtils.isEmpty(s.diagnosis.condition))
                    ? s.diagnosis.condition
                    : s.mode;
            String ndvi = s.diagnosis != null
                    ? String.format(Locale.US, " (NDVI %.2f)", s.diagnosis.ndviEstimate)
                    : "";
            String crop = !TextUtils.isEmpty(s.cropType) ? s.cropType + " • " : "";
            labels.add(crop + cond + ndvi);
        }

        new AlertDialog.Builder(context)
                .setTitle("Recent Cloud Scans")
                .setItems(labels.toArray(new String[0]), (d, idx) -> listener.onScanSelected(scans.get(idx)))
                .setNegativeButton("Close", null)
                .show();
    }
}
