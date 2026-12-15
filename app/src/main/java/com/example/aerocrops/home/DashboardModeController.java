package com.example.aerocrops.home;

import android.app.Activity;
import android.view.View;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.google.android.material.card.MaterialCardView;

/**
 * Controls animated switching between Leaf Camera and Drone Survey dashboard modes.
 */
public final class DashboardModeController {

    private final Activity activity;
    private final MaterialCardView cardDrone;
    private final MaterialCardView cardLeaf;
    private final View dotDrone;
    private final View dotLeaf;
    private final View layoutLeafStatus;
    private final View layoutDroneStatus;
    private final View layoutLeafScans;
    private final View layoutDroneScans;

    private boolean isDroneSurveyMode = false;

    public DashboardModeController(@NonNull Activity activity) {
        this.activity = activity;
        cardDrone = activity.findViewById(R.id.card_mode_drone);
        cardLeaf = activity.findViewById(R.id.card_mode_leaf);
        dotDrone = activity.findViewById(R.id.dot_drone_active);
        dotLeaf = activity.findViewById(R.id.dot_leaf_active);
        layoutLeafStatus = activity.findViewById(R.id.layout_leaf_status);
        layoutDroneStatus = activity.findViewById(R.id.layout_drone_status);
        layoutLeafScans = activity.findViewById(R.id.layout_leaf_scans);
        layoutDroneScans = activity.findViewById(R.id.layout_drone_scans);
    }

    public void attach() {
        if (cardDrone != null) {
            cardDrone.setOnClickListener(v -> {
                if (!isDroneSurveyMode) switchMode(true);
            });
        }
        if (cardLeaf != null) {
            cardLeaf.setOnClickListener(v -> {
                if (isDroneSurveyMode) switchMode(false);
            });
        }
        applyModeState(false);
    }

    private void switchMode(boolean toDroneSurvey) {
        if (isDroneSurveyMode == toDroneSurvey) return;
        isDroneSurveyMode = toDroneSurvey;

        float slideOutDelta = toDroneSurvey ? -80f : 80f;
        float slideInDelta = toDroneSurvey ? 80f : -80f;

        View activeOldStatus = toDroneSurvey ? layoutLeafStatus : layoutDroneStatus;
        View activeOldScans = toDroneSurvey ? layoutLeafScans : layoutDroneScans;
        View activeNewStatus = toDroneSurvey ? layoutDroneStatus : layoutLeafStatus;
        View activeNewScans = toDroneSurvey ? layoutDroneScans : layoutLeafScans;

        if (activeOldStatus != null) {
            activeOldStatus.animate()
                    .alpha(0f)
                    .translationX(slideOutDelta)
                    .setDuration(160)
                    .withEndAction(() -> {
                        applyModeState(toDroneSurvey);
                        animateIn(activeNewStatus, slideInDelta);
                        animateIn(activeNewScans, slideInDelta);
                    })
                    .start();
        } else {
            applyModeState(toDroneSurvey);
        }

        if (activeOldScans != null) {
            activeOldScans.animate().alpha(0f).translationX(slideOutDelta).setDuration(160).start();
        }
    }

    private void animateIn(View view, float startOffsetX) {
        if (view == null) return;
        view.setAlpha(0f);
        view.setTranslationX(startOffsetX);
        view.animate().alpha(1f).translationX(0f).setDuration(220).start();
    }

    private void applyModeState(boolean toDroneSurvey) {
        float density = activity.getResources().getDisplayMetrics().density;
        int strokePx = (int) (2.5f * density);

        if (cardDrone != null) cardDrone.setStrokeWidth(toDroneSurvey ? strokePx : 0);
        if (cardLeaf != null) cardLeaf.setStrokeWidth(toDroneSurvey ? 0 : strokePx);
        if (dotDrone != null) dotDrone.setVisibility(toDroneSurvey ? View.VISIBLE : View.GONE);
        if (dotLeaf != null) dotLeaf.setVisibility(toDroneSurvey ? View.GONE : View.VISIBLE);
        if (layoutLeafStatus != null) layoutLeafStatus.setVisibility(toDroneSurvey ? View.GONE : View.VISIBLE);
        if (layoutDroneStatus != null) layoutDroneStatus.setVisibility(toDroneSurvey ? View.VISIBLE : View.GONE);
        if (layoutLeafScans != null) layoutLeafScans.setVisibility(toDroneSurvey ? View.GONE : View.VISIBLE);
        if (layoutDroneScans != null) layoutDroneScans.setVisibility(toDroneSurvey ? View.VISIBLE : View.GONE);

        resetTransform(layoutLeafStatus);
        resetTransform(layoutDroneStatus);
        resetTransform(layoutLeafScans);
        resetTransform(layoutDroneScans);
    }

    private void resetTransform(View view) {
        if (view == null) return;
        view.setAlpha(1f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
    }
}
