package com.example.aerocrops.scanner;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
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
import com.example.aerocrops.scanner.data.AgronomistChatStore;
import com.example.aerocrops.scanner.ui.AgronomistVoicePlayer;
import com.example.aerocrops.scanner.ui.PathologyLiveWriter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Editorial controller for bottom_sheet_diagnosis.xml.
 * Renders real structured clinical pathology data with zero placeholders:
 * exact AI-identified plant/leaf species + scientific name, live word-by-word writing,
 * Swiss-grid telemetry, hero Gemini 2.5 Neural TTS audio playback, and collapsible care steps.
 */
public final class DiagnosticReportBinder {

    private static final FastOutSlowInInterpolator FAST_OUT_SLOW_IN = new FastOutSlowInInterpolator();
    private static final Set<String> PLACEHOLDER_LABELS = new HashSet<>(Arrays.asList(
            "unknown",
            "unknown crop",
            "unknown plant",
            "general crop",
            "general field",
            "leaf specimen",
            "field leaf sample",
            "unassigned",
            "plant",
            "leaf",
            "flower",
            "null",
            "n/a"
    ));

    private DiagnosticReportBinder() {}

    public interface ReportActions {
        void onBack();
        void onShare();
        void onOpenAiAgronomistVoice();
        void onSendAiAgronomistQuery(String query);
    }

    public static final class BindingHandle {
        @Nullable
        private final HeroAudioController audioController;
        @Nullable
        private final PathologyLiveWriter liveWriter;
        @Nullable
        private final ObjectAnimator[] pulseAnimatorHolder;

        BindingHandle(
                @Nullable HeroAudioController audioController,
                @Nullable PathologyLiveWriter liveWriter,
                @Nullable ObjectAnimator[] pulseAnimatorHolder
        ) {
            this.audioController = audioController;
            this.liveWriter = liveWriter;
            this.pulseAnimatorHolder = pulseAnimatorHolder;
        }

        public void release() {
            if (liveWriter != null) {
                liveWriter.cancel();
            }
            if (pulseAnimatorHolder != null && pulseAnimatorHolder[0] != null) {
                pulseAnimatorHolder[0].cancel();
                pulseAnimatorHolder[0] = null;
            }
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
        // Hero Views
        ImageView ivDiagPhoto = rootView.findViewById(R.id.ivDiagPhoto);
        TextView tvCropTag = rootView.findViewById(R.id.tvCropSpeciesTag);
        TextView tvScientificTag = rootView.findViewById(R.id.tvScientificSpeciesTag);
        TextView tvTimeTag = rootView.findViewById(R.id.tvTimeTag);
        View btnBack = rootView.findViewById(R.id.btnDiagBack);
        View btnShare = rootView.findViewById(R.id.btnDiagShare);

        // Live Writing Status Views
        View dotWritingPulse = rootView.findViewById(R.id.dotWritingPulse);
        TextView tvWritingStatus = rootView.findViewById(R.id.tvWritingStatus);
        TextView tvSkipWriting = rootView.findViewById(R.id.tvSkipWriting);

        // Editorial Pathology Report Views
        TextView tvCondition = rootView.findViewById(R.id.tvDiagCondition);
        TextView tvPathogen = rootView.findViewById(R.id.tvDiagPathogen);
        TextView tvVerdict = rootView.findViewById(R.id.tvDiagVerdict);

        View layoutTelemetryGrid = rootView.findViewById(R.id.layoutTelemetryGrid);
        View dotTelemetrySeverity = rootView.findViewById(R.id.dotTelemetrySeverity);
        TextView tvTelemetrySeverity = rootView.findViewById(R.id.tvTelemetrySeverity);
        TextView tvTelemetryConfidence = rootView.findViewById(R.id.tvTelemetryConfidence);
        TextView tvTelemetryNdvi = rootView.findViewById(R.id.tvTelemetryNdvi);
        TextView tvTelemetryAffected = rootView.findViewById(R.id.tvTelemetryAffected);

        View layoutFindingsSection = rootView.findViewById(R.id.layoutFindingsSection);
        TextView tvFindingsBody = rootView.findViewById(R.id.tvFindingsBody);

        View layoutCauseSection = rootView.findViewById(R.id.layoutCauseSection);
        TextView tvCauseBody = rootView.findViewById(R.id.tvCauseBody);

        ViewGroup layoutTreatmentSection = rootView.findViewById(R.id.layoutTreatmentSection);
        View layoutTreatmentHeader = rootView.findViewById(R.id.layoutTreatmentHeader);
        TextView tvStepCountBadge = rootView.findViewById(R.id.tvStepCountBadge);
        ImageView ivTreatmentChevron = rootView.findViewById(R.id.ivTreatmentChevron);
        LinearLayout layoutTreatmentSteps = rootView.findViewById(R.id.layoutTreatmentSteps);

        View layoutPreventionSection = rootView.findViewById(R.id.layoutPreventionSection);
        TextView tvRecheckBadge = rootView.findViewById(R.id.tvRecheckBadge);
        TextView tvPreventionBody = rootView.findViewById(R.id.tvPreventionBody);

        // 1. Hero Specimen Photo & Metadata
        if (ivDiagPhoto != null) {
            if (previewBitmap != null && !previewBitmap.isRecycled()) {
                ivDiagPhoto.setImageBitmap(previewBitmap);
            } else if (scan != null && !TextUtils.isEmpty(scan.imageUrl)) {
                RemoteImageLoader.load(ivDiagPhoto, scan.imageUrl, 1024, 0);
            } else {
                ivDiagPhoto.setImageDrawable(null);
            }
        }

        if (scan != null) {
            String plantName = resolvePlantName(scan);
            String scientificSubtitle = resolveScientificSubtitle(scan);
            String realSector = cleanRealLabel(scan.sectorName);
            boolean plantNotDetected = scan.diagnosis != null && Boolean.FALSE.equals(scan.diagnosis.isPlantDetected);

            if (tvCropTag != null) {
                if (!TextUtils.isEmpty(plantName)) {
                    tvCropTag.setText(plantName);
                    tvCropTag.setVisibility(View.VISIBLE);
                } else if (plantNotDetected) {
                    tvCropTag.setText("No Plant Detected");
                    tvCropTag.setVisibility(View.VISIBLE);
                } else {
                    tvCropTag.setVisibility(View.GONE);
                }
            }
            if (tvScientificTag != null) {
                if (!TextUtils.isEmpty(scientificSubtitle)) {
                    tvScientificTag.setText(scientificSubtitle);
                    tvScientificTag.setVisibility(View.VISIBLE);
                } else {
                    tvScientificTag.setVisibility(View.GONE);
                }
            }
            if (tvTimeTag != null) {
                String rel = TimeFormatUtils.formatRelativeTime(scan.createdAt);
                String timePart = !TextUtils.isEmpty(rel) ? rel : "";
                boolean showSector = !TextUtils.isEmpty(realSector)
                        && (plantName == null || !realSector.equalsIgnoreCase(plantName));
                String metaLine = showSector
                        ? (!timePart.isEmpty() ? realSector + " • " + timePart : realSector)
                        : timePart;
                if (!TextUtils.isEmpty(metaLine)) {
                    tvTimeTag.setText(metaLine);
                    tvTimeTag.setVisibility(View.VISIBLE);
                } else {
                    tvTimeTag.setVisibility(View.GONE);
                }
            }
        }

        // 2. Bind Headline & 3-Column Swiss Telemetry Grid
        ResolvedReport resolved = resolveReport(scan);
        if (tvCondition != null) {
            if (!TextUtils.isEmpty(resolved.condition)) {
                tvCondition.setText(resolved.condition);
                tvCondition.setVisibility(View.VISIBLE);
            } else {
                tvCondition.setVisibility(View.GONE);
            }
        }
        if (tvPathogen != null) {
            if (!TextUtils.isEmpty(resolved.pathogen)) {
                tvPathogen.setText(resolved.pathogen);
                tvPathogen.setVisibility(View.VISIBLE);
            } else {
                tvPathogen.setVisibility(View.GONE);
            }
        }

        bindTelemetryGrid(
                layoutTelemetryGrid,
                dotTelemetrySeverity,
                tvTelemetrySeverity,
                tvTelemetryConfidence,
                tvTelemetryNdvi,
                tvTelemetryAffected,
                scan
        );

        // 3. Choreograph Live Word-by-Word Pathology Report Writing
        final ObjectAnimator[] pulseHolder = {null};
        PathologyLiveWriter liveWriter = new PathologyLiveWriter(new PathologyLiveWriter.Listener() {
            @Override
            public void onWritingStarted() {
                if (tvWritingStatus != null) tvWritingStatus.setText("WRITING PATHOLOGY REPORT");
                if (tvSkipWriting != null) tvSkipWriting.setVisibility(View.VISIBLE);
                if (dotWritingPulse != null) {
                    dotWritingPulse.setVisibility(View.VISIBLE);
                    ObjectAnimator pulse = ObjectAnimator.ofFloat(dotWritingPulse, "alpha", 1f, 0.25f);
                    pulse.setDuration(550L);
                    pulse.setRepeatCount(ValueAnimator.INFINITE);
                    pulse.setRepeatMode(ValueAnimator.REVERSE);
                    pulse.start();
                    pulseHolder[0] = pulse;
                }
            }

            @Override
            public void onWritingFinished() {
                if (pulseHolder[0] != null) {
                    pulseHolder[0].cancel();
                    pulseHolder[0] = null;
                }
                if (dotWritingPulse != null) dotWritingPulse.setAlpha(1f);
                if (tvWritingStatus != null) tvWritingStatus.setText("PATHOLOGY REPORT");
                if (tvSkipWriting != null) tvSkipWriting.setVisibility(View.GONE);
            }
        });

        // Section A: Verdict
        if (tvVerdict != null) {
            if (!TextUtils.isEmpty(resolved.verdict)) {
                liveWriter.addSection(tvVerdict, tvVerdict, resolved.verdict, 24L);
            } else {
                tvVerdict.setVisibility(View.GONE);
            }
        }

        // Section B: Visual Findings
        if (!TextUtils.isEmpty(resolved.visualFindings)) {
            liveWriter.addSection(layoutFindingsSection, tvFindingsBody, resolved.visualFindings, 22L);
        } else if (layoutFindingsSection != null) {
            layoutFindingsSection.setVisibility(View.GONE);
        }

        // Section C: Why This Happens
        if (!TextUtils.isEmpty(resolved.causeExplanation)) {
            liveWriter.addSection(layoutCauseSection, tvCauseBody, resolved.causeExplanation, 22L);
        } else if (layoutCauseSection != null) {
            layoutCauseSection.setVisibility(View.GONE);
        }

        // Section D: Editorial Recommended Care Timeline (each step writes sequentially)
        if (layoutTreatmentSteps != null) {
            layoutTreatmentSteps.removeAllViews();
            if (resolved.actionSteps.isEmpty()) {
                if (layoutTreatmentSection != null) layoutTreatmentSection.setVisibility(View.GONE);
            } else {
                if (tvStepCountBadge != null) {
                    int n = resolved.actionSteps.size();
                    tvStepCountBadge.setText(n + (n == 1 ? " step" : " steps"));
                }
                if (layoutTreatmentSection != null) layoutTreatmentSection.setVisibility(View.GONE);

                for (int i = 0; i < resolved.actionSteps.size(); i++) {
                    DashboardModels.ActionStep step = resolved.actionSteps.get(i);
                    StepRowHolder rowHolder = createEditorialStepRow(
                            context,
                            i + 1,
                            step.title,
                            step.timing,
                            i < resolved.actionSteps.size() - 1
                    );
                    layoutTreatmentSteps.addView(rowHolder.rowView);
                    // First step reveals the whole treatment section container cleanly
                    View revealTarget = (i == 0) ? layoutTreatmentSection : rowHolder.rowView;
                    if (i > 0) {
                        rowHolder.rowView.setVisibility(View.GONE);
                    }
                    liveWriter.addSection(revealTarget, rowHolder.tvDetail, step.detail, 20L);
                }
            }
        }

        // Section E: Prevention & Follow-Up Footer
        if (!TextUtils.isEmpty(resolved.preventionNote)) {
            if (tvRecheckBadge != null) {
                if (resolved.recheckDays > 0) {
                    tvRecheckBadge.setText("Re-scan in " + resolved.recheckDays + (resolved.recheckDays == 1 ? " day" : " days"));
                    tvRecheckBadge.setVisibility(View.VISIBLE);
                } else {
                    tvRecheckBadge.setVisibility(View.GONE);
                }
            }
            liveWriter.addSection(layoutPreventionSection, tvPreventionBody, resolved.preventionNote, 20L);
        } else if (layoutPreventionSection != null) {
            layoutPreventionSection.setVisibility(View.GONE);
        }

        if (tvSkipWriting != null) {
            tvSkipWriting.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                liveWriter.skipToEnd();
            });
        }

        // Begin live writing right after layout settles
        rootView.post(liveWriter::start);

        // 4. Hero Neural Voice Audio Button (Gemini Neural TTS)
        HeroAudioController audioController = null;
        String spokenScript = scan != null ? buildSpokenBreakdown(scan, resolved) : "";
        View btnAudioPlayPause = rootView.findViewById(R.id.btnAudioPlayPause);
        if (scan != null && !TextUtils.isEmpty(spokenScript)) {
            if (btnAudioPlayPause != null) btnAudioPlayPause.setVisibility(View.VISIBLE);
            audioController = new HeroAudioController(
                    context,
                    rootView,
                    spokenScript,
                    tvWritingStatus,
                    liveWriter
            );
        } else if (btnAudioPlayPause != null) {
            btnAudioPlayPause.setVisibility(View.GONE);
        }

        // 5. Actions & Composer Dock
        attachTactileSpring(btnBack, actions != null ? actions::onBack : null);
        attachTactileSpring(btnShare, actions != null ? actions::onShare : null);

        View ivAiSparkle = rootView.findViewById(R.id.ivAiBarSparkle);
        EditText etAiPrompt = rootView.findViewById(R.id.etAiAgronomistPrompt);
        View btnAiMic = rootView.findViewById(R.id.btnAiMic);
        View btnAiSend = rootView.findViewById(R.id.btnAiSend);

        if (etAiPrompt != null && scan != null) {
            DashboardModels.AgronomistScanContext previewCtx = new DashboardModels.AgronomistScanContext();
            previewCtx.cropType = (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.detectedCrop))
                    ? scan.diagnosis.detectedCrop
                    : scan.cropType;
            previewCtx.condition = scan.diagnosis != null ? scan.diagnosis.condition : null;
            String plantName = AgronomistChatStore.extractCleanPlantName(previewCtx.cropType);
            String threadKey = AgronomistChatStore.resolveThreadKey(previewCtx, scan.id);
            int savedCount = AgronomistChatStore.getMessageCount(context, threadKey);
            if (savedCount > 0 && !plantName.isEmpty()) {
                etAiPrompt.setHint("Continue " + plantName + " chat (" + savedCount + " saved)");
            } else if (savedCount > 0) {
                etAiPrompt.setHint("Continue saved chat (" + savedCount + " messages)");
            } else if (!plantName.isEmpty()) {
                etAiPrompt.setHint("Ask " + plantName + " Agronomist");
            }
        }

        if (btnAiMic != null) {
            attachTactileSpring(btnAiMic, actions != null ? actions::onOpenAiAgronomistVoice : null);
        }

        if (ivAiSparkle != null) {
            attachTactileSpring(ivAiSparkle, () -> {
                if (actions != null) actions.onSendAiAgronomistQuery("");
            });
        }

        Runnable submitQueryAction = () -> {
            if (etAiPrompt != null) {
                String query = etAiPrompt.getText() != null ? etAiPrompt.getText().toString().trim() : "";
                etAiPrompt.setText("");
                etAiPrompt.clearFocus();
                if (actions != null) actions.onSendAiAgronomistQuery(query);
            }
        };

        if (btnAiSend != null) attachTactileSpring(btnAiSend, submitQueryAction);
        if (etAiPrompt != null) {
            etAiPrompt.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitQueryAction.run();
                    return true;
                }
                return false;
            });
        }

        // 6. Collapsible Recommended Care Steps
        if (layoutTreatmentHeader != null && layoutTreatmentSteps != null) {
            attachTactileSpring(layoutTreatmentHeader, () -> {
                boolean expanding = layoutTreatmentSteps.getVisibility() != View.VISIBLE;
                if (layoutTreatmentSection != null) {
                    AutoTransition transition = new AutoTransition();
                    transition.setDuration(220L);
                    transition.setInterpolator(FAST_OUT_SLOW_IN);
                    TransitionManager.beginDelayedTransition(layoutTreatmentSection, transition);
                }
                layoutTreatmentSteps.setVisibility(expanding ? View.VISIBLE : View.GONE);
                if (ivTreatmentChevron != null) {
                    ivTreatmentChevron.animate()
                            .rotation(expanding ? 180f : 0f)
                            .setDuration(220L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                }
            });
        }

        return new BindingHandle(audioController, liveWriter, pulseHolder);
    }

    private static final class ResolvedReport {
        final String condition;
        @Nullable
        final String pathogen;
        final String verdict;
        final String visualFindings;
        final String causeExplanation;
        final List<DashboardModels.ActionStep> actionSteps;
        final String preventionNote;
        final int recheckDays;

        ResolvedReport(
                String condition,
                @Nullable String pathogen,
                String verdict,
                String visualFindings,
                String causeExplanation,
                List<DashboardModels.ActionStep> actionSteps,
                String preventionNote,
                int recheckDays
        ) {
            this.condition = condition;
            this.pathogen = pathogen;
            this.verdict = verdict;
            this.visualFindings = visualFindings;
            this.causeExplanation = causeExplanation;
            this.actionSteps = actionSteps;
            this.preventionNote = preventionNote;
            this.recheckDays = recheckDays;
        }
    }

    @NonNull
    private static ResolvedReport resolveReport(@Nullable DashboardModels.ScanRecord scan) {
        if (scan == null || scan.diagnosis == null) {
            return new ResolvedReport(
                    "",
                    null,
                    "",
                    scan != null && !TextUtils.isEmpty(scan.notes) ? scan.notes.trim() : "",
                    "",
                    new ArrayList<>(),
                    "",
                    0
            );
        }

        DashboardModels.ScanDiagnosis d = scan.diagnosis;
        String condition = !TextUtils.isEmpty(d.condition) ? d.condition.trim() : "";
        String pathogen = cleanRealLabel(d.pathogen);

        DashboardModels.PathologyReport r = d.report;
        String summary = !TextUtils.isEmpty(d.summary) ? d.summary.trim() : "";

        String verdict = (r != null && !TextUtils.isEmpty(r.verdict))
                ? r.verdict.trim()
                : "";
        String findings = (r != null && !TextUtils.isEmpty(r.visualFindings))
                ? r.visualFindings.trim()
                : summary;
        String cause = (r != null && !TextUtils.isEmpty(r.causeExplanation))
                ? r.causeExplanation.trim()
                : "";
        if (!TextUtils.isEmpty(d.weatherImpact)) {
            String weatherHeader = buildWeatherHeader(d.weatherContext);
            String weatherNote = weatherHeader + d.weatherImpact.trim();
            cause = TextUtils.isEmpty(cause) ? weatherNote : (cause + "\n\n" + weatherNote);
        }
        String prevention = (r != null && !TextUtils.isEmpty(r.preventionNote))
                ? r.preventionNote.trim()
                : "";
        int recheckDays = (r != null && r.recheckDays > 0) ? r.recheckDays : 0;

        List<DashboardModels.ActionStep> steps = new ArrayList<>();
        if (r != null && r.actionSteps != null && !r.actionSteps.isEmpty()) {
            for (DashboardModels.ActionStep s : r.actionSteps) {
                if (s != null && !TextUtils.isEmpty(s.detail)) {
                    String title = !TextUtils.isEmpty(s.title) ? s.title.trim() : "";
                    String timing = !TextUtils.isEmpty(s.timing) ? s.timing.trim() : "";
                    steps.add(new DashboardModels.ActionStep(title, timing, s.detail.trim()));
                }
            }
        } else if (d.recommendations != null && !d.recommendations.isEmpty()) {
            for (String rec : d.recommendations) {
                if (TextUtils.isEmpty(rec)) continue;
                steps.add(new DashboardModels.ActionStep("", "", rec.trim()));
            }
        }

        return new ResolvedReport(condition, pathogen, verdict, findings, cause, steps, prevention, recheckDays);
    }

    @NonNull
    private static String buildWeatherHeader(@Nullable DashboardModels.WeatherContextSnapshot w) {
        if (w == null) return "Local Weather Factor: ";
        StringBuilder h = new StringBuilder("Local Weather");
        List<String> meta = new ArrayList<>();
        if (!TextUtils.isEmpty(w.locationName)) meta.add(w.locationName.trim());
        if (w.tempC != null) meta.add(String.format(Locale.US, "%.0f°C", w.tempC));
        if (w.humidity != null) meta.add(String.format(Locale.US, "%.0f%% RH", w.humidity));
        if (!meta.isEmpty()) {
            h.append(" (").append(TextUtils.join(" · ", meta)).append(")");
        }
        h.append(": ");
        return h.toString();
    }

    private static void bindTelemetryGrid(
            @Nullable View grid,
            @Nullable View dotSeverity,
            @Nullable TextView tvSeverity,
            @Nullable TextView tvConfidence,
            @Nullable TextView tvNdvi,
            @Nullable TextView tvAffected,
            @Nullable DashboardModels.ScanRecord scan
    ) {
        if (grid == null) return;
        if (scan == null || scan.diagnosis == null) {
            grid.setVisibility(View.GONE);
            return;
        }
        grid.setVisibility(View.VISIBLE);
        DashboardModels.ScanDiagnosis d = scan.diagnosis;
        String sev = !TextUtils.isEmpty(d.severity)
                ? d.severity.trim().toLowerCase(Locale.US)
                : (!TextUtils.isEmpty(scan.severity) ? scan.severity.trim().toLowerCase(Locale.US) : "healthy");

        if (dotSeverity != null) {
            if ("critical".equals(sev) || "high".equals(sev)) {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_red);
            } else if ("moderate".equals(sev) || "low".equals(sev)) {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_amber);
            } else {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_emerald);
            }
        }
        if (tvSeverity != null) {
            tvSeverity.setText(UiUtils.capitalizeWords(sev));
            tvSeverity.setTextColor(UiUtils.getSeverityColor(sev));
        }
        if (tvConfidence != null) {
            int pct = (int) Math.round(d.confidence * 100.0);
            if (pct > 0) {
                tvConfidence.setText(pct + "% confidence");
                tvConfidence.setVisibility(View.VISIBLE);
            } else {
                tvConfidence.setVisibility(View.GONE);
            }
        }
        if (tvNdvi != null) {
            tvNdvi.setText(d.ndviEstimate > 0 ? String.format(Locale.US, "%.2f", d.ndviEstimate) : "—");
        }
        if (tvAffected != null) {
            Double affected = resolveAffectedArea(d);
            if (affected != null) {
                tvAffected.setText(Math.round(affected) + "%");
                tvAffected.setTextColor(affected >= 15.0
                        ? Color.parseColor("#D97706")
                        : Color.parseColor("#0F172A"));
            } else {
                tvAffected.setText("—");
                tvAffected.setTextColor(Color.parseColor("#0F172A"));
            }
        }
    }

    private static final class StepRowHolder {
        final View rowView;
        final TextView tvDetail;

        StepRowHolder(View rowView, TextView tvDetail) {
            this.rowView = rowView;
            this.tvDetail = tvDetail;
        }
    }

    private static StepRowHolder createEditorialStepRow(
            @NonNull Context context,
            int stepNumber,
            @NonNull String title,
            @NonNull String timing,
            boolean showBottomDivider
    ) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout contentRow = new LinearLayout(context);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.TOP);

        // Clean editorial tabular step number ("01", "02", "03")
        TextView tvNum = new TextView(context);
        tvNum.setText(String.format(Locale.US, "%02d", stepNumber));
        tvNum.setTextColor(Color.parseColor("#059669"));
        tvNum.setTextSize(13f);
        tvNum.setTypeface(tvNum.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                UiUtils.dpToPx(context, 28),
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        numLp.topMargin = UiUtils.dpToPx(context, 2);
        tvNum.setLayoutParams(numLp);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        ));

        // Title + quiet Timing Chip row (only rendered when step has real title or timing)
        boolean hasTitle = !TextUtils.isEmpty(title);
        boolean hasTiming = !TextUtils.isEmpty(timing);
        if (hasTitle || hasTiming) {
            LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            if (hasTitle) {
                TextView tvTitle = new TextView(context);
                tvTitle.setText(title);
                tvTitle.setTextColor(Color.parseColor("#0F172A"));
                tvTitle.setTextSize(14.5f);
                tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
                tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                titleRow.addView(tvTitle);
            }

            if (hasTiming) {
                TextView tvTiming = new TextView(context);
                tvTiming.setText(timing);
                tvTiming.setTextColor(Color.parseColor("#475569"));
                tvTiming.setTextSize(11f);
                tvTiming.setBackgroundResource(R.drawable.bg_report_timing_chip);
                tvTiming.setPadding(
                        UiUtils.dpToPx(context, 9),
                        UiUtils.dpToPx(context, 3),
                        UiUtils.dpToPx(context, 9),
                        UiUtils.dpToPx(context, 3)
                );
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                if (hasTitle) tLp.leftMargin = UiUtils.dpToPx(context, 8);
                tvTiming.setLayoutParams(tLp);
                titleRow.addView(tvTiming);
            }

            textCol.addView(titleRow);
        }

        // Live-written detail paragraph
        TextView tvDetail = new TextView(context);
        tvDetail.setTextColor(Color.parseColor("#334155"));
        tvDetail.setTextSize(13.5f);
        tvDetail.setLineSpacing(UiUtils.dpToPx(context, 3), 1.05f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        if (hasTitle || hasTiming) {
            dLp.topMargin = UiUtils.dpToPx(context, 5);
        }
        tvDetail.setLayoutParams(dLp);
        textCol.addView(tvDetail);

        contentRow.addView(tvNum);
        contentRow.addView(textCol);
        outer.addView(contentRow);

        if (showBottomDivider) {
            View divider = new View(context);
            divider.setBackgroundColor(Color.parseColor("#E2E8F0"));
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    UiUtils.dpToPx(context, 1)
            );
            divLp.topMargin = UiUtils.dpToPx(context, 14);
            divLp.bottomMargin = UiUtils.dpToPx(context, 14);
            divLp.leftMargin = UiUtils.dpToPx(context, 28);
            divider.setLayoutParams(divLp);
            outer.addView(divider);
        }

        return new StepRowHolder(outer, tvDetail);
    }

    @NonNull
    public static String buildShareText(@Nullable DashboardModels.ScanRecord scan) {
        if (scan == null) return "Farmvix Pathology Report";
        ResolvedReport r = resolveReport(scan);
        StringBuilder sb = new StringBuilder();
        sb.append("Farmvix Leaf Pathology Report\n");
        String plant = resolvePlantName(scan);
        String sci = resolveScientificSubtitle(scan);
        String sector = cleanRealLabel(scan.sectorName);
        if (!TextUtils.isEmpty(plant)) {
            sb.append("Plant: ").append(plant);
            if (!TextUtils.isEmpty(sci)) sb.append(" (").append(sci).append(")");
            sb.append("\n");
        }
        if (!TextUtils.isEmpty(sector)) {
            sb.append("Sector: ").append(sector).append("\n");
        }
        if (!TextUtils.isEmpty(r.condition)) {
            sb.append("Condition: ").append(r.condition).append("\n");
        }
        if (!TextUtils.isEmpty(r.pathogen)) {
            sb.append("Pathogen: ").append(r.pathogen).append("\n");
        }
        if (scan.diagnosis != null) {
            sb.append("Severity: ").append(UiUtils.formatSeverityBadge(scan.diagnosis.severity, scan.diagnosis.confidence)).append("\n");
            if (scan.diagnosis.ndviEstimate > 0) {
                sb.append("NDVI Vigour: ").append(String.format(Locale.US, "%.2f", scan.diagnosis.ndviEstimate)).append("\n");
            }
        }
        if (!TextUtils.isEmpty(r.visualFindings)) {
            sb.append("\nFindings:\n").append(r.visualFindings).append("\n");
        }
        if (!TextUtils.isEmpty(r.causeExplanation)) {
            sb.append("\nCause:\n").append(r.causeExplanation).append("\n");
        }
        if (!r.actionSteps.isEmpty()) {
            sb.append("\nRecommended Care:\n");
            for (int i = 0; i < r.actionSteps.size(); i++) {
                DashboardModels.ActionStep s = r.actionSteps.get(i);
                sb.append(i + 1).append(". ");
                if (!TextUtils.isEmpty(s.title)) {
                    sb.append(s.title);
                    if (!TextUtils.isEmpty(s.timing)) sb.append(" (").append(s.timing).append(")");
                    sb.append(": ");
                }
                sb.append(s.detail).append("\n");
            }
        }
        if (!TextUtils.isEmpty(r.preventionNote)) {
            sb.append("\nPrevention");
            if (r.recheckDays > 0) {
                sb.append(" (Re-scan in ").append(r.recheckDays).append(r.recheckDays == 1 ? " day)" : " days)");
            }
            sb.append(":\n").append(r.preventionNote);
        }
        return sb.toString().trim();
    }

    @NonNull
    private static String buildSpokenBreakdown(@NonNull DashboardModels.ScanRecord scan, @NonNull ResolvedReport r) {
        StringBuilder speech = new StringBuilder();
        String plant = resolvePlantName(scan);

        // Crisp, fast opening sentence so chunk 0 synthesizes quickly and starts speaking right away
        if (!TextUtils.isEmpty(plant)) {
            String noun = resolveSpecimenNoun(scan);
            speech.append("Your ").append(plant).append(" ").append(noun);
            if (!TextUtils.isEmpty(r.condition)) {
                speech.append(" shows ").append(r.condition);
            }
        } else if (!TextUtils.isEmpty(r.condition)) {
            speech.append(r.condition);
        }
        if (!TextUtils.isEmpty(r.pathogen)) {
            speech.append(", linked to ").append(r.pathogen);
        }
        if (speech.length() > 0) speech.append(". ");

        if (!TextUtils.isEmpty(r.verdict)) {
            appendCleanSentence(speech, r.verdict);
        } else if (!TextUtils.isEmpty(r.visualFindings)) {
            appendCleanSentence(speech, r.visualFindings);
        }

        // Direct, flowing spoken care plan read straight through without pauses
        if (!r.actionSteps.isEmpty()) {
            String[] transitions = {"First, ", "Next, ", "Finally, "};
            int maxSpokenSteps = Math.min(r.actionSteps.size(), 3);
            for (int i = 0; i < maxSpokenSteps; i++) {
                DashboardModels.ActionStep s = r.actionSteps.get(i);
                if (TextUtils.isEmpty(s.detail)) continue;
                String lead = transitions[Math.min(i, transitions.length - 1)];
                appendCleanSentence(speech, lead + s.detail.trim());
            }
        }

        if (!TextUtils.isEmpty(r.preventionNote)) {
            appendCleanSentence(speech, r.preventionNote);
        }
        return speech.toString().replaceAll("\\s+", " ").trim();
    }

    private static void appendCleanSentence(@NonNull StringBuilder sb, @NonNull String raw) {
        String cleaned = raw.replaceAll("[\\r\\n]+", " ").replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) return;
        sb.append(cleaned);
        char last = cleaned.charAt(cleaned.length() - 1);
        if (last != '.' && last != '!' && last != '?') {
            sb.append('.');
        }
        sb.append(' ');
    }

    @Nullable
    private static String cleanRealLabel(@Nullable String value) {
        if (TextUtils.isEmpty(value)) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty() || PLACEHOLDER_LABELS.contains(trimmed.toLowerCase(Locale.US))) {
            return null;
        }
        return trimmed;
    }

    @NonNull
    private static String resolveSpecimenNoun(@NonNull DashboardModels.ScanRecord scan) {
        String cat = (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.specimenCategory))
                ? scan.diagnosis.specimenCategory.trim().toLowerCase(Locale.US)
                : "";
        switch (cat) {
            case "flower":
                return "flower";
            case "tree":
                return "tree";
            case "herb":
                return "herb";
            case "fruit":
                return "fruit";
            case "succulent":
            case "houseplant":
            case "shrub":
                return "plant";
            default:
                return "leaf";
        }
    }

    @Nullable
    private static String resolvePlantName(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis != null) {
            String detected = cleanRealLabel(scan.diagnosis.detectedCrop);
            if (detected != null) return detected;
        }
        return cleanRealLabel(scan.cropType);
    }

    @Nullable
    private static String resolveScientificSubtitle(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis == null) return null;
        String sci = cleanRealLabel(scan.diagnosis.scientificName);
        String family = cleanRealLabel(scan.diagnosis.plantFamily);
        if (sci != null && family != null) {
            return sci + " · " + family;
        }
        return sci != null ? sci : family;
    }

    @Nullable
    private static Double resolveAffectedArea(@NonNull DashboardModels.ScanDiagnosis d) {
        if (d.affectedAreaPercent != null) {
            return d.affectedAreaPercent;
        }
        if (d.visualMetrics != null) {
            return d.visualMetrics.lesionPercent + d.visualMetrics.chlorosisPercent;
        }
        return null;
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
     * Wires the floating Hero Audio Play button directly to Gemini 2.5 Neural TTS.
     */
    private static final class HeroAudioController {
        private final Context appContext;
        private final String spokenScript;
        @Nullable
        private final ImageView ivPlayIcon;
        @Nullable
        private final TextView tvStatus;
        @Nullable
        private final PathologyLiveWriter liveWriter;
        private final AgronomistVoicePlayer voicePlayer;
        @Nullable
        private ObjectAnimator loadingPulse;
        private boolean released = false;

        HeroAudioController(
                @NonNull Context context,
                @NonNull View rootView,
                @NonNull String script,
                @Nullable TextView tvStatus,
                @Nullable PathologyLiveWriter liveWriter
        ) {
            this.appContext = context.getApplicationContext();
            this.spokenScript = script;
            View btnAudio = rootView.findViewById(R.id.btnAudioPlayPause);
            this.ivPlayIcon = rootView.findViewById(R.id.ivAudioPlayIcon);
            this.tvStatus = tvStatus;
            this.liveWriter = liveWriter;

            this.voicePlayer = new AgronomistVoicePlayer(context, new AgronomistVoicePlayer.PlaybackListener() {
                @Override
                public void onLoading(@NonNull String voiceName) {
                    if (released) return;
                    if (tvStatus != null && (liveWriter == null || !liveWriter.isRunning())) {
                        tvStatus.setText("PREPARING " + voiceName.toUpperCase(Locale.US) + " VOICE");
                    }
                    if (ivPlayIcon != null) {
                        ivPlayIcon.setImageResource(R.drawable.ic_listen);
                        ivPlayIcon.setColorFilter(Color.parseColor("#34D399"));
                        startLoadingPulse();
                    }
                }

                @Override
                public void onPlaying(@NonNull String voiceLabel) {
                    if (released) return;
                    stopLoadingPulse();
                    if (tvStatus != null && (liveWriter == null || !liveWriter.isRunning())) {
                        tvStatus.setText("SPEAKING • " + voiceLabel.toUpperCase(Locale.US));
                    }
                    if (ivPlayIcon != null) {
                        ivPlayIcon.setImageResource(R.drawable.ic_chat_stop);
                        ivPlayIcon.setColorFilter(Color.parseColor("#34D399"));
                    }
                }

                @Override
                public void onCompleted() {
                    resetUi();
                }

                @Override
                public void onStopped() {
                    resetUi();
                }

                @Override
                public void onError(@NonNull String message) {
                    resetUi();
                    if (!released) {
                        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show();
                    }
                }
            });

            // Silently pre-fetch opening audio while the report live-writes so tapping Play starts immediately
            voicePlayer.prefetch(spokenScript);

            attachTactileSpring(btnAudio, () -> {
                if (released) return;
                if (voicePlayer.isBusy()) {
                    voicePlayer.stop();
                } else {
                    voicePlayer.speak(spokenScript);
                }
            });
        }

        private void startLoadingPulse() {
            stopLoadingPulse();
            if (ivPlayIcon == null) return;
            loadingPulse = ObjectAnimator.ofFloat(ivPlayIcon, "alpha", 1f, 0.35f);
            loadingPulse.setDuration(420L);
            loadingPulse.setRepeatCount(ValueAnimator.INFINITE);
            loadingPulse.setRepeatMode(ValueAnimator.REVERSE);
            loadingPulse.start();
        }

        private void stopLoadingPulse() {
            if (loadingPulse != null) {
                loadingPulse.cancel();
                loadingPulse = null;
            }
            if (ivPlayIcon != null) ivPlayIcon.setAlpha(1f);
        }

        private void resetUi() {
            if (released) return;
            stopLoadingPulse();
            if (tvStatus != null && (liveWriter == null || !liveWriter.isRunning())) {
                tvStatus.setText("PATHOLOGY REPORT");
            }
            if (ivPlayIcon != null) {
                ivPlayIcon.setImageResource(R.drawable.ic_play_triangle);
                ivPlayIcon.setColorFilter(Color.parseColor("#F3F7F5"));
            }
        }

        void release() {
            released = true;
            stopLoadingPulse();
            voicePlayer.release();
        }
    }
}
