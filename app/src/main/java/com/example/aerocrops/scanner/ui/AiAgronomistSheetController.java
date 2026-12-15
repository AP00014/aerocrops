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
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Single source of truth for the AI Agronomist interactive assistant bottom sheet.
 * Connects to POST /api/v1/agronomist/chat (with offline fallback) and Android SpeechRecognizer.
 */
public final class AiAgronomistSheetController {

    private static final int REQ_RECORD_AUDIO = 4102;

    private AiAgronomistSheetController() {}

    public static void show(
            @NonNull Context context,
            @Nullable DashboardModels.ScanRecord scan,
            @Nullable String initialQuery
    ) {
        DashboardModels.AgronomistScanContext scanContext = buildScanContext(scan);
        showInternal(context, scanContext, initialQuery);
    }

    public static void show(
            @NonNull Context context,
            @Nullable String condition,
            @Nullable String pathogen,
            @Nullable String primaryRecommendation,
            @Nullable String initialQuery
    ) {
        DashboardModels.AgronomistScanContext scanContext = new DashboardModels.AgronomistScanContext();
        scanContext.condition = condition;
        scanContext.pathogen = pathogen;
        if (!TextUtils.isEmpty(primaryRecommendation)) {
            scanContext.recommendations = new ArrayList<>();
            scanContext.recommendations.add(primaryRecommendation);
        }
        showInternal(context, scanContext, initialQuery);
    }

    private static void showInternal(
            @NonNull Context context,
            @NonNull DashboardModels.AgronomistScanContext scanContext,
            @Nullable String initialQuery
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View sheet = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_ai_agronomist, null);
        dialog.setContentView(sheet);

        View btnCollapse = sheet.findViewById(R.id.btnAiCollapse);
        View btnMic = sheet.findViewById(R.id.btnMicFab);
        View btnSend = sheet.findViewById(R.id.btnAiSendMsg);
        EditText etInput = sheet.findViewById(R.id.etAiInput);
        TextView tvSubtitle = sheet.findViewById(R.id.tvAiContextSubtitle);
        NestedScrollView scrollMessages = sheet.findViewById(R.id.scrollChatMessages);
        LinearLayout layoutMessages = sheet.findViewById(R.id.layoutChatMessages);
        View waveLeft = sheet.findViewById(R.id.layoutVoiceWaveformContainer);
        View waveRight = sheet.findViewById(R.id.layoutVoiceWaveRightContainer);

        if (tvSubtitle != null) {
            String cond = !TextUtils.isEmpty(scanContext.condition) ? scanContext.condition : "Leaf Specimen";
            String crop = !TextUtils.isEmpty(scanContext.cropType) ? scanContext.cropType + " • " : "";
            tvSubtitle.setText(crop + cond);
        }

        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> dialog.dismiss());
        }

        AeroCropApiService apiService = ApiClient.getService(context);
        List<DashboardModels.AgronomistHistoryItem> history = new ArrayList<>();
        final SpeechRecognizer[] recognizerHolder = {null};
        final boolean[] isListening = {false};

        // Initial dynamic greeting grounded in the actual scanned leaf
        String greeting = buildGreeting(scanContext);
        addChatMessage(context, layoutMessages, scrollMessages, greeting, false);

        Runnable stopListeningUi = () -> {
            isListening[0] = false;
            if (waveLeft != null) waveLeft.setVisibility(View.GONE);
            if (waveRight != null) waveRight.setVisibility(View.GONE);
            if (etInput != null) etInput.setHint("Type a message...");
        };

        final java.util.function.Consumer<String> sendMessage = (query) -> {
            String trimmed = query != null ? query.trim() : "";
            if (TextUtils.isEmpty(trimmed)) return;

            addChatMessage(context, layoutMessages, scrollMessages, trimmed, true);
            View thinkingBubble = addChatMessage(context, layoutMessages, scrollMessages, "Thinking...", false);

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
                    if (!dialog.isShowing()) return;
                    if (layoutMessages != null && thinkingBubble != null) {
                        layoutMessages.removeView(thinkingBubble);
                    }
                    String reply;
                    if (response.isSuccessful()
                            && response.body() != null
                            && response.body().success
                            && response.body().data != null
                            && !TextUtils.isEmpty(response.body().data.reply)) {
                        reply = response.body().data.reply.trim();
                    } else {
                        reply = buildOfflineFallbackReply(trimmed, scanContext);
                    }
                    history.add(new DashboardModels.AgronomistHistoryItem("assistant", reply));
                    addChatMessage(context, layoutMessages, scrollMessages, reply, false);
                }

                @Override
                public void onFailure(
                        @NonNull Call<ApiResponse<DashboardModels.AgronomistChatResponse>> call,
                        @NonNull Throwable t
                ) {
                    if (!dialog.isShowing()) return;
                    if (layoutMessages != null && thinkingBubble != null) {
                        layoutMessages.removeView(thinkingBubble);
                    }
                    String reply = buildOfflineFallbackReply(trimmed, scanContext);
                    history.add(new DashboardModels.AgronomistHistoryItem("assistant", reply));
                    addChatMessage(context, layoutMessages, scrollMessages, reply, false);
                }
            });
        };

        if (btnMic != null) {
            btnMic.setOnClickListener(v -> {
                if (isListening[0]) {
                    if (recognizerHolder[0] != null) {
                        recognizerHolder[0].stopListening();
                    }
                    stopListeningUi.run();
                    return;
                }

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
                    Toast.makeText(context, "Voice recognition is unavailable on this device.", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (recognizerHolder[0] == null) {
                    recognizerHolder[0] = SpeechRecognizer.createSpeechRecognizer(context);
                    recognizerHolder[0].setRecognitionListener(new RecognitionListener() {
                        @Override public void onReadyForSpeech(Bundle params) {}
                        @Override public void onBeginningOfSpeech() {}
                        @Override public void onRmsChanged(float rmsdB) {}
                        @Override public void onBufferReceived(byte[] buffer) {}
                        @Override public void onEndOfSpeech() { stopListeningUi.run(); }

                        @Override
                        public void onError(int error) {
                            stopListeningUi.run();
                            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                Toast.makeText(context, "Could not capture voice input.", Toast.LENGTH_SHORT).show();
                            }
                        }

                        @Override
                        public void onResults(Bundle results) {
                            stopListeningUi.run();
                            ArrayList<String> matches = results != null
                                    ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    : null;
                            if (matches != null && !matches.isEmpty() && !TextUtils.isEmpty(matches.get(0))) {
                                sendMessage.accept(matches.get(0));
                            }
                        }

                        @Override public void onPartialResults(Bundle partialResults) {}
                        @Override public void onEvent(int eventType, Bundle params) {}
                    });
                }

                Intent speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
                speechIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

                isListening[0] = true;
                if (waveLeft != null) waveLeft.setVisibility(View.VISIBLE);
                if (waveRight != null) waveRight.setVisibility(View.VISIBLE);
                if (etInput != null) etInput.setHint("Listening... Speak now");
                recognizerHolder[0].startListening(speechIntent);
            });
        }

        Runnable submitFromInput = () -> {
            if (etInput == null) return;
            String query = etInput.getText() != null ? etInput.getText().toString().trim() : "";
            if (TextUtils.isEmpty(query)) return;
            etInput.setText("");
            sendMessage.accept(query);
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
        });

        if (!TextUtils.isEmpty(initialQuery)) {
            sendMessage.accept(initialQuery);
        }

        dialog.show();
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
        return "I've loaded your " + cropPrefix + "scan (" + condition
                + "). Ask me about organic treatments, pruning, watering, or re-scan timing.";
    }

    @NonNull
    private static String buildOfflineFallbackReply(
            @NonNull String query,
            @NonNull DashboardModels.AgronomistScanContext ctx
    ) {
        String lower = query.toLowerCase(Locale.US);
        String condLabel = !TextUtils.isEmpty(ctx.condition) ? ctx.condition : "this leaf sample";
        String primaryRec = (ctx.recommendations != null && !ctx.recommendations.isEmpty())
                ? ctx.recommendations.get(0)
                : null;

        if (lower.contains("rain") || lower.contains("spray") || lower.contains("when")) {
            return "Wait until rain passes and foliage stays dry for at least 4 hours before applying treatment for "
                    + condLabel + ". Early morning offers calmer air and better coverage.";
        }
        if (lower.contains("prune") || lower.contains("cut") || lower.contains("leaves")) {
            return "Prune heavily affected lower leaves into a sealed bag to slow spore spread, and sanitize shears with alcohol between plants.";
        }
        if (lower.contains("organic") || lower.contains("fungicide") || lower.contains("treat")) {
            String base = !TextUtils.isEmpty(primaryRec)
                    ? primaryRec
                    : "Apply a targeted copper or biological fungicide during a dry morning window.";
            return "For " + condLabel + (!TextUtils.isEmpty(ctx.pathogen) ? " (" + ctx.pathogen + ")" : "") + ": " + base;
        }
        if (lower.contains("spread") || lower.contains("risk") || lower.contains("neighbor")) {
            return "Inspect adjacent plants within 3–5 meters of " + condLabel
                    + " and avoid evening overhead watering to reduce leaf wetness.";
        }
        if (!TextUtils.isEmpty(primaryRec)) {
            return "Based on " + condLabel + ", recommended next step: " + primaryRec;
        }
        return "For " + condLabel + ", monitor nearby foliage and capture a follow-up leaf scan in 48–72 hours.";
    }

    @Nullable
    private static View addChatMessage(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text,
            boolean isUser
    ) {
        if (container == null) return null;

        LinearLayout bubbleWrapper = new LinearLayout(context);
        bubbleWrapper.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = UiUtils.dpToPx(context, 12);

        TextView textView = new TextView(context);
        textView.setText(text);
        textView.setTextSize(13.5f);
        textView.setLineSpacing(UiUtils.dpToPx(context, 2), 1f);
        textView.setTextColor(Color.parseColor(isUser ? "#F3F7F5" : "#E2ECE7"));
        textView.setPadding(
                UiUtils.dpToPx(context, 14),
                UiUtils.dpToPx(context, 10),
                UiUtils.dpToPx(context, 14),
                UiUtils.dpToPx(context, 10)
        );
        textView.setBackgroundResource(isUser ? R.drawable.bg_chat_user_bubble : R.drawable.bg_chat_ai_bubble);

        if (isUser) {
            params.gravity = Gravity.END;
            params.leftMargin = UiUtils.dpToPx(context, 48);
            bubbleWrapper.setLayoutParams(params);
            bubbleWrapper.addView(textView);
        } else {
            params.gravity = Gravity.START;
            params.rightMargin = UiUtils.dpToPx(context, 24);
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
            bubbleWrapper.addView(textView);
        }

        container.addView(bubbleWrapper);
        if (scrollView != null) {
            scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
        }
        return bubbleWrapper;
    }
}
