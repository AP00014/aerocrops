package com.example.aerocrops.common;

import android.content.Context;
import android.graphics.Color;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Shared UI dimension, string formatting, and pathology severity styling helpers.
 */
public final class UiUtils {

    private UiUtils() {}

    public static int dpToPx(@NonNull Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    @NonNull
    public static String capitalizeWords(@Nullable String input) {
        if (input == null || input.trim().isEmpty()) return "";
        String[] parts = input.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(' ');
            String word = parts[i];
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1) {
                    sb.append(word.substring(1).toLowerCase(Locale.US));
                }
            }
        }
        return sb.toString();
    }

    @ColorInt
    public static int getSeverityColor(@Nullable String severity) {
        if (severity == null) return Color.parseColor("#059669");
        switch (severity.toLowerCase(Locale.US)) {
            case "critical":
            case "high":
                return Color.parseColor("#DC2626");
            case "moderate":
            case "low":
                return Color.parseColor("#D97706");
            default:
                return Color.parseColor("#059669");
        }
    }

    @NonNull
    public static String formatSeverityBadge(@Nullable String severity, double confidence) {
        String sev = (severity == null || severity.trim().isEmpty()) ? "healthy" : severity.toLowerCase(Locale.US);
        int matchPct = (int) Math.round(confidence * 100);
        String label;

        switch (sev) {
            case "critical":
                label = "Critical Risk";
                break;
            case "high":
                label = "High Risk";
                break;
            case "moderate":
                label = "Moderate Risk";
                break;
            case "low":
                label = "Low Risk";
                break;
            default:
                label = "Healthy";
                break;
        }
        return label + " • " + matchPct + "% Match";
    }

    @NonNull
    public static String computeSpreadRiskLabel(@Nullable String severity) {
        if (severity == null) return "Low";
        switch (severity.toLowerCase(Locale.US)) {
            case "critical":
                return "Critical (24h)";
            case "high":
                return "High (48h)";
            case "moderate":
                return "Moderate (72h)";
            case "low":
                return "Low (Monitor)";
            default:
                return "Minimal";
        }
    }
}
