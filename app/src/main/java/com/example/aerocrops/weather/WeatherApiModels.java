package com.example.aerocrops.weather;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * Gson models matching WeatherAPI's /v1/agriculture.json response payload.
 */
public final class WeatherApiModels {

    private WeatherApiModels() {}

    public static final class AgricultureResponse {
        @SerializedName("location")
        public Location location;

        @SerializedName("crop")
        public CropParams crop;

        @SerializedName("forecast")
        public Forecast forecast;
    }

    public static final class Location {
        @SerializedName("name")
        public String name;

        @SerializedName("region")
        public String region;

        @SerializedName("country")
        public String country;

        @SerializedName("lat")
        public double lat;

        @SerializedName("lon")
        public double lon;

        @SerializedName("tz_id")
        public String tzId;

        @SerializedName("localtime_epoch")
        public long localtimeEpoch;

        @SerializedName("localtime")
        public String localtime;
    }

    public static final class CropParams {
        @SerializedName("name")
        public String name;

        @SerializedName("gdd_base")
        public double gddBase;

        @SerializedName("gdd_upper")
        public double gddUpper;

        @SerializedName("kc")
        public double kc;

        @SerializedName("heat_threshold")
        public double heatThreshold;
    }

    public static final class Forecast {
        @SerializedName("forecastday")
        public List<ForecastDay> forecastday;
    }

    public static final class ForecastDay {
        @SerializedName("date")
        public String date;

        @SerializedName("date_epoch")
        public long dateEpoch;

        @SerializedName("day")
        public DaySummary day;

        @SerializedName("hour")
        public List<HourPoint> hour;
    }

    public static final class DaySummary {
        @SerializedName("maxtemp_c")
        public double maxTempC;

        @SerializedName("mintemp_c")
        public double minTempC;

        @SerializedName("gdd")
        public double gdd;

        @SerializedName("gdd_cumulative")
        public double gddCumulative;

        @SerializedName("rain_mm")
        public double rainMm;

        @SerializedName("et0_mm")
        public double et0Mm;

        @SerializedName("etc_mm")
        public double etcMm;

        @SerializedName("water_balance_mm")
        public double waterBalanceMm;

        @SerializedName("chill_hours")
        public double chillHours;

        @SerializedName("frost_hours")
        public double frostHours;

        @SerializedName("hard_frost_hours")
        public double hardFrostHours;

        @SerializedName("heat_stress_hours")
        public double heatStressHours;

        @SerializedName("leaf_wet_hours")
        public double leafWetHours;

        @SerializedName("disease_risk")
        public String diseaseRisk;

        @SerializedName("smith_period")
        public int smithPeriod;

        @SerializedName("spray_good_hours")
        public double sprayGoodHours;

        @SerializedName("spray_marginal_hours")
        public double sprayMarginalHours;
    }

    public static final class HourPoint {
        @SerializedName("time_epoch")
        public long timeEpoch;

        @SerializedName("time")
        public String time;

        @SerializedName("period_hours")
        public double periodHours;

        @SerializedName("temp_c")
        public double tempC;

        @SerializedName("humidity")
        public double humidity;

        @SerializedName("dewpoint_c")
        public double dewpointC;

        @SerializedName("wind_kph")
        public double windKph;

        @SerializedName("gust_kph")
        public double gustKph;

        @SerializedName("precip_mm")
        public double precipMm;

        @SerializedName("et0_mm")
        public double et0Mm;

        @SerializedName("etc_mm")
        public double etcMm;

        @SerializedName("delta_t")
        public double deltaT;

        @SerializedName("leaf_wet")
        public int leafWet;

        @SerializedName("spray")
        public String spray;

        @SerializedName("spray_reason")
        public String sprayReason;
    }

    public static final class LocationSearchResult {
        @SerializedName("id")
        public long id;

        @SerializedName("name")
        public String name;

        @SerializedName("region")
        public String region;

        @SerializedName("country")
        public String country;

        @SerializedName("lat")
        public double lat;

        @SerializedName("lon")
        public double lon;

        @SerializedName("url")
        public String url;
    }
}
