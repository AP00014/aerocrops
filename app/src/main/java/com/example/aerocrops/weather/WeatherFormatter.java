package com.example.aerocrops.weather;

import android.graphics.Color;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Formatting, agronomic advisory, and visual classification helpers for WeatherAPI agriculture data.
 */
public final class WeatherFormatter {

    private WeatherFormatter() {}

    public static final class WeatherVisual {
        public final String emoji;
        public final String label;

        public WeatherVisual(String emoji, String label) {
            this.emoji = emoji;
            this.label = label;
        }
    }

    public static final class SprayAdvisory {
        public static final int TONE_GOOD = 0;
        public static final int TONE_MARGINAL = 1;
        public static final int TONE_POOR = 2;

        public final String headline;
        public final String detail;
        public final int tone;

        public SprayAdvisory(@NonNull String headline, @NonNull String detail, int tone) {
            this.headline = headline;
            this.detail = detail;
            this.tone = tone;
        }
    }

    /**
     * Finds the hour entry in day 0 closest to location.localtime (or localtime_epoch).
     */
    @Nullable
    public static WeatherApiModels.HourPoint findCurrentHour(@Nullable WeatherApiModels.AgricultureResponse response) {
        if (response == null
                || response.forecast == null
                || response.forecast.forecastday == null
                || response.forecast.forecastday.isEmpty()) {
            return null;
        }

        WeatherApiModels.ForecastDay today = response.forecast.forecastday.get(0);
        if (today == null || today.hour == null || today.hour.isEmpty()) {
            return null;
        }

        List<WeatherApiModels.HourPoint> hours = today.hour;
        long targetEpoch = response.location != null ? response.location.localtimeEpoch : 0L;
        int targetHour = extractHourOfDay(response.location != null ? response.location.localtime : null);

        if (targetHour >= 0) {
            WeatherApiModels.HourPoint matchedByHour = null;
            int minHourDiff = Integer.MAX_VALUE;
            for (WeatherApiModels.HourPoint h : hours) {
                int hHour = extractHourOfDay(h.time);
                if (hHour >= 0) {
                    int diff = Math.abs(hHour - targetHour);
                    if (diff < minHourDiff) {
                        minHourDiff = diff;
                        matchedByHour = h;
                    }
                }
            }
            if (matchedByHour != null) {
                return matchedByHour;
            }
        }

        if (targetEpoch > 0L) {
            WeatherApiModels.HourPoint closest = hours.get(0);
            long minDiff = Math.abs(closest.timeEpoch - targetEpoch);
            for (WeatherApiModels.HourPoint h : hours) {
                long diff = Math.abs(h.timeEpoch - targetEpoch);
                if (diff < minDiff) {
                    minDiff = diff;
                    closest = h;
                }
            }
            return closest;
        }

        return hours.get(0);
    }

    @NonNull
    public static WeatherVisual resolveHourVisual(@Nullable WeatherApiModels.HourPoint hour) {
        if (hour == null) {
            return new WeatherVisual("☀️", "Clear");
        }
        int hourOfDay = extractHourOfDay(hour.time);
        boolean isNight = hourOfDay >= 0 && (hourOfDay < 6 || hourOfDay >= 20);

        if (hour.precipMm >= 2.5) {
            return new WeatherVisual("⛈️", "Heavy Rain");
        }
        if (hour.precipMm >= 0.3) {
            return new WeatherVisual("🌧️", "Rain");
        }
        if (hour.precipMm > 0.02) {
            return new WeatherVisual("🌦️", "Light Rain");
        }
        if (hour.tempC <= 0.5) {
            return new WeatherVisual("❄️", "Frost");
        }
        if (hour.windKph >= 32.0) {
            return new WeatherVisual("💨", "Windy");
        }
        if (hour.humidity >= 88.0) {
            return new WeatherVisual("☁️", "Cloudy");
        }
        if (hour.humidity >= 72.0) {
            return new WeatherVisual(isNight ? "🌙" : "⛅", isNight ? "Mostly Clear" : "Partly Cloudy");
        }
        return new WeatherVisual(isNight ? "🌙" : "☀️", isNight ? "Clear" : "Sunny");
    }

    @NonNull
    public static WeatherVisual resolveDayVisual(@Nullable WeatherApiModels.DaySummary day) {
        if (day == null) {
            return new WeatherVisual("☀️", "Clear");
        }
        if (day.rainMm >= 8.0) {
            return new WeatherVisual("🌧️", "Rainy");
        }
        if (day.rainMm >= 1.5) {
            return new WeatherVisual("🌦️", "Showers");
        }
        if (day.rainMm >= 0.2) {
            return new WeatherVisual("⛅", "Light Showers");
        }
        if (day.frostHours > 0 || day.hardFrostHours > 0) {
            return new WeatherVisual("❄️", "Frost Risk");
        }
        if (day.leafWetHours >= 12) {
            return new WeatherVisual("☁️", "Humid");
        }
        return new WeatherVisual("☀️", "Clear");
    }

    @NonNull
    public static String formatHomePillText(@Nullable WeatherApiModels.AgricultureResponse response) {
        WeatherApiModels.HourPoint current = findCurrentHour(response);
        if (current != null) {
            WeatherVisual visual = resolveHourVisual(current);
            int temp = (int) Math.round(current.tempC);
            return String.format(Locale.US, "%s %d°C • %s", visual.emoji, temp, visual.label);
        }
        if (response != null
                && response.forecast != null
                && response.forecast.forecastday != null
                && !response.forecast.forecastday.isEmpty()
                && response.forecast.forecastday.get(0).day != null) {
            WeatherApiModels.DaySummary day = response.forecast.forecastday.get(0).day;
            WeatherVisual visual = resolveDayVisual(day);
            int temp = (int) Math.round(day.maxTempC);
            return String.format(Locale.US, "%s %d°C • %s", visual.emoji, temp, visual.label);
        }
        return "⛅ Weather";
    }

    /**
     * Clean "Region, Country" subtitle that avoids duplicating identical region/country names.
     */
    @NonNull
    public static String formatLocationSubtitle(@Nullable WeatherApiModels.Location loc) {
        if (loc == null) return "";
        String region = loc.region != null ? loc.region.trim() : "";
        String country = loc.country != null ? loc.country.trim() : "";
        if (!region.isEmpty() && !country.isEmpty()) {
            if (region.equalsIgnoreCase(country)) {
                return country;
            }
            return region + ", " + country;
        }
        if (!region.isEmpty()) return region;
        return country;
    }

    /**
     * Computes a human-readable, actionable spray advisory from real hourly telemetry.
     */
    @NonNull
    public static SprayAdvisory buildSprayAdvisory(
            @Nullable WeatherApiModels.ForecastDay forecastDay,
            boolean isToday,
            int currentHourOfDay
    ) {
        if (forecastDay == null) {
            return new SprayAdvisory("Spray data unavailable", "", SprayAdvisory.TONE_POOR);
        }

        List<WeatherApiModels.HourPoint> allHours = forecastDay.hour != null ? forecastDay.hour : new ArrayList<>();
        List<WeatherApiModels.HourPoint> scope = new ArrayList<>();
        if (isToday && currentHourOfDay >= 0) {
            for (WeatherApiModels.HourPoint h : allHours) {
                int hr = extractHourOfDay(h.time);
                if (hr >= currentHourOfDay) {
                    scope.add(h);
                }
            }
        }
        if (scope.isEmpty()) {
            scope.addAll(allHours);
        }

        // Look for earliest contiguous "good" window in scope
        List<WeatherApiModels.HourPoint> goodRun = findFirstContiguousRun(scope, "good");
        if (!goodRun.isEmpty()) {
            String start = extractShortTime(goodRun.get(0).time);
            String end = formatEndHour(goodRun.get(goodRun.size() - 1).time);
            int startHr = extractHourOfDay(goodRun.get(0).time);
            boolean rightNow = isToday && currentHourOfDay >= 0 && startHr == currentHourOfDay;
            String headline = rightNow
                    ? "Good to spray now until " + end
                    : "Best spray window: " + start + " – " + end;
            int totalGood = countByStatus(scope, "good");
            String detail = totalGood == 1
                    ? "1 good hour with low drift and evaporation risk"
                    : totalGood + " good hours with steady wind and safe Delta-T";
            return new SprayAdvisory(headline, detail, SprayAdvisory.TONE_GOOD);
        }

        // Otherwise check for earliest contiguous "marginal" window
        List<WeatherApiModels.HourPoint> marginalRun = findFirstContiguousRun(scope, "marginal");
        if (!marginalRun.isEmpty()) {
            String start = extractShortTime(marginalRun.get(0).time);
            String end = formatEndHour(marginalRun.get(marginalRun.size() - 1).time);
            String reason = findDominantReason(marginalRun);
            String headline = "Marginal window: " + start + " – " + end;
            String detail = !isEmpty(reason)
                    ? "Use caution — " + formatSprayReason(reason).toLowerCase(Locale.US)
                    : "Use low-drift nozzles and monitor gusts";
            return new SprayAdvisory(headline, detail, SprayAdvisory.TONE_MARGINAL);
        }

        // No good or marginal hours
        String dominantPoorReason = findDominantReason(scope);
        String headline = isToday ? "Hold spraying for now" : "No safe spray window";
        String detail = !isEmpty(dominantPoorReason)
                ? formatSprayReason(dominantPoorReason) + " makes application unsafe"
                : "Conditions are unsuitable for spraying";
        return new SprayAdvisory(headline, detail, SprayAdvisory.TONE_POOR);
    }

    /**
     * Produces a concise, 1-line agronomic watchout from live daily metrics.
     */
    @NonNull
    public static String buildFieldWatchout(@Nullable WeatherApiModels.DaySummary d) {
        if (d == null) return "";
        String risk = d.diseaseRisk != null ? d.diseaseRisk.toLowerCase(Locale.US).trim() : "";
        if ("high".equals(risk) || "very_high".equals(risk) || d.smithPeriod > 0) {
            if (d.smithPeriod > 0) {
                return String.format(Locale.US, "Active blight window · %.0fh leaf wetness", d.leafWetHours);
            }
            return String.format(Locale.US, "High disease pressure · %.0fh leaf wetness", d.leafWetHours);
        }
        if (d.hardFrostHours > 0 || d.frostHours > 0) {
            return String.format(Locale.US, "Frost exposure (%.0fh) — protect tender growth", d.frostHours + d.hardFrostHours);
        }
        if (d.heatStressHours > 0) {
            return String.format(Locale.US, "Heat stress (%.0fh) — avoid midday spraying", d.heatStressHours);
        }
        if (d.waterBalanceMm <= -3.0) {
            return String.format(Locale.US, "Moisture deficit (%.1f mm) — plan irrigation", d.waterBalanceMm);
        }
        if (d.rainMm >= 12.0) {
            return String.format(Locale.US, "Heavy rain (%.1f mm) — nutrient washout risk", d.rainMm);
        }
        if ("medium".equals(risk) || "moderate".equals(risk)) {
            return String.format(Locale.US, "Moderate disease risk · %.0fh leaf wetness", d.leafWetHours);
        }
        return "Balanced moisture and low disease pressure";
    }

    /**
     * Human-readable breakdown for an individual tapped hour in the hourly spray timeline.
     */
    @NonNull
    public static String formatHourDetailLine(@NonNull WeatherApiModels.HourPoint h) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "Humidity %.0f%%", h.humidity));
        sb.append(String.format(Locale.US, " · Wind %.0f km/h", h.windKph));
        if (h.gustKph >= h.windKph + 4.0) {
            sb.append(String.format(Locale.US, " (gusts %.0f)", h.gustKph));
        }
        sb.append(String.format(Locale.US, " · Dew %.1f°", h.dewpointC));
        sb.append(h.leafWet == 1 ? " · Wet leaf" : " · Dry leaf");
        if (!isEmpty(h.sprayReason)) {
            sb.append(" · ").append(formatSprayReason(h.sprayReason));
        }
        return sb.toString();
    }

    @NonNull
    public static String formatDeltaTStatus(double deltaT) {
        if (deltaT < 2.0) return "Humid";
        if (deltaT <= 8.0) return "Ideal";
        return "High evap";
    }

    @NonNull
    public static String formatTemperatureStressHeadline(@NonNull WeatherApiModels.DaySummary d) {
        double totalFrost = d.frostHours + d.hardFrostHours;
        if (totalFrost > 0 && d.heatStressHours > 0) {
            return String.format(Locale.US, "%.0fh frost · %.0fh heat", totalFrost, d.heatStressHours);
        }
        if (totalFrost > 0) {
            return String.format(Locale.US, "%.0fh frost", totalFrost);
        }
        if (d.heatStressHours > 0) {
            return String.format(Locale.US, "%.0fh heat", d.heatStressHours);
        }
        return "None";
    }

    @NonNull
    public static String formatTemperatureStressDetail(@NonNull WeatherApiModels.DaySummary d) {
        if (d.hardFrostHours > 0) {
            return String.format(Locale.US, "Includes %.0fh hard frost · Chill %.0fh", d.hardFrostHours, d.chillHours);
        }
        if (d.frostHours > 0) {
            return String.format(Locale.US, "Light frost · Chill %.0fh", d.chillHours);
        }
        if (d.heatStressHours > 0) {
            return "Above crop heat threshold";
        }
        if (d.chillHours > 0) {
            return String.format(Locale.US, "%.0fh chill · No frost or heat", d.chillHours);
        }
        return "No frost or heat stress";
    }

    @NonNull
    private static List<WeatherApiModels.HourPoint> findFirstContiguousRun(
            @NonNull List<WeatherApiModels.HourPoint> hours,
            @NonNull String targetStatus
    ) {
        List<WeatherApiModels.HourPoint> run = new ArrayList<>();
        for (WeatherApiModels.HourPoint h : hours) {
            String s = h.spray != null ? h.spray.toLowerCase(Locale.US).trim() : "";
            if (targetStatus.equals(s)) {
                run.add(h);
            } else if (!run.isEmpty()) {
                break;
            }
        }
        return run;
    }

    private static int countByStatus(@NonNull List<WeatherApiModels.HourPoint> hours, @NonNull String targetStatus) {
        int count = 0;
        for (WeatherApiModels.HourPoint h : hours) {
            String s = h.spray != null ? h.spray.toLowerCase(Locale.US).trim() : "";
            if (targetStatus.equals(s)) count++;
        }
        return count;
    }

    @NonNull
    private static String findDominantReason(@NonNull List<WeatherApiModels.HourPoint> hours) {
        Map<String, Integer> freq = new HashMap<>();
        String best = "";
        int bestCount = 0;
        for (WeatherApiModels.HourPoint h : hours) {
            if (isEmpty(h.sprayReason)) continue;
            String key = h.sprayReason.trim().toLowerCase(Locale.US);
            int c = freq.containsKey(key) ? freq.get(key) + 1 : 1;
            freq.put(key, c);
            if (c > bestCount) {
                bestCount = c;
                best = key;
            }
        }
        return best;
    }

    @NonNull
    private static String formatEndHour(@Nullable String lastStartTime) {
        int hr = extractHourOfDay(lastStartTime);
        if (hr < 0) return extractShortTime(lastStartTime);
        int next = (hr + 1) % 24;
        return String.format(Locale.US, "%02d:00", next);
    }

    public static int extractHourOfDay(@Nullable String dateTime) {
        if (isEmpty(dateTime)) return -1;
        int space = dateTime.indexOf(' ');
        if (space < 0 || space + 2 >= dateTime.length()) return -1;
        String timePart = dateTime.substring(space + 1).trim();
        int colon = timePart.indexOf(':');
        if (colon <= 0) return -1;
        try {
            return Integer.parseInt(timePart.substring(0, colon));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    @NonNull
    public static String extractShortTime(@Nullable String dateTime) {
        if (isEmpty(dateTime)) return "";
        int space = dateTime.indexOf(' ');
        if (space >= 0 && space + 1 < dateTime.length()) {
            return dateTime.substring(space + 1).trim();
        }
        return dateTime;
    }

    @NonNull
    public static String formatDayLabel(@Nullable String dateStr, int index) {
        if (index == 0) return "Today";
        if (index == 1) return "Tomorrow";
        if (isEmpty(dateStr)) return "Day " + (index + 1);
        try {
            SimpleDateFormat inFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date parsed = inFmt.parse(dateStr);
            if (parsed != null) {
                SimpleDateFormat outFmt = new SimpleDateFormat("EEE", Locale.US);
                return outFmt.format(parsed);
            }
        } catch (ParseException ignored) {
            // fall through
        }
        return dateStr;
    }

    @NonNull
    public static String formatShortDate(@Nullable String dateStr) {
        if (isEmpty(dateStr)) return "";
        try {
            SimpleDateFormat inFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date parsed = inFmt.parse(dateStr);
            if (parsed != null) {
                SimpleDateFormat outFmt = new SimpleDateFormat("MMM d", Locale.US);
                return outFmt.format(parsed);
            }
        } catch (ParseException ignored) {
            // fall through
        }
        return dateStr;
    }

    @NonNull
    public static String formatSprayStatus(@Nullable String spray) {
        if (isEmpty(spray)) return "Hold";
        String lower = spray.toLowerCase(Locale.US).trim();
        switch (lower) {
            case "good":
                return "Good";
            case "marginal":
                return "Marginal";
            case "poor":
                return "Poor";
            default:
                return capitalize(lower);
        }
    }

    @NonNull
    public static String formatSprayReason(@Nullable String reason) {
        if (isEmpty(reason)) return "Optimal";
        String cleaned = reason.replace('_', ' ').trim();
        return capitalizeWords(cleaned);
    }

    public static int resolveSprayTextColor(@Nullable String spray) {
        if (spray == null) return Color.parseColor("#64748B");
        switch (spray.toLowerCase(Locale.US).trim()) {
            case "good":
                return Color.parseColor("#047857");
            case "marginal":
                return Color.parseColor("#B45309");
            case "poor":
                return Color.parseColor("#BE123C");
            default:
                return Color.parseColor("#475569");
        }
    }

    public static int resolveSprayBgColor(@Nullable String spray) {
        if (spray == null) return Color.parseColor("#F1F5F9");
        switch (spray.toLowerCase(Locale.US).trim()) {
            case "good":
                return Color.parseColor("#ECFDF5");
            case "marginal":
                return Color.parseColor("#FFFBEB");
            case "poor":
                return Color.parseColor("#FFF1F2");
            default:
                return Color.parseColor("#F1F5F9");
        }
    }

    public static int resolveDiseaseTextColor(@Nullable String risk) {
        if (risk == null) return Color.parseColor("#047857");
        switch (risk.toLowerCase(Locale.US).trim()) {
            case "high":
            case "very_high":
                return Color.parseColor("#BE123C");
            case "medium":
            case "moderate":
                return Color.parseColor("#B45309");
            default:
                return Color.parseColor("#047857");
        }
    }

    public static int resolveDiseaseBgColor(@Nullable String risk) {
        if (risk == null) return Color.parseColor("#ECFDF5");
        switch (risk.toLowerCase(Locale.US).trim()) {
            case "high":
            case "very_high":
                return Color.parseColor("#FFF1F2");
            case "medium":
            case "moderate":
                return Color.parseColor("#FFFBEB");
            default:
                return Color.parseColor("#ECFDF5");
        }
    }

    @NonNull
    public static String capitalize(@Nullable String s) {
        if (isEmpty(s)) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @NonNull
    public static String capitalizeWords(@Nullable String s) {
        if (isEmpty(s)) return "";
        String[] parts = s.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(capitalize(parts[i]));
        }
        return sb.toString();
    }

    private static boolean isEmpty(@Nullable String s) {
        return s == null || s.isEmpty();
    }
}
