package com.example.aerocrops.network;

import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.AuthModels;
import com.example.aerocrops.network.models.DashboardModels;

import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface AeroCropApiService {

    // --- Authentication & Profile ---
    @POST("auth/login")
    Call<ApiResponse<AuthModels.AuthData>> login(@Body AuthModels.LoginRequest body);

    @POST("auth/register")
    Call<ApiResponse<AuthModels.AuthData>> register(@Body AuthModels.RegisterRequest body);

    @POST("auth/refresh")
    Call<ApiResponse<AuthModels.AuthData>> refreshToken(@Body AuthModels.RefreshTokenRequest body);

    @POST("auth/forgot-password")
    Call<ApiResponse<Object>> forgotPassword(@Body AuthModels.ForgotPasswordRequest body);

    @GET("auth/me")
    Call<ApiResponse<AuthModels.UserProfile>> getProfile();

    @PATCH("auth/me")
    Call<ApiResponse<AuthModels.UserProfile>> updateProfile(@Body AuthModels.UpdateProfileRequest body);

    // --- Dashboard ---
    @GET("dashboard")
    Call<ApiResponse<DashboardModels.DashboardData>> getDashboard();

    // --- Farms & Sectors ---
    @GET("farms")
    Call<ApiResponse<List<DashboardModels.FarmRecord>>> listFarms();

    @GET("farms/overview")
    Call<ApiResponse<DashboardModels.FarmOverview>> getPrimaryFarmOverview();

    @GET("farms/{farmId}/sectors")
    Call<ApiResponse<List<DashboardModels.SectorRecord>>> listSectors(@Path("farmId") String farmId);

    @POST("farms/{farmId}/sectors")
    Call<ApiResponse<DashboardModels.SectorRecord>> createSector(
            @Path("farmId") String farmId,
            @Body DashboardModels.CreateSectorRequest body
    );

    @DELETE("farms/{farmId}/sectors/{sectorId}")
    Call<ApiResponse<Object>> deleteSector(
            @Path("farmId") String farmId,
            @Path("sectorId") String sectorId
    );

    // --- Drones (deferred in UI, kept for backend compatibility) ---
    @GET("drones/status")
    Call<ApiResponse<DashboardModels.DroneData>> getPrimaryDroneStatus();

    // --- Scans ---
    @Multipart
    @POST("scans")
    Call<ApiResponse<DashboardModels.ScanRecord>> uploadScan(
            @Part MultipartBody.Part image,
            @Part("type") RequestBody type,
            @Part("mode") RequestBody mode,
            @Part("farmId") RequestBody farmId,
            @Part("sectorId") RequestBody sectorId,
            @Part("sectorName") RequestBody sectorName,
            @Part("cropType") RequestBody cropType,
            @Part("strictTargetCrop") RequestBody strictTargetCrop,
            @Part("zoomLevel") RequestBody zoomLevel,
            @Part("notes") RequestBody notes,
            @Part("latitude") RequestBody latitude,
            @Part("longitude") RequestBody longitude
    );

    @GET("scans")
    Call<ApiResponse<List<DashboardModels.ScanRecord>>> listScans(
            @Query("type") String type,
            @Query("limit") Integer limit,
            @Query("cursor") String cursor
    );

    @DELETE("scans/{scanId}")
    Call<ApiResponse<Object>> deleteScan(@Path("scanId") String scanId);

    // --- AI Agronomist Chat & Neural Voice ---
    @POST("agronomist/chat")
    Call<ApiResponse<DashboardModels.AgronomistChatResponse>> chatWithAgronomist(
            @Body DashboardModels.AgronomistChatRequest body
    );

    @POST("agronomist/speak")
    Call<ResponseBody> speakAgronomist(@Body DashboardModels.AgronomistSpeakRequest body);

    @POST("agronomist/calculate")
    Call<ApiResponse<DashboardModels.FarmCalculateResponse>> calculateWithAgronomist(
            @Body DashboardModels.FarmCalculateRequest body
    );
}
