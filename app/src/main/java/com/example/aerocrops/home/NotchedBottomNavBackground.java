package com.example.aerocrops.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class NotchedBottomNavBackground extends Drawable {

    private final Paint paint;
    private final Path path;
    private final float density;

    public NotchedBottomNavBackground(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.FILL);
        paint.setShadowLayer(16f * density, 0f, -2f * density, Color.argb(40, 0, 0, 0));
        path = new Path();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        int width = getBounds().width();
        int height = getBounds().height();

        path.reset();

        float centerX = width / 2f;
        float cradleRadius = 38f * density;
        float cradleDepth = 22f * density;

        path.moveTo(0, 0);
        path.lineTo(centerX - cradleRadius - 12f * density, 0);

        path.cubicTo(
                centerX - cradleRadius + 8f * density, 0,
                centerX - cradleRadius + 8f * density, cradleDepth,
                centerX, cradleDepth
        );
        path.cubicTo(
                centerX + cradleRadius - 8f * density, cradleDepth,
                centerX + cradleRadius - 8f * density, 0,
                centerX + cradleRadius + 12f * density, 0
        );

        path.lineTo(width, 0);
        path.lineTo(width, height);
        path.lineTo(0, height);
        path.close();

        canvas.drawPath(path, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
