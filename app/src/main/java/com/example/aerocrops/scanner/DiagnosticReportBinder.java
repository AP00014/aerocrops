package com.example.aerocrops.scanner;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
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
import android.widget.Toast;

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

import java.util.List;
import java.util.Locale;

/**
 * Live UI & Audio controller for bottom_sheet_diagnosis.xml.
 * Binds real Gemini/Spectral CV scan data with zero placeholders, real TextToSpeech audio
 * breakdown with live 4-bar equalizer animation, dynamic treatment plan steps, and tactile motion.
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
        private final AudioBreakdownController audioController;

        BindingHandle(@Nullable AudioBreakdownController audioController) {
            this.audioController = audioController;
        }

        public void release() {
            if (audioController != null) {
                audioController.release();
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
        TextView tvPathogen = rootView.findViewById(R.id.tvDiagPathogen);
        View layoutSeverityPill = rootView.findViewById(R.id.layoutSeverityPill);
        ImageView ivSeverityDot = rootView.findViewById(R.id.ivSeverityDot);
        TextView tvSeverityLabel = rootView.findViewById(R.id.tvSeverityLabel);
        TextView tvDiagNdviBadge = rootView.findViewById(R.id.tvDiagNdviBadge);
        TextView tvDiagAffectedBadge = rootView.findViewById(R.id.tvDiagAffectedBadge);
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
        View layoutAudioCard = rootView.findViewById(R.id.layoutAudioPlayerCard);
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

        // 1. Bind real ScanRecord payload (no hardcoded disease/crop placeholders)
        if (scan != null) {
            if (tvTimeTag != null) {
                String relTime = TimeFormatUtils.formatRelativeTime(scan.createdAt);
                tvTimeTag.setText(TextUtils.isEmpty(relTime) ? "Just now" : relTime);
            }

            DashboardModels.ScanDiagnosis d = scan.diagnosis;
            String crop = resolveCropLabel(scan);
            if (tvCropTag != null) {
                tvCropTag.setText(crop);
            }

            if (d != null) {
                if (tvCondition != null) {
                    tvCondition.setText(!TextUtils.isEmpty(d.condition) ? d.condition.trim() : "Pathology Analysis Complete");
                }

                if (tvPathogen != null) {
                    if (!TextUtils.isEmpty(d.pathogen) && !"null".equalsIgnoreCase(d.pathogen.trim())) {
                        tvPathogen.setText(d.pathogen.trim());
                        tvPathogen.setVisibility(View.VISIBLE);
                    } else {
                        tvPathogen.setVisibility(View.GONE);
                    }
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

                if (tvDiagAffectedBadge != null) {
                    double affected = resolveAffectedArea(d);
                    if (affected >= 1.0 && !"healthy".equalsIgnoreCase(sev)) {
                        tvDiagAffectedBadge.setText(Math.round(affected) + "% Affected");
                        tvDiagAffectedBadge.setVisibility(View.VISIBLE);
                    } else {
                        tvDiagAffectedBadge.setVisibility(View.GONE);
                    }
                }

                if (tvSummary != null) {
                    tvSummary.setText(!TextUtils.isEmpty(d.summary)
                            ? d.summary.trim()
                            : "Scan recorded in AeroCrop Cloud.");
                }

                bindRecommendations(context, d.recommendations, layoutTreatmentCard, tvStepCountBadge, layoutTreatmentSteps);
            } else {
                if (tvCondition != null) tvCondition.setText("Leaf Scan Recorded");
                if (tvPathogen != null) tvPathogen.setVisibility(View.GONE);
                if (layoutSeverityPill != null) layoutSeverityPill.setVisibility(View.GONE);
                if (tvDiagNdviBadge != null) tvDiagNdviBadge.setVisibility(View.GONE);
                if (tvDiagAffectedBadge != null) tvDiagAffectedBadge.setVisibility(View.GONE);
                if (tvSummary != null) {
                    tvSummary.setText(!TextUtils.isEmpty(scan.notes) ? scan.notes.trim() : "No diagnostic notes available.");
                }
                if (layoutTreatmentCard != null) layoutTreatmentCard.setVisibility(View.GONE);
            }
        }

        // 2. Real Text-to-Speech Audio Breakdown Player + Animated 4-Bar Equalizer
        AudioBreakdownController audioController = null;
        if (layoutAudioCard != null && scan != null) {
            audioController = new AudioBreakdownController(context, rootView, buildSpokenBreakdown(scan));
        }

        // 3. Tactile press-scale springs & input field actions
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
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitQueryAction.run();
                    return true;
                }
                return false;
            });
        }

        // 4. Smooth Collapsible / Expandable Actionable Treatment Plan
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

        // 5. Physics-Inspired Staggered Entrance Reveal
        playStaggeredEntrance(
                cardSpecimen,
                layoutDiagHeader,
                layoutAudioCard,
                layoutObservation,
                layoutTreatmentCard,
                layoutAiBar
        );

        return new BindingHandle(audioController);
    }

    @NonNull
    public static String buildShareText(@Nullable DashboardModels.ScanRecord scan) {
        if (scan == null) return "AeroCrop Diagnostic Report";
        StringBuilder sb = new StringBuilder();
        sb.append("AeroCrop Leaf Diagnostic Report\n");
        sb.append("Crop: ").append(resolveCropLabel(scan)).append("\n");
        if (!TextUtils.isEmpty(scan.sectorName)) {
            sb.append("Sector: ").append(scan.sectorName).append("\n");
        }
        DashboardModels.ScanDiagnosis d = scan.diagnosis;
        if (d != null) {
            if (!TextUtils.isEmpty(d.condition)) {
                sb.append("Condition: ").append(d.condition).append("\n");
            }
            if (!TextUtils.isEmpty(d.pathogen) && !"null".equalsIgnoreCase(d.pathogen)) {
                sb.append("Pathogen: ").append(d.pathogen).append("\n");
            }
            if (!TextUtils.isEmpty(d.severity)) {
                sb.append("Severity: ").append(UiUtils.formatSeverityBadge(d.severity, d.confidence)).append("\n");
            }
            if (d.ndviEstimate > 0) {
                sb.append("Estimated NDVI: ").append(String.format(Locale.US, "%.2f", d.ndviEstimate)).append("\n");
            }
            if (!TextUtils.isEmpty(d.summary)) {
                sb.append("\nObservation:\n").append(d.summary).append("\n");
            }
            if (d.recommendations != null && !d.recommendations.isEmpty()) {
                sb.append("\nTreatment Plan:\n");
                for (int i = 0; i < d.recommendations.size(); i++) {
                    sb.append(i + 1).append(". ").append(d.recommendations.get(i)).append("\n");
                }
            }
        }
        return sb.toString().trim();
    }

    @NonNull
    private static String buildSpokenBreakdown(@NonNull DashboardModels.ScanRecord scan) {
        StringBuilder speech = new StringBuilder();
        String crop = resolveCropLabel(scan);
        DashboardModels.ScanDiagnosis d = scan.diagnosis;
        if (d == null) {
            return "Leaf scan recorded for " + crop + ".";
        }

        speech.append("Diagnosis for ").append(crop).append(". ");
        if (!TextUtils.isEmpty(d.condition)) {
            speech.append(d.condition).append(". ");
        }
        if (!TextUtils.isEmpty(d.pathogen) && !"null".equalsIgnoreCase(d.pathogen)) {
            speech.append("Suspected cause: ").append(d.pathogen).append(". ");
        }
        if (!TextUtils.isEmpty(d.summary)) {
            speech.append(d.summary).append(" ");
        }
        if (d.recommendations != null && !d.recommendations.isEmpty()) {
            speech.append("Recommended actions. ");
            for (int i = 0; i < d.recommendations.size(); i++) {
                String step = d.recommendations.get(i);
                if (!TextUtils.isEmpty(step)) {
                    speech.append("Step ").append(i + 1).append(": ").append(step).append(". ");
                }
            }
        }
        return speech.toString().trim();
    }

    @NonNull
    private static String resolveCropLabel(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis != null
                && !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                && !"Unknown".equalsIgnoreCase(scan.diagnosis.detectedCrop)
                && !"Unknown Crop".equalsIgnoreCase(scan.diagnosis.detectedCrop)) {
            return scan.diagnosis.detectedCrop.trim();
        }
        if (!TextUtils.isEmpty(scan.cropType)
                && !"Unknown".equalsIgnoreCase(scan.cropType)
                && !"Unknown Crop".equalsIgnoreCase(scan.cropType)) {
            return scan.cropType.trim();
        }
        return "Leaf Specimen";
    }

    private static double resolveAffectedArea(@NonNull DashboardModels.ScanDiagnosis d) {
        if (d.affectedAreaPercent != null && d.affectedAreaPercent > 0) {
            return d.affectedAreaPercent;
        }
        if (d.visualMetrics != null) {
            return d.visualMetrics.lesionPercent + d.visualMetrics.chlorosisPercent;
        }
        return 0.0;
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

        if (pillContainer != null) {
            pillContainer.setVisibility(View.VISIBLE);
            pillContainer.setBackgroundResource(bgRes);
        }
        if (dotView != null) dotView.setImageResource(dotRes);
        if (labelView != null) {
            labelView.setText(UiUtils.formatSeverityBadge(severity, confidence));
            labelView.setTextColor(colorInt);
        }
    }

    private static void bindRecommendations(
            @NonNull Context context,
            @Nullable List<String> recommendations,
            @Nullable ViewGroup treatmentCard,
            @Nullable TextView tvStepCountBadge,
            @Nullable LinearLayout stepsContainer
    ) {
        if (stepsContainer == null) return;
        stepsContainer.removeAllViews();

        if (recommendations == null || recommendations.isEmpty()) {
            if (treatmentCard != null) treatmentCard.setVisibility(View.GONE);
            return;
        }

        if (treatmentCard != null) treatmentCard.setVisibility(View.VISIBLE);

        int pad = UiUtils.dpToPx(context, 13);
        int badgeSize = UiUtils.dpToPx(context, 26);
        int rendered = 0;

        for (String rawStep : recommendations) {
            if (TextUtils.isEmpty(rawStep)) continue;
            String stepText = rawStep.trim();
            if (stepText.isEmpty()) continue;

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_step_item);
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.topMargin = UiUtils.dpToPx(context, rendered == 0 ? 14 : 8);
            row.setLayoutParams(rowParams);

            TextView tvNum = new TextView(context);
            tvNum.setText(String.valueOf(rendered + 1));
            tvNum.setGravity(Gravity.CENTER);
            tvNum.setBackgroundResource(R.drawable.bg_step_number);
            tvNum.setTextColor(Color.parseColor("#34D399"));
            tvNum.setTextSize(12f);
            tvNum.setTypeface(tvNum.getTypeface(), android.graphics.Typeface.BOLD);
            tvNum.setLayoutParams(new LinearLayout.LayoutParams(badgeSize, badgeSize));

            TextView tvBody = new TextView(context);
            tvBody.setText(stepText);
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
            rendered++;
        }

        if (rendered == 0 && treatmentCard != null) {
            treatmentCard.setVisibility(View.GONE);
            return;
        }
        if (tvStepCountBadge != null) {
            tvStepCountBadge.setText(rendered + (rendered == 1 ? " Step" : " Steps"));
        }
    }

    public static void playStaggeredEntrance(@Nullable View... elements) {
        long delay = 30L;
        for (View element : elements) {
            if (element == null || element.getVisibility() != View.VISIBLE) continue;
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

    /**
     * Real Android TextToSpeech playback controller with live 4-bar equalizer animation.
     */
    private static final class AudioBreakdownController {
        private final Context appContext;
        private final Handler mainHandler = new Handler(Looper.getMainLooper());
        private final String spokenScript;
        private final TextView tvStatus;
        private final ImageView ivPlayIcon;
        private final View[] eqBars;

        private TextToSpeech tts;
        private AnimatorSet eqAnimator;
        private boolean ttsReady = false;
        private boolean pendingPlay = false;
        private boolean isPlaying = false;
        private boolean released = false;

        AudioBreakdownController(@NonNull Context context, @NonNull View rootView, @NonNull String script) {
            this.appContext = context.getApplicationContext();
            this.spokenScript = script;
            View audioCard = rootView.findViewById(R.id.layoutAudioPlayerCard);
            this.tvStatus = rootView.findViewById(R.id.tvAudioPlayerStatus);
            this.ivPlayIcon = rootView.findViewById(R.id.ivAudioPlayIcon);
            this.eqBars = new View[]{
                    rootView.findViewById(R.id.eqBar1),
                    rootView.findViewById(R.id.eqBar2),
                    rootView.findViewById(R.id.eqBar3),
                    rootView.findViewById(R.id.eqBar4)
            };

            initTts();
            attachTactileSpring(audioCard, this::togglePlayback);
        }

        private void initTts() {
            tts = new TextToSpeech(appContext, status -> {
                if (released) return;
                if (status == TextToSpeech.SUCCESS) {
                    int langResult = tts.setLanguage(Locale.US);
                    ttsReady = langResult != TextToSpeech.LANG_MISSING_DATA
                            && langResult != TextToSpeech.LANG_NOT_SUPPORTED;
                    tts.setSpeechRate(0.98f);
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            mainHandler.post(() -> setPlayingUi(true, "Speaking diagnosis & treatment..."));
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            mainHandler.post(() -> setPlayingUi(false, "Playback complete • Tap to replay"));
                        }

                        @Override
                        public void onError(String utteranceId) {
                            mainHandler.post(() -> setPlayingUi(false, "Audio playback error • Tap to retry"));
                        }
                    });
                    if (pendingPlay && ttsReady) {
                        pendingPlay = false;
                        startSpeaking();
                    }
                } else {
                    ttsReady = false;
                }
            });
        }

        private void togglePlayback() {
            if (released) return;
            if (isPlaying) {
                stopSpeaking();
                return;
            }
            if (!ttsReady) {
                pendingPlay = true;
                if (tvStatus != null) tvStatus.setText("Preparing audio voice...");
                Toast.makeText(appContext, "Initializing voice engine...", Toast.LENGTH_SHORT).show();
                return;
            }
            startSpeaking();
        }

        private void startSpeaking() {
            if (released || tts == null || TextUtils.isEmpty(spokenScript)) return;
            setPlayingUi(true, "Speaking diagnosis & treatment...");
            tts.speak(spokenScript, TextToSpeech.QUEUE_FLUSH, null, "aerocrop_diag_audio");
        }

        private void stopSpeaking() {
            pendingPlay = false;
            if (tts != null) {
                tts.stop();
            }
            setPlayingUi(false, "Tap to listen to diagnosis & treatment");
        }

        private void setPlayingUi(boolean playing, @NonNull String statusText) {
            if (released) return;
            isPlaying = playing;
            if (tvStatus != null) tvStatus.setText(statusText);
            if (ivPlayIcon != null) {
                ivPlayIcon.setImageResource(playing ? R.drawable.ic_listen : R.drawable.ic_play_triangle);
            }
            if (playing) {
                startEqualizer();
            } else {
                stopEqualizer();
            }
        }

        private void startEqualizer() {
            stopEqualizer();
            AnimatorSet set = new AnimatorSet();
            long[] durations = {340L, 460L, 380L, 500L};
            float[] mins = {0.30f, 0.25f, 0.35f, 0.28f};
            for (int i = 0; i < eqBars.length; i++) {
                View bar = eqBars[i];
                if (bar == null) continue;
                bar.setPivotY(bar.getHeight() > 0 ? bar.getHeight() : 16f);
                ObjectAnimator anim = ObjectAnimator.ofFloat(bar, "scaleY", mins[i], 1.15f);
                anim.setDuration(durations[i]);
                anim.setRepeatCount(ValueAnimator.INFINITE);
                anim.setRepeatMode(ValueAnimator.REVERSE);
                set.playTogether(anim);
            }
            eqAnimator = set;
            eqAnimator.start();
        }

        private void stopEqualizer() {
            if (eqAnimator != null) {
                eqAnimator.cancel();
                eqAnimator = null;
            }
            for (View bar : eqBars) {
                if (bar != null) bar.setScaleY(1f);
            }
        }

        void release() {
            released = true;
            stopEqualizer();
            if (tts != null) {
                tts.stop();
                tts.shutdown();
                tts = null;
            }
        }
    }
}
