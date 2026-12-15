package com.example.aerocrops.network.models;

import com.google.gson.annotations.SerializedName;

public final class AuthModels {

    private AuthModels() {}

    public static class LoginRequest {
        @SerializedName("email")
        public final String email;

        @SerializedName("password")
        public final String password;

        public LoginRequest(String email, String password) {
            this.email = email;
            this.password = password;
        }
    }

    public static class RegisterRequest {
        @SerializedName("fullName")
        public final String fullName;

        @SerializedName("farmName")
        public final String farmName;

        @SerializedName("email")
        public final String email;

        @SerializedName("password")
        public final String password;

        public RegisterRequest(String fullName, String farmName, String email, String password) {
            this.fullName = fullName;
            this.farmName = farmName;
            this.email = email;
            this.password = password;
        }
    }

    public static class RefreshTokenRequest {
        @SerializedName("refreshToken")
        public final String refreshToken;

        public RefreshTokenRequest(String refreshToken) {
            this.refreshToken = refreshToken;
        }
    }

    public static class ForgotPasswordRequest {
        @SerializedName("email")
        public final String email;

        public ForgotPasswordRequest(String email) {
            this.email = email;
        }
    }

    public static class AuthData {
        @SerializedName("idToken")
        public String idToken;

        @SerializedName("refreshToken")
        public String refreshToken;

        @SerializedName("customToken")
        public String customToken;

        @SerializedName("expiresIn")
        public long expiresIn;

        @SerializedName("primaryFarmId")
        public String primaryFarmId;

        @SerializedName("user")
        public UserProfile user;
    }

    public static class UpdateProfileRequest {
        @SerializedName("fullName")
        public final String fullName;

        @SerializedName("farmName")
        public final String farmName;

        @SerializedName("phone")
        public final String phone;

        @SerializedName("preferredMode")
        public final String preferredMode;

        public UpdateProfileRequest(String fullName, String farmName, String phone, String preferredMode) {
            this.fullName = fullName;
            this.farmName = farmName;
            this.phone = phone;
            this.preferredMode = preferredMode;
        }
    }

    public static class UserProfile {
        @SerializedName("uid")
        public String uid;

        @SerializedName("fullName")
        public String fullName;

        @SerializedName("initials")
        public String initials;

        @SerializedName("farmName")
        public String farmName;

        @SerializedName("primaryFarmId")
        public String primaryFarmId;

        @SerializedName("email")
        public String email;

        @SerializedName("role")
        public String role;

        @SerializedName("phone")
        public String phone;

        @SerializedName("preferredMode")
        public String preferredMode;
    }
}
