package com.example.aerocrops.network.models;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Matches the Express API envelope:
 *   Success: { "success": true,  "message": "...", "data": ..., "meta": ... }
 *   Error:   { "success": false, "error": { "code": "...", "message": "...", "details": [...] } }
 */
public class ApiResponse<T> {

    private static final Gson GSON = new Gson();

    @SerializedName("success")
    public boolean success;

    @SerializedName("message")
    public String message;

    @SerializedName("data")
    public T data;

    @SerializedName("meta")
    public Meta meta;

    @SerializedName("error")
    public ApiError error;

    public static class Meta {
        @SerializedName("count")
        public int count;

        @SerializedName("limit")
        public int limit;

        @SerializedName("hasMore")
        public boolean hasMore;

        @SerializedName("nextCursor")
        public String nextCursor;
    }

    public static class ApiError {
        @SerializedName("code")
        public String code;

        @SerializedName("message")
        public String message;

        @SerializedName("details")
        public List<FieldError> details;
    }

    public static class FieldError {
        @SerializedName("field")
        public String field;

        @SerializedName("message")
        public String message;
    }

    public static String extractErrorMessage(Response<?> response, String fallback) {
        if (response == null) return fallback;
        try {
            ResponseBody errorBody = response.errorBody();
            if (errorBody != null) {
                String raw = errorBody.string();
                ApiResponse<?> parsed = GSON.fromJson(raw, ApiResponse.class);
                if (parsed != null && parsed.error != null) {
                    if (parsed.error.details != null && !parsed.error.details.isEmpty()) {
                        return parsed.error.details.get(0).message;
                    }
                    if (parsed.error.message != null && !parsed.error.message.isEmpty()) {
                        return parsed.error.message;
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall through to fallback
        }
        return fallback + " (HTTP " + response.code() + ")";
    }
}
