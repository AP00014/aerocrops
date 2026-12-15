package com.example.aerocrops.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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

public class loginPage extends AppCompatActivity {

    private AeroCropApiService apiService;
    private SessionManager sessionManager;
    private EditText etEmail;
    private EditText etPassword;
    private CheckBox cbRemember;
    private Button btnSignIn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = ApiClient.getSessionManager(this);
        apiService = ApiClient.getService(this);

        // Auto-continue if user already has a remembered valid session
        if (sessionManager.isLoggedIn() && sessionManager.isRemembered()) {
            navigateToHome();
            return;
        }

        EdgeToEdge.enable(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_auth_login);

        View rootView = findViewById(R.id.main);
        ImageView ivBgLeaf = findViewById(R.id.iv_bg_leaf);
        ScrollView scrollView = findViewById(R.id.scroll_auth);
        View scrollContent = findViewById(R.id.ll_scroll_content);
        View topSpacer = findViewById(R.id.view_top_spacer);
        View headerGroup = findViewById(R.id.ll_header_group);
        View groupEmail = findViewById(R.id.group_email);
        View groupPassword = findViewById(R.id.group_password);
        View groupOptions = findViewById(R.id.group_options);
        View footerGroup = findViewById(R.id.linearLayout);

        View boxEmail = findViewById(R.id.box_email);
        View boxPassword = findViewById(R.id.box_password);
        ImageView ivEmailIcon = findViewById(R.id.iv_email_icon);
        ImageView ivPasswordIcon = findViewById(R.id.iv_password_icon);
        ImageView ivPasswordToggle = findViewById(R.id.iv_password_toggle);

        etEmail = findViewById(R.id.et_email);
        etPassword = findViewById(R.id.et_password);
        cbRemember = findViewById(R.id.checkBox);
        btnSignIn = findViewById(R.id.button);

        if (cbRemember != null) {
            cbRemember.setChecked(true);
        }

        // Glass field focus states, emerald icon illumination & password toggle
        AuthMotionHelper.bindGlassField(boxEmail, etEmail, ivEmailIcon, null, scrollView);
        AuthMotionHelper.bindGlassField(boxPassword, etPassword, ivPasswordIcon, ivPasswordToggle, scrollView);

        // Keyboard-aware scroll padding + dynamic header compression
        AuthMotionHelper.setupKeyboardBehavior(
                rootView, scrollView, scrollContent, topSpacer, headerGroup, 44, 8
        );

        // Subtle press-scale physics on CTA
        AuthMotionHelper.attachPressScale(btnSignIn);

        // Staggered entrance choreography
        AuthMotionHelper.playEntrance(
                ivBgLeaf,
                headerGroup,
                Arrays.asList(groupEmail, groupPassword, groupOptions),
                btnSignIn,
                footerGroup
        );

        // Submit on keyboard "Done"
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });

        btnSignIn.setOnClickListener(view -> attemptLogin());

        // Forgot Password -> Firebase Password Reset dialog
        TextView forgotLink = findViewById(R.id.textView6);
        if (forgotLink != null) {
            forgotLink.setOnClickListener(view -> showForgotPasswordDialog());
        }

        // Sign up link -> shared-axis horizontal slide + crossfade transition
        TextView registerLink = findViewById(R.id.registrer_link);
        registerLink.setOnClickListener(view -> {
            Intent intent = new Intent(loginPage.this, Register.class);
            startActivity(intent);
            overridePendingTransition(R.anim.auth_enter_forward, R.anim.auth_exit_forward);
        });
    }

    private void attemptLogin() {
        if (etEmail != null) etEmail.setError(null);
        if (etPassword != null) etPassword.setError(null);

        String email = etEmail != null && etEmail.getText() != null
                ? etEmail.getText().toString().trim()
                : "";
        String password = etPassword != null && etPassword.getText() != null
                ? etPassword.getText().toString()
                : "";

        if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            if (etEmail != null) {
                etEmail.setError("Enter a valid operator email");
                etEmail.requestFocus();
            }
            return;
        }
        if (TextUtils.isEmpty(password)) {
            if (etPassword != null) {
                etPassword.setError("Password is required");
                etPassword.requestFocus();
            }
            return;
        }

        setLoading(true);
        boolean remember = cbRemember != null && cbRemember.isChecked();

        apiService.login(new AuthModels.LoginRequest(email, password))
                .enqueue(new Callback<ApiResponse<AuthModels.AuthData>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<AuthModels.AuthData>> call,
                            @NonNull Response<ApiResponse<AuthModels.AuthData>> response
                    ) {
                        setLoading(false);
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().success
                                && response.body().data != null
                                && !TextUtils.isEmpty(response.body().data.idToken)) {

                            AuthModels.AuthData auth = response.body().data;
                            sessionManager.saveSession(
                                    auth.idToken,
                                    auth.refreshToken,
                                    auth.user,
                                    remember
                            );

                            Toast.makeText(loginPage.this, "Signed in successfully", Toast.LENGTH_SHORT).show();
                            navigateToHome();
                        } else {
                            String err = ApiResponse.extractErrorMessage(response, "Sign in failed");
                            Toast.makeText(loginPage.this, err, Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<ApiResponse<AuthModels.AuthData>> call,
                            @NonNull Throwable t
                    ) {
                        setLoading(false);
                        Toast.makeText(
                                loginPage.this,
                                "Cannot reach AeroCrop server: " + t.getMessage(),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void showForgotPasswordDialog() {
        String prefill = etEmail != null && etEmail.getText() != null
                ? etEmail.getText().toString().trim()
                : "";

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint("pilot@aerocrop.ai");
        input.setText(prefill);

        int pad = AuthMotionHelper.dp(this, 20f);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("Enter your operator email to receive a password reset link.")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Link", (dialog, which) -> {
                    String email = input.getText() != null ? input.getText().toString().trim() : "";
                    if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        Toast.makeText(loginPage.this, "Enter a valid email address", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendPasswordReset(email);
                })
                .show();
    }

    private void sendPasswordReset(String email) {
        apiService.forgotPassword(new AuthModels.ForgotPasswordRequest(email))
                .enqueue(new Callback<ApiResponse<Object>>() {
                    @Override
                    public void onResponse(
                            @NonNull Call<ApiResponse<Object>> call,
                            @NonNull Response<ApiResponse<Object>> response
                    ) {
                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            Toast.makeText(
                                    loginPage.this,
                                    "If an account exists for " + email + ", a reset email has been sent.",
                                    Toast.LENGTH_LONG
                            ).show();
                        } else {
                            String err = ApiResponse.extractErrorMessage(response, "Could not send reset email");
                            Toast.makeText(loginPage.this, err, Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<ApiResponse<Object>> call, @NonNull Throwable t) {
                        Toast.makeText(
                                loginPage.this,
                                "Cannot reach AeroCrop server: " + t.getMessage(),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void setLoading(boolean loading) {
        if (btnSignIn != null) {
            btnSignIn.setEnabled(!loading);
            btnSignIn.setAlpha(loading ? 0.72f : 1f);
            btnSignIn.setText(loading ? "Signing in..." : "Sign In");
        }
    }

    private void navigateToHome() {
        Intent intent = new Intent(loginPage.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
