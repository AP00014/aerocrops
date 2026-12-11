package com.example.aerocrops.home;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.aerocrops.scanner.ScannerActivity;
import com.google.android.material.card.MaterialCardView;
import com.example.aerocrops.R;
import com.example.aerocrops.home.NotchedBottomNavBackground;

public class MainActivity extends AppCompatActivity {

    private boolean isDroneSurveyMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // System bar insets handling for edge-to-edge design
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        setupDashboardInteractions();
        setupModeSwitching();

        View bottomNav = findViewById(R.id.bottom_nav_bar);
        if (bottomNav != null) {
            bottomNav.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            bottomNav.setBackground(new NotchedBottomNavBackground(this));
        }

        View fabScan = findViewById(R.id.fab_scan);
        if (fabScan != null) {
            fabScan.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, ScannerActivity.class);
                startActivity(intent);
            });
        }
    }

    private void setupDashboardInteractions() {
        // Welcome message timer to disappear after 3.5 seconds on app start/restart
        View layoutWelcome = findViewById(R.id.layout_welcome);
        if (layoutWelcome != null) {
            layoutWelcome.postDelayed(() -> {
                layoutWelcome.animate()
                        .alpha(0f)
                        .setDuration(500)
                        .withEndAction(() -> layoutWelcome.setVisibility(View.GONE))
                        .start();
            }, 3500); // 3.5 seconds
        }
    }

    private void setupModeSwitching() {
        View cardDrone = findViewById(R.id.card_mode_drone);
        View cardLeaf = findViewById(R.id.card_mode_leaf);

        if (cardDrone != null) {
            cardDrone.setOnClickListener(v -> {
                if (!isDroneSurveyMode) {
                    switchMode(true);
                }
            });
        }

        if (cardLeaf != null) {
            cardLeaf.setOnClickListener(v -> {
                if (isDroneSurveyMode) {
                    switchMode(false);
                }
            });
        }

        updateModeUI(false);
    }

    private void switchMode(boolean toDroneSurvey) {
        if (isDroneSurveyMode == toDroneSurvey) return;
        isDroneSurveyMode = toDroneSurvey;

        View cardLeafFeature = findViewById(R.id.card_leaf_feature);
        View cardDroneFeature = findViewById(R.id.card_drone_feature);
        View layoutLeafStatus = findViewById(R.id.layout_leaf_status);
        View layoutDroneStatus = findViewById(R.id.layout_drone_status);
        View layoutLeafScans = findViewById(R.id.layout_leaf_scans);
        View layoutDroneScans = findViewById(R.id.layout_drone_scans);

        // Directional horizontal slide animations (coming in/out from left and right)
        float slideOutDelta = toDroneSurvey ? -80f : 80f;
        float slideInDelta = toDroneSurvey ? 80f : -80f;

        View activeOldFeature = toDroneSurvey ? cardLeafFeature : cardDroneFeature;
        View activeOldStatus = toDroneSurvey ? layoutLeafStatus : layoutDroneStatus;
        View activeOldScans = toDroneSurvey ? layoutLeafScans : layoutDroneScans;

        View activeNewFeature = toDroneSurvey ? cardDroneFeature : cardLeafFeature;
        View activeNewStatus = toDroneSurvey ? layoutDroneStatus : layoutLeafStatus;
        View activeNewScans = toDroneSurvey ? layoutDroneScans : layoutLeafScans;

        if (activeOldFeature != null) {
            activeOldFeature.animate()
                    .alpha(0f)
                    .translationX(slideOutDelta)
                    .setDuration(160)
                    .withEndAction(() -> {
                        updateModeUI(toDroneSurvey);

                        if (activeNewFeature != null) {
                            activeNewFeature.setAlpha(0f);
                            activeNewFeature.setTranslationX(slideInDelta);
                            activeNewFeature.animate().alpha(1f).translationX(0f).setDuration(220).start();
                        }
                        if (activeNewStatus != null) {
                            activeNewStatus.setAlpha(0f);
                            activeNewStatus.setTranslationX(slideInDelta);
                            activeNewStatus.animate().alpha(1f).translationX(0f).setDuration(220).start();
                        }
                        if (activeNewScans != null) {
                            activeNewScans.setAlpha(0f);
                            activeNewScans.setTranslationX(slideInDelta);
                            activeNewScans.animate().alpha(1f).translationX(0f).setDuration(220).start();
                        }
                    })
                    .start();
        }

        if (activeOldStatus != null) {
            activeOldStatus.animate().alpha(0f).translationX(slideOutDelta).setDuration(160).start();
        }
        if (activeOldScans != null) {
            activeOldScans.animate().alpha(0f).translationX(slideOutDelta).setDuration(160).start();
        }
    }

    private void updateModeUI(boolean toDroneSurvey) {
        MaterialCardView cardDrone = findViewById(R.id.card_mode_drone);
        MaterialCardView cardLeaf = findViewById(R.id.card_mode_leaf);
        View dotDrone = findViewById(R.id.dot_drone_active);
        View dotLeaf = findViewById(R.id.dot_leaf_active);
        View cardLeafFeature = findViewById(R.id.card_leaf_feature);
        View cardDroneFeature = findViewById(R.id.card_drone_feature);
        View layoutLeafStatus = findViewById(R.id.layout_leaf_status);
        View layoutDroneStatus = findViewById(R.id.layout_drone_status);
        View layoutLeafScans = findViewById(R.id.layout_leaf_scans);
        View layoutDroneScans = findViewById(R.id.layout_drone_scans);

        float density = getResources().getDisplayMetrics().density;

        if (toDroneSurvey) {
            if (cardDrone != null) cardDrone.setStrokeWidth((int)(2.5f * density));
            if (cardLeaf != null) cardLeaf.setStrokeWidth(0);
            if (dotDrone != null) dotDrone.setVisibility(View.VISIBLE);
            if (dotLeaf != null) dotLeaf.setVisibility(View.GONE);
            if (cardLeafFeature != null) cardLeafFeature.setVisibility(View.GONE);
            if (cardDroneFeature != null) cardDroneFeature.setVisibility(View.VISIBLE);
            if (layoutLeafStatus != null) layoutLeafStatus.setVisibility(View.GONE);
            if (layoutDroneStatus != null) layoutDroneStatus.setVisibility(View.VISIBLE);
            if (layoutLeafScans != null) layoutLeafScans.setVisibility(View.GONE);
            if (layoutDroneScans != null) layoutDroneScans.setVisibility(View.VISIBLE);
        } else {
            if (cardDrone != null) cardDrone.setStrokeWidth(0);
            if (cardLeaf != null) cardLeaf.setStrokeWidth((int)(2.5f * density));
            if (dotDrone != null) dotDrone.setVisibility(View.GONE);
            if (dotLeaf != null) dotLeaf.setVisibility(View.VISIBLE);
            if (cardLeafFeature != null) cardLeafFeature.setVisibility(View.VISIBLE);
            if (cardDroneFeature != null) cardDroneFeature.setVisibility(View.GONE);
            if (layoutLeafStatus != null) layoutLeafStatus.setVisibility(View.VISIBLE);
            if (layoutDroneStatus != null) layoutDroneStatus.setVisibility(View.GONE);
            if (layoutLeafScans != null) layoutLeafScans.setVisibility(View.VISIBLE);
            if (layoutDroneScans != null) layoutDroneScans.setVisibility(View.GONE);
        }

        if (cardLeafFeature != null) { cardLeafFeature.setAlpha(1f); cardLeafFeature.setTranslationX(0f); cardLeafFeature.setTranslationY(0f); }
        if (cardDroneFeature != null) { cardDroneFeature.setAlpha(1f); cardDroneFeature.setTranslationX(0f); cardDroneFeature.setTranslationY(0f); }
        if (layoutLeafStatus != null) { layoutLeafStatus.setAlpha(1f); layoutLeafStatus.setTranslationX(0f); layoutLeafStatus.setTranslationY(0f); }
        if (layoutDroneStatus != null) { layoutDroneStatus.setAlpha(1f); layoutDroneStatus.setTranslationX(0f); layoutDroneStatus.setTranslationY(0f); }
        if (layoutLeafScans != null) { layoutLeafScans.setAlpha(1f); layoutLeafScans.setTranslationX(0f); layoutLeafScans.setTranslationY(0f); }
        if (layoutDroneScans != null) { layoutDroneScans.setAlpha(1f); layoutDroneScans.setTranslationX(0f); layoutDroneScans.setTranslationY(0f); }
    }
}
