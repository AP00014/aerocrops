package com.example.aerocrops.scanner.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.scanner.camera.LeafFrameAnalyzer;

import java.util.Locale;

/**
 * Owns all Smart Guidance HUD updates (vector status pill, 3-channel optical telemetry bar,
 * reticle lock pulse, focus ring, zoom pill, frozen capture preview, and scan progress animations).
 */
public final class ScannerHudController {

    private static final int COLOR_EMERALD = Color.parseColor("#34D399");
    private static final int COLOR_AMBER = Color.parseColor("#F59E0B");
    private static final int COLOR_CRIMSON = Color.parseColor("#F87171");
    private static final int COLOR_SLATE = Color.parseColor("#94A3B8");
    private static final int COLOR_ALABASTER = Color.parseColor("#F3F7F5");
    private static final FastOutSlowInInterpolator PHYSICS = new FastOutSlowInInterpolator();

    private final Activity activity;
    private final ImageView ivFrozenPreview;
    private final ImageView ivReticle;
    private final ImageView ivRecentScanThumb;
    private final ImageView btnFlash;

    // Smart Guidance HUD Pill
    private final View hudStatusPill;
    private final ImageView ivHudIcon;
    private final TextView tvHudStatus;
    private final TextView tvHudReadiness;

    // Locked Target Crop Pill
    private final View layoutTargetCropPill;
    private final TextView tvTargetCropLabel;
    @Nullable
    private String lockedTargetCropName;

    // 3-Channel Live Optical Telemetry Bar
    private final View hudTelemetryBar;
    private final ImageView ivMetricFocus;
    private final TextView tvMetricFocus;
    private final ImageView ivMetricLight;
    private final TextView tvMetricLight;
    private final ImageView ivMetricFoliage;
    private final TextView tvMetricFoliage;
    private final TextView tvHudMetrics;

    private final TextView tvZoom1x;
    private final TextView tvZoom2x;
    private final View focusRing;

    private final View topControls;
    private final View typeSelectorScroll;
    private final View layoutAnalyzing;
    private final View scanLine;
    private final ImageView ivSync;
    private final TextView tvAnalyzingStage;
    private final TextView tvAnalyzingPercent;
    private final View progressFill;
    private final View btnCapture;
    private final View btnCaptureInner;

    private ObjectAnimator aiRingAnim;
    private ObjectAnimator syncSpinAnim;
    private ObjectAnimator scanLineAnim;
    private ValueAnimator progressAnim;

    private boolean scanningActive = false;
    @Nullable
    private LeafFrameAnalyzer.GuidanceState lastGuidanceState;

    public ScannerHudController(@NonNull Activity activity) {
        this.activity = activity;
        ivFrozenPreview = activity.findViewById(R.id.ivFrozenPreview);
        ivReticle = activity.findViewById(R.id.ivReticle);
        ivRecentScanThumb = activity.findViewById(R.id.ivRecentScanThumb);
        btnFlash = activity.findViewById(R.id.btnFlash);

        hudStatusPill = activity.findViewById(R.id.hudStatusPill);
        ivHudIcon = activity.findViewById(R.id.ivHudIcon);
        tvHudStatus = activity.findViewById(R.id.tvHudStatus);
        tvHudReadiness = activity.findViewById(R.id.tvHudReadiness);

        layoutTargetCropPill = activity.findViewById(R.id.layoutTargetCropPill);
        tvTargetCropLabel = activity.findViewById(R.id.tvTargetCropLabel);

        hudTelemetryBar = activity.findViewById(R.id.hudTelemetryBar);
        ivMetricFocus = activity.findViewById(R.id.ivMetricFocus);
        tvMetricFocus = activity.findViewById(R.id.tvMetricFocus);
        ivMetricLight = activity.findViewById(R.id.ivMetricLight);
        tvMetricLight = activity.findViewById(R.id.tvMetricLight);
        ivMetricFoliage = activity.findViewById(R.id.ivMetricFoliage);
        tvMetricFoliage = activity.findViewById(R.id.tvMetricFoliage);
        tvHudMetrics = activity.findViewById(R.id.tvHudMetrics);

        tvZoom1x = activity.findViewById(R.id.tvZoom1x);
        tvZoom2x = activity.findViewById(R.id.tvZoom2x);
        focusRing = activity.findViewById(R.id.focusRing);

        topControls = activity.findViewById(R.id.topControls);
        typeSelectorScroll = activity.findViewById(R.id.typeSelectorScroll);
        layoutAnalyzing = activity.findViewById(R.id.layoutAnalyzing);
        scanLine = activity.findViewById(R.id.scanLine);
        ivSync = activity.findViewById(R.id.ivSync);
        tvAnalyzingStage = activity.findViewById(R.id.tvAnalyzingStage);
        tvAnalyzingPercent = activity.findViewById(R.id.tvAnalyzingPercent);
        progressFill = activity.findViewById(R.id.progressFill);
        btnCapture = activity.findViewById(R.id.btnCapture);
        btnCaptureInner = activity.findViewById(R.id.btnCaptureInner);
    }

    @Nullable
    public LeafFrameAnalyzer.GuidanceState getLastGuidanceState() {
        return lastGuidanceState;
    }

    public void setTargetCropFocus(@Nullable String cropName, boolean locked) {
        lockedTargetCropName = (locked && cropName != null && !cropName.trim().isEmpty())
                ? cropName.trim()
                : null;
        if (layoutTargetCropPill != null) {
            if (lockedTargetCropName != null) {
                if (tvTargetCropLabel != null) {
                    tvTargetCropLabel.setText("FOCUS: " + lockedTargetCropName.toUpperCase(Locale.US));
                }
                if (!scanningActive) {
                    layoutTargetCropPill.setAlpha(1f);
                    layoutTargetCropPill.setVisibility(View.VISIBLE);
                }
            } else {
                layoutTargetCropPill.setVisibility(View.GONE);
            }
        }
    }

    public void startIdleAnimations() {
        View aiGradientRing = activity.findViewById(R.id.aiGradientRing);
        if (aiGradientRing != null) {
            aiRingAnim = ObjectAnimator.ofFloat(aiGradientRing, "rotation", 0f, 360f);
            aiRingAnim.setDuration(2500);
            aiRingAnim.setRepeatCount(ObjectAnimator.INFINITE);
            aiRingAnim.setInterpolator(new LinearInterpolator());
            aiRingAnim.start();
        }
    }

    public void updateLiveHud(@NonNull LeafFrameAnalyzer.FrameMetrics m) {
        if (scanningActive || activity.isFinishing() || activity.isDestroyed()) return;

        int accentColor;
        int iconRes;
        int reticleColor;

        switch (m.guidanceState) {
            case OPTIMAL_LOCK:
                accentColor = COLOR_EMERALD;
                iconRes = R.drawable.ic_hud_lock;
                reticleColor = COLOR_EMERALD;
                break;
            case LOW_LIGHT:
                accentColor = COLOR_AMBER;
                iconRes = R.drawable.ic_flash_on;
                reticleColor = COLOR_AMBER;
                break;
            case HARSH_GLARE:
                accentColor = COLOR_CRIMSON;
                iconRes = R.drawable.ic_hud_glare;
                reticleColor = COLOR_CRIMSON;
                break;
            case HOLD_STEADY:
                accentColor = COLOR_CRIMSON;
                iconRes = R.drawable.ic_hud_focus;
                reticleColor = COLOR_AMBER;
                break;
            case MOVE_CLOSER:
                accentColor = COLOR_AMBER;
                iconRes = R.drawable.ic_hud_distance;
                reticleColor = COLOR_EMERALD;
                break;
            case ALIGN_LEAF:
            default:
                accentColor = COLOR_AMBER;
                iconRes = R.drawable.ic_hud_leaf;
                reticleColor = Color.parseColor("#B3F3F7F5");
                break;
        }

        // Trigger a subtle one-shot lock-in pulse + haptic when transitioning into OPTIMAL_LOCK
        boolean newlyLocked = m.guidanceState == LeafFrameAnalyzer.GuidanceState.OPTIMAL_LOCK
                && lastGuidanceState != LeafFrameAnalyzer.GuidanceState.OPTIMAL_LOCK;
        lastGuidanceState = m.guidanceState;

        if (ivHudIcon != null) {
            ivHudIcon.setImageResource(iconRes);
            ivHudIcon.setColorFilter(accentColor);
        }
        if (tvHudStatus != null) {
            tvHudStatus.setText(resolveStatusLabel(m));
        }
        if (tvHudReadiness != null) {
            tvHudReadiness.setText(String.format(Locale.US, "%d%%", m.readinessScore));
            tvHudReadiness.setTextColor(m.isOptimal ? COLOR_EMERALD : (m.readinessScore >= 60 ? COLOR_ALABASTER : COLOR_SLATE));
        }

        // 3-Channel Live Optical Telemetry Readouts
        int focusColor = m.isSharp ? COLOR_EMERALD : COLOR_CRIMSON;
        if (ivMetricFocus != null) ivMetricFocus.setColorFilter(focusColor);
        if (tvMetricFocus != null) {
            tvMetricFocus.setText(String.format(Locale.US, "FOCUS %d", m.sharpnessScore));
            tvMetricFocus.setTextColor(m.isSharp ? COLOR_ALABASTER : COLOR_CRIMSON);
        }

        int lightColor = m.lightingState == LeafFrameAnalyzer.LightingState.OPTIMAL
                ? COLOR_EMERALD
                : (m.lightingState == LeafFrameAnalyzer.LightingState.TOO_DARK ? COLOR_AMBER : COLOR_CRIMSON);
        if (ivMetricLight != null) ivMetricLight.setColorFilter(lightColor);
        if (tvMetricLight != null) {
            tvMetricLight.setText(String.format(Locale.US, "LIGHT %d%%", m.brightnessPercent));
            tvMetricLight.setTextColor(m.lightingState == LeafFrameAnalyzer.LightingState.OPTIMAL ? COLOR_ALABASTER : lightColor);
        }

        int leafColor = m.foliagePercent >= 22 ? COLOR_EMERALD : (m.isLeafLocked ? COLOR_AMBER : COLOR_SLATE);
        if (ivMetricFoliage != null) ivMetricFoliage.setColorFilter(leafColor);
        if (tvMetricFoliage != null) {
            tvMetricFoliage.setText(String.format(Locale.US, "LEAF %d%%", m.foliagePercent));
            tvMetricFoliage.setTextColor(m.foliagePercent >= 22 ? COLOR_ALABASTER : leafColor);
        }

        if (ivReticle != null) {
            ivReticle.setColorFilter(reticleColor);
            if (newlyLocked) {
                ivReticle.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                ivReticle.animate()
                        .scaleX(0.95f)
                        .scaleY(0.95f)
                        .setDuration(110L)
                        .setInterpolator(PHYSICS)
                        .withEndAction(() ->
                                ivReticle.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(180L)
                                        .setInterpolator(PHYSICS)
                                        .start()
                        )
                        .start();
            }
        }
    }

    @NonNull
    public String updateZoomUI(float zoomRatio) {
        boolean is2xActive = zoomRatio >= 1.5f;
        String label;

        if (is2xActive) {
            label = Math.abs(zoomRatio - 2.0f) < 0.15f
                    ? "2x MACRO"
                    : String.format(Locale.US, "%.1fx MACRO", zoomRatio);
            if (tvZoom2x != null) {
                tvZoom2x.setText(label);
                tvZoom2x.setBackgroundResource(R.drawable.bg_zoom_selected);
                tvZoom2x.setTextColor(COLOR_EMERALD);
            }
            if (tvZoom1x != null) {
                tvZoom1x.setText("1x");
                tvZoom1x.setBackground(null);
                tvZoom1x.setTextColor(Color.WHITE);
            }
        } else {
            label = Math.abs(zoomRatio - 1.0f) < 0.15f
                    ? "1x MACRO"
                    : String.format(Locale.US, "%.1fx MACRO", zoomRatio);
            if (tvZoom1x != null) {
                tvZoom1x.setText(label);
                tvZoom1x.setBackgroundResource(R.drawable.bg_zoom_selected);
                tvZoom1x.setTextColor(COLOR_EMERALD);
            }
            if (tvZoom2x != null) {
                tvZoom2x.setText("2x");
                tvZoom2x.setBackground(null);
                tvZoom2x.setTextColor(Color.WHITE);
            }
        }
        return label;
    }

    public void updateFlashUI(boolean enabled, boolean available) {
        if (btnFlash == null) return;
        btnFlash.setAlpha(available ? 1f : 0.35f);
        btnFlash.setImageResource(enabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
        btnFlash.setColorFilter(enabled ? COLOR_EMERALD : Color.WHITE);
    }

    public void animateFocusRing(float x, float y) {
        if (focusRing == null) return;
        focusRing.animate().cancel();
        float halfW = focusRing.getWidth() > 0 ? focusRing.getWidth() / 2f : UiUtils.dpToPx(activity, 34);
        float halfH = focusRing.getHeight() > 0 ? focusRing.getHeight() / 2f : UiUtils.dpToPx(activity, 34);

        focusRing.setTranslationX(x - halfW);
        focusRing.setTranslationY(y - halfH);
        focusRing.setScaleX(1.35f);
        focusRing.setScaleY(1.35f);
        focusRing.setAlpha(1f);
        focusRing.setVisibility(View.VISIBLE);

        focusRing.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() ->
                        focusRing.animate()
                                .alpha(0f)
                                .setStartDelay(550)
                                .setDuration(250)
                                .withEndAction(() -> focusRing.setVisibility(View.GONE))
                                .start()
                )
                .start();
    }

    private String resolveStatusLabel(@NonNull LeafFrameAnalyzer.FrameMetrics m) {
        if (lockedTargetCropName == null) return m.statusLabel;
        String upperCrop = lockedTargetCropName.toUpperCase(Locale.US);
        switch (m.guidanceState) {
            case OPTIMAL_LOCK:
                return upperCrop + " LOCKED · TAP TO SCAN";
            case ALIGN_LEAF:
                return "POINT AT " + upperCrop + " LEAF";
            case MOVE_CLOSER:
                return "MOVE CLOSER TO " + upperCrop;
            case HOLD_STEADY:
                return "HOLD STEADY ON " + upperCrop;
            default:
                return m.statusLabel;
        }
    }

    public void showFrozenPreview(@Nullable Bitmap bitmap) {
        if (bitmap == null) return;
        if (ivFrozenPreview != null) {
            ivFrozenPreview.setImageBitmap(bitmap);
            ivFrozenPreview.setVisibility(View.VISIBLE);
        }
        if (ivRecentScanThumb != null) {
            ivRecentScanThumb.setImageBitmap(bitmap);
        }
    }

    public void updateAnalyzingStage(@NonNull String stageText) {
        if (tvAnalyzingStage != null) {
            tvAnalyzingStage.setText(stageText);
        }
    }

    public void startScanningAnimation(@NonNull String initialStage) {
        scanningActive = true;
        updateAnalyzingStage(initialStage);

        if (topControls != null) topControls.animate().alpha(0f).setDuration(220).start();
        if (hudStatusPill != null) hudStatusPill.animate().alpha(0f).setDuration(220).start();
        if (layoutTargetCropPill != null && layoutTargetCropPill.getVisibility() == View.VISIBLE) {
            layoutTargetCropPill.animate().alpha(0f).setDuration(220).start();
        }
        if (hudTelemetryBar != null) hudTelemetryBar.animate().alpha(0f).setDuration(220).start();
        if (tvHudMetrics != null) tvHudMetrics.animate().alpha(0f).setDuration(220).start();

        if (typeSelectorScroll != null) {
            typeSelectorScroll.animate().alpha(0f).setDuration(220).withEndAction(() -> {
                if (!scanningActive) return;
                typeSelectorScroll.setVisibility(View.GONE);
                if (topControls != null) topControls.setVisibility(View.GONE);
                if (hudStatusPill != null) hudStatusPill.setVisibility(View.GONE);
                if (layoutTargetCropPill != null) layoutTargetCropPill.setVisibility(View.GONE);
                if (hudTelemetryBar != null) hudTelemetryBar.setVisibility(View.GONE);
                if (layoutAnalyzing != null) {
                    layoutAnalyzing.setVisibility(View.VISIBLE);
                    layoutAnalyzing.animate().alpha(1f).setDuration(220).start();
                }
            }).start();
        }

        if (ivSync != null) {
            syncSpinAnim = ObjectAnimator.ofFloat(ivSync, "rotation", 0f, 360f);
            syncSpinAnim.setDuration(1200);
            syncSpinAnim.setRepeatCount(ObjectAnimator.INFINITE);
            syncSpinAnim.setInterpolator(new LinearInterpolator());
            syncSpinAnim.start();
        }

        if (progressFill != null && tvAnalyzingPercent != null) {
            progressFill.setPivotX(0f);
            progressFill.setScaleX(0f);

            progressAnim = ValueAnimator.ofInt(0, 90);
            progressAnim.setDuration(2800);
            progressAnim.setInterpolator(new DecelerateInterpolator());
            progressAnim.addUpdateListener(animation -> {
                int val = (int) animation.getAnimatedValue();
                tvAnalyzingPercent.setText(val + "%");
                progressFill.setScaleX(val / 100f);
                if (val == 65) {
                    updateAnalyzingStage(lockedTargetCropName != null
                            ? "Running " + lockedTargetCropName + " pathology AI..."
                            : "Running pathology vision model...");
                }
            });
            progressAnim.start();
        }

        if (scanLine != null && ivReticle != null) {
            scanLine.setVisibility(View.VISIBLE);
            scanLine.setAlpha(0f);
            scanLine.animate().alpha(1f).setDuration(220).start();

            ivReticle.post(() -> {
                if (!scanningActive || activity.isFinishing() || activity.isDestroyed()) return;
                float dist = ivReticle.getHeight();
                scanLineAnim = ObjectAnimator.ofFloat(scanLine, "translationY", 0f, dist);
                scanLineAnim.setDuration(1700);
                scanLineAnim.setRepeatCount(ObjectAnimator.INFINITE);
                scanLineAnim.setRepeatMode(ObjectAnimator.RESTART);
                scanLineAnim.setInterpolator(new LinearInterpolator());
                scanLineAnim.start();
            });
        }

        if (btnCapture != null) {
            btnCapture.setEnabled(false);
            btnCapture.animate().alpha(0.5f).setDuration(220).start();
        }
        if (btnCaptureInner != null) {
            btnCaptureInner.setEnabled(false);
        }
    }

    public void completeProgress() {
        if (progressAnim != null) progressAnim.cancel();
        if (tvAnalyzingPercent != null) tvAnalyzingPercent.setText("100%");
        if (progressFill != null) progressFill.setScaleX(1f);
        updateAnalyzingStage("Diagnosis complete");
    }

    public void resetScanningUI(boolean isAerialMode) {
        scanningActive = false;
        lastGuidanceState = null;
        if (syncSpinAnim != null) syncSpinAnim.cancel();
        if (scanLineAnim != null) scanLineAnim.cancel();
        if (progressAnim != null) progressAnim.cancel();

        if (ivFrozenPreview != null) {
            ivFrozenPreview.setVisibility(View.GONE);
            ivFrozenPreview.setImageDrawable(null);
        }
        if (layoutAnalyzing != null) {
            layoutAnalyzing.setAlpha(0f);
            layoutAnalyzing.setVisibility(View.GONE);
        }
        if (scanLine != null) {
            scanLine.setVisibility(View.GONE);
            scanLine.setTranslationY(0f);
        }
        if (topControls != null) {
            topControls.setVisibility(View.VISIBLE);
            topControls.setAlpha(1f);
        }
        if (hudStatusPill != null) {
            hudStatusPill.setVisibility(View.VISIBLE);
            hudStatusPill.setAlpha(1f);
        }
        if (layoutTargetCropPill != null && lockedTargetCropName != null) {
            layoutTargetCropPill.setVisibility(View.VISIBLE);
            layoutTargetCropPill.setAlpha(1f);
        }
        if (hudTelemetryBar != null) {
            hudTelemetryBar.setVisibility(View.VISIBLE);
            hudTelemetryBar.setAlpha(1f);
        }
        if (tvHudMetrics != null) {
            tvHudMetrics.setAlpha(1f);
        }
        if (typeSelectorScroll != null) {
            typeSelectorScroll.setVisibility(isAerialMode ? View.INVISIBLE : View.VISIBLE);
            typeSelectorScroll.setAlpha(1f);
        }
        if (btnCapture != null) {
            btnCapture.setEnabled(true);
            btnCapture.setAlpha(1f);
        }
        if (btnCaptureInner != null) {
            btnCaptureInner.setEnabled(true);
        }
    }

    public void destroy() {
        if (aiRingAnim != null) aiRingAnim.cancel();
        if (syncSpinAnim != null) syncSpinAnim.cancel();
        if (scanLineAnim != null) scanLineAnim.cancel();
        if (progressAnim != null) progressAnim.cancel();
    }
}
