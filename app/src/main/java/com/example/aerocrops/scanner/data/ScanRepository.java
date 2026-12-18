package com.example.aerocrops.scanner.data;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;

import java.io.File;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Data repository for crop scan uploads and cloud scan history retrieval.
 */
public final class ScanRepository {

    public static final class ScanMetadata {
        public final String scanType;
        public final String scanMode;
        @Nullable
        public final String farmId;
        @Nullable
        public final String sectorId;
        public final String sectorName;
        public final String cropType;
        public final boolean strictTargetCrop;
        public final String zoomLevel;
        public final String notes;
        @Nullable
        public final Double latitude;
        @Nullable
        public final Double longitude;

        public ScanMetadata(
                @NonNull String scanType,
                @NonNull String scanMode,
                @NonNull String sectorName,
                @NonNull String cropType,
                @NonNull String zoomLevel,
                @NonNull String notes
        ) {
            this(scanType, scanMode, null, null, sectorName, cropType, false, zoomLevel, notes, null, null);
        }

        public ScanMetadata(
                @NonNull String scanType,
                @NonNull String scanMode,
                @Nullable String farmId,
                @Nullable String sectorId,
                @NonNull String sectorName,
                @NonNull String cropType,
                @NonNull String zoomLevel,
                @NonNull String notes
        ) {
            this(scanType, scanMode, farmId, sectorId, sectorName, cropType, false, zoomLevel, notes, null, null);
        }

        public ScanMetadata(
                @NonNull String scanType,
                @NonNull String scanMode,
                @Nullable String farmId,
                @Nullable String sectorId,
                @NonNull String sectorName,
                @NonNull String cropType,
                boolean strictTargetCrop,
                @NonNull String zoomLevel,
                @NonNull String notes
        ) {
            this(scanType, scanMode, farmId, sectorId, sectorName, cropType, strictTargetCrop, zoomLevel, notes, null, null);
        }

        public ScanMetadata(
                @NonNull String scanType,
                @NonNull String scanMode,
                @Nullable String farmId,
                @Nullable String sectorId,
                @NonNull String sectorName,
                @NonNull String cropType,
                boolean strictTargetCrop,
                @NonNull String zoomLevel,
                @NonNull String notes,
                @Nullable Double latitude,
                @Nullable Double longitude
        ) {
            this.scanType = scanType;
            this.scanMode = scanMode;
            this.farmId = farmId;
            this.sectorId = sectorId;
            this.sectorName = sectorName;
            this.cropType = cropType;
            this.strictTargetCrop = strictTargetCrop;
            this.zoomLevel = zoomLevel;
            this.notes = notes;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public interface ResultCallback<T> {
        void onSuccess(@NonNull T data);
        void onError(@NonNull String message);
    }

    private final AeroCropApiService apiService;
    private final SessionManager sessionManager;

    public ScanRepository(@NonNull AeroCropApiService apiService, @NonNull SessionManager sessionManager) {
        this.apiService = apiService;
        this.sessionManager = sessionManager;
    }

    public void uploadScan(
            @NonNull File imageFile,
            @NonNull ScanMetadata metadata,
            @NonNull ResultCallback<DashboardModels.ScanRecord> callback
    ) {
        RequestBody fileBody = RequestBody.create(imageFile, MediaType.parse("image/jpeg"));
        MultipartBody.Part imagePart = MultipartBody.Part.createFormData("image", imageFile.getName(), fileBody);

        String farmId = !TextUtils.isEmpty(metadata.farmId) ? metadata.farmId : sessionManager.getPrimaryFarmId();
        RequestBody farmIdPart = !TextUtils.isEmpty(farmId) ? textPart(farmId) : null;
        RequestBody sectorIdPart = !TextUtils.isEmpty(metadata.sectorId) ? textPart(metadata.sectorId) : null;
        RequestBody latPart = metadata.latitude != null
                ? textPart(String.format(java.util.Locale.US, "%.6f", metadata.latitude))
                : null;
        RequestBody lngPart = metadata.longitude != null
                ? textPart(String.format(java.util.Locale.US, "%.6f", metadata.longitude))
                : null;

        apiService.uploadScan(
                        imagePart,
                        textPart(metadata.scanType),
                        textPart(metadata.scanMode),
                        farmIdPart,
                        sectorIdPart,
                        textPart(metadata.sectorName),
                        textPart(metadata.cropType),
                        textPart(metadata.strictTargetCrop ? "true" : "false"),
                        textPart(metadata.zoomLevel),
                        textPart(metadata.notes),
                        latPart,
                        lngPart
                )
                .enqueue(new Callback<ApiResponse<DashboardModels.ScanRecord>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<DashboardModels.ScanRecord>> call,
                            @NonNull Response<ApiResponse<DashboardModels.ScanRecord>> response
                    ) {
                        cleanupTempFile(imageFile);
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().success
                                && response.body().data != null) {
                            callback.onSuccess(response.body().data);
                        } else {
                            callback.onError(ApiResponse.extractErrorMessage(response, "Analysis failed"));
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<DashboardModels.ScanRecord>> call,
                            @NonNull Throwable t
                    ) {
                        cleanupTempFile(imageFile);
                        callback.onError("Upload failed: " + t.getMessage());
                    }
                });
    }

    public void fetchRecentScans(
            int limit,
            @NonNull ResultCallback<List<DashboardModels.ScanRecord>> callback
    ) {
        apiService.listScans(null, limit, null).enqueue(new Callback<ApiResponse<List<DashboardModels.ScanRecord>>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Response<ApiResponse<List<DashboardModels.ScanRecord>>> response
            ) {
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    callback.onSuccess(response.body().data);
                } else {
                    callback.onError(ApiResponse.extractErrorMessage(response, "Could not load scan history"));
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<List<DashboardModels.ScanRecord>>> call,
                    @NonNull Throwable t
            ) {
                callback.onError("Network error loading scans");
            }
        });
    }

    public static void cleanupTempFile(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static RequestBody textPart(String value) {
        return RequestBody.create(value != null ? value : "", MediaType.parse("text/plain"));
    }
}
