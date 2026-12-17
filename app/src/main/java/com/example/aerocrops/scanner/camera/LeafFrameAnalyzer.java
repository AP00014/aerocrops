package com.example.aerocrops.scanner.camera;

import android.graphics.ImageFormat;

import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;

import java.nio.ByteBuffer;

/**
 * Real-time zero-allocation YUV_420_888 computer-vision Smart Guidance engine.
 * Evaluates the center 65% targeting reticle ROI at ~4 fps with EMA temporal smoothing for:
 *  1. Exposure & specular glare clipping (mean Y luminance + blown highlight fraction)
 *  2. Optical focus sharpness & stability (4-neighbor Laplacian gradient variance)
 *  3. Botanical foliage coverage & framing distance (Excess Green + chlorotic hue band)
 */
public final class LeafFrameAnalyzer implements ImageAnalysis.Analyzer {

    public enum LightingState {
        TOO_DARK,
        OPTIMAL,
        OVEREXPOSED
    }

    public enum GuidanceState {
        LOW_LIGHT,
        HARSH_GLARE,
        ALIGN_LEAF,
        MOVE_CLOSER,
        HOLD_STEADY,
        OPTIMAL_LOCK
    }

    public static final class FrameMetrics {
        public final int brightnessPercent;
        public final int sharpnessScore;
        public final int foliagePercent;
        public final int readinessScore;
        public final LightingState lightingState;
        public final GuidanceState guidanceState;
        public final boolean isSharp;
        public final boolean isLeafLocked;
        public final boolean isOptimal;
        public final String statusLabel;

        public FrameMetrics(
                int brightnessPercent,
                int sharpnessScore,
                int foliagePercent,
                int readinessScore,
                LightingState lightingState,
                GuidanceState guidanceState,
                boolean isSharp,
                boolean isLeafLocked,
                boolean isOptimal
        ) {
            this.brightnessPercent = brightnessPercent;
            this.sharpnessScore = sharpnessScore;
            this.foliagePercent = foliagePercent;
            this.readinessScore = readinessScore;
            this.lightingState = lightingState;
            this.guidanceState = guidanceState;
            this.isSharp = isSharp;
            this.isLeafLocked = isLeafLocked;
            this.isOptimal = isOptimal;
            this.statusLabel = buildStatusLabel(guidanceState);
        }

        @NonNull
        private static String buildStatusLabel(@NonNull GuidanceState state) {
            switch (state) {
                case LOW_LIGHT:
                    return "LOW LIGHT • TAP TO ENABLE TORCH";
                case HARSH_GLARE:
                    return "HARSH GLARE • SHADE SPECIMEN";
                case ALIGN_LEAF:
                    return "ALIGN LEAF INSIDE RETICLE";
                case MOVE_CLOSER:
                    return "MOVE CLOSER TO LEAF SURFACE";
                case HOLD_STEADY:
                    return "HOLD STEADY • TAP TO FOCUS";
                case OPTIMAL_LOCK:
                default:
                    return "SPECIMEN LOCKED • READY TO SCAN";
            }
        }
    }

    public interface Listener {
        void onFrameMetrics(@NonNull FrameMetrics metrics);
    }

    private static final long MIN_INTERVAL_MS = 220L;
    private static final float EMA_ALPHA = 0.45f;

    private final Listener listener;
    private long lastAnalyzedMs = 0L;
    private volatile boolean paused = false;

    private boolean hasBaseline = false;
    private float emaBrightness = 50f;
    private float emaSharpness = 0f;
    private float emaFoliage = 0f;
    private float emaGlarePct = 0f;
    private int stableOptimalFrames = 0;

    public LeafFrameAnalyzer(@NonNull Listener listener) {
        this.listener = listener;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        if (paused) {
            stableOptimalFrames = 0;
        }
    }

    @Override
    public void analyze(@NonNull ImageProxy image) {
        try {
            if (paused) return;

            long now = System.currentTimeMillis();
            if (now - lastAnalyzedMs < MIN_INTERVAL_MS) return;
            lastAnalyzedMs = now;

            if (image.getFormat() != ImageFormat.YUV_420_888 || image.getPlanes().length < 3) return;

            int width = image.getWidth();
            int height = image.getHeight();
            if (width < 32 || height < 32) return;

            ImageProxy.PlaneProxy yPlane = image.getPlanes()[0];
            ImageProxy.PlaneProxy uPlane = image.getPlanes()[1];
            ImageProxy.PlaneProxy vPlane = image.getPlanes()[2];

            ByteBuffer yBuf = yPlane.getBuffer();
            ByteBuffer uBuf = uPlane.getBuffer();
            ByteBuffer vBuf = vPlane.getBuffer();

            int yRowStride = yPlane.getRowStride();
            int yPixelStride = yPlane.getPixelStride();
            int uvRowStride = uPlane.getRowStride();
            int uvPixelStride = uPlane.getPixelStride();

            int yCap = yBuf.limit();
            int uCap = uBuf.limit();
            int vCap = vBuf.limit();

            int x0 = (int) (width * 0.175f);
            int x1 = (int) (width * 0.825f);
            int y0 = (int) (height * 0.175f);
            int y1 = (int) (height * 0.825f);

            int step = Math.max(4, Math.min(width, height) / 80);

            long sumY = 0;
            long sumLap = 0;
            int lapCount = 0;
            int foliageCount = 0;
            int blownHighlightCount = 0;
            int sampleCount = 0;

            for (int row = y0; row < y1; row += step) {
                int yRowOffset = row * yRowStride;
                int uvRowOffset = (row >> 1) * uvRowStride;

                for (int col = x0; col < x1; col += step) {
                    int yIdx = yRowOffset + col * yPixelStride;
                    if (yIdx < 0 || yIdx >= yCap) continue;

                    int yVal = yBuf.get(yIdx) & 0xFF;
                    sumY += yVal;
                    if (yVal >= 242) blownHighlightCount++;
                    sampleCount++;

                    if (row - step >= y0 && row + step < y1 && col - step >= x0 && col + step < x1) {
                        int yLIdx = yRowOffset + (col - step) * yPixelStride;
                        int yRIdx = yRowOffset + (col + step) * yPixelStride;
                        int yUIdx = (row - step) * yRowStride + col * yPixelStride;
                        int yDIdx = (row + step) * yRowStride + col * yPixelStride;
                        if (yLIdx >= 0 && yLIdx < yCap
                                && yRIdx >= 0 && yRIdx < yCap
                                && yUIdx >= 0 && yUIdx < yCap
                                && yDIdx >= 0 && yDIdx < yCap) {
                            int yL = yBuf.get(yLIdx) & 0xFF;
                            int yR = yBuf.get(yRIdx) & 0xFF;
                            int yU = yBuf.get(yUIdx) & 0xFF;
                            int yD = yBuf.get(yDIdx) & 0xFF;
                            sumLap += Math.abs(4 * yVal - yL - yR - yU - yD);
                            lapCount++;
                        }
                    }

                    int uvIdx = uvRowOffset + (col >> 1) * uvPixelStride;
                    if (uvIdx >= 0 && uvIdx < uCap && uvIdx < vCap) {
                        int u = (uBuf.get(uvIdx) & 0xFF) - 128;
                        int v = (vBuf.get(uvIdx) & 0xFF) - 128;

                        int r = clamp255(yVal + ((1436 * v) >> 10));
                        int g = clamp255(yVal - ((352 * u + 731 * v) >> 10));
                        int b = clamp255(yVal + ((1815 * u) >> 10));

                        int exg = 2 * g - r - b;
                        boolean isGreenLeaf = g > 38 && exg > 16 && g >= r - 10 && g > b + 12;
                        boolean isChloroticLeaf = r > 90 && g > 85 && b < (g * 0.65f) && Math.abs(r - g) < 55;
                        if (isGreenLeaf || isChloroticLeaf) {
                            foliageCount++;
                        }
                    }
                }
            }

            if (sampleCount == 0) return;

            float rawBrightnessPct = ((float) sumY / sampleCount) / 255f * 100f;
            float meanLap = lapCount > 0 ? (float) sumLap / lapCount : 0f;
            float rawSharpness = Math.min(100f, meanLap * 2.8f);
            float rawFoliagePct = (foliageCount * 100f) / sampleCount;
            float rawGlarePct = (blownHighlightCount * 100f) / sampleCount;

            if (!hasBaseline) {
                emaBrightness = rawBrightnessPct;
                emaSharpness = rawSharpness;
                emaFoliage = rawFoliagePct;
                emaGlarePct = rawGlarePct;
                hasBaseline = true;
            } else {
                emaBrightness += EMA_ALPHA * (rawBrightnessPct - emaBrightness);
                emaSharpness += EMA_ALPHA * (rawSharpness - emaSharpness);
                emaFoliage += EMA_ALPHA * (rawFoliagePct - emaFoliage);
                emaGlarePct += EMA_ALPHA * (rawGlarePct - emaGlarePct);
            }

            int brightnessPct = Math.round(emaBrightness);
            int sharpnessScore = Math.min(100, Math.round(emaSharpness));
            int foliagePct = Math.min(100, Math.round(emaFoliage));

            LightingState lighting;
            if (brightnessPct < 20) {
                lighting = LightingState.TOO_DARK;
            } else if (brightnessPct > 86 || emaGlarePct > 28f) {
                lighting = LightingState.OVEREXPOSED;
            } else {
                lighting = LightingState.OPTIMAL;
            }

            boolean isSharp = sharpnessScore >= 18;
            boolean isLeafDetected = foliagePct >= 12;
            boolean isLeafFramed = foliagePct >= 22;

            boolean frameOptimal = lighting == LightingState.OPTIMAL && isSharp && isLeafFramed;
            if (frameOptimal) {
                stableOptimalFrames = Math.min(stableOptimalFrames + 1, 5);
            } else {
                stableOptimalFrames = 0;
            }
            boolean isLockedOptimal = stableOptimalFrames >= 2;

            GuidanceState guidanceState;
            if (lighting == LightingState.TOO_DARK) {
                guidanceState = GuidanceState.LOW_LIGHT;
            } else if (lighting == LightingState.OVEREXPOSED) {
                guidanceState = GuidanceState.HARSH_GLARE;
            } else if (!isLeafDetected) {
                guidanceState = GuidanceState.ALIGN_LEAF;
            } else if (!isLeafFramed) {
                guidanceState = GuidanceState.MOVE_CLOSER;
            } else if (!isSharp || !isLockedOptimal) {
                guidanceState = GuidanceState.HOLD_STEADY;
            } else {
                guidanceState = GuidanceState.OPTIMAL_LOCK;
            }

            int lightScore = lighting == LightingState.OPTIMAL ? 30 : 10;
            int foliageScore = Math.min(35, Math.round((foliagePct / 45f) * 35f));
            int focusScore = Math.min(35, Math.round((sharpnessScore / 45f) * 35f));
            int readinessScore = Math.min(100, lightScore + foliageScore + focusScore);

            listener.onFrameMetrics(new FrameMetrics(
                    brightnessPct,
                    sharpnessScore,
                    foliagePct,
                    readinessScore,
                    lighting,
                    guidanceState,
                    isSharp,
                    isLeafDetected,
                    isLockedOptimal
            ));
        } catch (Throwable ignored) {
            // Never crash camera pipeline on an unexpected frame buffer layout
        } finally {
            image.close();
        }
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }
}
