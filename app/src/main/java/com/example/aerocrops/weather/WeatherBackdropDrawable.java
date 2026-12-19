package com.example.aerocrops.weather;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Ambient atmospheric canvas derived strictly from the active CropWeatherTheme palette.
 * Draws the exact top-to-bottom vertical gradient (canvasStart -> canvasCenter -> canvasEnd)
 * plus restrained, softly diffused organic light washes tinted solely by the theme's own
 * sunlit tones so translucent frosted-glass cards above it reveal subtle physical depth.
 */
public final class WeatherBackdropDrawable extends Drawable {

    @ColorInt private final int canvasStart;
    @ColorInt private final int canvasCenter;
    @ColorInt private final int canvasEnd;
    @ColorInt private final int ambientAccentTint;

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topSunWashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint midDriftWashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lowerWarmWashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float parallaxOffsetPx = 0f;
    private boolean shadersDirty = true;

    public WeatherBackdropDrawable(@NonNull CropWeatherTheme theme) {
        this.canvasStart = theme.canvasStart;
        this.canvasCenter = theme.canvasCenter;
        this.canvasEnd = theme.canvasEnd;
        this.ambientAccentTint = theme.iconCircleBg;
    }

    /**
     * Applies a subtle scroll-linked drift to the ambient light washes so translucent glass
     * cards above gently diffuse shifting tones during scrolling.
     */
    public void setParallaxOffsetPx(float offsetPx) {
        if (Math.abs(this.parallaxOffsetPx - offsetPx) < 0.5f) return;
        this.parallaxOffsetPx = offsetPx;
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        super.onBoundsChange(bounds);
        shadersDirty = true;
    }

    private void rebuildShaders(@NonNull Rect b) {
        shadersDirty = false;
        float w = b.width();
        float h = b.height();
        if (w <= 0f || h <= 0f) return;

        // 1. Exact existing 3-stop sunlit botanical canvas gradient
        basePaint.setShader(new LinearGradient(
                0f, 0f, 0f, h,
                new int[]{canvasStart, canvasCenter, canvasEnd},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));

        // 2. Soft upper-right sunlit canopy wash (derived from iconCircleBg + canvasStart)
        float r1 = Math.max(w, h) * 0.58f;
        topSunWashPaint.setShader(new RadialGradient(
                w * 0.88f, h * 0.14f, r1,
                new int[]{
                        GlassSurfaceDrawable.withAlpha(ambientAccentTint, 92),
                        GlassSurfaceDrawable.withAlpha(canvasStart, 44),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP
        ));

        // 3. Gentle mid-left atmospheric depth pocket behind the advisory & hourly cards
        float r2 = Math.max(w, h) * 0.54f;
        midDriftWashPaint.setShader(new RadialGradient(
                w * 0.08f, h * 0.52f, r2,
                new int[]{
                        GlassSurfaceDrawable.withAlpha(canvasStart, 108),
                        GlassSurfaceDrawable.withAlpha(canvasEnd, 46),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));

        // 4. Soft lower-right atmospheric wash behind the field conditions & 7-day forecast cards
        float r3 = Math.max(w, h) * 0.56f;
        lowerWarmWashPaint.setShader(new RadialGradient(
                w * 0.86f, h * 0.84f, r3,
                new int[]{
                        GlassSurfaceDrawable.withAlpha(ambientAccentTint, 78),
                        GlassSurfaceDrawable.withAlpha(canvasStart, 38),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.50f, 1f},
                Shader.TileMode.CLAMP
        ));
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (shadersDirty) {
            rebuildShaders(b);
        }

        // Draw exact base canvas gradient (stationary)
        canvas.drawRect(b, basePaint);

        // Draw diffused ambient light washes with subtle clamped parallax
        float clampedShift = Math.max(-b.height() * 0.18f, Math.min(b.height() * 0.18f, -parallaxOffsetPx * 0.12f));
        int save = canvas.save();
        canvas.translate(0f, clampedShift);
        canvas.drawRect(b.left, b.top - Math.abs(clampedShift) - 60f, b.right, b.bottom + Math.abs(clampedShift) + 60f, topSunWashPaint);
        canvas.drawRect(b.left, b.top - Math.abs(clampedShift) - 60f, b.right, b.bottom + Math.abs(clampedShift) + 60f, midDriftWashPaint);
        canvas.drawRect(b.left, b.top - Math.abs(clampedShift) - 60f, b.right, b.bottom + Math.abs(clampedShift) + 60f, lowerWarmWashPaint);
        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        basePaint.setAlpha(alpha);
        topSunWashPaint.setAlpha(alpha);
        midDriftWashPaint.setAlpha(alpha);
        lowerWarmWashPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        basePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
