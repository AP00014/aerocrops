package com.example.aerocrops.scanner.ui;

import android.Manifest;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.aerocrops.R;
import com.example.aerocrops.common.KeyboardInsetsHelper;
import com.example.aerocrops.common.RemoteImageLoader;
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
 * Human-crafted editorial Field Agronomist chat sheet:
 * - Fluid full-height flex sheet with pinned leaf specimen context strip
 * - Calm zero-state starter prompt rows that transition smoothly into conversation
 * - Clean right-aligned user bubbles + full-width editorial specialist replies with per-message Listen/Copy pills
 * - Natural Gemini 2.5 Neural TTS voice playback + dedicated live RMS voice recording bar
 */
public final class AiAgronomistSheetController {

    private static final int REQ_RECORD_AUDIO = 4102;
    private static final FastOutSlowInInterpolator EASE = new FastOutSlowInInterpolator();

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
        String thumbUrl = scan != null ? scan.imageUrl : null;
        showInternal(context, scanContext, thumbUrl, initialQuery, autoStartVoice);
    }

    private static void showInternal(
            @NonNull Context context,
            @NonNull DashboardModels.AgronomistScanContext scanContext,
            @Nullable String thumbUrl,
            @Nullable String initialQuery,
            boolean autoStartVoice
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        View sheet = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_ai_agronomist, null);
        dialog.setContentView(sheet);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        // Size sheet cleanly to 86% of screen height when keyboard is closed, shrinking gracefully when IME opens
        final int targetHeight = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.86f);
        final View[] bottomSheetHolder = {null};
        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            bottomSheetHolder[0] = bottomSheet;
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                if (lp != null) {
                    lp.height = targetHeight;
                    bottomSheet.setLayoutParams(lp);
                }
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setPeekHeight(targetHeight);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        // Header & Context Views
        TextView tvStatusLine = sheet.findViewById(R.id.tvAiStatusLine);
        View btnSpeakToggle = sheet.findViewById(R.id.btnAiSpeakToggle);
        ImageView ivSpeakToggleIcon = sheet.findViewById(R.id.ivSpeakToggleIcon);
        TextView tvSpeakToggleLabel = sheet.findViewById(R.id.tvSpeakToggleLabel);
        View btnCollapse = sheet.findViewById(R.id.btnAiCollapse);

        View layoutScanContextBar = sheet.findViewById(R.id.layoutScanContextBar);
        ImageView ivContextThumb = sheet.findViewById(R.id.ivContextThumb);
        TextView tvContextSubtitle = sheet.findViewById(R.id.tvAiContextSubtitle);
        View dotContextSeverity = sheet.findViewById(R.id.dotContextSeverity);
        TextView tvContextMeta = sheet.findViewById(R.id.tvContextMeta);

        // Conversation Views
        NestedScrollView scrollMessages = sheet.findViewById(R.id.scrollChatMessages);

        // Keep input dock flush above the keyboard on Android 9 through Android 15+
        View inputDock = sheet.findViewById(R.id.layoutAiChatInputDock);
        if (inputDock != null) {
            KeyboardInsetsHelper.bind(sheet, inputDock, (imeVisible, visibleFrameHeight, windowResizedForIme) -> {
                View bottomSheet = bottomSheetHolder[0];
                if (bottomSheet != null) {
                    ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                    int desiredHeight;
                    if (!imeVisible) {
                        desiredHeight = targetHeight;
                    } else if (windowResizedForIme) {
                        desiredHeight = Math.min(targetHeight, visibleFrameHeight);
                    } else {
                        desiredHeight = ViewGroup.LayoutParams.MATCH_PARENT;
                    }
                    if (lp != null && lp.height != desiredHeight) {
                        lp.height = desiredHeight;
                        bottomSheet.setLayoutParams(lp);
                    }
                }
                if (imeVisible && scrollMessages != null) {
                    scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
                }
            });
        }
        View layoutEmptyWelcome = sheet.findViewById(R.id.layoutEmptyWelcome);
        LinearLayout layoutStarterPrompts = sheet.findViewById(R.id.layoutStarterPrompts);
        LinearLayout layoutMessages = sheet.findViewById(R.id.layoutChatMessages);

        // Follow-up Strip & Composers
        View scrollSuggested = sheet.findViewById(R.id.scrollSuggestedChips);
        LinearLayout layoutSuggested = sheet.findViewById(R.id.layoutSuggestedChips);

        View layoutTextComposer = sheet.findViewById(R.id.layoutTextComposer);
        EditText etInput = sheet.findViewById(R.id.etAiInput);
        View btnMic = sheet.findViewById(R.id.btnMicFab);
        View btnSend = sheet.findViewById(R.id.btnAiSendMsg);
        ImageView ivSendIcon = sheet.findViewById(R.id.ivSendIcon);

        View layoutVoiceComposer = sheet.findViewById(R.id.layoutVoiceComposer);
        View btnVoiceCancel = sheet.findViewById(R.id.btnVoiceCancel);
        View btnVoiceDone = sheet.findViewById(R.id.btnVoiceDone);
        View dotRecordingPulse = sheet.findViewById(R.id.dotRecordingPulse);
        TextView tvLiveTranscript = sheet.findViewById(R.id.tvLiveTranscript);
        View[] voiceBars = new View[]{
                sheet.findViewById(R.id.voiceBar1),
                sheet.findViewById(R.id.voiceBar2),
                sheet.findViewById(R.id.voiceBar3),
                sheet.findViewById(R.id.voiceBar4),
                sheet.findViewById(R.id.voiceBar5)
        };

        // Bind Pinned Leaf Context Bar
        bindContextBar(
                layoutScanContextBar,
                ivContextThumb,
                tvContextSubtitle,
                dotContextSeverity,
                tvContextMeta,
                scanContext,
                thumbUrl
        );

        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> dialog.dismiss());
        }

        // Track active audio button state so the right message shows "Stop" while playing
        final TextView[] activePlayLabelRef = {null};
        final ImageView[] activePlayIconRef = {null};
        final String[] activePlayingTextRef = {null};

        Runnable resetActiveMessagePlayButton = () -> {
            if (activePlayLabelRef[0] != null) {
                activePlayLabelRef[0].setText("Listen");
                activePlayLabelRef[0].setTextColor(Color.parseColor("#475569"));
            }
            if (activePlayIconRef[0] != null) {
                activePlayIconRef[0].setImageResource(R.drawable.ic_play_triangle);
                activePlayIconRef[0].setColorFilter(Color.parseColor("#475569"));
            }
            activePlayLabelRef[0] = null;
            activePlayIconRef[0] = null;
            activePlayingTextRef[0] = null;
        };

        final boolean[] autoSpeakEnabled = {autoStartVoice};
        final AgronomistVoicePlayer voicePlayer = new AgronomistVoicePlayer(context, new AgronomistVoicePlayer.PlaybackListener() {
            @Override
            public void onLoading(@NonNull String voiceName) {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Preparing " + voiceName + " voice...");
                if (activePlayLabelRef[0] != null) activePlayLabelRef[0].setText("Loading...");
            }

            @Override
            public void onPlaying(@NonNull String voiceLabel) {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Speaking • " + voiceLabel);
                if (activePlayLabelRef[0] != null) {
                    activePlayLabelRef[0].setText("Stop");
                    activePlayLabelRef[0].setTextColor(Color.parseColor("#059669"));
                }
                if (activePlayIconRef[0] != null) {
                    activePlayIconRef[0].setImageResource(R.drawable.ic_chat_stop);
                    activePlayIconRef[0].setColorFilter(Color.parseColor("#059669"));
                }
            }

            @Override
            public void onCompleted() {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Plant, flower & crop care advisor");
                resetActiveMessagePlayButton.run();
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
            boolean on = autoSpeakEnabled[0];
            if (btnSpeakToggle != null) {
                btnSpeakToggle.setBackgroundResource(on ? R.drawable.bg_pill_emerald_risk : R.drawable.bg_chat_action_pill);
            }
            if (ivSpeakToggleIcon != null) {
                ivSpeakToggleIcon.setColorFilter(Color.parseColor(on ? "#059669" : "#64748B"));
            }
            if (tvSpeakToggleLabel != null) {
                tvSpeakToggleLabel.setText(on ? "Voice on" : "Voice");
                tvSpeakToggleLabel.setTextColor(Color.parseColor(on ? "#059669" : "#475569"));
            }
        };
        updateSpeakToggleUi.run();

        if (btnSpeakToggle != null) {
            btnSpeakToggle.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                autoSpeakEnabled[0] = !autoSpeakEnabled[0];
                if (!autoSpeakEnabled[0]) {
                    voicePlayer.stop();
                }
                updateSpeakToggleUi.run();
            });
        }

        // Smart Send Button visual state
        Runnable updateSendButtonUi = () -> {
            if (btnSend == null || ivSendIcon == null || etInput == null) return;
            boolean hasText = etInput.getText() != null && !TextUtils.isEmpty(etInput.getText().toString().trim());
            btnSend.setBackgroundResource(hasText ? R.drawable.bg_chat_send_active : R.drawable.bg_chat_send_inactive);
            ivSendIcon.setColorFilter(Color.parseColor(hasText ? "#FFFFFF" : "#94A3B8"));
            btnSend.setEnabled(hasText);
        };
        updateSendButtonUi.run();

        if (etInput != null) {
            etInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateSendButtonUi.run(); }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        AeroCropApiService apiService = ApiClient.getService(context);
        List<DashboardModels.AgronomistHistoryItem> history = new ArrayList<>();
        final SpeechRecognizer[] recognizerHolder = {null};
        final ObjectAnimator[] recordPulseAnim = {null};
        final AnimatorSet[] typingAnimHolder = {null};
        final boolean[] isListening = {false};
        final boolean[] voiceCancelled = {false};
        final boolean[] isRequestInFlight = {false};
        final String[] latestPartialTranscript = {""};

        // Forward reference for sending a message
        final java.util.function.Consumer<String>[] sendMessageRef = new java.util.function.Consumer[1];

        // Populate spacious zero-state starter prompt rows
        List<String> starterQuestions = buildInitialFollowUps(scanContext);
        if (layoutStarterPrompts != null) {
            layoutStarterPrompts.removeAllViews();
            for (String prompt : starterQuestions) {
                layoutStarterPrompts.addView(buildStarterPromptRow(context, prompt, () -> {
                    if (sendMessageRef[0] != null && !isRequestInFlight[0]) {
                        sendMessageRef[0].accept(prompt);
                    }
                }));
            }
        }

        java.util.function.Consumer<List<String>> renderFollowUpChips = (chips) -> {
            if (scrollSuggested == null || layoutSuggested == null) return;
            layoutSuggested.removeAllViews();
            if (chips == null || chips.isEmpty()) {
                scrollSuggested.setVisibility(View.GONE);
                return;
            }
            scrollSuggested.setVisibility(View.VISIBLE);
            int padH = UiUtils.dpToPx(context, 13);
            int padV = UiUtils.dpToPx(context, 8);
            int marginEnd = UiUtils.dpToPx(context, 8);
            for (String chipText : chips) {
                if (TextUtils.isEmpty(chipText)) continue;
                TextView chip = new TextView(context);
                chip.setText(chipText.trim());
                chip.setTextColor(Color.parseColor("#334155"));
                chip.setTextSize(12.5f);
                chip.setBackgroundResource(R.drawable.bg_chat_action_pill);
                chip.setPadding(padH, padV, padH, padV);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                lp.rightMargin = marginEnd;
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    if (sendMessageRef[0] != null && !isRequestInFlight[0]) {
                        sendMessageRef[0].accept(chipText.trim());
                    }
                });
                layoutSuggested.addView(chip);
            }
        };

        Runnable exitVoiceMode = () -> {
            isListening[0] = false;
            if (recordPulseAnim[0] != null) {
                recordPulseAnim[0].cancel();
                recordPulseAnim[0] = null;
            }
            if (layoutVoiceComposer != null) layoutVoiceComposer.setVisibility(View.GONE);
            if (layoutTextComposer != null) layoutTextComposer.setVisibility(View.VISIBLE);
            if (tvStatusLine != null) tvStatusLine.setText("Plant, flower & crop care advisor");
            for (View bar : voiceBars) {
                if (bar != null) bar.setScaleY(1f);
            }
        };

        sendMessageRef[0] = (query) -> {
            String trimmed = query != null ? query.trim() : "";
            if (TextUtils.isEmpty(trimmed) || isRequestInFlight[0]) return;

            isRequestInFlight[0] = true;
            voicePlayer.stop();

            if (layoutEmptyWelcome != null && layoutEmptyWelcome.getVisibility() == View.VISIBLE) {
                layoutEmptyWelcome.setVisibility(View.GONE);
            }
            if (scrollSuggested != null) {
                scrollSuggested.setVisibility(View.GONE);
            }
            if (tvStatusLine != null) tvStatusLine.setText("Thinking...");

            addUserBubble(context, layoutMessages, scrollMessages, trimmed);
            TypingIndicatorHandle typing = addTypingIndicator(context, layoutMessages, scrollMessages);
            typingAnimHolder[0] = typing.animator;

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
                    typing.remove(layoutMessages);
                    typingAnimHolder[0] = null;
                    if (!dialog.isShowing()) return;
                    if (tvStatusLine != null) tvStatusLine.setText("Plant, flower & crop care advisor");

                    if (response.isSuccessful()
                            && response.body() != null
                            && response.body().success
                            && response.body().data != null
                            && !TextUtils.isEmpty(response.body().data.reply)) {
                        DashboardModels.AgronomistChatResponse data = response.body().data;
                        String reply = data.reply.trim();
                        history.add(new DashboardModels.AgronomistHistoryItem("assistant", reply));

                        ReplyAudioControls controls = addEditorialReply(
                                context,
                                layoutMessages,
                                scrollMessages,
                                reply,
                                false,
                                (clickedLabel, clickedIcon) -> {
                                    if (voicePlayer.isBusy() && reply.equals(activePlayingTextRef[0])) {
                                        voicePlayer.stop();
                                        return;
                                    }
                                    resetActiveMessagePlayButton.run();
                                    activePlayLabelRef[0] = clickedLabel;
                                    activePlayIconRef[0] = clickedIcon;
                                    activePlayingTextRef[0] = reply;
                                    voicePlayer.speak(reply);
                                }
                        );

                        if (data.suggestedFollowUps != null && !data.suggestedFollowUps.isEmpty()) {
                            renderFollowUpChips.accept(data.suggestedFollowUps);
                        }

                        if (autoSpeakEnabled[0] && controls != null) {
                            resetActiveMessagePlayButton.run();
                            activePlayLabelRef[0] = controls.playLabel;
                            activePlayIconRef[0] = controls.playIcon;
                            activePlayingTextRef[0] = reply;
                            voicePlayer.speak(reply);
                        } else {
                            // Pre-fetch in background so tapping "Listen" starts speaking immediately
                            voicePlayer.prefetch(reply);
                        }
                    } else {
                        String err = ApiResponse.extractErrorMessage(response, "Could not get a response right now.");
                        addEditorialReply(context, layoutMessages, scrollMessages, err, true, null);
                    }
                }

                @Override
                public void onFailure(
                        @NonNull Call<ApiResponse<DashboardModels.AgronomistChatResponse>> call,
                        @NonNull Throwable t
                ) {
                    isRequestInFlight[0] = false;
                    typing.remove(layoutMessages);
                    typingAnimHolder[0] = null;
                    if (!dialog.isShowing()) return;
                    if (tvStatusLine != null) tvStatusLine.setText("Offline");
                    addEditorialReply(
                            context,
                            layoutMessages,
                            scrollMessages,
                            "Unable to reach the server right now. Check your connection and try again.",
                            true,
                            null
                    );
                }
            });
        };

        // Dedicated Live Voice Capture
        Runnable startVoiceCapture = () -> {
            if (isListening[0]) return;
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
                Toast.makeText(context, "Speech recognition is unavailable on this device.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (recognizerHolder[0] == null) {
                recognizerHolder[0] = SpeechRecognizer.createSpeechRecognizer(context);
                recognizerHolder[0].setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {}
                    @Override public void onBeginningOfSpeech() {}

                    @Override
                    public void onRmsChanged(float rmsdB) {
                        float normalized = Math.max(0.25f, Math.min(1.4f, (rmsdB + 2f) / 9.5f));
                        float[] shape = {0.65f, 1.15f, 0.90f, 1.05f, 0.60f};
                        for (int i = 0; i < voiceBars.length; i++) {
                            if (voiceBars[i] != null) {
                                voiceBars[i].setScaleY(Math.max(0.25f, normalized * shape[i]));
                            }
                        }
                    }

                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() {}

                    @Override
                    public void onError(int error) {
                        boolean wasCancelled = voiceCancelled[0];
                        exitVoiceMode.run();
                        if (!wasCancelled) {
                            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                Toast.makeText(context, "Didn't catch that — tap mic to try again.", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(context, "Voice capture stopped (" + error + ").", Toast.LENGTH_SHORT).show();
                            }
                        }
                    }

                    @Override
                    public void onPartialResults(Bundle partialResults) {
                        ArrayList<String> partial = partialResults != null
                                ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                : null;
                        if (partial != null && !partial.isEmpty() && !TextUtils.isEmpty(partial.get(0))) {
                            latestPartialTranscript[0] = partial.get(0);
                            if (tvLiveTranscript != null) tvLiveTranscript.setText(partial.get(0));
                        }
                    }

                    @Override
                    public void onResults(Bundle results) {
                        boolean wasCancelled = voiceCancelled[0];
                        exitVoiceMode.run();
                        if (wasCancelled) return;
                        ArrayList<String> matches = results != null
                                ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                : null;
                        String transcript = (matches != null && !matches.isEmpty())
                                ? matches.get(0)
                                : latestPartialTranscript[0];
                        if (!TextUtils.isEmpty(transcript)) {
                            sendMessageRef[0].accept(transcript);
                        }
                    }

                    @Override public void onEvent(int eventType, Bundle params) {}
                });
            }

            voiceCancelled[0] = false;
            latestPartialTranscript[0] = "";
            isListening[0] = true;

            if (scrollSuggested != null) scrollSuggested.setVisibility(View.GONE);
            if (layoutTextComposer != null) layoutTextComposer.setVisibility(View.GONE);
            if (layoutVoiceComposer != null) layoutVoiceComposer.setVisibility(View.VISIBLE);
            if (tvLiveTranscript != null) tvLiveTranscript.setText("Listening...");
            if (tvStatusLine != null) tvStatusLine.setText("Listening to your question...");

            if (dotRecordingPulse != null) {
                ObjectAnimator pulse = ObjectAnimator.ofFloat(dotRecordingPulse, "alpha", 1f, 0.25f);
                pulse.setDuration(650L);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.setRepeatMode(ValueAnimator.REVERSE);
                pulse.start();
                recordPulseAnim[0] = pulse;
            }

            Intent speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
            speechIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            speechIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            recognizerHolder[0].startListening(speechIntent);
        };

        if (btnMic != null) {
            btnMic.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                startVoiceCapture.run();
            });
        }

        if (btnVoiceCancel != null) {
            btnVoiceCancel.setOnClickListener(v -> {
                voiceCancelled[0] = true;
                if (recognizerHolder[0] != null) recognizerHolder[0].cancel();
                exitVoiceMode.run();
            });
        }

        if (btnVoiceDone != null) {
            btnVoiceDone.setOnClickListener(v -> {
                if (recognizerHolder[0] != null) recognizerHolder[0].stopListening();
            });
        }

        Runnable submitFromInput = () -> {
            if (etInput == null) return;
            String query = etInput.getText() != null ? etInput.getText().toString().trim() : "";
            if (TextUtils.isEmpty(query)) return;
            etInput.setText("");
            sendMessageRef[0].accept(query);
        };

        if (btnSend != null) {
            btnSend.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                submitFromInput.run();
            });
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
            if (recordPulseAnim[0] != null) recordPulseAnim[0].cancel();
            if (typingAnimHolder[0] != null) typingAnimHolder[0].cancel();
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
            sheet.postDelayed(startVoiceCapture, 280L);
        }
    }

    private static void bindContextBar(
            @Nullable View container,
            @Nullable ImageView ivThumb,
            @Nullable TextView tvSubtitle,
            @Nullable View dotSeverity,
            @Nullable TextView tvMeta,
            @NonNull DashboardModels.AgronomistScanContext ctx,
            @Nullable String thumbUrl
    ) {
        if (container == null) return;
        boolean hasContext = !TextUtils.isEmpty(ctx.condition) || !TextUtils.isEmpty(ctx.cropType);
        if (!hasContext) {
            container.setVisibility(View.GONE);
            return;
        }
        container.setVisibility(View.VISIBLE);

        if (ivThumb != null && !TextUtils.isEmpty(thumbUrl)) {
            RemoteImageLoader.load(ivThumb, thumbUrl, 160, 0);
        }

        String crop = !TextUtils.isEmpty(ctx.cropType)
                && !"Unknown Crop".equalsIgnoreCase(ctx.cropType)
                && !"Unknown".equalsIgnoreCase(ctx.cropType)
                ? ctx.cropType.trim()
                : "";
        String condition = !TextUtils.isEmpty(ctx.condition) ? ctx.condition.trim() : "";
        if (tvSubtitle != null) {
            if (!crop.isEmpty() && !condition.isEmpty()) {
                tvSubtitle.setText(crop + " • " + condition);
            } else if (!crop.isEmpty()) {
                tvSubtitle.setText(crop);
            } else {
                tvSubtitle.setText(condition);
            }
        }

        String sev = !TextUtils.isEmpty(ctx.severity) ? ctx.severity.trim().toLowerCase(Locale.US) : "healthy";
        if (dotSeverity != null) {
            if ("critical".equals(sev) || "high".equals(sev)) {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_red);
            } else if ("moderate".equals(sev) || "low".equals(sev)) {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_amber);
            } else {
                dotSeverity.setBackgroundResource(R.drawable.ic_status_dot_emerald);
            }
        }

        if (tvMeta != null) {
            StringBuilder meta = new StringBuilder(UiUtils.capitalizeWords(sev));
            if (ctx.ndviEstimate != null && ctx.ndviEstimate > 0) {
                meta.append(" • NDVI ").append(String.format(Locale.US, "%.2f", ctx.ndviEstimate));
            }
            if (!TextUtils.isEmpty(ctx.pathogen) && !"null".equalsIgnoreCase(ctx.pathogen)) {
                meta.append(" • ").append(ctx.pathogen.trim());
            }
            tvMeta.setText(meta.toString());
        }
    }

    private static View buildStarterPromptRow(
            @NonNull Context context,
            @NonNull String promptText,
            @NonNull Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_chat_starter_row);
        row.setClickable(true);
        row.setFocusable(true);
        int padH = UiUtils.dpToPx(context, 14);
        int padV = UiUtils.dpToPx(context, 13);
        row.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = UiUtils.dpToPx(context, 8);
        row.setLayoutParams(lp);

        TextView tvText = new TextView(context);
        tvText.setText(promptText);
        tvText.setTextColor(Color.parseColor("#0F172A"));
        tvText.setTextSize(14f);
        tvText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvArrow = new TextView(context);
        tvArrow.setText("→");
        tvArrow.setTextColor(Color.parseColor("#64748B"));
        tvArrow.setTextSize(14f);
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        arrowLp.leftMargin = UiUtils.dpToPx(context, 10);
        tvArrow.setLayoutParams(arrowLp);

        row.addView(tvText);
        row.addView(tvArrow);
        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            onClick.run();
        });
        return row;
    }

    private static void addUserBubble(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text
    ) {
        if (container == null) return;

        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.HORIZONTAL);
        wrapper.setGravity(Gravity.END);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        wp.bottomMargin = UiUtils.dpToPx(context, 16);
        wrapper.setLayoutParams(wp);

        TextView bubble = new TextView(context);
        bubble.setText(text);
        bubble.setTextColor(Color.parseColor("#FFFFFF"));
        bubble.setTextSize(14.5f);
        bubble.setLineSpacing(UiUtils.dpToPx(context, 2), 1f);
        bubble.setBackgroundResource(R.drawable.bg_chat_user_bubble);
        bubble.setPadding(
                UiUtils.dpToPx(context, 16),
                UiUtils.dpToPx(context, 11),
                UiUtils.dpToPx(context, 16),
                UiUtils.dpToPx(context, 11)
        );
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bp.leftMargin = UiUtils.dpToPx(context, 56);
        bubble.setLayoutParams(bp);

        wrapper.addView(bubble);
        animateMessageIn(wrapper);
        container.addView(wrapper);
        scrollToBottom(scrollView);
    }

    private interface PlayToggleCallback {
        void onToggle(@NonNull TextView labelView, @NonNull ImageView iconView);
    }

    private static final class ReplyAudioControls {
        final TextView playLabel;
        final ImageView playIcon;

        ReplyAudioControls(TextView playLabel, ImageView playIcon) {
            this.playLabel = playLabel;
            this.playIcon = playIcon;
        }
    }

    @Nullable
    private static ReplyAudioControls addEditorialReply(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text,
            boolean isError,
            @Nullable PlayToggleCallback onPlayToggle
    ) {
        if (container == null) return null;

        LinearLayout block = new LinearLayout(context);
        block.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bp.bottomMargin = UiUtils.dpToPx(context, 20);
        bp.rightMargin = UiUtils.dpToPx(context, 10);
        block.setLayoutParams(bp);

        TextView body = new TextView(context);
        body.setText(text);
        body.setTextSize(15f);
        body.setLineSpacing(UiUtils.dpToPx(context, 4), 1.05f);
        body.setTextColor(Color.parseColor(isError ? "#DC2626" : "#0F172A"));
        block.addView(body);

        ReplyAudioControls controls = null;
        if (!isError && onPlayToggle != null) {
            LinearLayout actionsRow = new LinearLayout(context);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            actionsRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            ap.topMargin = UiUtils.dpToPx(context, 10);
            actionsRow.setLayoutParams(ap);

            // Listen / Stop pill
            LinearLayout playPill = new LinearLayout(context);
            playPill.setOrientation(LinearLayout.HORIZONTAL);
            playPill.setGravity(Gravity.CENTER_VERTICAL);
            playPill.setBackgroundResource(R.drawable.bg_chat_action_pill);
            playPill.setClickable(true);
            playPill.setFocusable(true);
            playPill.setPadding(
                    UiUtils.dpToPx(context, 11),
                    UiUtils.dpToPx(context, 6),
                    UiUtils.dpToPx(context, 12),
                    UiUtils.dpToPx(context, 6)
            );

            ImageView ivPlay = new ImageView(context);
            ivPlay.setImageResource(R.drawable.ic_play_triangle);
            ivPlay.setColorFilter(Color.parseColor("#475569"));
            int iconSize = UiUtils.dpToPx(context, 12);
            ivPlay.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));

            TextView tvPlay = new TextView(context);
            tvPlay.setText("Listen");
            tvPlay.setTextSize(12f);
            tvPlay.setTextColor(Color.parseColor("#475569"));
            LinearLayout.LayoutParams lpPlay = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lpPlay.leftMargin = UiUtils.dpToPx(context, 6);
            tvPlay.setLayoutParams(lpPlay);

            playPill.addView(ivPlay);
            playPill.addView(tvPlay);
            playPill.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                onPlayToggle.onToggle(tvPlay, ivPlay);
            });
            actionsRow.addView(playPill);

            // Copy pill
            LinearLayout copyPill = new LinearLayout(context);
            copyPill.setOrientation(LinearLayout.HORIZONTAL);
            copyPill.setGravity(Gravity.CENTER_VERTICAL);
            copyPill.setBackgroundResource(R.drawable.bg_chat_action_pill);
            copyPill.setClickable(true);
            copyPill.setFocusable(true);
            copyPill.setPadding(
                    UiUtils.dpToPx(context, 11),
                    UiUtils.dpToPx(context, 6),
                    UiUtils.dpToPx(context, 12),
                    UiUtils.dpToPx(context, 6)
            );
            LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cpLp.leftMargin = UiUtils.dpToPx(context, 8);
            copyPill.setLayoutParams(cpLp);

            ImageView ivCopy = new ImageView(context);
            ivCopy.setImageResource(R.drawable.ic_chat_copy);
            ivCopy.setColorFilter(Color.parseColor("#475569"));
            int copySize = UiUtils.dpToPx(context, 13);
            ivCopy.setLayoutParams(new LinearLayout.LayoutParams(copySize, copySize));

            TextView tvCopy = new TextView(context);
            tvCopy.setText("Copy");
            tvCopy.setTextSize(12f);
            tvCopy.setTextColor(Color.parseColor("#475569"));
            LinearLayout.LayoutParams lpCopy = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lpCopy.leftMargin = UiUtils.dpToPx(context, 6);
            tvCopy.setLayoutParams(lpCopy);

            copyPill.addView(ivCopy);
            copyPill.addView(tvCopy);
            copyPill.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Agronomist Advice", text));
                    tvCopy.setText("Copied");
                    tvCopy.setTextColor(Color.parseColor("#059669"));
                    copyPill.postDelayed(() -> {
                        tvCopy.setText("Copy");
                        tvCopy.setTextColor(Color.parseColor("#475569"));
                    }, 1400L);
                }
            });
            actionsRow.addView(copyPill);

            block.addView(actionsRow);
            controls = new ReplyAudioControls(tvPlay, ivPlay);
        }

        animateMessageIn(block);
        container.addView(block);
        scrollToBottom(scrollView);
        return controls;
    }

    private static final class TypingIndicatorHandle {
        final View view;
        final AnimatorSet animator;

        TypingIndicatorHandle(View view, AnimatorSet animator) {
            this.view = view;
            this.animator = animator;
        }

        void remove(@Nullable LinearLayout parent) {
            if (animator != null) animator.cancel();
            if (parent != null && view != null) parent.removeView(view);
        }
    }

    private static TypingIndicatorHandle addTypingIndicator(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rp.topMargin = UiUtils.dpToPx(context, 4);
        rp.bottomMargin = UiUtils.dpToPx(context, 18);
        row.setLayoutParams(rp);

        int dotSize = UiUtils.dpToPx(context, 7);
        int dotGap = UiUtils.dpToPx(context, 5);
        AnimatorSet set = new AnimatorSet();
        List<android.animation.Animator> anims = new ArrayList<>();

        for (int i = 0; i < 3; i++) {
            View dot = new View(context);
            dot.setBackgroundResource(R.drawable.ic_status_dot_emerald);
            dot.setAlpha(0.3f);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(dotSize, dotSize);
            if (i > 0) dp.leftMargin = dotGap;
            dot.setLayoutParams(dp);
            row.addView(dot);

            ObjectAnimator alpha = ObjectAnimator.ofFloat(dot, "alpha", 0.25f, 1f);
            alpha.setDuration(480L);
            alpha.setStartDelay(i * 150L);
            alpha.setRepeatCount(ValueAnimator.INFINITE);
            alpha.setRepeatMode(ValueAnimator.REVERSE);
            anims.add(alpha);
        }

        set.playTogether(anims);
        set.start();

        if (container != null) {
            container.addView(row);
            scrollToBottom(scrollView);
        }
        return new TypingIndicatorHandle(row, set);
    }

    private static void animateMessageIn(@NonNull View view) {
        view.setAlpha(0f);
        view.setTranslationY(UiUtils.dpToPx(view.getContext(), 8));
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(EASE)
                .start();
    }

    private static void scrollToBottom(@Nullable NestedScrollView scrollView) {
        if (scrollView != null) {
            scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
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
            ctx.weatherImpact = scan.diagnosis.weatherImpact;
            ctx.weatherContext = scan.diagnosis.weatherContext;
            ctx.recommendations = scan.diagnosis.recommendations;
        } else {
            ctx.cropType = scan.cropType;
            ctx.severity = scan.severity;
            ctx.summary = scan.notes;
        }
        return ctx;
    }

    @NonNull
    private static List<String> buildInitialFollowUps(@NonNull DashboardModels.AgronomistScanContext ctx) {
        String sev = ctx.severity != null ? ctx.severity.toLowerCase(Locale.US) : "healthy";
        if ("healthy".equals(sev) || "none".equals(sev)) {
            return Arrays.asList(
                    "How often should I re-scan this crop?",
                    "Best preventive care before humid weather?",
                    "What early warning signs should I watch for?"
            );
        }
        return Arrays.asList(
                "Can I treat this organically?",
                "Should I prune the affected leaves first?",
                "Will this spread to nearby plants?"
        );
    }
}
