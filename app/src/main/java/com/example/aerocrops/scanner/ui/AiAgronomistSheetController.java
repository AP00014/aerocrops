package com.example.aerocrops.scanner.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Live Gemini AI Agronomist interactive bottom sheet:
 * - Connects to POST /api/v1/agronomist/chat with full scan context & conversation history
 * - Real Android SpeechRecognizer with live RMS waveform bars & live partial transcription
 * - Real Android TextToSpeech spoken replies (toggleable auto-speak + tap any AI bubble to hear)
 * - Dynamic backend-driven suggested follow-up chips
 */
public final class AiAgronomistSheetController {

    private static final int REQ_RECORD_AUDIO = 4102;

    private AiAgronomistSheetController() {}

    public static void show(
            @NonNull Context context,
            @Nullable DashboardModels.ScanRecord scan,
            @Nullable String initialQuery
    ) {
        show(context, scan, initialQuery, false);
    }

    public static void show(
            @NonNull Context context,
            @Nullable DashboardModels.ScanRecord scan,
            @Nullable String initialQuery,
            boolean autoStartVoice
    ) {
        DashboardModels.AgronomistScanContext scanContext = buildScanContext(scan);
        showInternal(context, scanContext, initialQuery, autoStartVoice);
    }

    private static void showInternal(
            @NonNull Context context,
            @NonNull DashboardModels.AgronomistScanContext scanContext,
            @Nullable String initialQuery,
            boolean autoStartVoice
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View sheet = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_ai_agronomist, null);
        dialog.setContentView(sheet);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        View btnCollapse = sheet.findViewById(R.id.btnAiCollapse);
        ImageView btnSpeakToggle = sheet.findViewById(R.id.btnAiSpeakToggle);
        View btnMic = sheet.findViewById(R.id.btnMicFab);
        ImageView ivMicIcon = sheet.findViewById(R.id.ivMicIcon);
        View btnSend = sheet.findViewById(R.id.btnAiSendMsg);
        EditText etInput = sheet.findViewById(R.id.etAiInput);
        TextView tvSubtitle = sheet.findViewById(R.id.tvAiContextSubtitle);
        NestedScrollView scrollMessages = sheet.findViewById(R.id.scrollChatMessages);
        LinearLayout layoutMessages = sheet.findViewById(R.id.layoutChatMessages);
        View scrollSuggested = sheet.findViewById(R.id.scrollSuggestedChips);
        LinearLayout layoutSuggested = sheet.findViewById(R.id.layoutSuggestedChips);
        View voiceWaveform = sheet.findViewById(R.id.layoutVoiceWaveformContainer);
        View[] voiceBars = new View[]{
                sheet.findViewById(R.id.voiceBar1),
                sheet.findViewById(R.id.voiceBar2),
                sheet.findViewById(R.id.voiceBar3),
                sheet.findViewById(R.id.voiceBar4)
        };

        if (tvSubtitle != null) {
            String cond = !TextUtils.isEmpty(scanContext.condition) ? scanContext.condition : "Leaf Specimen";
            String crop = !TextUtils.isEmpty(scanContext.cropType) && !"Unknown Crop".equalsIgnoreCase(scanContext.cropType)
                    ? scanContext.cropType + " • "
                    : "";
            tvSubtitle.setText(crop + cond);
        }

        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> dialog.dismiss());
        }

        // Real Gemini 2.5 Neural Voice engine for spoken AI Agronomist responses
        final boolean[] autoSpeakEnabled = {autoStartVoice};
        final AgronomistVoicePlayer voicePlayer = new AgronomistVoicePlayer(context, new AgronomistVoicePlayer.PlaybackListener() {
            @Override
            public void onLoading(@NonNull String voiceName) {
                if (dialog.isShowing() && tvSubtitle != null) {
                    tvSubtitle.setText("Preparing " + voiceName + " AI voice...");
                }
            }

            @Override
            public void onPlaying(@NonNull String voiceLabel) {
                if (dialog.isShowing() && tvSubtitle != null) {
                    tvSubtitle.setText("Speaking with " + voiceLabel + "...");
                }
            }

            @Override
            public void onCompleted() {
                if (dialog.isShowing() && tvSubtitle != null) {
                    String cond = !TextUtils.isEmpty(scanContext.condition) ? scanContext.condition : "Leaf Specimen";
                    String crop = !TextUtils.isEmpty(scanContext.cropType) && !"Unknown Crop".equalsIgnoreCase(scanContext.cropType)
                            ? scanContext.cropType + " • "
                            : "";
                    tvSubtitle.setText(crop + cond);
                }
            }

            @Override
            public void onStopped() {
                onCompleted();
            }

            @Override
            public void onError(@NonNull String message) {
                onCompleted();
            }
        });

        Runnable updateSpeakToggleUi = () -> {
            if (btnSpeakToggle != null) {
                btnSpeakToggle.setColorFilter(Color.parseColor(autoSpeakEnabled[0] ? "#34D399" : "#6F857B"));
                btnSpeakToggle.setAlpha(autoSpeakEnabled[0] ? 1f : 0.6f);
            }
        };
        updateSpeakToggleUi.run();

        if (btnSpeakToggle != null) {
            btnSpeakToggle.setOnClickListener(v -> {
                autoSpeakEnabled[0] = !autoSpeakEnabled[0];
                if (!autoSpeakEnabled[0]) {
                    voicePlayer.stop();
                }
                updateSpeakToggleUi.run();
                Toast.makeText(
                        context,
                        autoSpeakEnabled[0] ? "AI voice replies enabled" : "AI voice replies muted",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }

        final java.util.function.Consumer<String> speakText = (text) -> {
            if (!TextUtils.isEmpty(text)) {
                voicePlayer.speak(text);
            }
        };

        AeroCropApiService apiService = ApiClient.getService(context);
        List<DashboardModels.AgronomistHistoryItem> history = new ArrayList<>();
        final SpeechRecognizer[] recognizerHolder = {null};
        final boolean[] isListening = {false};
        final boolean[] isRequestInFlight = {false};

        // Context-grounded welcome message
        addChatMessage(context, layoutMessages, scrollMessages, buildGreeting(scanContext), false, null, speakText);

        Runnable stopListeningUi = () -> {
            isListening[0] = false;
            if (voiceWaveform != null) voiceWaveform.setVisibility(View.GONE);
            if (ivMicIcon != null) ivMicIcon.setColorFilter(Color.parseColor("#34D399"));
            if (etInput != null) etInput.setHint("Ask about treatment, pruning, or care...");
            for (View bar : voiceBars) {
                if (bar != null) bar.setScaleY(1f);
            }
        };

        // Forward reference for suggested chips -> sendMessage
        final java.util.function.Consumer<String>[] sendMessageRef = new java.util.function.Consumer[1];

        java.util.function.Consumer<List<String>> renderSuggestedChips = (chips) -> {
            if (scrollSuggested == null || layoutSuggested == null) return;
            layoutSuggested.removeAllViews();
            if (chips == null || chips.isEmpty()) {
                scrollSuggested.setVisibility(View.GONE);
                return;
            }
            scrollSuggested.setVisibility(View.VISIBLE);
            int padH = UiUtils.dpToPx(context, 12);
            int padV = UiUtils.dpToPx(context, 7);
            int marginEnd = UiUtils.dpToPx(context, 8);
            for (String chipText : chips) {
                if (TextUtils.isEmpty(chipText)) continue;
                TextView chip = new TextView(context);
                chip.setText(chipText.trim());
                chip.setTextColor(Color.parseColor("#D6E5DD"));
                chip.setTextSize(12f);
                chip.setBackgroundResource(R.drawable.bg_gallery_chip_inactive);
                chip.setPadding(padH, padV, padH, padV);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                lp.rightMargin = marginEnd;
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> {
                    if (sendMessageRef[0] != null && !isRequestInFlight[0]) {
                        sendMessageRef[0].accept(chipText.trim());
                    }
                });
                layoutSuggested.addView(chip);
            }
        };

        // Initial relevant follow-up chips grounded in severity
        renderSuggestedChips.accept(buildInitialFollowUps(scanContext));

        sendMessageRef[0] = (query) -> {
            String trimmed = query != null ? query.trim() : "";
            if (TextUtils.isEmpty(trimmed) || isRequestInFlight[0]) return;

            isRequestInFlight[0] = true;
            voicePlayer.stop();

            addChatMessage(context, layoutMessages, scrollMessages, trimmed, true, null, null);
            View thinkingBubble = addChatMessage(
                    context,
                    layoutMessages,
                    scrollMessages,
                    "Consulting Gemini AI Agronomist...",
                    false,
                    null,
                    null
            );

            List<DashboardModels.AgronomistHistoryItem> snapshotHistory = new ArrayList<>(history);
            history.add(new DashboardModels.AgronomistHistoryItem("user", trimmed));

            DashboardModels.AgronomistChatRequest req = new DashboardModels.AgronomistChatRequest(
                    trimmed,
                    scanContext,
                    snapshotHistory
            );

            apiService.chatWithAgronomist(req).enqueue(new Callback<ApiResponse<DashboardModels.AgronomistChatResponse>>() {
                @Override
                public void onResponse(
                        @NonNull Call<ApiResponse<DashboardModels.AgronomistChatResponse>> call,
                        @NonNull Response<ApiResponse<DashboardModels.AgronomistChatResponse>> response
                ) {
                    isRequestInFlight[0] = false;
                    if (!dialog.isShowing()) return;
                    if (layoutMessages != null && thinkingBubble != null) {
                        layoutMessages.removeView(thinkingBubble);
                    }
                    if (response.isSuccessful()
                            && response.body() != null
                            && response.body().success
                            && response.body().data != null
                            && !TextUtils.isEmpty(response.body().data.reply)) {
                        DashboardModels.AgronomistChatResponse data = response.body().data;
                        String reply = data.reply.trim();
                        String badge = "gemini".equalsIgnoreCase(data.source)
                                ? "GEMINI AI"
                                : "AGRONOMY RULES";
                        history.add(new DashboardModels.AgronomistHistoryItem("assistant", reply));
                        addChatMessage(context, layoutMessages, scrollMessages, reply, false, badge, speakText);
                        if (data.suggestedFollowUps != null && !data.suggestedFollowUps.isEmpty()) {
                            renderSuggestedChips.accept(data.suggestedFollowUps);
                        }
                        if (autoSpeakEnabled[0]) {
                            speakText.accept(reply);
                        }
                    } else {
                        String err = ApiResponse.extractErrorMessage(response, "Unable to reach Gemini AI");
                        addChatMessage(context, layoutMessages, scrollMessages, err, false, "ERROR", null);
                    }
                }

                @Override
                public void onFailure(
                        @NonNull Call<ApiResponse<DashboardModels.AgronomistChatResponse>> call,
                        @NonNull Throwable t
                ) {
                    isRequestInFlight[0] = false;
                    if (!dialog.isShowing()) return;
                    if (layoutMessages != null && thinkingBubble != null) {
                        layoutMessages.removeView(thinkingBubble);
                    }
                    String errMsg = "Network error contacting Gemini AI. Check your internet connection and retry.";
                    addChatMessage(context, layoutMessages, scrollMessages, errMsg, false, "OFFLINE", null);
                }
            });
        };

        Runnable startVoiceCapture = () -> {
            if (isListening[0]) {
                if (recognizerHolder[0] != null) {
                    recognizerHolder[0].stopListening();
                }
                stopListeningUi.run();
                return;
            }

            voicePlayer.stop();

            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                if (context instanceof Activity) {
                    ActivityCompat.requestPermissions(
                            (Activity) context,
                            new String[]{Manifest.permission.RECORD_AUDIO},
                            REQ_RECORD_AUDIO
                    );
                }
                Toast.makeText(context, "Allow microphone permission, then tap mic again.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Toast.makeText(context, "Speech recognition is not available on this device.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (recognizerHolder[0] == null) {
                recognizerHolder[0] = SpeechRecognizer.createSpeechRecognizer(context);
                recognizerHolder[0].setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {}
                    @Override public void onBeginningOfSpeech() {}

                    @Override
                    public void onRmsChanged(float rmsdB) {
                        // Drive real microphone volume bars from live RMS audio input
                        float normalized = Math.max(0.25f, Math.min(1.35f, (rmsdB + 2f) / 10f));
                        float[] multipliers = {0.75f, 1.15f, 0.95f, 0.65f};
                        for (int i = 0; i < voiceBars.length; i++) {
                            if (voiceBars[i] != null) {
                                voiceBars[i].setScaleY(Math.max(0.25f, normalized * multipliers[i]));
                            }
                        }
                    }

                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() { stopListeningUi.run(); }

                    @Override
                    public void onError(int error) {
                        stopListeningUi.run();
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            Toast.makeText(context, "Didn't catch that — tap mic to try again.", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(context, "Voice capture error (" + error + ").", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onPartialResults(Bundle partialResults) {
                        ArrayList<String> partial = partialResults != null
                                ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                : null;
                        if (partial != null && !partial.isEmpty() && etInput != null) {
                            etInput.setText(partial.get(0));
                            etInput.setSelection(etInput.getText().length());
                        }
                    }

                    @Override
                    public void onResults(Bundle results) {
                        stopListeningUi.run();
                        ArrayList<String> matches = results != null
                                ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                : null;
                        if (matches != null && !matches.isEmpty() && !TextUtils.isEmpty(matches.get(0))) {
                            if (etInput != null) etInput.setText("");
                            sendMessageRef[0].accept(matches.get(0));
                        }
                    }

                    @Override public void onEvent(int eventType, Bundle params) {}
                });
            }

            Intent speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
            speechIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            speechIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

            isListening[0] = true;
            if (voiceWaveform != null) voiceWaveform.setVisibility(View.VISIBLE);
            if (ivMicIcon != null) ivMicIcon.setColorFilter(Color.parseColor("#F87171"));
            if (etInput != null) {
                etInput.setText("");
                etInput.setHint("Listening... Speak your question");
            }
            recognizerHolder[0].startListening(speechIntent);
        };

        if (btnMic != null) {
            btnMic.setOnClickListener(v -> startVoiceCapture.run());
        }

        Runnable submitFromInput = () -> {
            if (etInput == null) return;
            String query = etInput.getText() != null ? etInput.getText().toString().trim() : "";
            if (TextUtils.isEmpty(query)) return;
            etInput.setText("");
            sendMessageRef[0].accept(query);
        };

        if (btnSend != null) {
            btnSend.setOnClickListener(v -> submitFromInput.run());
        }

        if (etInput != null) {
            etInput.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitFromInput.run();
                    return true;
                }
                return false;
            });
        }

        dialog.setOnDismissListener(d -> {
            if (recognizerHolder[0] != null) {
                recognizerHolder[0].destroy();
                recognizerHolder[0] = null;
            }
            voicePlayer.release();
        });

        dialog.show();

        if (!TextUtils.isEmpty(initialQuery)) {
            sendMessageRef[0].accept(initialQuery);
        } else if (autoStartVoice) {
            sheet.postDelayed(startVoiceCapture, 250L);
        }
    }

    @NonNull
    private static DashboardModels.AgronomistScanContext buildScanContext(@Nullable DashboardModels.ScanRecord scan) {
        DashboardModels.AgronomistScanContext ctx = new DashboardModels.AgronomistScanContext();
        if (scan == null) return ctx;

        if (scan.diagnosis != null) {
            ctx.cropType = !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                    ? scan.diagnosis.detectedCrop
                    : scan.cropType;
            ctx.condition = scan.diagnosis.condition;
            ctx.pathogen = scan.diagnosis.pathogen;
            ctx.severity = scan.diagnosis.severity;
            ctx.ndviEstimate = scan.diagnosis.ndviEstimate > 0 ? scan.diagnosis.ndviEstimate : null;
            ctx.summary = scan.diagnosis.summary;
            ctx.recommendations = scan.diagnosis.recommendations;
        } else {
            ctx.cropType = scan.cropType;
            ctx.severity = scan.severity;
            ctx.summary = scan.notes;
        }
        return ctx;
    }

    @NonNull
    private static String buildGreeting(@NonNull DashboardModels.AgronomistScanContext ctx) {
        String condition = !TextUtils.isEmpty(ctx.condition) ? ctx.condition : "this leaf scan";
        String cropPrefix = !TextUtils.isEmpty(ctx.cropType) && !"Unknown Crop".equalsIgnoreCase(ctx.cropType)
                ? ctx.cropType + " "
                : "";
        return "Loaded your " + cropPrefix + "scan (" + condition
                + "). Tap a quick question below, type, or use the mic—tap any reply to hear it aloud.";
    }

    @NonNull
    private static List<String> buildInitialFollowUps(@NonNull DashboardModels.AgronomistScanContext ctx) {
        String sev = ctx.severity != null ? ctx.severity.toLowerCase(Locale.US) : "healthy";
        if ("healthy".equals(sev) || "none".equals(sev)) {
            return Arrays.asList(
                    "How often should I re-scan this crop?",
                    "Best preventive care for humid weather?"
            );
        }
        return Arrays.asList(
                "Can I treat this organically?",
                "Should I prune affected leaves first?",
                "Will this spread to nearby plants?"
        );
    }

    @Nullable
    private static View addChatMessage(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text,
            boolean isUser,
            @Nullable String sourceBadge,
            @Nullable java.util.function.Consumer<String> onSpeakClick
    ) {
        if (container == null) return null;

        LinearLayout bubbleWrapper = new LinearLayout(context);
        bubbleWrapper.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = UiUtils.dpToPx(context, 12);

        LinearLayout contentBox = new LinearLayout(context);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(
                UiUtils.dpToPx(context, 14),
                UiUtils.dpToPx(context, 10),
                UiUtils.dpToPx(context, 14),
                UiUtils.dpToPx(context, 10)
        );
        contentBox.setBackgroundResource(isUser ? R.drawable.bg_chat_user_bubble : R.drawable.bg_chat_ai_bubble);

        if (!isUser && !TextUtils.isEmpty(sourceBadge)) {
            TextView tvBadge = new TextView(context);
            tvBadge.setText(sourceBadge + (onSpeakClick != null ? "  •  TAP TO LISTEN" : ""));
            tvBadge.setTextSize(9.5f);
            tvBadge.setLetterSpacing(0.08f);
            tvBadge.setTypeface(tvBadge.getTypeface(), android.graphics.Typeface.BOLD);
            int badgeColor = "GEMINI AI".equals(sourceBadge)
                    ? Color.parseColor("#34D399")
                    : ("ERROR".equals(sourceBadge) || "OFFLINE".equals(sourceBadge)
                            ? Color.parseColor("#F87171")
                            : Color.parseColor("#F59E0B"));
            tvBadge.setTextColor(badgeColor);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            bp.bottomMargin = UiUtils.dpToPx(context, 4);
            tvBadge.setLayoutParams(bp);
            contentBox.addView(tvBadge);
        }

        TextView textView = new TextView(context);
        textView.setText(text);
        textView.setTextSize(13.5f);
        textView.setLineSpacing(UiUtils.dpToPx(context, 2), 1f);
        textView.setTextColor(Color.parseColor(isUser ? "#F3F7F5" : "#E2ECE7"));
        contentBox.addView(textView);

        if (!isUser && onSpeakClick != null) {
            contentBox.setClickable(true);
            contentBox.setFocusable(true);
            contentBox.setOnClickListener(v -> onSpeakClick.accept(text));
        }

        if (isUser) {
            params.gravity = Gravity.END;
            params.leftMargin = UiUtils.dpToPx(context, 48);
            bubbleWrapper.setLayoutParams(params);
            bubbleWrapper.addView(contentBox);
        } else {
            params.gravity = Gravity.START;
            params.rightMargin = UiUtils.dpToPx(context, 20);
            bubbleWrapper.setLayoutParams(params);

            FrameLayout avatar = new FrameLayout(context);
            LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(
                    UiUtils.dpToPx(context, 32),
                    UiUtils.dpToPx(context, 32)
            );
            avatarParams.rightMargin = UiUtils.dpToPx(context, 10);
            avatar.setLayoutParams(avatarParams);
            avatar.setBackgroundResource(R.drawable.bg_pill_glass);

            ImageView leaf = new ImageView(context);
            leaf.setImageResource(R.drawable.ic_hud_leaf);
            FrameLayout.LayoutParams leafParams = new FrameLayout.LayoutParams(
                    UiUtils.dpToPx(context, 16),
                    UiUtils.dpToPx(context, 16)
            );
            leafParams.gravity = Gravity.CENTER;
            avatar.addView(leaf, leafParams);

            bubbleWrapper.addView(avatar);
            bubbleWrapper.addView(contentBox);
        }

        container.addView(bubbleWrapper);
        if (scrollView != null) {
            scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
        }
        return bubbleWrapper;
    }
}
