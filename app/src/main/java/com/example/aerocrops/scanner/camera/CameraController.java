package com.example.aerocrops.scanner.camera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.core.ZoomState;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Encapsulates CameraX lifecycle binding, Preview, ImageCapture, live ImageAnalysis,
 * hardware-clamped zoom, pinch-to-zoom, tap-to-focus, and torch control.
 */
public final class CameraController {

    public interface Callback {
        void onCameraReady(boolean hasFlashUnit, float appliedZoomRatio);
        void onCameraError(@NonNull String message);
        void onZoomChanged(float zoomRatio);
        void onTapFocus(float x, float y);
        void onFrameMetrics(@NonNull LeafFrameAnalyzer.FrameMetrics metrics);
    }

    public interface CaptureCallback {
        void onCaptured(@NonNull File rawPhotoFile);
        void onError(@NonNull String message);
    }

    private final Context context;
    private final LifecycleOwner lifecycleOwner;
    private final PreviewView previewView;
    private final ExecutorService executor;
    private final Callback callback;

    private ListenableFuture<ProcessCameraProvider> cameraProviderFuture;
    @Nullable
    private ImageCapture imageCapture;
    @Nullable
    private Camera boundCamera;
    @Nullable
    private LeafFrameAnalyzer frameAnalyzer;

    private float targetZoomRatio = 2.0f;
    private boolean torchEnabled = false;
    private boolean gesturesLocked = false;

    public CameraController(
            @NonNull Context context,
            @NonNull LifecycleOwner lifecycleOwner,
            @NonNull PreviewView previewView,
            @NonNull ExecutorService executor,
            @NonNull Callback callback
    ) {
        this.context = context;
        this.lifecycleOwner = lifecycleOwner;
        this.previewView = previewView;
        this.executor = executor;
        this.callback = callback;
        attachGestures();
    }

    public void start(float initialZoomRatio) {
        this.targetZoomRatio = initialZoomRatio;
        cameraProviderFuture = ProcessCameraProvider.getInstance(context);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider provider = cameraProviderFuture.get();
                bindUseCases(provider);
            } catch (Exception e) {
                callback.onCameraError("Unable to initialize camera");
            }
        }, ContextCompat.getMainExecutor(context));
    }

    private void bindUseCases(@NonNull ProcessCameraProvider provider) {
        int rotation = previewView.getDisplay() != null
                ? previewView.getDisplay().getRotation()
                : Surface.ROTATION_0;

        Preview preview = new Preview.Builder()
                .setTargetRotation(rotation)
                .build();

        imageCapture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetRotation(rotation)
                .build();

        frameAnalyzer = new LeafFrameAnalyzer(callback::onFrameMetrics);
        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setTargetRotation(rotation)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        imageAnalysis.setAnalyzer(executor, frameAnalyzer);

        CameraSelector selector = new CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                .build();

        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        try {
            provider.unbindAll();
            boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageCapture,
                    imageAnalysis
            );
            float applied = setZoomRatio(targetZoomRatio);
            callback.onCameraReady(hasFlashUnit(), applied);
        } catch (Exception e) {
            callback.onCameraError("Camera binding failed. You can still import from gallery.");
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachGestures() {
        ScaleGestureDetector scaleDetector = new ScaleGestureDetector(
                context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector detector) {
                        if (boundCamera == null || gesturesLocked) return false;
                        ZoomState state = boundCamera.getCameraInfo().getZoomState().getValue();
                        if (state == null) return false;
                        setZoomRatio(state.getZoomRatio() * detector.getScaleFactor());
                        return true;
                    }
                }
        );

        previewView.setOnTouchListener((view, event) -> {
            scaleDetector.onTouchEvent(event);
            if (!scaleDetector.isInProgress() && event.getAction() == MotionEvent.ACTION_UP && !gesturesLocked) {
                focusAt(event.getX(), event.getY());
            }
            return true;
        });
    }

    public void focusAt(float x, float y) {
        if (boundCamera == null) return;
        MeteringPoint point = previewView.getMeteringPointFactory().createPoint(x, y);
        FocusMeteringAction action = new FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF | FocusMeteringAction.FLAG_AE
        )
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build();

        boundCamera.getCameraControl().startFocusAndMetering(action);
        previewView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        callback.onTapFocus(x, y);
    }

    public float setZoomRatio(float requestedRatio) {
        float clamped = requestedRatio;
        if (boundCamera != null) {
            ZoomState state = boundCamera.getCameraInfo().getZoomState().getValue();
            if (state != null) {
                clamped = Math.max(state.getMinZoomRatio(), Math.min(requestedRatio, state.getMaxZoomRatio()));
            }
            boundCamera.getCameraControl().setZoomRatio(clamped);
        }
        targetZoomRatio = clamped;
        callback.onZoomChanged(clamped);
        return clamped;
    }

    public boolean hasFlashUnit() {
        return boundCamera != null && boundCamera.getCameraInfo().hasFlashUnit();
    }

    public boolean toggleTorch() {
        if (!hasFlashUnit()) return false;
        torchEnabled = !torchEnabled;
        if (boundCamera != null) {
            boundCamera.getCameraControl().enableTorch(torchEnabled);
        }
        return torchEnabled;
    }

    public void turnOffTorch() {
        if (torchEnabled && boundCamera != null && hasFlashUnit()) {
            torchEnabled = false;
            boundCamera.getCameraControl().enableTorch(false);
        }
    }

    public boolean isTorchEnabled() {
        return torchEnabled;
    }

    public boolean isReadyForCapture() {
        return imageCapture != null;
    }

    public void setAnalysisPaused(boolean paused) {
        this.gesturesLocked = paused;
        if (frameAnalyzer != null) {
            frameAnalyzer.setPaused(paused);
        }
    }

    public void capturePhoto(@NonNull File outputFile, @NonNull CaptureCallback captureCallback) {
        if (imageCapture == null) {
            captureCallback.onError("Camera not initialized");
            return;
        }

        ImageCapture.OutputFileOptions options =
                new ImageCapture.OutputFileOptions.Builder(outputFile).build();

        imageCapture.takePicture(options, executor, new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults results) {
                captureCallback.onCaptured(outputFile);
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                captureCallback.onError(exception.getMessage() != null ? exception.getMessage() : "Capture failed");
            }
        });
    }
}
