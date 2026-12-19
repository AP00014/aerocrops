package com.example.aerocrops.profile;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.AuthModels;
import com.example.aerocrops.scanner.DiagnosticReportBinder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileActivity extends AppCompatActivity {

    private static final int COLOR_VALUE_PRIMARY = Color.parseColor("#0F172A");
    private static final int COLOR_VALUE_ACTION = Color.parseColor("#059669");
    private static final int COLOR_VALUE_MUTED = Color.parseColor("#94A3B8");

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, ProfileActivity.class));
    }

    private AeroCropApiService apiService;
    private SessionManager sessionManager;

    private LinearProgressIndicator progressProfile;
    private TextView tvDisplayFullName;
    private TextView tvDisplayEmail;
    private TextView tvDisplayFarmName;
    private TextView tvDisplayPhone;

    private boolean isUpdating = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_profile);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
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

        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        progressProfile = findViewById(R.id.progressProfile);
        tvDisplayFullName = findViewById(R.id.tvDisplayFullName);
        tvDisplayEmail = findViewById(R.id.tvDisplayEmail);
        tvDisplayFarmName = findViewById(R.id.tvDisplayFarmName);
        tvDisplayPhone = findViewById(R.id.tvDisplayPhone);

        populateFromCache();
        wireRowActions();
        fetchProfile();

        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileBack), this::finish);
        DiagnosticReportBinder.attachTactileSpring(findViewById(R.id.btnProfileSignOut), this::confirmSignOut);
    }

    private void wireRowActions() {
        View rowFullName = findViewById(R.id.rowProfileFullName);
        if (rowFullName != null) {
            rowFullName.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showEditFieldDialog(
                        "Full Name",
                        sessionManager.getFullName(),
                        "Enter your full name",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        100,
                        false,
                        newValue -> submitProfileUpdate(new AuthModels.UpdateProfileRequest(newValue, null, null, null))
                );
            });
        }

        View rowEmail = findViewById(R.id.rowProfileEmail);
        if (rowEmail != null) {
            rowEmail.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                String email = sessionManager.getEmail();
                if (!TextUtils.isEmpty(email)) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Email", email));
                        Toast.makeText(this, "Email copied", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        View rowFarmName = findViewById(R.id.rowProfileFarmName);
        if (rowFarmName != null) {
            rowFarmName.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showEditFieldDialog(
                        "Farm / Organization",
                        sessionManager.getFarmName(),
                        "Enter farm or organization name",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        120,
                        false,
                        newValue -> submitProfileUpdate(new AuthModels.UpdateProfileRequest(null, newValue, null, null))
                );
            });
        }

        View rowPhone = findViewById(R.id.rowProfilePhone);
        if (rowPhone != null) {
            rowPhone.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showEditFieldDialog(
                        "Phone",
                        sessionManager.getPhone(),
                        "Enter phone number",
                        InputType.TYPE_CLASS_PHONE,
                        30,
                        true,
                        newValue -> submitProfileUpdate(new AuthModels.UpdateProfileRequest(null, null, newValue, null))
                );
            });
        }
    }

    private interface OnValueConfirmed {
        void onConfirmed(@NonNull String value);
    }

    private void showEditFieldDialog(
            @NonNull String title,
            @Nullable String currentValue,
            @NonNull String hint,
            int inputType,
            int maxLength,
            boolean allowEmpty,
            @NonNull OnValueConfirmed listener
    ) {
        if (isUpdating) return;

        EditText input = new EditText(this);
        input.setInputType(inputType);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        if (!TextUtils.isEmpty(currentValue)) {
            input.setText(currentValue);
            input.setSelection(currentValue.length());
        }

        FrameLayout container = new FrameLayout(this);
        int padH = UiUtils.dpToPx(this, 22);
        int padV = UiUtils.dpToPx(this, 8);
        container.setPadding(padH, padV, padH, 0);
        container.addView(input);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn -> {
            String value = input.getText() != null ? input.getText().toString().trim() : "";
            if (!allowEmpty && value.length() < 2) {
                input.setError("Must be at least 2 characters");
                return;
            }
            if (currentValue != null && value.equals(currentValue.trim())) {
                dialog.dismiss();
                return;
            }
            dialog.dismiss();
            listener.onConfirmed(value);
        }));

        dialog.show();
    }

    private void submitProfileUpdate(@NonNull AuthModels.UpdateProfileRequest request) {
        if (isUpdating) return;
        setLoading(true);
        isUpdating = true;

        apiService.updateProfile(request).enqueue(new Callback<ApiResponse<AuthModels.UserProfile>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthModels.UserProfile>> call,
                    @NonNull Response<ApiResponse<AuthModels.UserProfile>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                isUpdating = false;
                setLoading(false);

                if (response.code() == 401) {
                    handleSessionExpired();
                    return;
                }

                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    applyProfile(response.body().data);
                    Toast.makeText(ProfileActivity.this, "Profile updated", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(
                            ProfileActivity.this,
                            ApiResponse.extractErrorMessage(response, "Could not update profile"),
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<AuthModels.UserProfile>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                isUpdating = false;
                setLoading(false);
                Toast.makeText(ProfileActivity.this, "Check your connection and try again", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void populateFromCache() {
        bindFields(
                sessionManager.getFullName(),
                sessionManager.getEmail(),
                sessionManager.getFarmName(),
                sessionManager.getPhone()
        );
    }

    private void fetchProfile() {
        setLoading(true);
        apiService.getProfile().enqueue(new Callback<ApiResponse<AuthModels.UserProfile>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthModels.UserProfile>> call,
                    @NonNull Response<ApiResponse<AuthModels.UserProfile>> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);

                if (response.code() == 401) {
                    handleSessionExpired();
                    return;
                }

                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    applyProfile(response.body().data);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<AuthModels.UserProfile>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
            }
        });
    }

    private void applyProfile(@NonNull AuthModels.UserProfile user) {
        sessionManager.saveProfile(user);
        bindFields(user.fullName, user.email, user.farmName, user.phone);
    }

    private void bindFields(
            @Nullable String fullName,
            @Nullable String email,
            @Nullable String farmName,
            @Nullable String phone
    ) {
        bindTextValue(tvDisplayFullName, fullName, "Add name", COLOR_VALUE_ACTION);
        bindTextValue(tvDisplayEmail, email, "—", COLOR_VALUE_MUTED);
        bindTextValue(tvDisplayFarmName, farmName, "Add farm", COLOR_VALUE_ACTION);
        bindTextValue(tvDisplayPhone, phone, "Add phone", COLOR_VALUE_ACTION);
    }

    private void bindTextValue(
            @Nullable TextView view,
            @Nullable String value,
            @NonNull String emptyLabel,
            int emptyColor
    ) {
        if (view == null) return;
        String trimmed = value != null ? value.trim() : "";
        if (!trimmed.isEmpty()) {
            view.setText(trimmed);
            view.setTextColor(COLOR_VALUE_PRIMARY);
        } else {
            view.setText(emptyLabel);
            view.setTextColor(emptyColor);
        }
    }

    private void setLoading(boolean loading) {
        if (progressProfile != null) {
            progressProfile.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void handleSessionExpired() {
        sessionManager.clear();
        Toast.makeText(this, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
        redirectToLogin();
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setTitle("Sign Out?")
                .setMessage("You will need to sign in again to sync leaf scans with Cropvix.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    sessionManager.clear();
                    redirectToLogin();
                })
                .show();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
