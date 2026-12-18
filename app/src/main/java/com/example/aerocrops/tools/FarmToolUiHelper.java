package com.example.aerocrops.tools;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.aerocrops.common.UiUtils;

import java.text.DecimalFormat;
import java.util.Locale;

/**
 * Shared UI, formatting, edge-to-edge inset, and prescription export helpers
 * for the three dedicated Farm Tools calculator pages.
 */
final class FarmToolUiHelper {

    private static final DecimalFormat INT_FMT = new DecimalFormat("#,###");

    private FarmToolUiHelper() {}

    static void applyLightSystemBarsAndInsets(@NonNull Activity activity, @NonNull View rootView) {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
            controller.setAppearanceLightNavigationBars(true);
        }
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(sys.left, sys.top, sys.right, Math.max(sys.bottom, ime.bottom));
            return insets;
        });
    }

    static void styleSegmentChip(
            @NonNull Context context,
            @NonNull TextView chip,
            boolean selected,
            int activeBgColor,
            int activeTextColor,
            int activeStrokeColor
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiUtils.dpToPx(context, 10));
        if (selected) {
            bg.setColor(activeBgColor);
            bg.setStroke(UiUtils.dpToPx(context, 1), activeStrokeColor);
            chip.setTextColor(activeTextColor);
        } else {
            bg.setColor(Color.parseColor("#FFFFFF"));
            bg.setStroke(UiUtils.dpToPx(context, 1), Color.parseColor("#E2E8F0"));
            chip.setTextColor(Color.parseColor("#475569"));
        }
        chip.setBackground(bg);
    }

    static void styleTabChip(
            @NonNull Context context,
            @NonNull TextView chip,
            boolean selected,
            int activeBgColor
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(UiUtils.dpToPx(context, 10));
        if (selected) {
            bg.setColor(activeBgColor);
            chip.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.TRANSPARENT);
            chip.setTextColor(Color.parseColor("#64748B"));
        }
        chip.setBackground(bg);
    }

    static void attachTextWatcher(@NonNull Runnable onChange, @NonNull EditText... inputs) {
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                onChange.run();
            }
        };
        for (EditText et : inputs) {
            if (et != null) et.addTextChangedListener(watcher);
        }
    }

    static double readDouble(EditText editText) {
        if (editText == null || editText.getText() == null) return 0.0;
        String raw = editText.getText().toString().trim().replace(",", ".");
        if (raw.isEmpty() || ".".equals(raw)) return 0.0;
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    static int readInt(EditText editText, int fallback) {
        if (editText == null || editText.getText() == null) return fallback;
        String raw = editText.getText().toString().trim();
        if (raw.isEmpty()) return fallback;
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static String fmt1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    static String fmt2(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    static String fmtSmart(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.05) {
            return INT_FMT.format(Math.round(v));
        }
        return String.format(Locale.US, v >= 100 ? "%.1f" : "%.2f", v);
    }

    static String fmtInt(long v) {
        return INT_FMT.format(v);
    }

    static String fmtMassSmart(double kg) {
        if (kg <= 0.0) return "0 g";
        if (kg < 1.0) {
            return fmtSmart(kg * 1000.0) + " g";
        }
        return fmtSmart(kg) + " kg";
    }

    static String fmtLiquidSmart(double ml, String smallUnit, String bulkUnit) {
        if (ml <= 0.0) return "0 " + smallUnit;
        if (ml >= 1000.0) {
            return fmt2(ml / 1000.0) + " " + bulkUnit;
        }
        return fmtSmart(ml) + " " + smallUnit;
    }

    static void copyPrescription(@NonNull Context context, @NonNull String label, @NonNull String text) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(context, "Prescription copied to clipboard", Toast.LENGTH_SHORT).show();
        }
    }

    static void sharePrescription(@NonNull Context context, @NonNull String subject, @NonNull String text) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.putExtra(Intent.EXTRA_TEXT, text);
        context.startActivity(Intent.createChooser(intent, "Share " + subject));
    }
}
