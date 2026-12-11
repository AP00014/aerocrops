package com.example.aerocrops.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.home.MainActivity;
import com.example.aerocrops.R;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;

public class loginPage extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private TextInputEditText etEmail, etPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_auth_login);

        mAuth = FirebaseAuth.getInstance();
        etEmail = findViewById(R.id.et_email);
        etPassword = findViewById(R.id.et_password);

        // Sign in button -> authenticates with Firebase Auth
        Button btnSignIn = findViewById(R.id.button);
        btnSignIn.setOnClickListener(view -> {
            String email = etEmail != null && etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
            String password = etPassword != null && etPassword.getText() != null ? etPassword.getText().toString().trim() : "";

            if (TextUtils.isEmpty(email) || TextUtils.isEmpty(password)) {
                navigateToHome();
                return;
            }

            mAuth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener(this, task -> {
                        if (task.isSuccessful()) {
                            Toast.makeText(loginPage.this, "Authentication Successful.", Toast.LENGTH_SHORT).show();
                            navigateToHome();
                        } else {
                            mAuth.createUserWithEmailAndPassword(email, password)
                                    .addOnCompleteListener(regTask -> {
                                        if (regTask.isSuccessful()) {
                                            Toast.makeText(loginPage.this, "Account Created & Logged In.", Toast.LENGTH_SHORT).show();
                                            navigateToHome();
                                        } else {
                                            Toast.makeText(loginPage.this, "Authentication failed: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                                            navigateToHome();
                                        }
                                    });
                        }
                    });
        });

        // Register link -> opens Register activity
        TextView registerLink = findViewById(R.id.registrer_link);
        registerLink.setOnClickListener(view -> {
            Intent intent = new Intent(loginPage.this, Register.class);
            startActivity(intent);
        });

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void navigateToHome() {
        Intent intent = new Intent(loginPage.this, MainActivity.class);
        startActivity(intent);
        finish();
    }
}
