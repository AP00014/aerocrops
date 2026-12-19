package com.example.aerocrops.weather;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.graphics.drawable.shapes.RoundRectShape;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

/**
 * Tactile, hardware-accelerated frosted glass Drawable derived strictly from an existing color
 * palette. Renders:
 *  1. Subtle directional translucent body wash (top-left sunlit white tint to theme surface tint).
 *  2. Restrained top-edge daylight sheen clipped cleanly inside the card geometry.
 *  3. Ultra-thin 1px outer contour for optical crispness on bright sunlit canvases.
 *  4. Physical 1px directional specular inner rim (luminous top-left catch fading into soft
 *     low-opacity bottom-right edges) to suggest real glass thickness without heavy shadows.
 */
public final class GlassSurfaceDrawable extends Drawable {

    public enum Shape {
        ROUNDED_RECT,
        OVAL
    }

    private final Shape shape;
    private final float cornerRadiusPx;
    @Nullable
    private final float[] cornerRadiiPx;

    @ColorInt private final int fillTopColor;
    @ColorInt private final int fillBottomColor;
    @ColorInt private final int sheenTopColor;
    @ColorInt private final int specularStartColor;
    @ColorInt private final int specularMidColor;
    @ColorInt private final int specularEndColor;
    @ColorInt private final int outerHairlineColor;

    private final float innerStrokeWidthPx;
    private final float outerStrokeWidthPx;
    @Nullable
    private final DashPathEffect dashEffect;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerHairlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF boundsF = new RectF();
    private final RectF innerStrokeRect = new RectF();
    private final RectF outerStrokeRect = new RectF();
    private final Path clipPath = new Path();
    private final Path innerStrokePath = new Path();
    private final Path outerStrokePath = new Path();

    private boolean shadersDirty = true;

    private GlassSurfaceDrawable(Builder b) {
        this.shape = b.shape;
        this.cornerRadiusPx = b.cornerRadiusPx;
        this.cornerRadiiPx = b.cornerRadiiPx != null ? b.cornerRadiiPx.clone() : null;
        this.fillTopColor = b.fillTopColor;
        this.fillBottomColor = b.fillBottomColor;
        this.sheenTopColor = b.sheenTopColor;
        this.specularStartColor = b.specularStartColor;
        this.specularMidColor = b.specularMidColor;
        this.specularEndColor = b.specularEndColor;
        this.outerHairlineColor = b.outerHairlineColor;
        this.innerStrokeWidthPx = b.innerStrokeWidthPx;
        this.outerStrokeWidthPx = b.outerStrokeWidthPx;
        this.dashEffect = b.dashEffect;

        fillPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);

        innerRimPaint.setStyle(Paint.Style.STROKE);
        innerRimPaint.setStrokeWidth(innerStrokeWidthPx);
        if (dashEffect != null) {
            innerRimPaint.setPathEffect(dashEffect);
        }

        outerHairlinePaint.setStyle(Paint.Style.STROKE);
        outerHairlinePaint.setStrokeWidth(outerStrokeWidthPx);
        outerHairlinePaint.setColor(outerHairlineColor);
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        super.onBoundsChange(bounds);
        boundsF.set(bounds);
        shadersDirty = true;
    }

    private void rebuildGeometryAndShaders() {
        shadersDirty = false;
        float w = boundsF.width();
        float h = boundsF.height();
        if (w <= 0f || h <= 0f) return;

        // 1. Subtle diagonal body translucency (top-left airy frost -> bottom-right warm surface tint)
        fillPaint.setShader(new LinearGradient(
                boundsF.left, boundsF.top,
                boundsF.right * 0.45f, boundsF.bottom,
                fillTopColor,
                fillBottomColor,
                Shader.TileMode.CLAMP
        ));

        // 2. Restrained top-edge diffused daylight catch (top 26% of surface)
        float sheenHeight = Math.max(12f, h * 0.28f);
        sheenPaint.setShader(new LinearGradient(
                boundsF.left, boundsF.top,
                boundsF.left, boundsF.top + sheenHeight,
                sheenTopColor,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
        ));

        // 3. Directional 1px specular rim gradient (top-left light catch fading into soft edges)
        innerRimPaint.setShader(new LinearGradient(
                boundsF.left, boundsF.top,
                boundsF.right, boundsF.bottom,
                new int[]{specularStartColor, specularMidColor, specularEndColor},
                new float[]{0f, 0.42f, 1f},
                Shader.TileMode.CLAMP
        ));

        // 4. Rebuild clip & stroke paths
        clipPath.reset();
        outerStrokePath.reset();
        innerStrokePath.reset();

        float outerInset = outerStrokeWidthPx * 0.5f;
        outerStrokeRect.set(
                boundsF.left + outerInset,
                boundsF.top + outerInset,
                boundsF.right - outerInset,
                boundsF.bottom - outerInset
        );

        float innerInset = outerStrokeWidthPx + (innerStrokeWidthPx * 0.5f);
        innerStrokeRect.set(
                boundsF.left + innerInset,
                boundsF.top + innerInset,
                boundsF.right - innerInset,
                boundsF.bottom - innerInset
        );

        if (shape == Shape.OVAL) {
            clipPath.addOval(boundsF, Path.Direction.CW);
            outerStrokePath.addOval(outerStrokeRect, Path.Direction.CW);
            innerStrokePath.addOval(innerStrokeRect, Path.Direction.CW);
        } else if (cornerRadiiPx != null && cornerRadiiPx.length == 8) {
            clipPath.addRoundRect(boundsF, cornerRadiiPx, Path.Direction.CW);
            outerStrokePath.addRoundRect(outerStrokeRect, insetRadii(cornerRadiiPx, outerInset), Path.Direction.CW);
            innerStrokePath.addRoundRect(innerStrokeRect, insetRadii(cornerRadiiPx, innerInset), Path.Direction.CW);
        } else {
            float r = Math.min(cornerRadiusPx, Math.min(w, h) * 0.5f);
            clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW);
            float rOuter = Math.max(0f, r - outerInset);
            outerStrokePath.addRoundRect(outerStrokeRect, rOuter, rOuter, Path.Direction.CW);
            float rInner = Math.max(0f, r - innerInset);
            innerStrokePath.addRoundRect(innerStrokeRect, rInner, rInner, Path.Direction.CW);
        }
    }

    private static float[] insetRadii(float[] src, float inset) {
        float[] dst = new float[8];
        for (int i = 0; i < 8; i++) {
            dst[i] = src[i] > 0f ? Math.max(0f, src[i] - inset) : 0f;
        }
        return dst;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (boundsF.isEmpty()) return;
        if (shadersDirty) {
            rebuildGeometryAndShaders();
        }

        canvas.drawPath(clipPath, fillPaint);
        if (Color.alpha(sheenTopColor) > 0) {
            canvas.drawPath(clipPath, sheenPaint);
        }

        if (outerStrokeWidthPx > 0f && Color.alpha(outerHairlineColor) > 0) {
            canvas.drawPath(outerStrokePath, outerHairlinePaint);
        }
        if (innerStrokeWidthPx > 0f) {
            canvas.drawPath(innerStrokePath, innerRimPaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        fillPaint.setAlpha(alpha);
        sheenPaint.setAlpha(alpha);
        innerRimPaint.setAlpha(alpha);
        outerHairlinePaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    // ── Tactile Ripple Wrapper ────────────────────────────────────────────────────────

    @NonNull
    public static Drawable wrapWithRipple(
            @NonNull GlassSurfaceDrawable content,
            @ColorInt int rippleColor
    ) {
        ShapeDrawable mask;
        if (content.shape == Shape.OVAL) {
            mask = new ShapeDrawable(new OvalShape());
        } else if (content.cornerRadiiPx != null && content.cornerRadiiPx.length == 8) {
            mask = new ShapeDrawable(new RoundRectShape(content.cornerRadiiPx, null, null));
        } else {
            float r = content.cornerRadiusPx;
            float[] radii = new float[]{r, r, r, r, r, r, r, r};
            mask = new ShapeDrawable(new RoundRectShape(radii, null, null));
        }
        mask.getPaint().setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    // ── Curated Layered Glass Presets (Derived Strictly from Active Theme Palette) ────

    /**
     * Primary focal frosted glass surface (Field Advisory card, Empty Error card).
     * Slightly higher frost density for calm visual anchoring and crisp text legibility.
     */
    @NonNull
    public static GlassSurfaceDrawable primaryCard(
            @ColorInt int baseSurfaceColor,
            @ColorInt int strokeColor,
            float cornerRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.42f), 206);    // ~81% frosted white-warm
        int bottomFill = withAlpha(baseSurfaceColor, 184);                            // ~72% warm glass body
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadius(cornerRadiusPx)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 48))
                .specularRim(
                        withAlpha(Color.WHITE, 232),
                        withAlpha(strokeColor, 128),
                        withAlpha(strokeColor, 68),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(strokeColor, 95), Math.max(1f, density * 0.75f))
                .build();
    }

    /**
     * Secondary translucent glass surface (2x2 metric capsules, 2x2 field condition tiles,
     * selected hour detail strip, unselected forecast cards).
     * Lighter frost opacity lets the sunlit botanical canvas softly breathe through.
     */
    @NonNull
    public static GlassSurfaceDrawable secondaryTile(
            @ColorInt int baseSurfaceColor,
            @ColorInt int strokeColor,
            float cornerRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.36f), 178);    // ~70% airy frost
        int bottomFill = withAlpha(baseSurfaceColor, 152);                            // ~60% translucent body
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadius(cornerRadiusPx)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 42))
                .specularRim(
                        withAlpha(Color.WHITE, 224),
                        withAlpha(strokeColor, 118),
                        withAlpha(strokeColor, 62),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(strokeColor, 86), Math.max(1f, density * 0.75f))
                .build();
    }

    /**
     * Elevated interactive selected glass surface (active hourly card, active 7-day row,
     * selected crop row in drawer).
     */
    @NonNull
    public static GlassSurfaceDrawable selectedCard(
            @ColorInt int selectedSurfaceColor,
            @ColorInt int accentColor,
            @ColorInt int strokeColor,
            float cornerRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(selectedSurfaceColor, 0.30f), 226); // ~89% crisp luminous frost
        int bottomFill = withAlpha(selectedSurfaceColor, 206);                         // ~81% tinted glass
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadius(cornerRadiusPx)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 54))
                .specularRim(
                        withAlpha(Color.WHITE, 235),
                        withAlpha(accentColor, 155),
                        withAlpha(strokeColor, 115),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(accentColor, 195), Math.max(1.25f, density * 1.25f))
                .build();
    }

    /**
     * Subtle "Now" indicator glass card (unselected current hour) — gentle deep-accent contour.
     */
    @NonNull
    public static GlassSurfaceDrawable nowCard(
            @ColorInt int baseSurfaceColor,
            @ColorInt int accentDeepColor,
            @ColorInt int strokeColor,
            float cornerRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.40f), 196);
        int bottomFill = withAlpha(baseSurfaceColor, 170);
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadius(cornerRadiusPx)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 46))
                .specularRim(
                        withAlpha(Color.WHITE, 230),
                        withAlpha(accentDeepColor, 120),
                        withAlpha(strokeColor, 80),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(accentDeepColor, 130), Math.max(1f, density * 0.95f))
                .build();
    }

    /**
     * Circular frosted glass control (Back button, Refresh button, idle Crop Medallion).
     */
    @NonNull
    public static GlassSurfaceDrawable circleGlass(
            @ColorInt int baseSurfaceColor,
            @ColorInt int strokeColor,
            float density,
            int fillAlphaTop,
            int fillAlphaBottom
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.50f), fillAlphaTop);
        int bottomFill = withAlpha(baseSurfaceColor, fillAlphaBottom);
        return new Builder(Shape.OVAL)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 52))
                .specularRim(
                        withAlpha(Color.WHITE, 236),
                        withAlpha(strokeColor, 115),
                        withAlpha(strokeColor, 62),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(strokeColor, 95), Math.max(1f, density * 0.75f))
                .build();
    }

    /**
     * Circular active / tinted glass medallion or metric icon well.
     */
    @NonNull
    public static GlassSurfaceDrawable circleTintedGlass(
            @ColorInt int tintColor,
            @ColorInt int ringColor,
            float density,
            float ringStrokeDp,
            boolean dashed
    ) {
        int topFill = withAlpha(blendTowardsWhite(tintColor, 0.22f), 214);
        int bottomFill = withAlpha(tintColor, 178);
        Builder b = new Builder(Shape.OVAL)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 56))
                .specularRim(
                        withAlpha(Color.WHITE, 215),
                        withAlpha(ringColor, dashed ? 195 : 140),
                        withAlpha(ringColor, dashed ? 165 : 90),
                        Math.max(1f, density * (dashed ? ringStrokeDp : 1.0f))
                );
        if (dashed) {
            b.dash(density * 5f, density * 3.5f);
            b.outerHairline(Color.TRANSPARENT, 0f);
        } else {
            b.outerHairline(withAlpha(ringColor, ringStrokeDp > 1.1f ? 210 : 110), Math.max(1f, density * ringStrokeDp));
        }
        return b.build();
    }

    /**
     * Frosted status pill / badge (Spray status, Disease risk, Active GPS chip).
     */
    @NonNull
    public static GlassSurfaceDrawable statusPill(
            @ColorInt int bgColor,
            @ColorInt int textColor,
            float cornerRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(bgColor, 0.25f), 224);
        int bottomFill = withAlpha(bgColor, 206);
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadius(cornerRadiusPx)
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 34))
                .specularRim(
                        withAlpha(Color.WHITE, 180),
                        withAlpha(textColor, 48),
                        withAlpha(textColor, 28),
                        Math.max(1f, density * 0.75f)
                )
                .outerHairline(withAlpha(textColor, 45), Math.max(1f, density * 0.75f))
                .build();
    }

    /**
     * Frosted slide-in drawer panel with left rounded corners and subtle left-edge specular catch.
     */
    @NonNull
    public static GlassSurfaceDrawable drawerPanel(
            @ColorInt int baseSurfaceColor,
            @ColorInt int strokeColor,
            float leftRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.35f), 232);    // ~91% frosted sheet
        int bottomFill = withAlpha(baseSurfaceColor, 222);                            // ~87% translucent frost
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadii(new float[]{
                        leftRadiusPx, leftRadiusPx,
                        0f, 0f,
                        0f, 0f,
                        leftRadiusPx, leftRadiusPx
                })
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 46))
                .specularRim(
                        withAlpha(Color.WHITE, 238),
                        withAlpha(strokeColor, 130),
                        withAlpha(strokeColor, 76),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(strokeColor, 110), Math.max(1f, density * 0.8f))
                .build();
    }

    /**
     * Frosted top-rounded bottom sheet container (Location Picker sheet).
     */
    @NonNull
    public static GlassSurfaceDrawable bottomSheetPanel(
            @ColorInt int baseSurfaceColor,
            @ColorInt int strokeColor,
            float topRadiusPx,
            float density
    ) {
        int topFill = withAlpha(blendTowardsWhite(baseSurfaceColor, 0.55f), 240);
        int bottomFill = withAlpha(baseSurfaceColor, 236);
        return new Builder(Shape.ROUNDED_RECT)
                .cornerRadii(new float[]{
                        topRadiusPx, topRadiusPx,
                        topRadiusPx, topRadiusPx,
                        0f, 0f,
                        0f, 0f
                })
                .fillGradient(topFill, bottomFill)
                .sheenTop(withAlpha(Color.WHITE, 42))
                .specularRim(
                        withAlpha(Color.WHITE, 240),
                        withAlpha(strokeColor, 120),
                        withAlpha(strokeColor, 60),
                        Math.max(1f, density * 1.0f)
                )
                .outerHairline(withAlpha(strokeColor, 90), Math.max(1f, density * 0.75f))
                .build();
    }

    // ── Color Utilities ───────────────────────────────────────────────────────────────

    @ColorInt
    public static int withAlpha(@ColorInt int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (clamped << 24);
    }

    @ColorInt
    public static int blendTowardsWhite(@ColorInt int color, float ratio) {
        return ColorUtils.blendARGB(color | 0xFF000000, Color.WHITE, Math.max(0f, Math.min(1f, ratio)));
    }

    // ── Builder ───────────────────────────────────────────────────────────────────────

    public static final class Builder {
        private final Shape shape;
        private float cornerRadiusPx = 0f;
        @Nullable private float[] cornerRadiiPx;
        @ColorInt private int fillTopColor = Color.WHITE;
        @ColorInt private int fillBottomColor = Color.WHITE;
        @ColorInt private int sheenTopColor = Color.TRANSPARENT;
        @ColorInt private int specularStartColor = Color.TRANSPARENT;
        @ColorInt private int specularMidColor = Color.TRANSPARENT;
        @ColorInt private int specularEndColor = Color.TRANSPARENT;
        @ColorInt private int outerHairlineColor = Color.TRANSPARENT;
        private float innerStrokeWidthPx = 1f;
        private float outerStrokeWidthPx = 0f;
        @Nullable private DashPathEffect dashEffect;

        public Builder(@NonNull Shape shape) {
            this.shape = shape;
        }

        public Builder cornerRadius(float radiusPx) {
            this.cornerRadiusPx = radiusPx;
            this.cornerRadiiPx = null;
            return this;
        }

        public Builder cornerRadii(@NonNull float[] radiiPx) {
            this.cornerRadiiPx = radiiPx;
            return this;
        }

        public Builder fillGradient(@ColorInt int topColor, @ColorInt int bottomColor) {
            this.fillTopColor = topColor;
            this.fillBottomColor = bottomColor;
            return this;
        }

        public Builder sheenTop(@ColorInt int topColor) {
            this.sheenTopColor = topColor;
            return this;
        }

        public Builder specularRim(
                @ColorInt int startColor,
                @ColorInt int midColor,
                @ColorInt int endColor,
                float strokeWidthPx
        ) {
            this.specularStartColor = startColor;
            this.specularMidColor = midColor;
            this.specularEndColor = endColor;
            this.innerStrokeWidthPx = strokeWidthPx;
            return this;
        }

        public Builder outerHairline(@ColorInt int color, float strokeWidthPx) {
            this.outerHairlineColor = color;
            this.outerStrokeWidthPx = strokeWidthPx;
            return this;
        }

        public Builder dash(float dashWidthPx, float dashGapPx) {
            this.dashEffect = new DashPathEffect(new float[]{dashWidthPx, dashGapPx}, 0f);
            return this;
        }

        @NonNull
        public GlassSurfaceDrawable build() {
            return new GlassSurfaceDrawable(this);
        }
    }
}
