package com.example.aerocrops.scanner;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.common.KeyboardInsetsHelper;
import com.example.aerocrops.common.RemoteImageLoader;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.camera.CameraController;
import com.example.aerocrops.scanner.camera.ImagePreprocessor;
import com.example.aerocrops.scanner.camera.LeafFrameAnalyzer;
import com.example.aerocrops.scanner.data.ScanRepository;
import com.example.aerocrops.scanner.ui.AiAgronomistSheetController;
import com.example.aerocrops.scanner.ui.ScannerDialogs;
import com.example.aerocrops.scanner.ui.ScannerHudController;
import com.example.aerocrops.weather.DeviceLocationProvider;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Flagship CameraX Scanner Activity powered by live Smart Guidance HUD,
 * real-time YUV optical CV (lighting, glare, sharpness, foliage lock),
 * EXIF-aware image preprocessing, and Apple-grade Diagnostic Report bottom sheet.
 */
public class ScannerActivity extends AppCompatActivity {

    public static final String EXTRA_FARM_ID = "extra_farm_id";
    public static final String EXTRA_SECTOR_ID = "extra_sector_id";
    public static final String EXTRA_SECTOR_NAME = "extra_sector_name";
    public static final String EXTRA_CROP_TYPE = "extra_crop_type";
    public static final String EXTRA_TARGET_CROP_LOCKED = "extra_target_crop_locked";

    public static void launchForTargetCrop(
            @NonNull android.content.Context context,
            @NonNull String cropName
    ) {
        Intent intent = new Intent(context, ScannerActivity.class);
        intent.putExtra(EXTRA_CROP_TYPE, cropName);
        intent.putExtra(EXTRA_TARGET_CROP_LOCKED, true);
        context.startActivity(intent);
    }

    public static void launchForSector(
            @NonNull android.content.Context context,
            @Nullable String farmId,
            @Nullable String sectorId,
            @Nullable String sectorName,
            @Nullable String cropType
    ) {
        Intent intent = new Intent(context, ScannerActivity.class);
        if (!TextUtils.isEmpty(farmId)) intent.putExtra(EXTRA_FARM_ID, farmId);
        if (!TextUtils.isEmpty(sectorId)) intent.putExtra(EXTRA_SECTOR_ID, sectorId);
        if (!TextUtils.isEmpty(sectorName)) intent.putExtra(EXTRA_SECTOR_NAME, sectorName);
        if (!TextUtils.isEmpty(cropType)) intent.putExtra(EXTRA_CROP_TYPE, cropType);
        context.startActivity(intent);
    }

    private CameraController cameraController;
    private ScannerHudController hudController;
    private ScanRepository scanRepository;
    private ExecutorService cameraExecutor;

    private String selectedScanType = "leaf";
    private String selectedScanMode = "STEM_VEIN";
    private String selectedZoomLabel = "1x MACRO";
    @Nullable
    private String selectedFarmId;
    @Nullable
    private String selectedSectorId;
    private String selectedCropType = "";
    private boolean targetCropLocked = false;
    private String selectedSectorName = "";
    private boolean isScanning = false;
    @Nullable
    private Double currentShotLat;
    @Nullable
    private Double currentShotLng;

    @Nullable
    private Bitmap lastPreviewBitmap;

    private final ActivityResultLauncher<String[]> requestLocationLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                if (DeviceLocationProvider.hasLocationPermission(this)) {
                    warmUpShotLocation();
                }
            });

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    cameraController.start(1.0f);
                    ensureShotLocationReady();
                } else {
                    new AlertDialog.Builder(this)
                            .setTitle("Camera Permission Needed")
                            .setMessage("Grant camera access to scan leaves live, or pick an existing photo from your gallery.")
                            .setPositiveButton("Import from Gallery", (d, w) -> launchGalleryPicker())
                            .setNegativeButton("Close", (d, w) -> finish())
                            .setCancelable(false)
                            .show();
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickMediaLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) analyzeGalleryImage(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera);

        // Keep white status-bar icons over the dark live camera viewfinder
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(false);
            insetsController.setAppearanceLightNavigationBars(false);
        }

        cameraExecutor = Executors.newSingleThreadExecutor();
        scanRepository = new ScanRepository(ApiClient.getService(this), ApiClient.getSessionManager(this));
        hudController = new ScannerHudController(this);

        applyLaunchSectorExtras(getIntent());

        applyWindowInsets();
        initCameraController();
        setupInteractions();

        hudController.startIdleAnimations();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            cameraController.start(1.0f);
            ensureShotLocationReady();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void ensureShotLocationReady() {
        if (DeviceLocationProvider.hasLocationPermission(this)) {
            warmUpShotLocation();
        } else {
            // Also resolve cached/IP fallback right away and politely request GPS for exact field microclimate
            DeviceLocationProvider.Coordinates fallback = DeviceLocationProvider.getLastBestCoordinates(this);
            if (fallback != null) {
                currentShotLat = fallback.latitude;
                currentShotLng = fallback.longitude;
            }
            requestLocationLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    private void warmUpShotLocation() {
        DeviceLocationProvider.Coordinates immediate = DeviceLocationProvider.getLastBestCoordinates(this);
        if (immediate != null) {
            currentShotLat = immediate.latitude;
            currentShotLng = immediate.longitude;
        }
        DeviceLocationProvider.requestFreshCoordinates(this, 3500L, coords -> {
            if (isFinishing() || isDestroyed() || coords == null) return;
            currentShotLat = coords.latitude;
            currentShotLng = coords.longitude;
        });
    }

    private void applyLaunchSectorExtras(@Nullable Intent intent) {
        if (intent == null) return;
        String farmId = intent.getStringExtra(EXTRA_FARM_ID);
        String sectorId = intent.getStringExtra(EXTRA_SECTOR_ID);
        String sectorName = intent.getStringExtra(EXTRA_SECTOR_NAME);
        String cropType = intent.getStringExtra(EXTRA_CROP_TYPE);
        boolean locked = intent.getBooleanExtra(EXTRA_TARGET_CROP_LOCKED, false);

        if (!TextUtils.isEmpty(farmId)) selectedFarmId = farmId;
        if (!TextUtils.isEmpty(sectorId)) selectedSectorId = sectorId;
        if (!TextUtils.isEmpty(sectorName)) selectedSectorName = sectorName;
        if (!TextUtils.isEmpty(cropType) && !"General Crop".equalsIgnoreCase(cropType)) {
            selectedCropType = cropType.trim();
            targetCropLocked = locked;
        } else {
            targetCropLocked = false;
        }
        hudController.setTargetCropFocus(selectedCropType, targetCropLocked);

        if (targetCropLocked && !TextUtils.isEmpty(selectedCropType)) {
            Toast.makeText(this, "Focused on " + selectedCropType, Toast.LENGTH_SHORT).show();
        } else if (!TextUtils.isEmpty(sectorName)) {
            Toast.makeText(this, "Scanning for " + sectorName, Toast.LENGTH_SHORT).show();
        }
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            View topControls = findViewById(R.id.topControls);
            if (topControls != null) topControls.setPadding(0, systemBars.top + 24, 0, 0);

            View captureContainer = findViewById(R.id.captureContainer);
            if (captureContainer != null) captureContainer.setPadding(0, 0, 0, systemBars.bottom + 36);
            return insets;
        });
    }

    private void initCameraController() {
        cameraController = new CameraController(
                this,
                this,
                findViewById(R.id.cameraPreview),
                cameraExecutor,
                new CameraController.Callback() {
                    @Override
                    public void onCameraReady(boolean hasFlashUnit, float appliedZoomRatio) {
                        if (isFinishing() || isDestroyed()) return;
                        hudController.updateFlashUI(cameraController.isTorchEnabled(), hasFlashUnit);
                        selectedZoomLabel = hudController.updateZoomUI(appliedZoomRatio);
                    }

                    @Override
                    public void onCameraError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(ScannerActivity.this, message, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onZoomChanged(float zoomRatio) {
                        if (isFinishing() || isDestroyed()) return;
                        selectedZoomLabel = hudController.updateZoomUI(zoomRatio);
                    }

                    @Override
                    public void onTapFocus(float x, float y) {
                        if (isFinishing() || isDestroyed()) return;
                        hudController.animateFocusRing(x, y);
                    }

                    @Override
                    public void onFrameMetrics(@NonNull LeafFrameAnalyzer.FrameMetrics metrics) {
                        runOnUiThread(() -> hudController.updateLiveHud(metrics));
                    }
                }
        );
    }

    private void setupInteractions() {
        View btnClose = findViewById(R.id.btnClose);
        if (btnClose != null) btnClose.setOnClickListener(v -> finish());

        // Locked Target Crop Pill: tap to switch crop, tap × to unlock to Auto-Detect
        View targetCropPill = findViewById(R.id.layoutTargetCropPill);
        if (targetCropPill != null) {
            targetCropPill.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                com.example.aerocrops.crops.CropsCatalogActivity.launch(ScannerActivity.this);
                finish();
            });
        }
        View btnClearTarget = findViewById(R.id.btnClearTargetCrop);
        if (btnClearTarget != null) {
            btnClearTarget.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                targetCropLocked = false;
                selectedCropType = "";
                hudController.setTargetCropFocus(null, false);
                Toast.makeText(this, "Switched to Auto-Detect", Toast.LENGTH_SHORT).show();
            });
        }

        // Smart Guidance HUD pill interactive tap (enables torch in low light, or lets user tag crop/sector)
        View hudPill = findViewById(R.id.hudStatusPill);
        if (hudPill != null) {
            hudPill.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                if (hudController.getLastGuidanceState() == LeafFrameAnalyzer.GuidanceState.LOW_LIGHT
                        && cameraController.hasFlashUnit()
                        && !cameraController.isTorchEnabled()) {
                    boolean enabled = cameraController.toggleTorch();
                    hudController.updateFlashUI(enabled, true);
                } else {
                    ScannerDialogs.showCropAndSectorDialog(
                            this,
                            selectedCropType,
                            selectedSectorName,
                            (crop, sector) -> {
                                selectedCropType = crop;
                                selectedSectorName = sector;
                                targetCropLocked = !TextUtils.isEmpty(crop);
                                hudController.setTargetCropFocus(selectedCropType, targetCropLocked);
                                String label = !TextUtils.isEmpty(crop)
                                        ? crop
                                        : (!TextUtils.isEmpty(sector) ? sector : "Auto Detect");
                                Toast.makeText(this, "Target: " + label, Toast.LENGTH_SHORT).show();
                            }
                    );
                }
            });
        }

        View captureBtn = findViewById(R.id.btnCaptureInner);
        if (captureBtn != null) {
            captureBtn.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                animateShutterPress(v);
                captureAndAnalyzeLeaf();
            });
        }

        View btnRecentScans = findViewById(R.id.btnRecentScans);
        if (btnRecentScans != null) {
            btnRecentScans.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                RecentScansActivity.launch(this);
            });
        }

        View btnGalleryImport = findViewById(R.id.btnGalleryImport);
        if (btnGalleryImport != null) {
            btnGalleryImport.setOnClickListener(v -> {
                if (isScanning) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                        .start();
                launchGalleryPicker();
            });
        }

        View btnFlash = findViewById(R.id.btnFlash);
        if (btnFlash != null) {
            btnFlash.setOnClickListener(v -> {
                if (!cameraController.hasFlashUnit()) {
                    Toast.makeText(this, "Flash torch unavailable on this device", Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean enabled = cameraController.toggleTorch();
                hudController.updateFlashUI(enabled, true);
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            });
        }

        View tvZoom1x = findViewById(R.id.tvZoom1x);
        View tvZoom2x = findViewById(R.id.tvZoom2x);
        if (tvZoom1x != null) {
            tvZoom1x.setOnClickListener(v -> {
                cameraController.setZoomRatio(1.0f);
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            });
        }
        if (tvZoom2x != null) {
            tvZoom2x.setOnClickListener(v -> {
                cameraController.setZoomRatio(2.0f);
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            });
        }

        setupModeCarousel();
    }

    private void animateShutterPress(@NonNull View v) {
        v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(200)
                                .setInterpolator(new OvershootInterpolator(1.5f))
                                .start()
                ).start();
    }

    private void setupModeCarousel() {
        HorizontalScrollView scroll = findViewById(R.id.typeSelectorScroll);
        TextView[] modes = new TextView[]{
                findViewById(R.id.tvModeLeafBlade),
                findViewById(R.id.tvModeStemVein),
                findViewById(R.id.tvModeWholePlant),
                findViewById(R.id.tvModePestBlight)
        };
        String[] modeKeys = new String[]{"LEAF_BLADE", "STEM_VEIN", "WHOLE_PLANT", "PEST_BLIGHT"};

        for (int i = 0; i < modes.length; i++) {
            final TextView mode = modes[i];
            final String modeKey = modeKeys[i];
            if (mode == null) continue;

            mode.setOnClickListener(v -> {
                selectedScanMode = modeKey;
                selectedScanType = "leaf";
                for (TextView t : modes) {
                    if (t != null) t.setTextColor(Color.WHITE);
                }
                ((TextView) v).setTextColor(Color.parseColor("#34D399"));

                if (scroll != null) {
                    int scrollX = (v.getLeft() + (v.getWidth() / 2)) - (scroll.getWidth() / 2);
                    scroll.smoothScrollTo(scrollX, 0);
                }
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            });
        }
    }

    private void launchGalleryPicker() {
        pickMediaLauncher.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()
        );
    }

    private void captureAndAnalyzeLeaf() {
        if (!cameraController.isReadyForCapture()) {
            new AlertDialog.Builder(this)
                    .setTitle("Camera Unavailable")
                    .setMessage("No active camera sensor detected. Would you like to analyze a leaf photo from your gallery instead?")
                    .setPositiveButton("Import from Gallery", (d, w) -> launchGalleryPicker())
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        beginScanPipeline(targetCropLocked && !TextUtils.isEmpty(selectedCropType)
                ? "Capturing " + selectedCropType + " specimen..."
                : "Capturing optical specimen...");
        File rawFile = new File(getCacheDir(), "aerocrop_raw_" + System.currentTimeMillis() + ".jpg");

        cameraController.capturePhoto(rawFile, new CameraController.CaptureCallback() {
            @Override
            public void onCaptured(@NonNull File capturedFile) {
                DeviceLocationProvider.Coordinates live = DeviceLocationProvider.getLastBestCoordinates(ScannerActivity.this);
                Double lat = live != null ? live.latitude : currentShotLat;
                Double lng = live != null ? live.longitude : currentShotLng;
                preprocessAndUpload(
                        () -> ImagePreprocessor.processCapturedFile(ScannerActivity.this, capturedFile),
                        capturedFile,
                        lat,
                        lng
                );
            }

            @Override
            public void onError(@NonNull String message) {
                ScanRepository.cleanupTempFile(rawFile);
                runOnUiThread(() -> failScan("Capture failed: " + message));
            }
        });
    }

    private void analyzeGalleryImage(@NonNull Uri uri) {
        if (isScanning || cameraExecutor == null || cameraExecutor.isShutdown()) return;
        beginScanPipeline(targetCropLocked && !TextUtils.isEmpty(selectedCropType)
                ? "Inspecting " + selectedCropType + " photo..."
                : "Preparing gallery leaf specimen...");
        cameraExecutor.execute(() -> {
            DeviceLocationProvider.Coordinates exifCoords = DeviceLocationProvider.extractExifCoordinates(ScannerActivity.this, uri);
            DeviceLocationProvider.Coordinates resolved = exifCoords != null
                    ? exifCoords
                    : DeviceLocationProvider.getLastBestCoordinates(ScannerActivity.this);
            Double lat = resolved != null ? resolved.latitude : currentShotLat;
            Double lng = resolved != null ? resolved.longitude : currentShotLng;
            preprocessAndUpload(() -> ImagePreprocessor.processGalleryUri(ScannerActivity.this, uri), null, lat, lng);
        });
    }

    private interface ImageTask {
        ImagePreprocessor.ProcessedImage run() throws Exception;
    }

    private void preprocessAndUpload(
            @NonNull ImageTask task,
            @Nullable File rawToCleanup,
            @Nullable Double shotLat,
            @Nullable Double shotLng
    ) {
        try {
            runOnUiThread(() -> hudController.updateAnalyzingStage("Optimizing image for pathology AI..."));
            ImagePreprocessor.ProcessedImage processed = task.run();
            ScanRepository.cleanupTempFile(rawToCleanup);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    ScanRepository.cleanupTempFile(processed.uploadFile);
                    return;
                }
                lastPreviewBitmap = processed.previewBitmap;
                hudController.showFrozenPreview(processed.previewBitmap);
                long kb = Math.max(1, processed.sizeBytes / 1024);
                hudController.updateAnalyzingStage("Uploading (" + kb + " KB) to AeroCrop Cloud...");

                ScanRepository.ScanMetadata meta = new ScanRepository.ScanMetadata(
                        selectedScanType,
                        selectedScanMode,
                        selectedFarmId,
                        selectedSectorId,
                        selectedSectorName,
                        selectedCropType,
                        targetCropLocked && !TextUtils.isEmpty(selectedCropType),
                        selectedZoomLabel,
                        "",
                        shotLat,
                        shotLng
                );
                scanRepository.uploadScan(processed.uploadFile, meta, new ScanRepository.ResultCallback<DashboardModels.ScanRecord>() {
                    @Override
                    public void onSuccess(@NonNull DashboardModels.ScanRecord scan) {
                        if (isFinishing() || isDestroyed()) return;
                        boolean isMismatch = "mismatch".equalsIgnoreCase(scan.status)
                                || (scan.diagnosis != null && Boolean.FALSE.equals(scan.diagnosis.targetCropMatch));
                        if (isMismatch) {
                            showTargetCropMismatchDialog(scan);
                            return;
                        }
                        View badge = findViewById(R.id.ivRecentScanBadge);
                        if (badge != null) badge.setVisibility(View.VISIBLE);
                        hudController.completeProgress();
                        showDiagnosisBottomSheet(scan, processed.previewBitmap);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        if (isFinishing() || isDestroyed()) return;
                        failScan(message);
                    }
                });
            });
        } catch (Throwable t) {
            ScanRepository.cleanupTempFile(rawToCleanup);
            String msg = t instanceof OutOfMemoryError
                    ? "Image was too large to process. Please try scanning again."
                    : ("Image processing error: " + (t.getMessage() != null ? t.getMessage() : "unexpected error"));
            runOnUiThread(() -> failScan(msg));
        }
    }

    private void beginScanPipeline(@NonNull String initialStage) {
        isScanning = true;
        cameraController.setAnalysisPaused(true);
        hudController.startScanningAnimation(initialStage);
    }

    private void failScan(@NonNull String message) {
        if (isFinishing() || isDestroyed()) return;
        resetScanningState();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void resetScanningState() {
        isScanning = false;
        cameraController.setAnalysisPaused(false);
        hudController.resetScanningUI(false);
    }

    private void showTargetCropMismatchDialog(@NonNull DashboardModels.ScanRecord scan) {
        resetScanningState();
        if (isFinishing() || isDestroyed()) return;

        String expected = !TextUtils.isEmpty(selectedCropType)
                ? selectedCropType
                : (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.expectedCrop)
                        ? scan.diagnosis.expectedCrop
                        : "Selected Crop");
        String observed = (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.observedSubject))
                ? scan.diagnosis.observedSubject
                : null;
        boolean sawOtherPlant = scan.diagnosis != null
                && Boolean.TRUE.equals(scan.diagnosis.isPlantDetected)
                && !TextUtils.isEmpty(observed)
                && !expected.equalsIgnoreCase(observed);
        String reason = (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.mismatchReason))
                ? scan.diagnosis.mismatchReason
                : (sawOtherPlant
                        ? "This looks like " + observed + ", not " + expected + ". Point the camera at a " + expected + " leaf."
                        : "No " + expected + " plant was detected. Point directly at a " + expected + " leaf and try again.");

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Not " + expected)
                .setMessage(reason)
                .setPositiveButton("Retake for " + expected, (d, w) -> d.dismiss())
                .setNegativeButton("Auto-Detect", (d, w) -> {
                    targetCropLocked = false;
                    selectedCropType = "";
                    hudController.setTargetCropFocus(null, false);
                    Toast.makeText(this, "Switched to Auto-Detect", Toast.LENGTH_SHORT).show();
                });

        if (sawOtherPlant) {
            builder.setNeutralButton("Focus on " + observed, (d, w) -> {
                selectedCropType = observed;
                targetCropLocked = true;
                hudController.setTargetCropFocus(observed, true);
                Toast.makeText(this, "Focused on " + observed, Toast.LENGTH_SHORT).show();
            });
        }

        try {
            builder.show();
        } catch (WindowManager.BadTokenException ignored) {
        }
    }

    private void showDiagnosisBottomSheet(
            @NonNull DashboardModels.ScanRecord scan,
            @Nullable Bitmap previewBitmap
    ) {
        if (isFinishing() || isDestroyed()) {
            resetScanningState();
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(this, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        View sheet = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_diagnosis, null);
        dialog.setContentView(sheet);
        dialog.setCancelable(true);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        View layoutAiDock = sheet.findViewById(R.id.layoutAiDockContainer);
        if (layoutAiDock != null) {
            KeyboardInsetsHelper.bind(sheet, layoutAiDock);
        }

        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    bottomSheet.setLayoutParams(lp);
                }
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        DiagnosticReportBinder.BindingHandle handle = DiagnosticReportBinder.bind(
                this,
                sheet,
                scan,
                previewBitmap != null ? previewBitmap : lastPreviewBitmap,
                new DiagnosticReportBinder.ReportActions() {
                    @Override
                    public void onBack() {
                        dialog.dismiss();
                        resetScanningState();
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
                        AiAgronomistSheetController.show(ScannerActivity.this, scan, null, true);
                    }

                    @Override
                    public void onSendAiAgronomistQuery(String query) {
                        AiAgronomistSheetController.show(ScannerActivity.this, scan, query, false);
                    }
                }
        );

        dialog.setOnDismissListener(d -> {
            handle.release();
            if (isScanning) resetScanningState();
        });
        try {
            dialog.show();
        } catch (android.view.WindowManager.BadTokenException e) {
            handle.release();
            resetScanningState();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isScanning) {
            refreshLatestScanThumbnail();
        }
    }

    private void refreshLatestScanThumbnail() {
        scanRepository.fetchRecentScans(1, new ScanRepository.ResultCallback<List<DashboardModels.ScanRecord>>() {
            @Override
            public void onSuccess(@NonNull List<DashboardModels.ScanRecord> scans) {
                if (isFinishing() || isDestroyed() || isScanning) return;
                ImageView ivThumb = findViewById(R.id.ivRecentScanThumb);
                View badge = findViewById(R.id.ivRecentScanBadge);

                if (scans.isEmpty()) {
                    lastPreviewBitmap = null;
                    if (ivThumb != null) {
                        ivThumb.setImageDrawable(null);
                    }
                    if (badge != null) {
                        badge.setVisibility(View.GONE);
                    }
                    return;
                }

                DashboardModels.ScanRecord latest = scans.get(0);
                if (badge != null) badge.setVisibility(View.VISIBLE);
                if (ivThumb != null && !TextUtils.isEmpty(latest.imageUrl)) {
                    RemoteImageLoader.load(ivThumb, latest.imageUrl, 256, 0);
                }
            }

            @Override
            public void onError(@NonNull String message) {
                // Keep current thumbnail state silently when offline
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        cameraController.turnOffTorch();
        hudController.updateFlashUI(false, cameraController.hasFlashUnit());
    }

    @Override
    protected void onDestroy() {
        hudController.destroy();
        if (cameraExecutor != null) cameraExecutor.shutdown();
        super.onDestroy();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
