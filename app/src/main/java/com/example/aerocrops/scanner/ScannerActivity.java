package com.example.aerocrops.scanner;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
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
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.R;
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
    private TextToSpeech textToSpeech;

    private String selectedScanType = "leaf";
    private String selectedScanMode = "STEM_VEIN";
    private String selectedZoomLabel = "1x MACRO";
    @Nullable
    private String selectedFarmId;
    @Nullable
    private String selectedSectorId;
    private String selectedCropType = "Unknown Crop";
    private String selectedSectorName = "Field Leaf Sample";
    private boolean isScanning = false;

    @Nullable
    private Bitmap lastPreviewBitmap;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    cameraController.start(1.0f);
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

        cameraExecutor = Executors.newSingleThreadExecutor();
        scanRepository = new ScanRepository(ApiClient.getService(this), ApiClient.getSessionManager(this));
        hudController = new ScannerHudController(this);

        applyLaunchSectorExtras(getIntent());

        applyWindowInsets();
        initCameraController();
        initTextToSpeech();
        setupInteractions();

        hudController.startIdleAnimations();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            cameraController.start(1.0f);
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void applyLaunchSectorExtras(@Nullable Intent intent) {
        if (intent == null) return;
        String farmId = intent.getStringExtra(EXTRA_FARM_ID);
        String sectorId = intent.getStringExtra(EXTRA_SECTOR_ID);
        String sectorName = intent.getStringExtra(EXTRA_SECTOR_NAME);
        String cropType = intent.getStringExtra(EXTRA_CROP_TYPE);
        if (!TextUtils.isEmpty(farmId)) selectedFarmId = farmId;
        if (!TextUtils.isEmpty(sectorId)) selectedSectorId = sectorId;
        if (!TextUtils.isEmpty(sectorName)) selectedSectorName = sectorName;
        if (!TextUtils.isEmpty(cropType) && !"General Crop".equalsIgnoreCase(cropType)) {
            selectedCropType = cropType;
        }
        if (!TextUtils.isEmpty(sectorName)) {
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

    private void initTextToSpeech() {
        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech.setLanguage(Locale.US);
            }
        });
    }

    private void setupInteractions() {
        View btnClose = findViewById(R.id.btnClose);
        if (btnClose != null) btnClose.setOnClickListener(v -> finish());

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
                                Toast.makeText(this, "Target: " + sector, Toast.LENGTH_SHORT).show();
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

        beginScanPipeline("Capturing optical specimen...");
        File rawFile = new File(getCacheDir(), "aerocrop_raw_" + System.currentTimeMillis() + ".jpg");

        cameraController.capturePhoto(rawFile, new CameraController.CaptureCallback() {
            @Override
            public void onCaptured(@NonNull File capturedFile) {
                preprocessAndUpload(() -> ImagePreprocessor.processCapturedFile(ScannerActivity.this, capturedFile), capturedFile);
            }

            @Override
            public void onError(@NonNull String message) {
                ScanRepository.cleanupTempFile(rawFile);
                runOnUiThread(() -> failScan("Capture failed: " + message));
            }
        });
    }

    private void analyzeGalleryImage(@NonNull Uri uri) {
        if (isScanning) return;
        beginScanPipeline("Preparing gallery leaf specimen...");
        cameraExecutor.execute(() ->
                preprocessAndUpload(() -> ImagePreprocessor.processGalleryUri(ScannerActivity.this, uri), null));
    }

    private interface ImageTask {
        ImagePreprocessor.ProcessedImage run() throws Exception;
    }

    private void preprocessAndUpload(@NonNull ImageTask task, @Nullable File rawToCleanup) {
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
                        selectedZoomLabel,
                        ""
                );
                scanRepository.uploadScan(processed.uploadFile, meta, new ScanRepository.ResultCallback<DashboardModels.ScanRecord>() {
                    @Override
                    public void onSuccess(@NonNull DashboardModels.ScanRecord scan) {
                        if (isFinishing() || isDestroyed()) return;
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
        } catch (Exception e) {
            ScanRepository.cleanupTempFile(rawToCleanup);
            runOnUiThread(() -> failScan("Image processing error: " + e.getMessage()));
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

    private void showDiagnosisBottomSheet(
            @NonNull DashboardModels.ScanRecord scan,
            @Nullable Bitmap previewBitmap
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_diagnosis, null);
        dialog.setContentView(sheet);
        dialog.setCancelable(true);

        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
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
                        if (textToSpeech != null) textToSpeech.stop();
                        dialog.dismiss();
                        resetScanningState();
                    }

                    @Override
                    public void onShare() {
                        Intent shareIntent = new Intent(Intent.ACTION_SEND);
                        shareIntent.setType("text/plain");
                        String condition = scan.diagnosis != null ? scan.diagnosis.condition : "Leaf Scan";
                        shareIntent.putExtra(
                                Intent.EXTRA_TEXT,
                                "AeroCrop Diagnostic Report: " + condition + " analyzed with AeroCrop Vision."
                        );
                        startActivity(Intent.createChooser(shareIntent, "Share Diagnostic Report"));
                    }

                    @Override
                    public void onOpenAiAgronomistVoice() {
                        openAiAgronomist(scan, null);
                    }

                    @Override
                    public void onSendAiAgronomistQuery(String query) {
                        openAiAgronomist(scan, query);
                    }
                }
        );

        dialog.setOnDismissListener(d -> {
            handle.release();
            if (textToSpeech != null) textToSpeech.stop();
            if (isScanning) resetScanningState();
        });
        dialog.show();
    }

    private void openAiAgronomist(@NonNull DashboardModels.ScanRecord scan, @Nullable String initialQuery) {
        AiAgronomistSheetController.show(ScannerActivity.this, scan, initialQuery);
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
        if (textToSpeech != null) textToSpeech.stop();
    }

    @Override
    protected void onDestroy() {
        hudController.destroy();
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        if (cameraExecutor != null) cameraExecutor.shutdown();
        super.onDestroy();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
