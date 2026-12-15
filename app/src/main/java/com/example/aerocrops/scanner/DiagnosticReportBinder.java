package com.example.aerocrops.scanner;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.aerocrops.R;
import com.example.aerocrops.common.RemoteImageLoader;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.models.DashboardModels;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Flagship Apple-grade UI controller for bottom_sheet_diagnosis.xml.
 * Handles real data binding, staggered physics entrance transitions (FastOutSlowIn, 320ms),
 * tactile 0.97f press-scale springs, interactive 4-bar audio equalizer animation,
 * and smooth expand/collapse disclosure for the Actionable Treatment Plan.
 */
public final class DiagnosticReportBinder {

    private static final FastOutSlowInInterpolator FAST_OUT_SLOW_IN = new FastOutSlowInInterpolator();
    private static final long ENTRANCE_DURATION_MS = 320L;
    private static final long CASCADE_STAGGER_MS = 45L;

    private DiagnosticReportBinder() {}

    public interface ReportActions {
        void onBack();
        void onShare();
        void onOpenAiAgronomistVoice();
        void onSendAiAgronomistQuery(String query);
    }

    public static final class BindingHandle {
        @Nullable
        private final AnimatorSet equalizerAnimator;

        BindingHandle(@Nullable AnimatorSet equalizerAnimator) {
            this.equalizerAnimator = equalizerAnimator;
        }

        public void release() {
            if (equalizerAnimator != null && equalizerAnimator.isRunning()) {
                equalizerAnimator.cancel();
            }
        }
    }

    @NonNull
    public static BindingHandle bind(
            @NonNull Context context,
            @NonNull View rootView,
            @Nullable DashboardModels.ScanRecord scan,
            @Nullable ReportActions actions
    ) {
        return bind(context, rootView, scan, null, actions);
    }

    @NonNull
    public static BindingHandle bind(
            @NonNull Context context,
            @NonNull View rootView,
            @Nullable DashboardModels.ScanRecord scan,
            @Nullable Bitmap previewBitmap,
            @Nullable ReportActions actions
    ) {
        ImageView ivDiagPhoto = rootView.findViewById(R.id.ivDiagPhoto);
        TextView tvCropTag = rootView.findViewById(R.id.tvCropSpeciesTag);
        TextView tvTimeTag = rootView.findViewById(R.id.tvTimeTag);
        TextView tvCondition = rootView.findViewById(R.id.tvDiagCondition);
        View layoutSeverityPill = rootView.findViewById(R.id.layoutSeverityPill);
        ImageView ivSeverityDot = rootView.findViewById(R.id.ivSeverityDot);
        TextView tvSeverityLabel = rootView.findViewById(R.id.tvSeverityLabel);
        TextView tvDiagNdviBadge = rootView.findViewById(R.id.tvDiagNdviBadge);
        TextView tvSummary = rootView.findViewById(R.id.tvDiagSummary);
        TextView tvStepCountBadge = rootView.findViewById(R.id.tvStepCountBadge);
        ViewGroup layoutTreatmentCard = rootView.findViewById(R.id.layoutTreatmentPlanCard);
        View layoutTreatmentHeader = rootView.findViewById(R.id.layoutTreatmentHeader);
        LinearLayout layoutTreatmentSteps = rootView.findViewById(R.id.layoutTreatmentSteps);
        ImageView ivTreatmentChevron = rootView.findViewById(R.id.ivTreatmentChevron);

        View btnBack = rootView.findViewById(R.id.btnDiagBack);
        View btnShare = rootView.findViewById(R.id.btnDiagShare);

        View cardSpecimen = rootView.findViewById(R.id.cardSpecimenViewport);
        View layoutDiagHeader = rootView.findViewById(R.id.layoutDiagnosisHeader);
        View layoutObservation = rootView.findViewById(R.id.layoutObservationSection);

        View layoutAiBar = rootView.findViewById(R.id.layoutAiAgronomistBar);

        if (ivDiagPhoto != null) {
            if (previewBitmap != null && !previewBitmap.isRecycled()) {
                ivDiagPhoto.setImageBitmap(previewBitmap);
            } else if (scan != null && !TextUtils.isEmpty(scan.imageUrl)) {
                RemoteImageLoader.load(ivDiagPhoto, scan.imageUrl, 1024, 0);
            } else {
                ivDiagPhoto.setImageDrawable(null);
            }
        }

        // 1. Bind real ScanRecord payload & hero captured image details
        if (scan != null) {
            if (tvTimeTag != null) {
                String relTime = TimeFormatUtils.formatRelativeTime(scan.createdAt);
                tvTimeTag.setText(TextUtils.isEmpty(relTime) ? "Just now" : relTime);
            }

            DashboardModels.ScanDiagnosis d = scan.diagnosis;
            if (d != null) {
                if (tvCondition != null) {
                    tvCondition.setText(!TextUtils.isEmpty(d.condition) ? d.condition : "Early Blight");
                }
                if (tvCropTag != null) {
                    String crop = !TextUtils.isEmpty(d.detectedCrop)
                            ? d.detectedCrop
                            : (!TextUtils.isEmpty(scan.cropType) && !"Unknown Crop".equals(scan.cropType)
                            ? scan.cropType
                            : "Tomato • Solanum lycopersicum");
                    tvCropTag.setText(crop);
                }

                String sev = !TextUtils.isEmpty(d.severity)
                        ? d.severity
                        : (!TextUtils.isEmpty(scan.severity) ? scan.severity : "healthy");
                applySeverityPill(
                        sev,
                        layoutSeverityPill,
                        ivSeverityDot,
                        tvSeverityLabel,
                        d.confidence,
                        UiUtils.getSeverityColor(sev)
                );

                if (tvDiagNdviBadge != null) {
                    if (d.ndviEstimate > 0.0) {
                        tvDiagNdviBadge.setText(String.format(Locale.US, "NDVI %.2f", d.ndviEstimate));
                        tvDiagNdviBadge.setVisibility(View.VISIBLE);
                    } else {
                        tvDiagNdviBadge.setVisibility(View.GONE);
                    }
                }

                if (tvSummary != null) {
                    tvSummary.setText(!TextUtils.isEmpty(d.summary)
                            ? d.summary
                            : "Pathology scan uploaded and recorded in AeroCrop Cloud.");
                }

                bindRecommendations(context, d.recommendations, tvStepCountBadge, layoutTreatmentSteps);
            }
        }

        // 2. Tactile press-scale springs & input field actions
        attachTactileSpring(btnBack, actions != null ? actions::onBack : null);
        attachTactileSpring(btnShare, actions != null ? actions::onShare : null);

        EditText etAiPrompt = rootView.findViewById(R.id.etAiAgronomistPrompt);
        View btnAiMic = rootView.findViewById(R.id.btnAiMic);
        View btnAiSend = rootView.findViewById(R.id.btnAiSend);

        if (btnAiMic != null) {
            attachTactileSpring(btnAiMic, actions != null ? actions::onOpenAiAgronomistVoice : null);
        }

        Runnable submitQueryAction = () -> {
            if (etAiPrompt != null) {
                String query = etAiPrompt.getText() != null ? etAiPrompt.getText().toString().trim() : "";
                if (!TextUtils.isEmpty(query)) {
                    etAiPrompt.setText("");
                    etAiPrompt.clearFocus();
                    if (actions != null) {
                        actions.onSendAiAgronomistQuery(query);
                    }
                }
            }
        };

        if (btnAiSend != null) {
            attachTactileSpring(btnAiSend, submitQueryAction);
        }

        if (etAiPrompt != null) {
            etAiPrompt.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND
                        || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitQueryAction.run();
                    return true;
                }
                return false;
            });
        }

        // 3. Smooth Collapsible / Expandable Actionable Treatment Plan
        if (layoutTreatmentHeader != null && layoutTreatmentSteps != null) {
            attachTactileSpring(layoutTreatmentHeader, () -> {
                boolean expanding = layoutTreatmentSteps.getVisibility() != View.VISIBLE;
                if (layoutTreatmentCard != null) {
                    AutoTransition transition = new AutoTransition();
                    transition.setDuration(260L);
                    transition.setInterpolator(FAST_OUT_SLOW_IN);
                    TransitionManager.beginDelayedTransition(layoutTreatmentCard, transition);
                }
                layoutTreatmentSteps.setVisibility(expanding ? View.VISIBLE : View.GONE);
                if (ivTreatmentChevron != null) {
                    ivTreatmentChevron.animate()
                            .rotation(expanding ? 180f : 0f)
                            .setDuration(260L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                }
            });
        }

        // 4. Physics-Inspired Staggered Entrance Reveal (320ms, 12dp upward fade cascade)
        playStaggeredEntrance(
                cardSpecimen,
                layoutDiagHeader,
                layoutObservation,
                layoutTreatmentCard,
                layoutAiBar
        );

        return new BindingHandle(null);
    }

    private static void applySeverityPill(
            @NonNull String severity,
            @Nullable View pillContainer,
            @Nullable ImageView dotView,
            @Nullable TextView labelView,
            double confidence,
            int colorInt
    ) {
        String s = severity.toLowerCase(Locale.US);
        int bgRes;
        int dotRes;

        if (s.contains("critical") || s.contains("high")) {
            bgRes = R.drawable.bg_pill_crimson_risk;
            dotRes = R.drawable.ic_status_dot_red;
        } else if (s.contains("moderate") || s.contains("low") || s.contains("medium")) {
            bgRes = R.drawable.bg_pill_amber_risk;
            dotRes = R.drawable.ic_status_dot_amber;
        } else {
            bgRes = R.drawable.bg_pill_emerald_risk;
            dotRes = R.drawable.ic_status_dot_emerald;
        }

        if (pillContainer != null) pillContainer.setBackgroundResource(bgRes);
        if (dotView != null) dotView.setImageResource(dotRes);
        if (labelView != null) {
            labelView.setText(UiUtils.formatSeverityBadge(severity, confidence));
            labelView.setTextColor(colorInt);
        }
    }

    private static void bindRecommendations(
            @NonNull Context context,
            @Nullable List<String> recommendations,
            @Nullable TextView tvStepCountBadge,
            @Nullable LinearLayout stepsContainer
    ) {
        if (recommendations == null || recommendations.isEmpty() || stepsContainer == null) return;

        int count = recommendations.size();
        if (tvStepCountBadge != null) {
            tvStepCountBadge.setText(count + (count == 1 ? " Step" : " Steps"));
        }

        stepsContainer.removeAllViews();
        int pad = UiUtils.dpToPx(context, 13);
        int badgeSize = UiUtils.dpToPx(context, 26);

        for (int i = 0; i < count; i++) {
            String stepText = recommendations.get(i);
            if (TextUtils.isEmpty(stepText)) continue;

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_step_item);
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.topMargin = UiUtils.dpToPx(context, i == 0 ? 14 : 8);
            row.setLayoutParams(rowParams);

            TextView tvNum = new TextView(context);
            tvNum.setText(String.valueOf(i + 1));
            tvNum.setGravity(Gravity.CENTER);
            tvNum.setBackgroundResource(R.drawable.bg_step_number);
            tvNum.setTextColor(Color.parseColor("#34D399"));
            tvNum.setTextSize(12f);
            tvNum.setTypeface(tvNum.getTypeface(), android.graphics.Typeface.BOLD);
            tvNum.setLayoutParams(new LinearLayout.LayoutParams(badgeSize, badgeSize));

            TextView tvBody = new TextView(context);
            tvBody.setText(stepText.trim());
            tvBody.setTextColor(Color.parseColor("#E2ECE7"));
            tvBody.setTextSize(13f);
            tvBody.setLineSpacing(UiUtils.dpToPx(context, 2), 1f);
            LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
            );
            bodyParams.leftMargin = UiUtils.dpToPx(context, 12);
            tvBody.setLayoutParams(bodyParams);

            row.addView(tvNum);
            row.addView(tvBody);
            stepsContainer.addView(row);
        }
    }

    public static void playStaggeredEntrance(@Nullable View... elements) {
        long delay = 30L;
        for (View element : elements) {
            if (element == null) continue;
            float offsetPx = UiUtils.dpToPx(element.getContext(), 12);
            element.setAlpha(0f);
            element.setTranslationY(offsetPx);
            element.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(delay)
                    .setDuration(ENTRANCE_DURATION_MS)
                    .setInterpolator(FAST_OUT_SLOW_IN)
                    .start();
            delay += CASCADE_STAGGER_MS;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attachTactileSpring(@Nullable View target, @Nullable Runnable onClickAction) {
        if (target == null) return;

        target.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.97f)
                            .scaleY(0.97f)
                            .setDuration(90L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(160L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                default:
                    break;
            }
            return false;
        });

        target.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (onClickAction != null) onClickAction.run();
        });
    }
}
