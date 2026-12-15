package com.example.aerocrops.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.home.MainActivity;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.AuthModels;

import java.util.Arrays;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class Register extends AppCompatActivity {

    private AeroCropApiService apiService;
    private SessionManager sessionManager;

    private EditText etFullName;
    private EditText etFarm;
    private EditText etEmail;
    private EditText etPassword;
    private EditText etConfirmPassword;
    private CheckBox cbTerms;
    private Button btnRegister;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_auth_register);

        apiService = ApiClient.getService(this);
        sessionManager = ApiClient.getSessionManager(this);

        View rootView = findViewById(R.id.main);
        ImageView ivBgLeaf = findViewById(R.id.iv_bg_leaf);
        ScrollView scrollView = findViewById(R.id.scroll_auth);
        View scrollContent = findViewById(R.id.ll_scroll_content);
        View topSpacer = findViewById(R.id.view_top_spacer);
        View headerGroup = findViewById(R.id.ll_header_group);
        View footerGroup = findViewById(R.id.ll_login_navigation);

        View groupFullName = findViewById(R.id.group_fullname);
        View groupFarm = findViewById(R.id.group_farm);
        View groupEmail = findViewById(R.id.group_email);
        View groupPassword = findViewById(R.id.group_password);
        View groupConfirmPassword = findViewById(R.id.group_confirm_password);

        View boxFullName = findViewById(R.id.box_fullname);
        View boxFarm = findViewById(R.id.box_farm);
        View boxEmail = findViewById(R.id.box_email);
        View boxPassword = findViewById(R.id.box_password);
        View boxConfirmPassword = findViewById(R.id.box_confirm_password);

        ImageView ivFullNameIcon = findViewById(R.id.iv_fullname_icon);
        ImageView ivFarmIcon = findViewById(R.id.iv_farm_icon);
        ImageView ivEmailIcon = findViewById(R.id.iv_email_icon);
        ImageView ivPasswordIcon = findViewById(R.id.iv_password_icon);
        ImageView ivPasswordToggle = findViewById(R.id.iv_password_toggle);
        ImageView ivConfirmPasswordIcon = findViewById(R.id.iv_confirm_password_icon);
        ImageView ivConfirmPasswordToggle = findViewById(R.id.iv_confirm_password_toggle);

        etFullName = findViewById(R.id.et_fullname);
        etFarm = findViewById(R.id.et_farm);
        etEmail = findViewById(R.id.et_email);
        etPassword = findViewById(R.id.et_password);
        etConfirmPassword = findViewById(R.id.et_confirm_password);
        cbTerms = findViewById(R.id.cb_terms);
        btnRegister = findViewById(R.id.btn_register);

        // Glass field focus states, emerald icon illumination & password toggles
        AuthMotionHelper.bindGlassField(boxFullName, etFullName, ivFullNameIcon, null, scrollView);
        AuthMotionHelper.bindGlassField(boxFarm, etFarm, ivFarmIcon, null, scrollView);
        AuthMotionHelper.bindGlassField(boxEmail, etEmail, ivEmailIcon, null, scrollView);
        AuthMotionHelper.bindGlassField(boxPassword, etPassword, ivPasswordIcon, ivPasswordToggle, scrollView);
        AuthMotionHelper.bindGlassField(
                boxConfirmPassword,
                etConfirmPassword,
                ivConfirmPasswordIcon,
                ivConfirmPasswordToggle,
                scrollView
        );

        if (cbTerms != null) {
            cbTerms.setOnClickListener(v -> {
                if (scrollView != null) {
                    scrollView.postDelayed(() -> AuthMotionHelper.scrollFieldIntoView(scrollView, btnRegister), 100L);
                }
            });
        }

        // Intelligent keyboard scroll padding & compact header compression for 5-field form
        AuthMotionHelper.setupKeyboardBehavior(
                rootView, scrollView, scrollContent, topSpacer, headerGroup, 18, 2
        );

        // Subtle press-scale physics on CTA
        AuthMotionHelper.attachPressScale(btnRegister);

        // Staggered entrance choreography (45ms cascade per field)
        AuthMotionHelper.playEntrance(
                ivBgLeaf,
                headerGroup,
                Arrays.asList(
                        groupFullName,
                        groupFarm,
                        groupEmail,
                        groupPassword,
                        groupConfirmPassword,
                        cbTerms
                ),
                btnRegister,
                footerGroup
        );

        // Submit on keyboard "Done" from last field
        etConfirmPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptRegister();
                return true;
            }
            return false;
        });

        btnRegister.setOnClickListener(v -> attemptRegister());

        TextView loginLink = findViewById(R.id.tv_login_link);
        loginLink.setOnClickListener(v -> navigateBackToLogin());
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.auth_enter_back, R.anim.auth_exit_back);
    }

    private void navigateBackToLogin() {
        Intent intent = new Intent(Register.this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void attemptRegister() {
        if (etFullName != null) etFullName.setError(null);
        if (etFarm != null) etFarm.setError(null);
        if (etEmail != null) etEmail.setError(null);
        if (etPassword != null) etPassword.setError(null);
        if (etConfirmPassword != null) etConfirmPassword.setError(null);

        String fullName = readText(etFullName);
        String farmName = readText(etFarm);
        String email = readText(etEmail);
        String password = etPassword != null && etPassword.getText() != null
                ? etPassword.getText().toString()
                : "";
        String confirmPassword = etConfirmPassword != null && etConfirmPassword.getText() != null
                ? etConfirmPassword.getText().toString()
                : "";

        if (fullName.length() < 2) {
            etFullName.setError("Enter your full name");
            etFullName.requestFocus();
            return;
        }
        if (farmName.length() < 2) {
            etFarm.setError("Enter your farm or organization");
            etFarm.requestFocus();
            return;
        }
        if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email address");
            etEmail.requestFocus();
            return;
        }
        if (password.length() < 8) {
            etPassword.setError("Password must be at least 8 characters");
            etPassword.requestFocus();
            return;
        }
        if (!password.equals(confirmPassword)) {
            etConfirmPassword.setError("Passwords do not match");
            etConfirmPassword.requestFocus();
            return;
        }
        if (cbTerms != null && !cbTerms.isChecked()) {
            Toast.makeText(this, "Please agree to the Terms of Service", Toast.LENGTH_SHORT).show();
            return;
        }

        setLoading(true);
        AuthModels.RegisterRequest request =
                new AuthModels.RegisterRequest(fullName, farmName, email, password);

        apiService.register(request).enqueue(new Callback<ApiResponse<AuthModels.AuthData>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<AuthModels.AuthData>> call,
                    @NonNull Response<ApiResponse<AuthModels.AuthData>> response
            ) {
                setLoading(false);
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {

                    AuthModels.AuthData auth = response.body().data;
                    if (!TextUtils.isEmpty(auth.idToken)) {
                        sessionManager.saveSession(auth.idToken, auth.refreshToken, auth.user, true);
                        Toast.makeText(Register.this, "Account created! Welcome to AeroCrop.", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(Register.this, MainActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    } else {
                        Toast.makeText(Register.this, "Account created! Please sign in.", Toast.LENGTH_SHORT).show();
                        navigateBackToLogin();
                    }
                } else {
                    String err = ApiResponse.extractErrorMessage(response, "Registration failed");
                    Toast.makeText(Register.this, err, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<AuthModels.AuthData>> call,
                    @NonNull Throwable t
            ) {
                setLoading(false);
                Toast.makeText(
                        Register.this,
                        "Cannot reach AeroCrop server: " + t.getMessage(),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    private String readText(EditText input) {
        return input != null && input.getText() != null ? input.getText().toString().trim() : "";
    }

    private void setLoading(boolean loading) {
        if (btnRegister != null) {
            btnRegister.setEnabled(!loading);
            btnRegister.setAlpha(loading ? 0.72f : 1f);
            btnRegister.setText(loading ? "Creating account..." : "Create Account");
        }
    }
}
