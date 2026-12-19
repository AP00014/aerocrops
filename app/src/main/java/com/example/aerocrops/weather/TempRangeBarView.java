package com.example.aerocrops.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Compact proportional temperature range bar for 7-day weather forecast rows,
 * mapping each day's [dayMin, dayMax] onto the week's overall [weekMin, weekMax].
 * Renders a subtle translucent frosted track with an etched hairline contour and a smooth
 * theme-derived gradient range indicator.
 */
public class TempRangeBarView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF trackRimRect = new RectF();
    private final RectF fillRect = new RectF();

    private float startFraction = 0f;
    private float endFraction = 1f;
    private int trackColor = Color.parseColor("#E2E8F0");
    private int fillStartColor = Color.parseColor("#38BDF8");
    private int fillMidColor = Color.parseColor("#10B981");
    private int fillEndColor = Color.parseColor("#F59E0B");

    public TempRangeBarView(Context context) {
        super(context);
        init();
    }

    public TempRangeBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public TempRangeBarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        trackPaint.setColor(GlassSurfaceDrawable.withAlpha(trackColor, 175));
        trackPaint.setStyle(Paint.Style.FILL);
        trackRimPaint.setColor(GlassSurfaceDrawable.withAlpha(Color.WHITE, 140));
        trackRimPaint.setStyle(Paint.Style.STROKE);
        trackRimPaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density * 0.6f));
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setThemeColors(int trackColor, int accentPrimary, int accentDeep) {
        this.trackColor = trackColor;
        this.fillStartColor = GlassSurfaceDrawable.blendTowardsWhite(accentPrimary, 0.14f);
        this.fillMidColor = accentPrimary;
        this.fillEndColor = accentDeep;
        trackPaint.setColor(GlassSurfaceDrawable.withAlpha(trackColor, 170));
        invalidate();
    }

    public void setRange(double dayMin, double dayMax, double weekMin, double weekMax) {
        double span = Math.max(1.0, weekMax - weekMin);
        float start = (float) ((dayMin - weekMin) / span);
        float end = (float) ((dayMax - weekMin) / span);
        start = Math.max(0f, Math.min(1f, start));
        end = Math.max(start, Math.min(1f, end));
        if (end - start < 0.16f) {
            float mid = (start + end) * 0.5f;
            start = Math.max(0f, mid - 0.08f);
            end = Math.min(1f, start + 0.16f);
        }
        this.startFraction = start;
        this.endFraction = end;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float radius = h * 0.5f;
        trackRect.set(0f, 0f, w, h);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        float rimInset = trackRimPaint.getStrokeWidth() * 0.5f;
        trackRimRect.set(rimInset, rimInset, w - rimInset, h - rimInset);
        canvas.drawRoundRect(trackRimRect, Math.max(0f, radius - rimInset), Math.max(0f, radius - rimInset), trackRimPaint);

        float left = startFraction * w;
        float right = Math.max(left + h, endFraction * w);
        if (right > w) {
            right = w;
            left = Math.max(0f, right - h);
        }

        fillPaint.setShader(new LinearGradient(
                0f, 0f, w, 0f,
                new int[]{
                        fillStartColor,
                        fillMidColor,
                        fillEndColor
                },
                null,
                Shader.TileMode.CLAMP
        ));
        fillRect.set(left, 0f, right, h);
        canvas.drawRoundRect(fillRect, radius, radius, fillPaint);
    }
}
