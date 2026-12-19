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
     * Multi-domain, crop-aware, daylight-safe agronomic briefing for the primary Field Advisory card.
     * Synthesizes frost, heat stress, disease pressure, rainfall, soil water balance (ETc vs rain),
     * thermal growth (GDD), wind, and daylight-only (06:00-18:59) operational windows.
     */
    public static final class FieldAdvisory {
        public static final int TONE_GOOD = 0;
        public static final int TONE_CAUTION = 1;
        public static final int TONE_ALERT = 2;
        public static final int TONE_INFO = 3;

        public final String headline;
        public final String detail;
        public final String badgeLabel;
        public final String secondaryInsight;
        public final int tone;

        public FieldAdvisory(
                @NonNull String headline,
                @NonNull String detail,
                @NonNull String badgeLabel,
                @NonNull String secondaryInsight,
                int tone
        ) {
            this.headline = headline;
            this.detail = detail;
            this.badgeLabel = badgeLabel;
            this.secondaryInsight = secondaryInsight;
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

    private static final int DAYLIGHT_START_HOUR = 6;
    private static final int DAYLIGHT_END_HOUR = 18; // Inclusive (06:00 - 18:59)

    public static boolean isDaylightHour(int hourOfDay) {
        return hourOfDay >= DAYLIGHT_START_HOUR && hourOfDay <= DAYLIGHT_END_HOUR;
    }

    /**
     * Counts daylight-only (06:00-18:59) hours matching the given spray status.
     */
    public static int countDaylightSprayHours(@Nullable WeatherApiModels.ForecastDay day, @NonNull String targetStatus) {
        if (day == null || day.hour == null) return 0;
        int count = 0;
        for (WeatherApiModels.HourPoint h : day.hour) {
            int hr = extractHourOfDay(h.time);
            if (!isDaylightHour(hr)) continue;
            String s = h.spray != null ? h.spray.toLowerCase(Locale.US).trim() : "";
            if (targetStatus.equals(s)) count++;
        }
        return count;
    }

    /**
     * Builds an intelligent, crop-aware, time-of-day-aware agronomic briefing synthesizing
     * irrigation timing, fertilizer windows, weeding/harvest/soil prep, frost/heat stress,
     * disease risk, rainfall, growth (GDD), and daylight-only (06:00-18:59) operational windows.
     */
    @NonNull
    public static FieldAdvisory buildFieldIntelligence(
            @Nullable WeatherApiModels.ForecastDay forecastDay,
            @Nullable WeatherApiModels.ForecastDay nextDay,
            @Nullable String cropLabel,
            double heatThresholdC,
            boolean isToday,
            int currentHourOfDay
    ) {
        String crop = !isEmpty(cropLabel) ? cropLabel.trim() : "crop";
        if (forecastDay == null) {
            return new FieldAdvisory(
                    "Field forecast unavailable",
                    "Refresh to load local microclimate guidance",
                    "Offline",
                    "",
                    FieldAdvisory.TONE_INFO
            );
        }

        WeatherApiModels.DaySummary d = forecastDay.day;
        List<WeatherApiModels.HourPoint> allHours = forecastDay.hour != null ? forecastDay.hour : new ArrayList<>();
        boolean isNightNow = isToday && currentHourOfDay >= 0 && !isDaylightHour(currentHourOfDay);

        // Daylight operational hours only (06:00 - 18:59) so spraying/fieldwork is never suggested at night
        List<WeatherApiModels.HourPoint> daylightScope = new ArrayList<>();
        for (WeatherApiModels.HourPoint h : allHours) {
            int hr = extractHourOfDay(h.time);
            if (!isDaylightHour(hr)) continue;
            if (isToday && currentHourOfDay >= DAYLIGHT_START_HOUR && hr < currentHourOfDay) continue;
            daylightScope.add(h);
        }

        List<WeatherApiModels.HourPoint> goodDaylightRun = findFirstContiguousRun(daylightScope, "good");
        List<WeatherApiModels.HourPoint> marginalDaylightRun = findFirstContiguousRun(daylightScope, "marginal");
        String daylightWindowSummary = formatDaylightWindowNote(goodDaylightRun, marginalDaylightRun);

        // Compute concrete daylight windows for Watering, Fertilizer, and Dry Fieldwork (weeding/harvest/soil prep)
        String waterWindow = findBestWateringWindow(daylightScope, d);
        String fertWindow = findBestFertilizerWindow(daylightScope, d, heatThresholdC);
        String dryWorkWindow = findBestDryFieldworkWindow(daylightScope);
        boolean lightRainAfterDryMorning = hasLightRainAfterDryMorning(daylightScope, d);

        double peakDaylightWind = 0.0;
        double peakDaylightGust = 0.0;
        double avgGoodWind = 0.0;
        for (WeatherApiModels.HourPoint h : daylightScope) {
            if (h.windKph > peakDaylightWind) peakDaylightWind = h.windKph;
            if (h.gustKph > peakDaylightGust) peakDaylightGust = h.gustKph;
        }
        if (!goodDaylightRun.isEmpty()) {
            double sum = 0.0;
            for (WeatherApiModels.HourPoint h : goodDaylightRun) sum += h.windKph;
            avgGoodWind = sum / goodDaylightRun.size();
        }

        String risk = (d != null && d.diseaseRisk != null) ? d.diseaseRisk.toLowerCase(Locale.US).trim() : "";
        boolean highDisease = d != null && ("high".equals(risk) || "very_high".equals(risk) || d.smithPeriod > 0);
        boolean modDisease = d != null && ("medium".equals(risk) || "moderate".equals(risk));
        boolean hasFrost = d != null && (d.hardFrostHours > 0 || d.frostHours > 0);
        boolean hasHeatStress = d != null && (d.heatStressHours > 0 || (heatThresholdC > 0 && d.maxTempC >= heatThresholdC));
        boolean heavyRain = d != null && d.rainMm >= 12.0;
        boolean moderateRain = d != null && d.rainMm >= 2.5 && d.rainMm < 12.0;
        boolean dryDeficit = d != null && d.waterBalanceMm <= -2.5;

        // ── Nighttime Intelligence (19:00 - 05:59 on Today): Overnight protection & next-morning schedule ──
        if (isNightNow) {
            WeatherApiModels.ForecastDay planDay = (currentHourOfDay >= 19 && nextDay != null) ? nextDay : forecastDay;
            WeatherApiModels.DaySummary planSummary = planDay != null ? planDay.day : d;
            String morningPrefix = (currentHourOfDay >= 19 && nextDay != null) ? "Tomorrow" : "At dawn";

            List<WeatherApiModels.HourPoint> morningDaylight = new ArrayList<>();
            if (planDay != null && planDay.hour != null) {
                for (WeatherApiModels.HourPoint h : planDay.hour) {
                    if (isDaylightHour(extractHourOfDay(h.time))) morningDaylight.add(h);
                }
            }
            List<WeatherApiModels.HourPoint> nextGoodRun = findFirstContiguousRun(morningDaylight, "good");
            String nextWaterWin = findBestWateringWindow(morningDaylight, planSummary);
            String nextFertWin = findBestFertilizerWindow(morningDaylight, planSummary, heatThresholdC);
            String nextDryWin = findBestDryFieldworkWindow(morningDaylight);

            if (hasFrost || (planSummary != null && (planSummary.frostHours > 0 || planSummary.hardFrostHours > 0))) {
                double lowTemp = planSummary != null ? planSummary.minTempC : (d != null ? d.minTempC : 0.0);
                String headline = "Overnight frost risk for " + crop;
                String detail = String.format(
                        Locale.US,
                        "Drops near %.0f°C before dawn — cover tender growth; hold watering & fertilizer until thaw",
                        lowTemp
                );
                String secondary = formatNextMorningSchedule(morningPrefix, nextWaterWin, nextFertWin, nextDryWin, nextGoodRun, planSummary, "frost");
                return new FieldAdvisory(headline, detail, "Frost alert", secondary, FieldAdvisory.TONE_ALERT);
            }

            if (highDisease || (d != null && d.leafWetHours >= 12.0)) {
                double wetHrs = d != null ? d.leafWetHours : 12.0;
                String headline = "Heavy overnight dew — scout " + crop + " at dawn";
                String detail = String.format(
                        Locale.US,
                        "%.0fh leaf wetness favors fungal risk — skip overhead watering and let leaves dry first",
                        wetHrs
                );
                String secondary = formatNextMorningSchedule(morningPrefix, nextWaterWin, nextFertWin, nextDryWin, nextGoodRun, planSummary, "disease");
                return new FieldAdvisory(headline, detail, "Disease watch", secondary, FieldAdvisory.TONE_CAUTION);
            }

            if (planSummary != null && planSummary.rainMm >= 10.0) {
                String headline = morningPrefix + " heavy rain — hold fertilizer";
                String detail = String.format(
                        Locale.US,
                        "%.1f mm rainfall ahead for %s — check drainage, skip watering & delay fertilizing to stop leaching",
                        planSummary.rainMm, crop
                );
                String secondary = String.format(Locale.US, "%s rain %.1f mm · Water %+.1f mm", morningPrefix, planSummary.rainMm, planSummary.waterBalanceMm);
                return new FieldAdvisory(headline, detail, "Rain ahead", secondary, FieldAdvisory.TONE_INFO);
            }

            if (planSummary != null && planSummary.waterBalanceMm <= -2.5) {
                String waterSlot = !nextWaterWin.isEmpty() ? nextWaterWin : "06:00 – 08:00";
                String headline = "Plan " + crop + " watering " + morningPrefix.toLowerCase(Locale.US) + " " + waterSlot;
                String detail = String.format(
                        Locale.US,
                        "Moisture deficit %.1f mm (ETc %.1f mm) — irrigate early before evaporation rises",
                        planSummary.waterBalanceMm, planSummary.etcMm
                );
                String secondary = formatNextMorningSchedule(morningPrefix, "", nextFertWin, nextDryWin, nextGoodRun, planSummary, "water");
                return new FieldAdvisory(headline, detail, "Water AM", secondary, FieldAdvisory.TONE_CAUTION);
            }

            if (!nextFertWin.isEmpty() && planSummary != null && planSummary.rainMm >= 1.5 && planSummary.rainMm < 9.0) {
                String headline = morningPrefix + " fertilize " + crop + ": " + nextFertWin;
                String detail = String.format(
                        Locale.US,
                        "Apply before %.1f mm light rain so nutrients move cleanly into roots without washout",
                        planSummary.rainMm
                );
                String secondary = formatNextMorningSchedule(morningPrefix, nextWaterWin, "", nextDryWin, nextGoodRun, planSummary, "fert");
                return new FieldAdvisory(headline, detail, "Fertilize AM", secondary, FieldAdvisory.TONE_GOOD);
            }

            if (!nextGoodRun.isEmpty()) {
                String start = extractShortTime(nextGoodRun.get(0).time);
                String end = formatEndHour(nextGoodRun.get(nextGoodRun.size() - 1).time);
                String headline = "Calm night — prime " + crop + " window " + morningPrefix.toLowerCase(Locale.US);
                String detail = String.format(
                        Locale.US,
                        "Hold night work; daylight window %s – %s suits fertilizing, watering, or spraying",
                        start, end
                );
                String secondary = formatNextMorningSchedule(morningPrefix, nextWaterWin, nextFertWin, nextDryWin, nextGoodRun, planSummary, "spray");
                return new FieldAdvisory(headline, detail, "Plan ahead", secondary, FieldAdvisory.TONE_GOOD);
            }

            String headline = "Overnight rest — hold " + crop + " fieldwork";
            String detail = planSummary != null
                    ? String.format(Locale.US, "Avoid night spraying/watering; %s %.0f°–%.0f°C with %.1f GDD growth", morningPrefix.toLowerCase(Locale.US), planSummary.minTempC, planSummary.maxTempC, planSummary.gdd)
                    : "Avoid night application due to dew and inversion drift; resume after sunrise";
            String secondary = formatNextMorningSchedule(morningPrefix, nextWaterWin, nextFertWin, nextDryWin, nextGoodRun, planSummary, "night");
            return new FieldAdvisory(headline, detail, "Overnight", secondary, FieldAdvisory.TONE_INFO);
        }

        // ── Daytime & Future-Day Multi-Domain Priority Intelligence ───────────────────────────

        // 1. Frost / Hard Frost protection
        if (hasFrost) {
            double totalFrost = d.frostHours + d.hardFrostHours;
            String headline = "Frost protection needed for " + crop;
            String detail = String.format(
                    Locale.US,
                    "%.0fh frost exposure (low %.0f°C) — shield tender shoots; delay fertilizer & irrigation until midday warmth",
                    totalFrost, d.minTempC
            );
            String secondary = buildMultiActionNote(d, "", "", dryWorkWindow, daylightWindowSummary, "frost");
            return new FieldAdvisory(headline, detail, "Frost risk", secondary, FieldAdvisory.TONE_ALERT);
        }

        // 2. Active blight / high fungal disease pressure
        if (highDisease) {
            String headline = d.smithPeriod > 0
                    ? "Active blight window on " + crop
                    : "High disease pressure on " + crop;
            String detail;
            if (!goodDaylightRun.isEmpty()) {
                String start = extractShortTime(goodDaylightRun.get(0).time);
                String end = formatEndHour(goodDaylightRun.get(goodDaylightRun.size() - 1).time);
                detail = String.format(
                        Locale.US,
                        "%.0fh wet canopy — scout leaves, use drip/base watering only; treatment window %s – %s",
                        d.leafWetHours, start, end
                );
            } else {
                detail = String.format(
                        Locale.US,
                        "%.0fh wet canopy — inspect lower leaves; avoid overhead watering & heavy nitrogen",
                        d.leafWetHours
                );
            }
            String secondary = buildMultiActionNote(d, "", "", dryWorkWindow, daylightWindowSummary, "disease");
            return new FieldAdvisory(headline, detail, "Disease alert", secondary, FieldAdvisory.TONE_ALERT);
        }

        // 3. Heavy rainfall / washout & soil compaction risk
        if (heavyRain) {
            String headline = "Heavy rain — hold " + crop + " fertilizer & watering";
            String detail = String.format(
                    Locale.US,
                    "%.1f mm rainfall expected — clear field drainage and postpone fertilizing to prevent nutrient leaching",
                    d.rainMm
            );
            String secondary = buildMultiActionNote(d, "", "", dryWorkWindow, "", "rain");
            return new FieldAdvisory(headline, detail, "Wet field", secondary, FieldAdvisory.TONE_INFO);
        }

        // 4. Heat stress & transpiration management
        if (hasHeatStress) {
            String waterSlot = !waterWindow.isEmpty() ? waterWindow : "06:00 – 08:00";
            String headline = String.format(Locale.US, "Heat watch (%s %.0f°C) · Water %s", crop, d.maxTempC, waterSlot);
            String detail = String.format(
                    Locale.US,
                    "High crop water demand (ETc %.1f mm) — irrigate early/late & avoid midday fertilizer or sprays to prevent scorch",
                    d.etcMm
            );
            String secondary = buildMultiActionNote(d, "", fertWindow, dryWorkWindow, daylightWindowSummary, "heat");
            return new FieldAdvisory(headline, detail, "Heat stress", secondary, FieldAdvisory.TONE_CAUTION);
        }

        // 5. Significant soil moisture deficit -> Concrete Irrigation Timing
        if (dryDeficit) {
            String waterSlot = !waterWindow.isEmpty() ? waterWindow : "06:00 – 08:00";
            String headline = String.format(Locale.US, "Irrigate %s %s · %.1f mm deficit", crop, waterSlot, d.waterBalanceMm);
            String detail = String.format(
                    Locale.US,
                    "Water use (ETc %.1f mm) exceeds rain (%.1f mm) — water during cool hours, then side-dress fertilizer on moist soil",
                    d.etcMm, d.rainMm
            );
            String secondary = buildMultiActionNote(d, "", fertWindow, dryWorkWindow, daylightWindowSummary, "water");
            return new FieldAdvisory(headline, detail, "Irrigate", secondary, FieldAdvisory.TONE_CAUTION);
        }

        // 6. Gold-standard Fertilizer Window before gentle soaking rain (1.5 - 8.9 mm)
        if (lightRainAfterDryMorning && !fertWindow.isEmpty()) {
            String headline = "Best time to fertilize " + crop + ": " + fertWindow;
            String detail = String.format(
                    Locale.US,
                    "Apply granular fertilizer before %.1f mm light rain arrives to carry nutrients into roots; skip watering",
                    d.rainMm
            );
            String secondary = buildMultiActionNote(d, "", "", dryWorkWindow, daylightWindowSummary, "fert");
            return new FieldAdvisory(headline, detail, "Fertilize", secondary, FieldAdvisory.TONE_GOOD);
        }

        // 7. Moderate rain supporting moisture -> Skip irrigation & focus on root-zone nutrition / drainage
        if (moderateRain) {
            String headline = "Rainfall replenishing " + crop + " moisture";
            String detail = String.format(
                    Locale.US,
                    "%.1f mm rain reduces watering need — hold foliar sprays until canopy dries; avoid working muddy soil",
                    d.rainMm
            );
            String secondary = buildMultiActionNote(d, "", fertWindow, dryWorkWindow, daylightWindowSummary, "rain");
            return new FieldAdvisory(headline, detail, "Rain boost", secondary, FieldAdvisory.TONE_INFO);
        }

        // 8. Prime daylight multi-purpose operational window (fertilizing, watering, planting, scouting, spraying)
        if (!goodDaylightRun.isEmpty()) {
            String start = extractShortTime(goodDaylightRun.get(0).time);
            String end = formatEndHour(goodDaylightRun.get(goodDaylightRun.size() - 1).time);
            int startHr = extractHourOfDay(goodDaylightRun.get(0).time);
            boolean rightNow = isToday && currentHourOfDay >= DAYLIGHT_START_HOUR && startHr == currentHourOfDay;
            String headline = rightNow
                    ? "Prime " + crop + " window now until " + end
                    : "Prime " + crop + " fieldwork: " + start + " – " + end;
            String detail = String.format(
                    Locale.US,
                    "Calm wind (%.0f km/h) & safe ΔT — ideal for fertilizing, transplanting, scouting, or foliar spraying",
                    avgGoodWind
            );
            String secondary = buildMultiActionNote(d, waterWindow, fertWindow, dryWorkWindow, "", "spray");
            return new FieldAdvisory(headline, detail, "Optimal", secondary, FieldAdvisory.TONE_GOOD);
        }

        // 9. Breezy / gusty dry day -> Great for weeding, soil prep, harvesting, and base irrigation
        String dominantPoorReason = findDominantReason(daylightScope);
        if (peakDaylightWind >= 20.0 || peakDaylightGust >= 28.0 || "wind".equals(dominantPoorReason)) {
            String headline = "Breezy — ideal for weeding, harvest & soil prep";
            String detail = String.format(
                    Locale.US,
                    "Gusts near %.0f km/h make spraying & broadcast fertilizing uneven; stick to base watering & dry %s tasks",
                    Math.max(peakDaylightWind, peakDaylightGust), crop
            );
            String secondary = buildMultiActionNote(d, waterWindow, "", dryWorkWindow, "", "wind");
            return new FieldAdvisory(headline, detail, "Dry tasks", secondary, FieldAdvisory.TONE_CAUTION);
        }

        // 10. Moderate disease pressure on a calm day
        if (modDisease) {
            String headline = "Scout " + crop + " canopy & water at soil base";
            String detail = String.format(
                    Locale.US,
                    "Moderate disease risk (%.0fh wet leaf) — avoid overhead watering and check lower leaves once dry",
                    d.leafWetHours
            );
            String secondary = buildMultiActionNote(d, waterWindow, fertWindow, dryWorkWindow, daylightWindowSummary, "disease");
            return new FieldAdvisory(headline, detail, "Scout today", secondary, FieldAdvisory.TONE_CAUTION);
        }

        // 11. Steady balanced growth day with concrete fertilizing / watering / weeding guidance
        if (d != null) {
            String headline = !fertWindow.isEmpty()
                    ? "Fertilize & tend " + crop + ": " + fertWindow
                    : (d.gdd >= 8.0 ? "Strong growth day for " + crop : "Balanced fieldwork day for " + crop);
            String detail = String.format(
                    Locale.US,
                    "%.1f GDD growth (%.0f°–%.0f°C) — good conditions for side-dressing, weeding, pruning, or planting",
                    d.gdd, d.minTempC, d.maxTempC
            );
            String secondary = buildMultiActionNote(d, waterWindow, "", dryWorkWindow, daylightWindowSummary, "fert");
            return new FieldAdvisory(headline, detail, "Favorable", secondary, FieldAdvisory.TONE_GOOD);
        }

        return new FieldAdvisory(
                "Balanced conditions for " + crop,
                "Good window for routine watering, weeding, and crop care",
                "Favorable",
                daylightWindowSummary,
                FieldAdvisory.TONE_GOOD
        );
    }

    /**
     * Finds the best low-evaporation daylight window for watering/irrigation (early morning 06:00-09:00
     * preferred, or late afternoon 16:00-18:59 if morning has passed), skipping rainy hours.
     */
    @NonNull
    private static String findBestWateringWindow(
            @NonNull List<WeatherApiModels.HourPoint> daylightHours,
            @Nullable WeatherApiModels.DaySummary d
    ) {
        if (d != null && d.rainMm >= 6.0) return "";
        if (daylightHours.isEmpty()) return "";

        // Prefer early morning (06:00 - 09:00) dry hours for lowest evaporation & fungal dry-off
        List<WeatherApiModels.HourPoint> morning = new ArrayList<>();
        List<WeatherApiModels.HourPoint> lateAfternoon = new ArrayList<>();
        for (WeatherApiModels.HourPoint h : daylightHours) {
            if (h.precipMm >= 0.8) continue;
            int hr = extractHourOfDay(h.time);
            if (hr >= 6 && hr <= 8) {
                morning.add(h);
            } else if (hr >= 16 && hr <= 18) {
                lateAfternoon.add(h);
            }
        }
        List<WeatherApiModels.HourPoint> chosen = !morning.isEmpty() ? morning : lateAfternoon;
        if (chosen.isEmpty()) return "";
        int endIdx = Math.min(chosen.size() - 1, 2); // concise 1-3h window
        return extractShortTime(chosen.get(0).time) + " – " + formatEndHour(chosen.get(endIdx).time);
    }

    /**
     * Finds the optimal daylight window for granular/side-dress fertilizer application:
     * calm wind (<=18 km/h), mild temp (below volatilization/scorch zone), and no heavy rain leaching.
     */
    @NonNull
    private static String findBestFertilizerWindow(
            @NonNull List<WeatherApiModels.HourPoint> daylightHours,
            @Nullable WeatherApiModels.DaySummary d,
            double heatThresholdC
    ) {
        if (d != null && d.rainMm >= 10.0) return "";
        if (daylightHours.isEmpty()) return "";

        double maxSafeTemp = heatThresholdC > 0 ? (heatThresholdC - 2.5) : 30.0;
        List<WeatherApiModels.HourPoint> run = new ArrayList<>();
        for (WeatherApiModels.HourPoint h : daylightHours) {
            int hr = extractHourOfDay(h.time);
            boolean goodTiming = (hr >= 6 && hr <= 11) || (hr >= 15 && hr <= 18);
            boolean calmDryMild = h.precipMm < 0.8 && h.windKph <= 18.0 && h.gustKph <= 26.0 && h.tempC <= maxSafeTemp;
            if (goodTiming && calmDryMild) {
                run.add(h);
                if (run.size() >= 3) break;
            } else if (!run.isEmpty()) {
                break;
            }
        }
        if (run.isEmpty()) return "";
        return extractShortTime(run.get(0).time) + " – " + formatEndHour(run.get(run.size() - 1).time);
    }

    /**
     * Finds the best dry daylight stretch for weeding, harvesting, pruning, or soil preparation.
     */
    @NonNull
    private static String findBestDryFieldworkWindow(@NonNull List<WeatherApiModels.HourPoint> daylightHours) {
        if (daylightHours.isEmpty()) return "";
        List<WeatherApiModels.HourPoint> best = new ArrayList<>();
        List<WeatherApiModels.HourPoint> curr = new ArrayList<>();
        for (WeatherApiModels.HourPoint h : daylightHours) {
            int hr = extractHourOfDay(h.time);
            if (hr >= 8 && hr <= 17 && h.precipMm < 0.1 && h.leafWet == 0) {
                curr.add(h);
                if (curr.size() > best.size()) {
                    best = new ArrayList<>(curr);
                }
            } else {
                curr.clear();
            }
        }
        if (best.size() < 2) return "";
        int endIdx = Math.min(best.size() - 1, 4);
        return extractShortTime(best.get(0).time) + " – " + formatEndHour(best.get(endIdx).time);
    }

    /**
     * Returns true when morning hours are dry and calm followed by gentle soaking rain (1.5 - 8.9 mm)
     * later in the day — ideal timing for granular fertilizer incorporation without leaching.
     */
    private static boolean hasLightRainAfterDryMorning(
            @NonNull List<WeatherApiModels.HourPoint> daylightHours,
            @Nullable WeatherApiModels.DaySummary d
    ) {
        if (d == null || d.rainMm < 1.5 || d.rainMm >= 9.0) return false;
        boolean dryMorning = false;
        boolean laterRain = false;
        for (WeatherApiModels.HourPoint h : daylightHours) {
            int hr = extractHourOfDay(h.time);
            if (hr >= 6 && hr <= 10 && h.precipMm < 0.2) {
                dryMorning = true;
            } else if (hr >= 11 && h.precipMm >= 0.3) {
                laterRain = true;
            }
        }
        return dryMorning && laterRain;
    }

    @NonNull
    private static String formatDaylightWindowNote(
            @NonNull List<WeatherApiModels.HourPoint> goodRun,
            @NonNull List<WeatherApiModels.HourPoint> marginalRun
    ) {
        if (!goodRun.isEmpty()) {
            String start = extractShortTime(goodRun.get(0).time);
            String end = formatEndHour(goodRun.get(goodRun.size() - 1).time);
            return "Spray " + start + " – " + end;
        }
        if (!marginalRun.isEmpty()) {
            String start = extractShortTime(marginalRun.get(0).time);
            String end = formatEndHour(marginalRun.get(marginalRun.size() - 1).time);
            return "Marginal spray " + start + " – " + end;
        }
        return "";
    }

    @NonNull
    private static String formatNextMorningSchedule(
            @NonNull String prefix,
            @NonNull String waterWin,
            @NonNull String fertWin,
            @NonNull String dryWin,
            @NonNull List<WeatherApiModels.HourPoint> nextGoodRun,
            @Nullable WeatherApiModels.DaySummary planSummary,
            @NonNull String primaryTopic
    ) {
        List<String> actions = new ArrayList<>();
        if (!"water".equals(primaryTopic) && !"frost".equals(primaryTopic) && !"disease".equals(primaryTopic)
                && !waterWin.isEmpty() && planSummary != null && planSummary.waterBalanceMm < -0.5) {
            actions.add("Water " + waterWin);
        }
        if (!"fert".equals(primaryTopic) && !"frost".equals(primaryTopic) && !"disease".equals(primaryTopic)
                && !fertWin.isEmpty()) {
            actions.add("Fertilize " + fertWin);
        }
        if (actions.size() < 2 && !"spray".equals(primaryTopic) && !nextGoodRun.isEmpty()) {
            String start = extractShortTime(nextGoodRun.get(0).time);
            String end = formatEndHour(nextGoodRun.get(nextGoodRun.size() - 1).time);
            actions.add("Spray " + start + " – " + end);
        }
        if (actions.isEmpty() && !dryWin.isEmpty()) {
            actions.add("Fieldwork " + dryWin);
        }
        if (!actions.isEmpty()) {
            String joined = actions.size() >= 2 ? actions.get(0) + " · " + actions.get(1) : actions.get(0);
            return prefix + ": " + joined;
        }
        if (planSummary != null) {
            return String.format(Locale.US, "%s %.0f°–%.0f° · %.1f GDD", prefix, planSummary.minTempC, planSummary.maxTempC, planSummary.gdd);
        }
        return "Resume field operations after 06:00";
    }

    /**
     * Composes a concise secondary action line highlighting complementary timed farm operations
     * (water, fertilizer, weeding/harvest, spray, or watchouts) without repeating the primary headline.
     */
    @NonNull
    private static String buildMultiActionNote(
            @Nullable WeatherApiModels.DaySummary d,
            @NonNull String waterWindow,
            @NonNull String fertWindow,
            @NonNull String dryWorkWindow,
            @NonNull String daylightSprayNote,
            @NonNull String primaryTopic
    ) {
        List<String> parts = new ArrayList<>();

        if (!"water".equals(primaryTopic) && !waterWindow.isEmpty() && d != null && d.waterBalanceMm <= -1.0) {
            parts.add("Water " + waterWindow);
        }
        if (!"fert".equals(primaryTopic) && !"rain".equals(primaryTopic) && !"frost".equals(primaryTopic)
                && !"disease".equals(primaryTopic) && !fertWindow.isEmpty()) {
            parts.add("Fertilize " + fertWindow);
        }
        if (parts.size() < 2 && !"spray".equals(primaryTopic) && !daylightSprayNote.isEmpty()) {
            parts.add(daylightSprayNote);
        }
        if (parts.size() < 2 && !dryWorkWindow.isEmpty()) {
            parts.add("Weed/harvest " + dryWorkWindow);
        }

        if (!parts.isEmpty()) {
            return parts.size() >= 2 ? parts.get(0) + " · " + parts.get(1) : parts.get(0);
        }

        if (d != null) {
            String risk = d.diseaseRisk != null ? d.diseaseRisk.toLowerCase(Locale.US).trim() : "";
            if (!"disease".equals(primaryTopic) && ("high".equals(risk) || "very_high".equals(risk) || d.smithPeriod > 0)) {
                return String.format(Locale.US, "High disease risk · %.0fh wet leaf", d.leafWetHours);
            }
            if ("rain".equals(primaryTopic)) {
                return String.format(Locale.US, "Skip watering · Water %+.1f mm", d.waterBalanceMm);
            }
            if (d.gdd > 0.1) {
                return String.format(Locale.US, "Growth +%.1f GDD · Water %+.1f mm", d.gdd, d.waterBalanceMm);
            }
            return String.format(Locale.US, "Water balance %+.1f mm · ETc %.1f mm", d.waterBalanceMm, d.etcMm);
        }
        return daylightSprayNote;
    }

    /**
     * Computes a human-readable, actionable spray advisory from real hourly telemetry,
     * preferring daylight hours (06:00-18:59) so spraying is never advised at night.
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
        for (WeatherApiModels.HourPoint h : allHours) {
            int hr = extractHourOfDay(h.time);
            if (!isDaylightHour(hr)) continue;
            if (isToday && currentHourOfDay >= 0 && hr < currentHourOfDay) continue;
            scope.add(h);
        }
        if (scope.isEmpty()) {
            return new SprayAdvisory(
                    isToday ? "Hold spraying until sunrise" : "No safe daylight spray window",
                    "Avoid night spraying due to dew and inversion drift",
                    SprayAdvisory.TONE_POOR
            );
        }

        // Look for earliest contiguous daylight "good" window in scope
        List<WeatherApiModels.HourPoint> goodRun = findFirstContiguousRun(scope, "good");
        if (!goodRun.isEmpty()) {
            String start = extractShortTime(goodRun.get(0).time);
            String end = formatEndHour(goodRun.get(goodRun.size() - 1).time);
            int startHr = extractHourOfDay(goodRun.get(0).time);
            boolean rightNow = isToday && currentHourOfDay >= DAYLIGHT_START_HOUR && startHr == currentHourOfDay;
            String headline = rightNow
                    ? "Good to spray now until " + end
                    : "Best spray window: " + start + " – " + end;
            int totalGood = countByStatus(scope, "good");
            String detail = totalGood == 1
                    ? "1 good daylight hour with low drift and evaporation risk"
                    : totalGood + " good daylight hours with steady wind and safe Delta-T";
            return new SprayAdvisory(headline, detail, SprayAdvisory.TONE_GOOD);
        }

        // Otherwise check for earliest contiguous daylight "marginal" window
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

        // No good or marginal daylight hours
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

    public static int resolveAdvisoryDotColor(int tone) {
        switch (tone) {
            case FieldAdvisory.TONE_GOOD:
                return Color.parseColor("#10B981");
            case FieldAdvisory.TONE_CAUTION:
                return Color.parseColor("#F59E0B");
            case FieldAdvisory.TONE_ALERT:
                return Color.parseColor("#E11D48");
            default:
                return Color.parseColor("#0284C7");
        }
    }

    public static int resolveAdvisoryBadgeBgColor(int tone) {
        switch (tone) {
            case FieldAdvisory.TONE_GOOD:
                return Color.parseColor("#ECFDF5");
            case FieldAdvisory.TONE_CAUTION:
                return Color.parseColor("#FFFBEB");
            case FieldAdvisory.TONE_ALERT:
                return Color.parseColor("#FFF1F2");
            default:
                return Color.parseColor("#F0F9FF");
        }
    }

    public static int resolveAdvisoryBadgeTextColor(int tone) {
        switch (tone) {
            case FieldAdvisory.TONE_GOOD:
                return Color.parseColor("#047857");
            case FieldAdvisory.TONE_CAUTION:
                return Color.parseColor("#B45309");
            case FieldAdvisory.TONE_ALERT:
                return Color.parseColor("#BE123C");
            default:
                return Color.parseColor("#0369A1");
        }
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
