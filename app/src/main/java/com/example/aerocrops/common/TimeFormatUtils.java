package com.example.aerocrops.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Shared ISO-8601 timestamp parsing (supports Supabase PostgreSQL microseconds & +00:00 offsets)
 * and relative time formatting across dashboard and diagnostic reports.
 */
public final class TimeFormatUtils {

    private static final String[] ISO_PATTERNS = new String[]{
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
    };

    private TimeFormatUtils() {}

    @NonNull
    public static String formatRelativeTime(@Nullable String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.isEmpty()) return "";
        Date date = parseIsoTimestamp(isoTimestamp);
        if (date == null) return "";

        long diffMs = Math.max(0L, System.currentTimeMillis() - date.getTime());
        long mins = diffMs / 60_000L;
        if (mins < 1) return "Just now";
        if (mins < 60) return mins + "m ago";
        long hours = mins / 60;
        if (hours < 24) return hours + "h ago";
        long days = hours / 24;
        return days + "d ago";
    }

    @Nullable
    public static Date parseIsoTimestamp(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) return null;

        String normalized = raw.trim()
                .replaceFirst("\\.(\\d{3})\\d+", ".$1")
                .replaceFirst("([+-]\\d{2}):(\\d{2})$", "$1$2");

        for (String pattern : ISO_PATTERNS) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
                parser.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date parsed = parser.parse(normalized);
                if (parsed != null) return parsed;
            } catch (ParseException ignored) {
            }
        }
        return null;
    }
}
