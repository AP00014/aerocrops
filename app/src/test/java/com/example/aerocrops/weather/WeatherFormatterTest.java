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
}
