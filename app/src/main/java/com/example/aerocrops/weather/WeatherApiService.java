package com.example.aerocrops.weather;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

/**
 * Retrofit interface for WeatherAPI's Agriculture Forecast and Location Search endpoints.
 */
public interface WeatherApiService {

    @GET("agriculture.json")
    Call<WeatherApiModels.AgricultureResponse> getAgricultureForecast(
            @Query("key") String apiKey,
            @Query("q") String query,
            @Query("days") int days,
            @Query("crop") String crop
    );

    @GET("search.json")
    Call<List<WeatherApiModels.LocationSearchResult>> searchLocations(
            @Query("key") String apiKey,
            @Query("q") String query
    );
}
