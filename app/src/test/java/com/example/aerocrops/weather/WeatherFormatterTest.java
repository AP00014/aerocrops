package com.example.aerocrops.weather;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class WeatherFormatterTest {

    private static final String SAMPLE_JSON = "{"
            + "\"location\":{\"name\":\"Newnham\",\"region\":\"Cambridgeshire\",\"country\":\"United Kingdom\","
            + "\"lat\":52.197,\"lon\":0.113,\"tz_id\":\"Europe/London\",\"localtime_epoch\":1797606000,\"localtime\":\"2026-12-18 15:18\"},"
            + "\"crop\":{\"name\":\"wheat\",\"gdd_base\":0.0,\"gdd_upper\":30.0,\"kc\":1.15,\"heat_threshold\":30.0},"
            + "\"forecast\":{\"forecastday\":[{"
            + "\"date\":\"2026-12-18\",\"date_epoch\":1797552000,"
            + "\"day\":{\"maxtemp_c\":9.8,\"mintemp_c\":6.9,\"gdd\":8.3,\"gdd_cumulative\":8.3,\"rain_mm\":1.07,"
            + "\"et0_mm\":0.67,\"etc_mm\":0.77,\"water_balance_mm\":0.29,\"chill_hours\":5.0,\"frost_hours\":0.0,"
            + "\"hard_frost_hours\":0.0,\"heat_stress_hours\":0.0,\"leaf_wet_hours\":9.0,\"disease_risk\":\"low\","
            + "\"smith_period\":0,\"spray_good_hours\":0.0,\"spray_marginal_hours\":2.0},"
            + "\"hour\":["
            + "{\"time_epoch\":1797552000,\"time\":\"2026-12-18 00:00\",\"temp_c\":7.7,\"humidity\":88.0,\"dewpoint_c\":5.8,\"wind_kph\":26.6,\"gust_kph\":49.5,\"precip_mm\":0.0,\"delta_t\":1.3,\"leaf_wet\":0,\"spray\":\"poor\",\"spray_reason\":\"wind\"},"
            + "{\"time_epoch\":1797606000,\"time\":\"2026-12-18 15:00\",\"temp_c\":8.9,\"humidity\":86.0,\"dewpoint_c\":6.6,\"wind_kph\":15.8,\"gust_kph\":29.4,\"precip_mm\":0.0,\"delta_t\":1.5,\"leaf_wet\":0,\"spray\":\"marginal\",\"spray_reason\":\"wind\"}"
            + "]}]"
            + "}}";

    @Test
    public void deserializesAgricultureResponseAndFindsCurrentHour() {
        WeatherApiModels.AgricultureResponse resp =
                new Gson().fromJson(SAMPLE_JSON, WeatherApiModels.AgricultureResponse.class);

        assertNotNull(resp);
        assertNotNull(resp.location);
        assertEquals("Newnham", resp.location.name);
        assertEquals("wheat", resp.crop.name);
        assertEquals(1.15, resp.crop.kc, 0.001);

        WeatherApiModels.HourPoint current = WeatherFormatter.findCurrentHour(resp);
        assertNotNull(current);
        assertEquals("2026-12-18 15:00", current.time);
        assertEquals(8.9, current.tempC, 0.001);
        assertEquals("marginal", current.spray);

        String pill = WeatherFormatter.formatHomePillText(resp);
        assertTrue(pill.contains("9°C"));
        assertTrue(pill.contains("Partly Cloudy"));
    }

    @Test
    public void formatsDayLabelsAndSprayReasons() {
        assertEquals("Today", WeatherFormatter.formatDayLabel("2026-12-18", 0));
        assertEquals("Tomorrow", WeatherFormatter.formatDayLabel("2026-12-19", 1));
        assertEquals("Dec 18", WeatherFormatter.formatShortDate("2026-12-18"));
        assertEquals("High Humidity", WeatherFormatter.formatSprayReason("high_humidity"));
        assertEquals("Marginal", WeatherFormatter.formatSprayStatus("marginal"));
    }

    @Test
    public void avoidsDuplicateLocationSubtitles() {
        WeatherApiModels.Location sameRegionCountry = new WeatherApiModels.Location();
        sameRegionCountry.region = "Singapore";
        sameRegionCountry.country = "Singapore";
        assertEquals("Singapore", WeatherFormatter.formatLocationSubtitle(sameRegionCountry));

        WeatherApiModels.Location normal = new WeatherApiModels.Location();
        normal.region = "Nairobi Area";
        normal.country = "Kenya";
        assertEquals("Nairobi Area, Kenya", WeatherFormatter.formatLocationSubtitle(normal));

        WeatherApiModels.Location noRegion = new WeatherApiModels.Location();
        noRegion.region = "";
        noRegion.country = "Kenya";
        assertEquals("Kenya", WeatherFormatter.formatLocationSubtitle(noRegion));
    }

    @Test
    public void buildsActionableSprayAdvisoryAndWatchouts() {
        WeatherApiModels.ForecastDay day = new WeatherApiModels.ForecastDay();
        WeatherApiModels.HourPoint h1 = new WeatherApiModels.HourPoint();
        h1.time = "2026-12-18 07:00";
        h1.spray = "good";
        WeatherApiModels.HourPoint h2 = new WeatherApiModels.HourPoint();
        h2.time = "2026-12-18 08:00";
        h2.spray = "good";
        WeatherApiModels.HourPoint h3 = new WeatherApiModels.HourPoint();
        h3.time = "2026-12-18 09:00";
        h3.spray = "poor";
        h3.sprayReason = "wind";
        day.hour = Arrays.asList(h1, h2, h3);

        WeatherFormatter.SprayAdvisory future = WeatherFormatter.buildSprayAdvisory(day, false, -1);
        assertEquals(WeatherFormatter.SprayAdvisory.TONE_GOOD, future.tone);
        assertEquals("Best spray window: 07:00 – 09:00", future.headline);

        WeatherFormatter.SprayAdvisory nowGood = WeatherFormatter.buildSprayAdvisory(day, true, 7);
        assertEquals(WeatherFormatter.SprayAdvisory.TONE_GOOD, nowGood.tone);
        assertEquals("Good to spray now until 09:00", nowGood.headline);

        WeatherApiModels.DaySummary summary = new WeatherApiModels.DaySummary();
        summary.diseaseRisk = "high";
        summary.leafWetHours = 19.0;
        assertEquals("High disease pressure · 19h leaf wetness", WeatherFormatter.buildFieldWatchout(summary));

        assertEquals("None", WeatherFormatter.formatTemperatureStressHeadline(summary));
        assertEquals("No frost or heat stress", WeatherFormatter.formatTemperatureStressDetail(summary));
        assertEquals("Ideal", WeatherFormatter.formatDeltaTStatus(4.2));
        assertEquals("Humid", WeatherFormatter.formatDeltaTStatus(1.1));
    }

    @Test
    public void neverSuggestsSprayingAtNightAndPlansNextMorning() {
        WeatherApiModels.ForecastDay tonight = new WeatherApiModels.ForecastDay();
        tonight.day = new WeatherApiModels.DaySummary();
        tonight.day.maxTempC = 24.0;
        tonight.day.minTempC = 14.0;
        tonight.day.gdd = 9.0;
        WeatherApiModels.HourPoint lateNight = new WeatherApiModels.HourPoint();
        lateNight.time = "2026-12-18 22:00";
        lateNight.spray = "good";
        WeatherApiModels.HourPoint midnight = new WeatherApiModels.HourPoint();
        midnight.time = "2026-12-18 23:00";
        midnight.spray = "good";
        tonight.hour = Arrays.asList(lateNight, midnight);

        WeatherApiModels.ForecastDay tomorrow = new WeatherApiModels.ForecastDay();
        tomorrow.day = new WeatherApiModels.DaySummary();
        tomorrow.day.maxTempC = 25.0;
        tomorrow.day.minTempC = 15.0;
        tomorrow.day.gdd = 10.5;
        WeatherApiModels.HourPoint dawnGood = new WeatherApiModels.HourPoint();
        dawnGood.time = "2026-12-19 07:00";
        dawnGood.spray = "good";
        tomorrow.hour = Arrays.asList(dawnGood);

        WeatherFormatter.FieldAdvisory nightAdvice = WeatherFormatter.buildFieldIntelligence(
                tonight, tomorrow, "Wheat", 30.0, true, 22
        );
        assertEquals("Plan ahead", nightAdvice.badgeLabel);
        assertTrue(nightAdvice.detail.contains("07:00"));
        assertTrue(!nightAdvice.headline.toLowerCase().contains("spray now"));
        assertEquals(0, WeatherFormatter.countDaylightSprayHours(tonight, "good"));
    }

    @Test
    public void prioritizesMultiDomainAgronomyOverSingleTrackSpray() {
        // Irrigation priority when crop has water deficit
        WeatherApiModels.ForecastDay dryDay = new WeatherApiModels.ForecastDay();
        dryDay.day = new WeatherApiModels.DaySummary();
        dryDay.day.maxTempC = 27.0;
        dryDay.day.minTempC = 16.0;
        dryDay.day.etcMm = 5.2;
        dryDay.day.rainMm = 0.0;
        dryDay.day.waterBalanceMm = -5.2;
        dryDay.day.diseaseRisk = "low";
        dryDay.day.gdd = 11.5;

        WeatherFormatter.FieldAdvisory irrigate = WeatherFormatter.buildFieldIntelligence(
                dryDay, null, "Maize", 35.0, true, 10
        );
        assertEquals("Irrigate", irrigate.badgeLabel);
        assertTrue(irrigate.headline.contains("Maize"));

        // Heavy rain priority
        WeatherApiModels.ForecastDay stormDay = new WeatherApiModels.ForecastDay();
        stormDay.day = new WeatherApiModels.DaySummary();
        stormDay.day.rainMm = 18.4;
        stormDay.day.waterBalanceMm = 15.0;
        stormDay.day.diseaseRisk = "low";

        WeatherFormatter.FieldAdvisory rainAdvice = WeatherFormatter.buildFieldIntelligence(
                stormDay, null, "Tomato", 32.0, true, 9
        );
        assertEquals("Wet field", rainAdvice.badgeLabel);
        assertTrue(rainAdvice.detail.contains("drainage"));

        // Heat stress priority
        WeatherApiModels.ForecastDay hotDay = new WeatherApiModels.ForecastDay();
        hotDay.day = new WeatherApiModels.DaySummary();
        hotDay.day.maxTempC = 36.0;
        hotDay.day.heatStressHours = 4.0;
        hotDay.day.waterBalanceMm = -2.0;
        hotDay.day.etcMm = 4.8;
        hotDay.day.diseaseRisk = "low";

        WeatherFormatter.FieldAdvisory heatAdvice = WeatherFormatter.buildFieldIntelligence(
                hotDay, null, "Wheat", 30.0, true, 11
        );
        assertEquals("Heat stress", heatAdvice.badgeLabel);
        assertTrue(heatAdvice.headline.contains("Wheat"));
        assertTrue(heatAdvice.headline.contains("Water"));
    }

    @Test
    public void suggestsConcreteWaterAndFertilizerTimingWindows() {
        // Dry morning followed by light afternoon rain -> ideal pre-rain fertilizer window
        WeatherApiModels.ForecastDay fertDay = new WeatherApiModels.ForecastDay();
        fertDay.day = new WeatherApiModels.DaySummary();
        fertDay.day.maxTempC = 23.0;
        fertDay.day.minTempC = 14.0;
        fertDay.day.rainMm = 3.5;
        fertDay.day.waterBalanceMm = 0.5;
        fertDay.day.diseaseRisk = "low";
        fertDay.day.gdd = 9.0;

        WeatherApiModels.HourPoint h7 = new WeatherApiModels.HourPoint();
        h7.time = "2026-12-19 07:00";
        h7.tempC = 17.0;
        h7.windKph = 9.0;
        h7.gustKph = 13.0;
        h7.precipMm = 0.0;
        h7.spray = "marginal";

        WeatherApiModels.HourPoint h8 = new WeatherApiModels.HourPoint();
        h8.time = "2026-12-19 08:00";
        h8.tempC = 18.5;
        h8.windKph = 10.0;
        h8.gustKph = 14.0;
        h8.precipMm = 0.0;
        h8.spray = "marginal";

        WeatherApiModels.HourPoint h13 = new WeatherApiModels.HourPoint();
        h13.time = "2026-12-19 13:00";
        h13.tempC = 21.0;
        h13.windKph = 12.0;
        h13.precipMm = 2.0;
        h13.spray = "poor";

        fertDay.hour = Arrays.asList(h7, h8, h13);

        WeatherFormatter.FieldAdvisory fertAdvice = WeatherFormatter.buildFieldIntelligence(
                fertDay, null, "Wheat", 30.0, false, -1
        );
        assertEquals("Fertilize", fertAdvice.badgeLabel);
        assertTrue(fertAdvice.headline.contains("07:00 – 09:00"));
        assertTrue(fertAdvice.detail.toLowerCase().contains("fertilizer"));
    }
}
