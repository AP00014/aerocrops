package com.example.aerocrops.scanner;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.R;
import com.google.common.util.concurrent.ListenableFuture;

public class ScannerActivity extends AppCompatActivity {

    private PreviewView cameraPreview;
    private ListenableFuture<ProcessCameraProvider> cameraProviderFuture;
    
    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    startCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Add nice fade-in animation for a modern transition from the Dashboard
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera);
        
        cameraPreview = findViewById(R.id.cameraPreview);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            
            // Apply top inset to topControls (so it pushes down below notch/status bar)
            View topControls = findViewById(R.id.topControls);
            if (topControls != null) {
                topControls.setPadding(0, systemBars.top + 32, 0, 0); 
            }
            
            // Apply bottom inset to captureContainer (so it pushes up above nav bar)
            View captureContainer = findViewById(R.id.captureContainer);
            if (captureContainer != null) {
                captureContainer.setPadding(0, 0, 0, systemBars.bottom + 48); 
            }
            
            return insets;
        });

        setupInteractions();

        // Request camera permissions
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void setupInteractions() {
        View btnClose = findViewById(R.id.btnClose);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> finish());
        }
        
        View captureBtn = findViewById(R.id.btnCaptureInner);
        if (captureBtn != null) {
            captureBtn.setOnClickListener(v -> {
                // Haptic feedback for tactile feel
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                
                // Snappy press animation with spring/overshoot recovery
                v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(80)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> 
                        v.animate().scaleX(1f).scaleY(1f).setDuration(200)
                         .setInterpolator(new OvershootInterpolator(1.5f))
                         .start()
                    ).start();
                
                startScanningProcess();
            });
        }

        // Set up the recent scans thumbnail
        View btnRecentScans = findViewById(R.id.btnRecentScans);
        if (btnRecentScans != null) {
            btnRecentScans.setOnClickListener(v -> {
                // Subtle tap animation for the thumbnail
                v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80)
                    .withEndAction(() -> 
                        v.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
                    ).start();
                
                Toast.makeText(this, "Opening recent scans...", Toast.LENGTH_SHORT).show();
            });
        }

        // --- AI Glowing Border Idle Animation ---
        View aiGradientRing = findViewById(R.id.aiGradientRing);
        if (aiGradientRing != null) {
            // Elegant, continuous rotating sweep gradient
            ObjectAnimator rotate = ObjectAnimator.ofFloat(aiGradientRing, "rotation", 0f, 360f);
            rotate.setDuration(2500);
            rotate.setRepeatCount(ObjectAnimator.INFINITE);
            rotate.setInterpolator(new LinearInterpolator());
            rotate.start();
        }

        setupTypeSelector();
    }

    private void setupTypeSelector() {
        HorizontalScrollView scroll = findViewById(R.id.typeSelectorScroll);
        
        TextView[] modes = new TextView[]{
            findViewById(R.id.tvModeLeafBlade),
            findViewById(R.id.tvModeStemVein),
            findViewById(R.id.tvModeWholePlant),
            findViewById(R.id.tvModePestBlight)
        };

        for (TextView mode : modes) {
            if (mode != null) {
                mode.setOnClickListener(v -> {
                    // Reset all to white
                    for (TextView t : modes) {
                        if (t != null) {
                            t.setTextColor(Color.parseColor("#FFFFFF"));
                        }
                    }
                    
                    // Set tapped mode to active green
                    ((TextView) v).setTextColor(Color.parseColor("#59E8B5"));
                    
                    // Smoothly scroll the tapped item directly to the center of the screen
                    if (scroll != null) {
                        int scrollX = (v.getLeft() + (v.getWidth() / 2)) - (scroll.getWidth() / 2);
                        scroll.smoothScrollTo(scrollX, 0);
                    }
                    
                    // Subtle haptic feedback when changing modes
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                });
            }
        }
    }

    private void startCamera() {
        cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                bindPreview(cameraProvider);
            } catch (Exception e) {
                // Handle exception
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindPreview(@NonNull ProcessCameraProvider cameraProvider) {
        Preview preview = new Preview.Builder()
                .build();

        CameraSelector cameraSelector = new CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                .build();

        preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());

        try {
            cameraProvider.unbindAll();
            cameraProvider.bindToLifecycle(this, cameraSelector, preview);
        } catch (Exception e) {
            // Handle binding failure
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void startScanningProcess() {
        View topControls = findViewById(R.id.topControls);
        View typeSelectorScroll = findViewById(R.id.typeSelectorScroll);
        View layoutAnalyzing = findViewById(R.id.layoutAnalyzing);
        View scanLine = findViewById(R.id.scanLine);
        ImageView ivSync = findViewById(R.id.ivSync);
        TextView tvAnalyzingPercent = findViewById(R.id.tvAnalyzingPercent);
        View progressFill = findViewById(R.id.progressFill);
        View ivReticle = findViewById(R.id.ivReticle);
        View btnCaptureLayer = findViewById(R.id.btnCapture);

        // 1. Crossfade Top Controls & Type Selector into the Analyzing Card
        if (topControls != null) topControls.animate().alpha(0f).setDuration(300).start();
        if (typeSelectorScroll != null) {
            typeSelectorScroll.animate().alpha(0f).setDuration(300).withEndAction(() -> {
                typeSelectorScroll.setVisibility(View.GONE);
                if (topControls != null) topControls.setVisibility(View.GONE);

                if (layoutAnalyzing != null) {
                    layoutAnalyzing.setVisibility(View.VISIBLE);
                    layoutAnalyzing.animate().alpha(1f).setDuration(300).start();
                }
            }).start();
        }

        // 2. Spin the Sync Icon infinitely
        if (ivSync != null) {
            ObjectAnimator spin = ObjectAnimator.ofFloat(ivSync, "rotation", 0f, 360f);
            spin.setDuration(1200);
            spin.setRepeatCount(ObjectAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.start();
        }

        // 3. Progress Bar & Percent Text Animation (0 to 100%)
        if (progressFill != null && tvAnalyzingPercent != null) {
            // Anchor the scaling to the left edge of the progress bar
            progressFill.setPivotX(0f);
            progressFill.setScaleX(0f); // Start empty
            
            ValueAnimator progressAnim = ValueAnimator.ofInt(0, 100);
            progressAnim.setDuration(4000); // 4 seconds analysis
            progressAnim.setInterpolator(new DecelerateInterpolator());
            progressAnim.addUpdateListener(animation -> {
                int val = (int) animation.getAnimatedValue();
                tvAnalyzingPercent.setText(val + "%");
                // Scale from 0.0 to 1.0 (100% width)
                progressFill.setScaleX(val / 100f);
            });
            progressAnim.start();
        }

        // 4. Sweep the Scan Line down the Reticle continuously
        if (scanLine != null && ivReticle != null) {
            scanLine.setVisibility(View.VISIBLE);
            scanLine.setAlpha(0f);
            scanLine.animate().alpha(1f).setDuration(300).start();

            // Measure height dynamically after a tiny delay for layout bounds to settle
            ivReticle.post(() -> {
                float dist = ivReticle.getHeight();
                ObjectAnimator scanAnim = ObjectAnimator.ofFloat(scanLine, "translationY", 0f, dist);
                scanAnim.setDuration(1800);
                scanAnim.setRepeatCount(ObjectAnimator.INFINITE);
                scanAnim.setRepeatMode(ObjectAnimator.RESTART);
                scanAnim.setInterpolator(new LinearInterpolator());
                scanAnim.start();
            });
        }
        
        // Disable capture button during scan to prevent double clicks
        if (btnCaptureLayer != null) {
            btnCaptureLayer.setEnabled(false);
            btnCaptureLayer.animate().alpha(0.5f).setDuration(300).start();
        }
    }
}