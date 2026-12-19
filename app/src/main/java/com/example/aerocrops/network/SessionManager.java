package com.example.aerocrops.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.example.aerocrops.network.models.AuthModels;

/**
 * Persists authenticated pilot session (Firebase ID token, refresh token, and cached profile)
 * in private SharedPreferences.
 */
public class SessionManager {

    private static final String PREFS_NAME = "aerocrop_session_prefs";
    private static final String KEY_ID_TOKEN = "id_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_UID = "uid";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_INITIALS = "initials";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_FARM_NAME = "farm_name";
    private static final String KEY_PRIMARY_FARM_ID = "primary_farm_id";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_ROLE = "role";
    private static final String KEY_AI_VOICE = "ai_voice_name";
    private static final String KEY_REMEMBER_ME = "remember_me";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(
            @Nullable String idToken,
            @Nullable String refreshToken,
            @Nullable AuthModels.UserProfile user,
            boolean rememberMe
    ) {
        SharedPreferences.Editor editor = prefs.edit();
        if (!TextUtils.isEmpty(idToken)) {
            editor.putString(KEY_ID_TOKEN, idToken);
        }
        if (!TextUtils.isEmpty(refreshToken)) {
            editor.putString(KEY_REFRESH_TOKEN, refreshToken);
        }
        editor.putBoolean(KEY_REMEMBER_ME, rememberMe);

        if (user != null) {
            saveProfileInternal(editor, user);
        }
        editor.apply();
    }

    public void updateTokens(@Nullable String idToken, @Nullable String refreshToken) {
        SharedPreferences.Editor editor = prefs.edit();
        if (!TextUtils.isEmpty(idToken)) {
            editor.putString(KEY_ID_TOKEN, idToken);
        }
        if (!TextUtils.isEmpty(refreshToken)) {
            editor.putString(KEY_REFRESH_TOKEN, refreshToken);
        }
        editor.apply();
    }

    public void saveProfile(@Nullable AuthModels.UserProfile user) {
        if (user == null) return;
        SharedPreferences.Editor editor = prefs.edit();
        saveProfileInternal(editor, user);
        editor.apply();
    }

    private void saveProfileInternal(SharedPreferences.Editor editor, AuthModels.UserProfile user) {
        if (user.uid != null) editor.putString(KEY_UID, user.uid);
        if (user.fullName != null) editor.putString(KEY_FULL_NAME, user.fullName);
        if (user.initials != null) editor.putString(KEY_INITIALS, user.initials);
        if (user.email != null) editor.putString(KEY_EMAIL, user.email);
        if (user.farmName != null) editor.putString(KEY_FARM_NAME, user.farmName);
        if (user.primaryFarmId != null) editor.putString(KEY_PRIMARY_FARM_ID, user.primaryFarmId);
        if (!TextUtils.isEmpty(user.phone)) {
            editor.putString(KEY_PHONE, user.phone);
        } else {
            editor.remove(KEY_PHONE);
        }
        if (user.role != null) editor.putString(KEY_ROLE, user.role);
    }

    @Nullable
    public String getIdToken() {
        return prefs.getString(KEY_ID_TOKEN, null);
    }

    @Nullable
    public String getRefreshToken() {
        return prefs.getString(KEY_REFRESH_TOKEN, null);
    }

    @Nullable
    public String getFullName() {
        return prefs.getString(KEY_FULL_NAME, null);
    }

    @Nullable
    public String getInitials() {
        return prefs.getString(KEY_INITIALS, null);
    }

    @Nullable
    public String getEmail() {
        return prefs.getString(KEY_EMAIL, null);
    }

    @Nullable
    public String getPrimaryFarmId() {
        return prefs.getString(KEY_PRIMARY_FARM_ID, null);
    }

    @Nullable
    public String getFarmName() {
        return prefs.getString(KEY_FARM_NAME, null);
    }

    @Nullable
    public String getPhone() {
        return prefs.getString(KEY_PHONE, null);
    }

    @Nullable
    public String getRole() {
        return prefs.getString(KEY_ROLE, null);
    }

    public String getPreferredAiVoice() {
        return prefs.getString(KEY_AI_VOICE, "Aoede");
    }

    public void setPreferredAiVoice(@Nullable String voiceName) {
        if (!TextUtils.isEmpty(voiceName)) {
            prefs.edit().putString(KEY_AI_VOICE, voiceName.trim()).apply();
        }
    }

    public boolean isRemembered() {
        return prefs.getBoolean(KEY_REMEMBER_ME, false);
    }

    public boolean isLoggedIn() {
        return !TextUtils.isEmpty(getIdToken());
    }

    public void clear() {
        prefs.edit().clear().apply();
    }
}
