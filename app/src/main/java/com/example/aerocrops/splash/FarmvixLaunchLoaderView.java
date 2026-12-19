package com.example.aerocrops.splash;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.aerocrops.R;

/**
 * High-craft 60-120fps kinetic launch animation view for Farmvix:
 *  Act 1 (0.00 - 0.19): Botanical halo ignites & 6 frosted crop medallions bloom into orbit.
 *  Act 2 (0.19 - 0.52): Crops spin in a weighted botanical orbit with luminous emerald trails.
 *  Act 3 (0.52 - 0.74): Accelerating logarithmic vortex spirals all crops into the core,
 *                       releasing an etched ripple wave as the Farmvix logo materializes
 *                       with a tactile spring micro-overshoot and specular light sweep.
 *  Act 4 (0.74 - 1.00): Logo settles with calm breathing luminance while progress reaches 100%.
 */
public class FarmvixLaunchLoaderView extends View {

    public interface OnTimelineListener {
        void onLogoFormed();
        void onProgressUpdated(float progress01);
        void onSequenceComplete();
    }

    private static final long TOTAL_DURATION_MS = 3100L;

    @DrawableRes
    private static final int[] CROP_RES = new int[]{
            R.drawable.img_weather_wheat,
            R.drawable.img_weather_maize,
            R.drawable.img_weather_rice,
            R.drawable.img_weather_tomato,
            R.drawable.img_weather_sunflower,
            R.drawable.img_weather_grape
    };

    // Subtle botanical tint rings matched to each crop's natural palette
    private static final int[] CROP_RING_TINTS = new int[]{
            0xFFD97706, // Wheat gold
            0xFFCA8A04, // Maize harvest
            0xFF059669, // Rice emerald
            0xFFDC2626, // Tomato coral
            0xFFEAB308, // Sunflower honey
            0xFF7C3AED  // Grape plum
    };

    // Curated Apple / Material kinetic easing curves
    private final PathInterpolator expoOut = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private final PathInterpolator quintOut = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    private final PathInterpolator smoothInOut = new PathInterpolator(0.65f, 0f, 0.35f, 1f);
    private final PathInterpolator vortexAccel = new PathInterpolator(0.55f, 0.04f, 0.78f, 0.35f);

    private final Bitmap[] cropBitmaps = new Bitmap[CROP_RES.length];
    @Nullable
    private Drawable farmvixLogoDrawable;

    // Reusable Paints (zero allocations in onDraw)
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbitTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbitDashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trailArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint medallionFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint medallionShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint medallionRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint medallionTintRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private final RectF tempRectF = new RectF();
    private final Rect tempSrcRect = new Rect();
    private final Path clipCirclePath = new Path();

    private float timeline = 0f;
    private boolean logoFormedNotified = false;
    private float density = 1f;

    @Nullable
    private ValueAnimator masterAnimator;
    @Nullable
    private OnTimelineListener listener;

    public FarmvixLaunchLoaderView(Context context) {
        super(context);
        init(context);
    }

    public FarmvixLaunchLoaderView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public FarmvixLaunchLoaderView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(@NonNull Context context) {
        density = context.getResources().getDisplayMetrics().density;
        farmvixLogoDrawable = ContextCompat.getDrawable(context, R.drawable.img_farmvix_logo);

        // Decode crisp downsampled crop illustrations fast (<10ms total)
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 4;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        for (int i = 0; i < CROP_RES.length; i++) {
            try {
                cropBitmaps[i] = BitmapFactory.decodeResource(context.getResources(), CROP_RES[i], opts);
            } catch (Throwable ignored) {
                cropBitmaps[i] = null;
            }
        }

        orbitTrackPaint.setStyle(Paint.Style.STROKE);
        orbitTrackPaint.setStrokeWidth(Math.max(1f, density * 0.9f));

        orbitDashPaint.setStyle(Paint.Style.STROKE);
        orbitDashPaint.setStrokeWidth(Math.max(1f, density * 0.85f));
        orbitDashPaint.setPathEffect(new DashPathEffect(new float[]{density * 4f, density * 5f}, 0f));

        trailArcPaint.setStyle(Paint.Style.STROKE);
        trailArcPaint.setStrokeCap(Paint.Cap.ROUND);
        trailArcPaint.setStrokeWidth(density * 2.4f);

        ripplePaint.setStyle(Paint.Style.STROKE);

        medallionFillPaint.setStyle(Paint.Style.FILL);
        medallionFillPaint.setColor(0xEBFFFFFF);

        medallionShadowPaint.setStyle(Paint.Style.FILL);
        medallionShadowPaint.setColor(0x140F172A);

        medallionRimPaint.setStyle(Paint.Style.STROKE);
        medallionRimPaint.setStrokeWidth(Math.max(1f, density * 1.1f));
        medallionRimPaint.setColor(0xE8FFFFFF);

        medallionTintRimPaint.setStyle(Paint.Style.STROKE);
        medallionTintRimPaint.setStrokeWidth(Math.max(1f, density * 0.9f));
    }

    public void setOnTimelineListener(@Nullable OnTimelineListener listener) {
        this.listener = listener;
    }

    public void startSequence() {
        cancelSequence();
        logoFormedNotified = false;
        timeline = 0f;

        masterAnimator = ValueAnimator.ofFloat(0f, 1f);
        masterAnimator.setDuration(TOTAL_DURATION_MS);
        masterAnimator.setInterpolator(new LinearInterpolator());
        masterAnimator.addUpdateListener(anim -> {
            timeline = (float) anim.getAnimatedValue();
            if (!logoFormedNotified && timeline >= 0.65f) {
                logoFormedNotified = true;
                if (listener != null) listener.onLogoFormed();
            }
            if (listener != null) {
                float loadProgress = clamp01(timeline / 0.86f);
                listener.onProgressUpdated(quintOut.getInterpolation(loadProgress));
            }
            invalidate();
        });
        masterAnimator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled = false;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!cancelled && listener != null) {
                    if (!logoFormedNotified) {
                        logoFormedNotified = true;
                        listener.onLogoFormed();
                    }
                    listener.onProgressUpdated(1f);
                    listener.onSequenceComplete();
                }
            }
        });
        masterAnimator.start();
    }

    public void cancelSequence() {
        if (masterAnimator != null) {
            masterAnimator.cancel();
            masterAnimator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelSequence();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxOrbitR = Math.min(w, h) * 0.34f;
        float medallionBaseR = Math.min(density * 23f, maxOrbitR * 0.27f);
        float logoFinalSize = Math.min(density * 88f, Math.min(w, h) * 0.36f);

        float t = timeline;

        // 1. Soft breathing botanical emerald halo at center
        drawAmbientHalo(canvas, cx, cy, maxOrbitR, t);

        // 2. Delicate orbital guide tracks & rotating emerald comet sweep (Acts 1–3)
        if (t < 0.74f) {
            drawOrbitalRingsAndSweep(canvas, cx, cy, maxOrbitR, t);
        }

        // 3. The 6 orbiting crop medallions blooming, spinning, and spiraling into the Farmvix core
        if (t < 0.72f) {
            drawCropVortex(canvas, cx, cy, maxOrbitR, medallionBaseR, t);
        }

        // 4. Tactile converging energy ripple rings as crops fuse into the emblem
        if (t >= 0.56f && t <= 0.94f) {
            drawConvergenceRipples(canvas, cx, cy, maxOrbitR, t);
        }

        // 5. Official Farmvix squircle emblem emerging from the core with micro-overshoot + shimmer
        if (t >= 0.55f) {
            drawFarmvixLogo(canvas, cx, cy, logoFinalSize, t);
        }
    }

    private void drawAmbientHalo(@NonNull Canvas canvas, float cx, float cy, float maxOrbitR, float t) {
        float intro = expoOut.getInterpolation(clamp01(t / 0.24f));
        float pulse = 1f + 0.06f * (float) Math.sin(t * Math.PI * 3.0);
        float convergeBoost = t > 0.55f ? (1f - 0.18f * smoothInOut.getInterpolation(clamp01((t - 0.55f) / 0.30f))) : 1f;
        float radius = Math.max(10f, maxOrbitR * 1.48f * intro * pulse * convergeBoost);
        int centerAlpha = Math.round(46f * intro);

        haloPaint.setShader(new RadialGradient(
                cx, cy, radius,
                new int[]{
                        (centerAlpha << 24) | 0x0010B981,
                        ((centerAlpha / 3) << 24) | 0x0034D399,
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, radius, haloPaint);
    }

    private void drawOrbitalRingsAndSweep(@NonNull Canvas canvas, float cx, float cy, float maxOrbitR, float t) {
        float bloom = expoOut.getInterpolation(clamp01(t / 0.22f));
        float collapse = smoothInOut.getInterpolation(clamp01((t - 0.50f) / 0.22f));
        float alphaFactor = bloom * (1f - collapse);
        if (alphaFactor <= 0.01f) return;

        float currentRadius = maxOrbitR * (0.35f + 0.65f * bloom) * (1f - 0.85f * collapse);
        if (currentRadius <= 4f) return;

        // Outer solid hairline track
        orbitTrackPaint.setColor(withAlpha(0xFF10B981, Math.round(38f * alphaFactor)));
        canvas.drawCircle(cx, cy, currentRadius, orbitTrackPaint);

        // Inner rotating dashed precision reticle ring
        orbitDashPaint.setColor(withAlpha(0xFF059669, Math.round(32f * alphaFactor)));
        int save = canvas.save();
        canvas.rotate(-t * 140f, cx, cy);
        canvas.drawCircle(cx, cy, currentRadius * 0.72f, orbitDashPaint);
        canvas.restoreToCount(save);

        // Luminous sweeping comet arc synced with the orbiting crops
        float sweepAngle = computeOrbitAngleDeg(t);
        int saveSweep = canvas.save();
        canvas.rotate(sweepAngle, cx, cy);
        trailArcPaint.setShader(new SweepGradient(
                cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(0xFF10B981, Math.round(115f * alphaFactor)),
                        withAlpha(0xFF059669, Math.round(165f * alphaFactor)),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.16f, 0.25f, 0.27f}
        ));
        tempRectF.set(cx - currentRadius, cy - currentRadius, cx + currentRadius, cy + currentRadius);
        canvas.drawArc(tempRectF, 0f, 360f, false, trailArcPaint);
        canvas.restoreToCount(saveSweep);
    }

    private void drawCropVortex(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float maxOrbitR,
            float medallionBaseR,
            float t
    ) {
        float baseAngleDeg = computeOrbitAngleDeg(t);
        int count = CROP_RES.length;

        for (int i = 0; i < count; i++) {
            // Staggered petal bloom in Act 1
            float bloomStart = i * 0.018f;
            float bloomProgress = expoOut.getInterpolation(clamp01((t - bloomStart) / 0.19f));

            // Staggered inward vortex spiral in Act 3
            float convergeStart = 0.49f + (i * 0.014f);
            float convergeRaw = clamp01((t - convergeStart) / 0.19f);
            float converge = vortexAccel.getInterpolation(convergeRaw);

            // Harmonic breathing during mid-orbit spin
            float midPhase = clamp01((t - 0.18f) / 0.34f);
            float breath = (float) Math.sin(midPhase * Math.PI) * density * 5f;

            // Radius: bloom out -> breathe in orbit -> pull tightly into exact center (0)
            float r = (maxOrbitR * bloomProgress + breath * (1f - converge)) * (1f - converge);

            // Conservation of angular momentum: twist gracefully tighter as each crop spirals inward
            float swirlTwist = converge * 118f;
            float angleDeg = baseAngleDeg + (i * (360f / count)) + swirlTwist;
            double rad = Math.toRadians(angleDeg);

            float x = cx + (float) (Math.cos(rad) * r);
            float y = cy + (float) (Math.sin(rad) * r);

            // Scale & alpha fade cleanly as crop merges into the forming emblem
            float scale = bloomProgress * (1f - 0.62f * converge);
            float alpha = bloomProgress * (1f - smoothInOut.getInterpolation(clamp01((convergeRaw - 0.55f) / 0.45f)));
            if (alpha <= 0.01f || scale <= 0.05f) continue;

            float drawR = medallionBaseR * scale;

            // Soft grounded shadow
            medallionShadowPaint.setColor(withAlpha(0xFF0F172A, Math.round(22f * alpha)));
            canvas.drawCircle(x, y + density * 2.5f * scale, drawR * 0.98f, medallionShadowPaint);

            // Frosted translucent circular glass disc
            medallionFillPaint.setColor(withAlpha(0xFFFFFFFF, Math.round(236f * alpha)));
            canvas.drawCircle(x, y, drawR, medallionFillPaint);

            // Crisp botanical crop artwork clipped cleanly inside the frosted glass medallion
            Bitmap bmp = cropBitmaps[i];
            if (bmp != null && !bmp.isRecycled()) {
                int save = canvas.save();
                clipCirclePath.reset();
                clipCirclePath.addCircle(x, y, drawR * 0.80f, Path.Direction.CW);
                canvas.clipPath(clipCirclePath);

                // Keep artwork upright with subtle kinetic counter-tilt during vortex pull
                canvas.rotate(converge * 28f, x, y);
                float imgHalf = drawR * 0.82f;
                tempSrcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
                tempRectF.set(x - imgHalf, y - imgHalf, x + imgHalf, y + imgHalf);
                bitmapPaint.setAlpha(Math.round(255f * alpha));
                canvas.drawBitmap(bmp, tempSrcRect, tempRectF, bitmapPaint);
                canvas.restoreToCount(save);
            }

            // Delicate crop-tinted outer ring + 1px inner specular white rim
            medallionTintRimPaint.setColor(withAlpha(CROP_RING_TINTS[i], Math.round(92f * alpha)));
            canvas.drawCircle(x, y, drawR, medallionTintRimPaint);

            medallionRimPaint.setColor(withAlpha(0xFFFFFFFF, Math.round(225f * alpha)));
            canvas.drawCircle(x, y, Math.max(1f, drawR - density * 1.1f), medallionRimPaint);
        }
    }

    private void drawConvergenceRipples(@NonNull Canvas canvas, float cx, float cy, float maxOrbitR, float t) {
        // Single restrained, whisper-thin settling hairline as the crops hand off to the emblem
        float p1 = clamp01((t - 0.58f) / 0.26f);
        if (p1 > 0f && p1 < 1f) {
            float eased = expoOut.getInterpolation(p1);
            float radius = maxOrbitR * (0.34f + 0.68f * eased);
            float alpha = (1f - eased) * (1f - eased);
            ripplePaint.setStrokeWidth(Math.max(1f, density * 0.9f));
            ripplePaint.setColor(withAlpha(0xFF059669, Math.round(50f * alpha)));
            canvas.drawCircle(cx, cy, radius, ripplePaint);
        }
    }

    private void drawFarmvixLogo(@NonNull Canvas canvas, float cx, float cy, float logoSize, float t) {
        if (farmvixLogoDrawable == null) return;

        float raw = clamp01((t - 0.56f) / 0.24f);
        float alpha = quintOut.getInterpolation(clamp01(raw * 1.45f));

        // Calm, authoritative upright emergence (0.76 -> 1.015 -> 1.0)
        float scale;
        if (raw < 0.65f) {
            float up = quintOut.getInterpolation(raw / 0.65f);
            scale = 0.76f + (1.015f - 0.76f) * up;
        } else {
            float settle = smoothInOut.getInterpolation((raw - 0.65f) / 0.35f);
            scale = 1.015f - 0.015f * settle;
        }

        // Subtle optical upward lift (-10dp) as the wordmark arrives so the final lockup is dead-centered
        float liftProgress = quintOut.getInterpolation(clamp01((t - 0.64f) / 0.22f));
        float liftY = -density * 10f * liftProgress;
        float drawCy = cy + liftY;

        // Dual-layer physical elevation shadow (wide soft ambient + tight botanical contact shadow)
        float ambientW = logoSize * 0.48f * scale;
        float ambientH = logoSize * 0.13f * scale;
        float ambientCy = drawCy + (logoSize * 0.5f * scale) + density * 7f;
        if (ambientW > 2f && ambientH > 1f) {
            int saveAmb = canvas.save();
            canvas.translate(cx, ambientCy);
            canvas.scale(1f, ambientH / ambientW);
            haloPaint.setShader(new RadialGradient(
                    0f, 0f, ambientW,
                    new int[]{
                            withAlpha(0xFF0F172A, Math.round(24f * alpha)),
                            withAlpha(0xFF0F172A, Math.round(8f * alpha)),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(0f, 0f, ambientW, haloPaint);
            canvas.restoreToCount(saveAmb);
        }

        float contactW = logoSize * 0.34f * scale;
        float contactH = logoSize * 0.07f * scale;
        float contactCy = drawCy + (logoSize * 0.5f * scale) + density * 2.5f;
        if (contactW > 2f && contactH > 1f) {
            int saveContact = canvas.save();
            canvas.translate(cx, contactCy);
            canvas.scale(1f, contactH / contactW);
            haloPaint.setShader(new RadialGradient(
                    0f, 0f, contactW,
                    new int[]{
                            withAlpha(0xFF064E3B, Math.round(30f * alpha)),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(0f, 0f, contactW, haloPaint);
            canvas.restoreToCount(saveContact);
        }

        int half = Math.round(logoSize * 0.5f);
        int save = canvas.save();
        canvas.translate(cx, drawCy);
        canvas.scale(scale, scale);

        farmvixLogoDrawable.setBounds(-half, -half, half, half);
        farmvixLogoDrawable.setAlpha(Math.round(255f * alpha));
        farmvixLogoDrawable.draw(canvas);
        canvas.restoreToCount(save);
    }

    /**
     * Smoothly accelerating orbital rotation angle (degrees) across bloom, orbit, and vortex pull.
     */
    private float computeOrbitAngleDeg(float t) {
        // Smooth base spin + gentle quadratic acceleration into the vortex
        float steady = t * 270f;
        float accel = smoothInOut.getInterpolation(clamp01((t - 0.22f) / 0.52f)) * 185f;
        return -90f + steady + accel;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int withAlpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (a << 24);
    }
}
