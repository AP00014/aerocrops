package com.example.aerocrops.profile;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.auth.loginPage;
import com.example.aerocrops.fields.FieldsActivity;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.AuthModels;
import com.example.aerocrops.scanner.DiagnosticReportBinder;
import com.example.aerocrops.scanner.RecentScansActivity;
import com.example.aerocrops.scanner.ui.AgronomistVoicePlayer;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, ProfileActivity.class));
    }

    private AeroCropApiService apiService;
    private SessionManager sessionManager;

    private static final String[] VOICE_IDS = {"Aoede", "Sulafat", "Charon", "Kore", "Zephyr"};
    private static final String[] VOICE_LABELS = {
            "Aoede — Natural & Conversational (Default)",
            "Sulafat — Warm & Gentle",
            "Charon — Calm & Informative (Male)",
            "Kore — Clear & Professional",
            "Zephyr — Bright & Upbeat"
    };

    private TextView tvInitials;
    private TextView tvHeaderName;
    private TextView tvEmail;
    private TextView tvRole;
    private TextView tvSelectedAiVoice;
    private EditText etFullName;
    private EditText etFarmName;
    private EditText etPhone;
    private View btnSave;
    private TextView tvSaveLabel;
    private AgronomistVoicePlayer previewPlayer;
    private boolean isSaving = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(false);
            insetsController.setAppearanceLightNavigationBars(false);
        }

        View root = findViewById(R.id.rootProfile);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        apiService = ApiClient.getService(this);
        sessionManager = ApiClient.getSessionManager(this);

        tvInitials = findViewById(R.id.tvProfileInitials);
        tvHeaderName = findViewById(R.id.tvProfileHeaderName);
        tvEmail = findViewById(R.id.tvProfileEmail);
        tvRole = findViewById(R.id.tvProfileRole);
        tvSelectedAiVoice = findViewById(R.id.tvSelectedAiVoice);
        etFullName = findViewById(R.id.etProfileFullName);
        etFarmName = findViewById(R.id.etProfileFarmName);
        etPhone = findViewById(R.id.etProfilePhone);
        btnSave = findViewById(R.id.btnSaveProfile);
        tvSaveLabel = findViewById(R.id.tvSaveProfileLabel);
        previewPlayer = new AgronomistVoicePlayer(this, new AgronomistVoicePlayer.PlaybackListener() {
            @Override
            public void onLoading(@NonNull String voiceName) {}

            @Override
            public void onPlaying(@NonNull String voiceLabel) {}

            @Override
            public void onCompleted() {}

            @Override
            public void onStopped() {}

            @Override
            public void onError(@NonNull String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(ProfileActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        });

        populateFromCache();
        fetchProfile();

        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileBack), this::finish);
        DiagnosticReportBinder.attachTactileSpring(btnSave, this::saveProfileChanges);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileOpenLibrary),
                () -> RecentScansActivity.launch(this));
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileOpenFields),
                () -> FieldsActivity.launch(this));
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileSelectVoice),
                this::showVoiceSelectorDialog);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileSignOut), this::confirmSignOut);
    }

    private void populateFromCache() {
        String name = sessionManager.getFullName();
        String initials = sessionManager.getInitials();
        String email = sessionManager.getEmail();
        String farm = sessionManager.getFarmName();
        String phone = sessionManager.getPhone();
        String role = sessionManager.getRole();

        if (!TextUtils.isEmpty(initials) && tvInitials != null) tvInitials.setText(initials);
        if (!TextUtils.isEmpty(name)) {
            if (tvHeaderName != null) tvHeaderName.setText(name);
            if (etFullName != null) etFullName.setText(name);
        }
        if (!TextUtils.isEmpty(email) && tvEmail != null) tvEmail.setText(email);
        if (!TextUtils.isEmpty(farm) && etFarmName != null) etFarmName.setText(farm);
        if (!TextUtils.isEmpty(phone) && etPhone != null) etPhone.setText(phone);
        if (!TextUtils.isEmpty(role) && tvRole != null) tvRole.setText(role);
        if (tvSelectedAiVoice != null) tvSelectedAiVoice.setText(sessionManager.getPreferredAiVoice());
    }

    private void showVoiceSelectorDialog() {
        String current = sessionManager.getPreferredAiVoice();
        int checked = 0;
        for (int i = 0; i < VOICE_IDS.length; i++) {
            if (VOICE_IDS[i].equalsIgnoreCase(current)) {
                checked = i;
                break;
            }
        }
        final int[] picked = {checked};
        new AlertDialog.Builder(this)
                .setTitle("Choose AI Agronomist Voice")
                .setSingleChoiceItems(VOICE_LABELS, checked, (dialog, which) -> picked[0] = which)
                .setNeutralButton("Preview", (dialog, which) -> {
                    String chosen = VOICE_IDS[picked[0]];
                    sessionManager.setPreferredAiVoice(chosen);
                    if (tvSelectedAiVoice != null) tvSelectedAiVoice.setText(chosen);
                    Toast.makeText(this, "Previewing " + chosen + " voice...", Toast.LENGTH_SHORT).show();
                    if (previewPlayer != null) {
                        previewPlayer.speak("Hello! I am your AeroCrop agronomist assistant. Your foliage looks vibrant and healthy.");
                    }
                })
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Use Voice", (dialog, which) -> {
                    String chosen = VOICE_IDS[picked[0]];
                    sessionManager.setPreferredAiVoice(chosen);
                    if (tvSelectedAiVoice != null) tvSelectedAiVoice.setText(chosen);
                    Toast.makeText(this, "AI voice set to " + chosen, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    @Override
    protected void onDestroy() {
        if (previewPlayer != null) {
            previewPlayer.release();
            previewPlayer = null;
        }
        super.onDestroy();
    }

    private void fetchProfile() {
        apiService.getProfile().enqueue(new Callback<ApiResponse<AuthModels.UserProfile>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthModels.UserProfile>> call,
                    @NonNull Response<ApiResponse<AuthModels.UserProfile>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    applyProfile(response.body().data);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<AuthModels.UserProfile>> call, @NonNull Throwable t) {
                // Keep cached values when offline
            }
        });
    }

    private void applyProfile(@NonNull AuthModels.UserProfile user) {
        sessionManager.saveProfile(user);
        if (!TextUtils.isEmpty(user.initials) && tvInitials != null) tvInitials.setText(user.initials);
        if (!TextUtils.isEmpty(user.fullName)) {
            if (tvHeaderName != null) tvHeaderName.setText(user.fullName);
            if (etFullName != null) etFullName.setText(user.fullName);
        }
        if (!TextUtils.isEmpty(user.email) && tvEmail != null) tvEmail.setText(user.email);
        if (!TextUtils.isEmpty(user.farmName) && etFarmName != null) etFarmName.setText(user.farmName);
        if (etPhone != null) etPhone.setText(user.phone != null ? user.phone : "");
        if (!TextUtils.isEmpty(user.role) && tvRole != null) tvRole.setText(user.role);
    }

    private void saveProfileChanges() {
        if (isSaving) return;

        String fullName = etFullName != null && etFullName.getText() != null
                ? etFullName.getText().toString().trim()
                : "";
        String farmName = etFarmName != null && etFarmName.getText() != null
                ? etFarmName.getText().toString().trim()
                : "";
        String phone = etPhone != null && etPhone.getText() != null
                ? etPhone.getText().toString().trim()
                : "";

        if (fullName.length() < 2) {
            if (etFullName != null) etFullName.setError("Name must be at least 2 characters");
            return;
        }
        if (farmName.length() < 2) {
            if (etFarmName != null) etFarmName.setError("Farm name must be at least 2 characters");
            return;
        }

        setSaving(true);
        AuthModels.UpdateProfileRequest req = new AuthModels.UpdateProfileRequest(
                fullName,
                farmName,
                TextUtils.isEmpty(phone) ? null : phone,
                "leaf_camera"
        );

        apiService.updateProfile(req).enqueue(new Callback<ApiResponse<AuthModels.UserProfile>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthModels.UserProfile>> call,
                    @NonNull Response<ApiResponse<AuthModels.UserProfile>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                setSaving(false);
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    applyProfile(response.body().data);
                    Toast.makeText(ProfileActivity.this, "Profile saved", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(ProfileActivity.this,
                            ApiResponse.extractErrorMessage(response, "Could not update profile"),
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<AuthModels.UserProfile>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setSaving(false);
                Toast.makeText(ProfileActivity.this, "Network error saving profile", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setSaving(boolean saving) {
        isSaving = saving;
        if (btnSave != null) {
            btnSave.setEnabled(!saving);
            btnSave.setAlpha(saving ? 0.65f : 1f);
        }
        if (tvSaveLabel != null) {
            tvSaveLabel.setText(saving ? "Saving..." : "Save Profile");
        }
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign Out?")
                .setMessage("You will need to sign in again to sync leaf scans with AeroCrop Cloud.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    sessionManager.clear();
                    Intent intent = new Intent(this, loginPage.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .show();
    }
}
