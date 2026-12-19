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
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import androidx.appcompat.app.AlertDialog;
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
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.ScannerActivity;
import com.example.aerocrops.scanner.data.AgronomistChatStore;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;

import java.net.SocketTimeoutException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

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
        String scanId = scan != null ? scan.id : null;
        showInternal(context, scanContext, thumbUrl, scanId, initialQuery, autoStartVoice);
    }

    private static void showInternal(
            @NonNull Context context,
            @NonNull DashboardModels.AgronomistScanContext initialScanContext,
            @Nullable String initialThumbUrl,
            @Nullable String initialScanId,
            @Nullable String initialQuery,
            boolean autoStartVoice
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        View sheet = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_ai_agronomist, null);
        dialog.setContentView(sheet);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            );
        }

        // Size sheet cleanly to 88% of screen height when keyboard is closed, adapting cleanly on every phone size when IME opens
        final int targetHeight = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.88f);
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
                behavior.setDraggable(true);
            }
        });

        // Header & Context Views
        View viewWelcomeGlow = sheet.findViewById(R.id.viewAiWelcomeGlow);
        View ivWelcomeSparkle = sheet.findViewById(R.id.ivAiWelcomeSparkle);
        TextView tvHeaderTitle = sheet.findViewById(R.id.tvAiHeaderTitle);
        TextView tvStatusLine = sheet.findViewById(R.id.tvAiStatusLine);
        TextView tvWelcomeHeadline = sheet.findViewById(R.id.tvWelcomeHeadline);
        View btnHistory = sheet.findViewById(R.id.btnAiHistory);
        TextView tvHistoryLabel = sheet.findViewById(R.id.tvHistoryLabel);
        View btnSpeakToggle = sheet.findViewById(R.id.btnAiSpeakToggle);
        ImageView ivSpeakToggleIcon = sheet.findViewById(R.id.ivSpeakToggleIcon);
        TextView tvSpeakToggleLabel = sheet.findViewById(R.id.tvSpeakToggleLabel);
        View btnCollapse = sheet.findViewById(R.id.btnAiCollapse);

        View layoutScanContextBar = sheet.findViewById(R.id.layoutScanContextBar);
        ImageView ivContextThumb = sheet.findViewById(R.id.ivContextThumb);
        TextView tvContextSubtitle = sheet.findViewById(R.id.tvAiContextSubtitle);
        View dotContextSeverity = sheet.findViewById(R.id.dotContextSeverity);
        TextView tvContextMeta = sheet.findViewById(R.id.tvContextMeta);
        TextView tvContextSavedBadge = sheet.findViewById(R.id.tvContextSavedBadge);

        // Saved Plant Chats Overlay Panel
        View layoutHistoryPanel = sheet.findViewById(R.id.layoutAiHistoryPanel);
        View btnCloseHistoryPanel = sheet.findViewById(R.id.btnCloseHistoryPanel);
        TextView tvHistoryPanelSubtitle = sheet.findViewById(R.id.tvHistoryPanelSubtitle);
        TextView tvSavedThreadsEmpty = sheet.findViewById(R.id.tvSavedThreadsEmpty);
        LinearLayout layoutSavedThreadsList = sheet.findViewById(R.id.layoutSavedThreadsList);

        // Conversation Views
        NestedScrollView scrollMessages = sheet.findViewById(R.id.scrollChatMessages);

        // Keep input dock flush right on top of the keyboard on every screen size & Android version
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
                        // Window already shrunk above the keyboard: fill available height cleanly so nothing squishes
                        desiredHeight = Math.min(targetHeight, visibleFrameHeight);
                    } else {
                        // Edge-to-Edge overlay: expand sheet to full height while inputDock's bottom padding sits flush on IME
                        desiredHeight = ViewGroup.LayoutParams.MATCH_PARENT;
                    }
                    if (lp != null && lp.height != desiredHeight) {
                        lp.height = desiredHeight;
                        bottomSheet.setLayoutParams(lp);
                    }
                    BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                    behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                }
                // Compact welcome ornament while keyboard is open so small screens stay roomy
                if (ivWelcomeSparkle != null) {
                    ivWelcomeSparkle.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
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

        // Active Plant Thread State (auto-persisted per crop/plant so growers can refer back anytime)
        final DashboardModels.AgronomistScanContext[] activeScanContext = {initialScanContext};
        final String[] activeThumbUrl = {initialThumbUrl};
        final String[] activeThreadKey = {AgronomistChatStore.resolveThreadKey(initialScanContext, initialScanId)};
        final long[] lastRenderedMsgTs = {0L};

        // Bind Pinned Leaf Context Bar
        bindContextBar(
                layoutScanContextBar,
                ivContextThumb,
                tvContextSubtitle,
                dotContextSeverity,
                tvContextMeta,
                activeScanContext[0],
                activeThumbUrl[0]
        );

        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> dialog.dismiss());
        }

        // Track active audio icon state so the right reply tints emerald / shows Stop while playing
        final ImageView[] activePlayIconRef = {null};
        final String[] activePlayingTextRef = {null};

        Runnable resetActiveMessagePlayButton = () -> {
            if (activePlayIconRef[0] != null) {
                activePlayIconRef[0].setImageResource(R.drawable.ic_listen);
                activePlayIconRef[0].setImageTintList(ColorStateList.valueOf(Color.parseColor("#475569")));
                activePlayIconRef[0].setAlpha(1f);
            }
            activePlayIconRef[0] = null;
            activePlayingTextRef[0] = null;
        };

        final boolean[] autoSpeakEnabled = {autoStartVoice};
        final AgronomistVoicePlayer voicePlayer = new AgronomistVoicePlayer(context, new AgronomistVoicePlayer.PlaybackListener() {
            @Override
            public void onLoading(@NonNull String voiceName) {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Preparing " + voiceName + " voice...");
                if (activePlayIconRef[0] != null) {
                    activePlayIconRef[0].setImageResource(R.drawable.ic_listen);
                    activePlayIconRef[0].setImageTintList(ColorStateList.valueOf(Color.parseColor("#059669")));
                    activePlayIconRef[0].setAlpha(0.55f);
                }
            }

            @Override
            public void onPlaying(@NonNull String voiceLabel) {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Speaking • " + voiceLabel);
                if (activePlayIconRef[0] != null) {
                    activePlayIconRef[0].setImageResource(R.drawable.ic_chat_stop);
                    activePlayIconRef[0].setImageTintList(ColorStateList.valueOf(Color.parseColor("#059669")));
                    activePlayIconRef[0].setAlpha(1f);
                }
            }

            @Override
            public void onCompleted() {
                if (!dialog.isShowing()) return;
                if (tvStatusLine != null) tvStatusLine.setText("Plant & crop care advisor");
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
        final Consumer<String>[] sendMessageRef = new Consumer[1];

        Runnable updateSavedBadges = () -> {
            List<AgronomistChatStore.CropChatThread> allSaved = AgronomistChatStore.listAllThreads(context);
            if (tvHistoryLabel != null) {
                tvHistoryLabel.setText(allSaved.isEmpty() ? "Saved" : "Saved (" + allSaved.size() + ")");
            }
            int currentCount = AgronomistChatStore.getMessageCount(context, activeThreadKey[0]);
            if (tvContextSavedBadge != null) {
                if (currentCount > 0) {
                    tvContextSavedBadge.setText(currentCount + " saved");
                    tvContextSavedBadge.setVisibility(View.VISIBLE);
                } else {
                    tvContextSavedBadge.setVisibility(View.GONE);
                }
            }
            if (tvHeaderTitle != null) {
                String plantName = AgronomistChatStore.extractCleanPlantName(activeScanContext[0].cropType);
                tvHeaderTitle.setText(!plantName.isEmpty() ? plantName + " Agronomist" : "Field Agronomist");
            }
            if (tvStatusLine != null && !isRequestInFlight[0] && !isListening[0]) {
                tvStatusLine.setText(currentCount > 0
                        ? "Saved chat • " + currentCount + (currentCount == 1 ? " message" : " messages")
                        : "Plant & crop care advisor");
            }
        };

        Runnable populateStarterPrompts = () -> {
            if (tvWelcomeHeadline != null) {
                String plantName = AgronomistChatStore.extractCleanPlantName(activeScanContext[0].cropType);
                tvWelcomeHeadline.setText(!plantName.isEmpty()
                        ? "What should we\nfocus on for " + plantName + "?"
                        : "What should we\nfocus on?");
            }
            List<String> starterQuestions = buildInitialFollowUps(activeScanContext[0]);
            if (layoutStarterPrompts != null) {
                layoutStarterPrompts.removeAllViews();
                for (int i = 0; i < starterQuestions.size(); i++) {
                    String prompt = starterQuestions.get(i);
                    layoutStarterPrompts.addView(buildStarterPromptChip(context, prompt, i > 0, () -> {
                        if (sendMessageRef[0] != null && !isRequestInFlight[0]) {
                            sendMessageRef[0].accept(prompt);
                        }
                    }));
                }
            }
        };
        populateStarterPrompts.run();

        Consumer<List<String>> renderFollowUpChips = (chips) -> {
            if (scrollSuggested == null || layoutSuggested == null) return;
            layoutSuggested.removeAllViews();
            if (chips == null || chips.isEmpty()) {
                scrollSuggested.setVisibility(View.GONE);
                return;
            }
            scrollSuggested.setVisibility(View.VISIBLE);
            int padH = UiUtils.dpToPx(context, 14);
            int padV = UiUtils.dpToPx(context, 8);
            int marginEnd = UiUtils.dpToPx(context, 8);
            int radius = UiUtils.dpToPx(context, 18);
            int stroke = UiUtils.dpToPx(context, 1);
            for (String chipText : chips) {
                if (TextUtils.isEmpty(chipText)) continue;
                TextView chip = new TextView(context);
                chip.setText(chipText.trim());
                chip.setTextColor(Color.parseColor("#065F46"));
                chip.setTextSize(12.5f);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                chip.setClickable(true);
                chip.setFocusable(true);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(Color.parseColor("#ECFDF5"));
                bg.setCornerRadius(radius);
                bg.setStroke(stroke, Color.parseColor("#A7F3D0"));
                chip.setBackground(bg);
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
            if (tvStatusLine != null) tvStatusLine.setText("Plant & crop care advisor");
            for (View bar : voiceBars) {
                if (bar != null) bar.setScaleY(1f);
            }
        };

        Runnable restoreActiveThreadUi = () -> {
            voicePlayer.stop();
            resetActiveMessagePlayButton.run();
            history.clear();
            lastRenderedMsgTs[0] = 0L;
            if (layoutMessages != null) layoutMessages.removeAllViews();

            bindContextBar(
                    layoutScanContextBar,
                    ivContextThumb,
                    tvContextSubtitle,
                    dotContextSeverity,
                    tvContextMeta,
                    activeScanContext[0],
                    activeThumbUrl[0]
            );
            populateStarterPrompts.run();

            AgronomistChatStore.CropChatThread saved = AgronomistChatStore.getThread(context, activeThreadKey[0]);
            if (saved != null && saved.messages != null && !saved.messages.isEmpty()) {
                if (layoutEmptyWelcome != null) layoutEmptyWelcome.setVisibility(View.GONE);
                if (viewWelcomeGlow != null) viewWelcomeGlow.setAlpha(0f);

                for (AgronomistChatStore.SavedMessage msg : saved.messages) {
                    if (msg == null || TextUtils.isEmpty(msg.text)) continue;
                    if (shouldShowTimeSeparator(lastRenderedMsgTs[0], msg.timestampMs)) {
                        addTimestampDivider(context, layoutMessages, formatTimestampHeader(msg.timestampMs));
                    }
                    lastRenderedMsgTs[0] = msg.timestampMs;

                    if ("user".equalsIgnoreCase(msg.role)) {
                        history.add(new DashboardModels.AgronomistHistoryItem("user", msg.text));
                        addUserBubble(context, layoutMessages, null, msg.text, false);
                    } else {
                        final String replyText = msg.text;
                        history.add(new DashboardModels.AgronomistHistoryItem("assistant", replyText));
                        addEditorialReply(
                                context,
                                layoutMessages,
                                null,
                                replyText,
                                false,
                                false,
                                (clickedIcon) -> {
                                    if (voicePlayer.isBusy() && replyText.equals(activePlayingTextRef[0])) {
                                        voicePlayer.stop();
                                        return;
                                    }
                                    resetActiveMessagePlayButton.run();
                                    activePlayIconRef[0] = clickedIcon;
                                    activePlayingTextRef[0] = replyText;
                                    voicePlayer.speak(replyText);
                                }
                        );
                    }
                }
                List<String> chips = (saved.savedFollowUps != null && !saved.savedFollowUps.isEmpty())
                        ? saved.savedFollowUps
                        : buildInitialFollowUps(activeScanContext[0]);
                renderFollowUpChips.accept(chips);
                scrollToBottom(scrollMessages);
            } else {
                if (layoutEmptyWelcome != null) layoutEmptyWelcome.setVisibility(View.VISIBLE);
                if (viewWelcomeGlow != null) viewWelcomeGlow.setAlpha(1f);
                if (scrollSuggested != null) scrollSuggested.setVisibility(View.GONE);
            }
            updateSavedBadges.run();
        };

        final Runnable[] renderHistoryListRef = new Runnable[1];
        Runnable closeHistoryPanel = () -> {
            if (layoutHistoryPanel == null || layoutHistoryPanel.getVisibility() != View.VISIBLE) return;
            layoutHistoryPanel.animate().cancel();
            layoutHistoryPanel.animate()
                    .alpha(0f)
                    .translationX(UiUtils.dpToPx(context, 24))
                    .setDuration(180L)
                    .setInterpolator(EASE)
                    .withEndAction(() -> layoutHistoryPanel.setVisibility(View.GONE))
                    .start();
        };

        Runnable openHistoryPanel = () -> {
            if (layoutHistoryPanel == null) return;
            if (renderHistoryListRef[0] != null) renderHistoryListRef[0].run();
            layoutHistoryPanel.animate().cancel();
            layoutHistoryPanel.setAlpha(0f);
            layoutHistoryPanel.setTranslationX(UiUtils.dpToPx(context, 24));
            layoutHistoryPanel.setVisibility(View.VISIBLE);
            layoutHistoryPanel.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(220L)
                    .setInterpolator(EASE)
                    .start();
        };

        renderHistoryListRef[0] = () -> {
            if (layoutSavedThreadsList == null) return;
            layoutSavedThreadsList.removeAllViews();
            List<AgronomistChatStore.CropChatThread> threads = AgronomistChatStore.listAllThreads(context);
            if (tvHistoryPanelSubtitle != null) {
                tvHistoryPanelSubtitle.setText(threads.isEmpty()
                        ? "Conversations auto-save per plant or crop"
                        : threads.size() + (threads.size() == 1 ? " plant conversation saved" : " plant conversations saved"));
            }
            if (threads.isEmpty()) {
                if (tvSavedThreadsEmpty != null) tvSavedThreadsEmpty.setVisibility(View.VISIBLE);
                return;
            }
            if (tvSavedThreadsEmpty != null) tvSavedThreadsEmpty.setVisibility(View.GONE);

            LayoutInflater inflater = LayoutInflater.from(context);
            for (AgronomistChatStore.CropChatThread thread : threads) {
                View row = inflater.inflate(R.layout.item_agronomist_saved_thread, layoutSavedThreadsList, false);
                MaterialCardView card = row.findViewById(R.id.cardSavedThread);
                ImageView ivThumb = row.findViewById(R.id.ivThreadThumb);
                TextView tvName = row.findViewById(R.id.tvThreadPlantName);
                TextView tvActive = row.findViewById(R.id.tvThreadActiveBadge);
                TextView tvPreview = row.findViewById(R.id.tvThreadPreview);
                TextView tvMeta = row.findViewById(R.id.tvThreadMeta);
                View btnDelete = row.findViewById(R.id.btnDeleteThread);

                boolean isCurrent = thread.threadKey != null && thread.threadKey.equals(activeThreadKey[0]);
                if (card != null) {
                    card.setStrokeColor(Color.parseColor(isCurrent ? "#10B981" : "#E2E8F0"));
                    card.setStrokeWidth(UiUtils.dpToPx(context, isCurrent ? 2 : 1));
                    card.setCardBackgroundColor(Color.parseColor(isCurrent ? "#F7FEFA" : "#FFFFFF"));
                }
                if (tvActive != null) {
                    tvActive.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
                }
                if (ivThumb != null && !TextUtils.isEmpty(thread.lastThumbUrl)) {
                    RemoteImageLoader.load(ivThumb, thread.lastThumbUrl, 160, 0);
                }
                if (tvName != null) {
                    tvName.setText(!TextUtils.isEmpty(thread.plantName) ? thread.plantName : "Field Chat");
                }
                if (tvPreview != null && thread.messages != null && !thread.messages.isEmpty()) {
                    AgronomistChatStore.SavedMessage last = thread.messages.get(thread.messages.size() - 1);
                    String prefix = "user".equalsIgnoreCase(last.role) ? "You: " : "";
                    tvPreview.setText(prefix + last.text);
                }
                if (tvMeta != null) {
                    int count = thread.messages != null ? thread.messages.size() : 0;
                    String rel = formatRelativeMillis(thread.updatedAtMs);
                    String condPart = !TextUtils.isEmpty(thread.lastCondition) ? thread.lastCondition + " • " : "";
                    tvMeta.setText(condPart + count + (count == 1 ? " msg" : " msgs") + " • " + rel);
                }

                if (card != null) {
                    card.setOnClickListener(v -> {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        activeThreadKey[0] = thread.threadKey;
                        activeScanContext[0] = thread.toScanContext();
                        activeThumbUrl[0] = thread.lastThumbUrl;
                        restoreActiveThreadUi.run();
                        closeHistoryPanel.run();
                    });
                }
                if (btnDelete != null) {
                    btnDelete.setOnClickListener(v -> {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        String title = !TextUtils.isEmpty(thread.plantName) ? thread.plantName : "this plant";
                        new AlertDialog.Builder(context)
                                .setTitle("Clear " + title + " chat?")
                                .setMessage("All saved questions and Agronomist advice for " + title + " will be removed from this device.")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Clear", (d, which) -> {
                                    AgronomistChatStore.clearThread(context, thread.threadKey);
                                    if (isCurrent) {
                                        restoreActiveThreadUi.run();
                                    } else {
                                        updateSavedBadges.run();
                                    }
                                    if (renderHistoryListRef[0] != null) renderHistoryListRef[0].run();
                                })
                                .show();
                    });
                }
                layoutSavedThreadsList.addView(row);
            }
        };

        if (btnHistory != null) {
            btnHistory.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                openHistoryPanel.run();
            });
        }
        if (tvContextSavedBadge != null) {
            tvContextSavedBadge.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                openHistoryPanel.run();
            });
        }
        if (btnCloseHistoryPanel != null) {
            btnCloseHistoryPanel.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                closeHistoryPanel.run();
            });
        }

        // Restore any previously saved conversation for this plant/crop immediately on open
        restoreActiveThreadUi.run();

        sendMessageRef[0] = (query) -> {
            String trimmed = query != null ? query.trim() : "";
            if (TextUtils.isEmpty(trimmed) || isRequestInFlight[0]) return;

            final String reqThreadKey = activeThreadKey[0];
            final DashboardModels.AgronomistScanContext reqScanContext = activeScanContext[0];
            final String reqThumbUrl = activeThumbUrl[0];

            isRequestInFlight[0] = true;
            voicePlayer.stop();

            if (layoutEmptyWelcome != null && layoutEmptyWelcome.getVisibility() == View.VISIBLE) {
                layoutEmptyWelcome.setVisibility(View.GONE);
                if (viewWelcomeGlow != null) {
                    viewWelcomeGlow.animate()
                            .alpha(0f)
                            .setDuration(280L)
                            .setInterpolator(EASE)
                            .start();
                }
            }
            if (scrollSuggested != null) {
                scrollSuggested.setVisibility(View.GONE);
            }
            if (tvStatusLine != null) tvStatusLine.setText("Thinking...");

            long nowMs = System.currentTimeMillis();
            if (shouldShowTimeSeparator(lastRenderedMsgTs[0], nowMs)) {
                addTimestampDivider(context, layoutMessages, formatTimestampHeader(nowMs));
            }
            lastRenderedMsgTs[0] = nowMs;

            addUserBubble(context, layoutMessages, scrollMessages, trimmed, true);
            TypingIndicatorHandle typing = addTypingIndicator(context, layoutMessages, scrollMessages);
            typingAnimHolder[0] = typing.animator;

            List<DashboardModels.AgronomistHistoryItem> snapshotHistory = new ArrayList<>(history);
            history.add(new DashboardModels.AgronomistHistoryItem("user", trimmed));

            // Persist user's prompt immediately under this plant/crop thread
            AgronomistChatStore.appendMessage(
                    context,
                    reqThreadKey,
                    reqScanContext,
                    reqThumbUrl,
                    "user",
                    trimmed,
                    null
            );
            updateSavedBadges.run();

            DashboardModels.AgronomistChatRequest req = new DashboardModels.AgronomistChatRequest(
                    trimmed,
                    reqScanContext,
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

                    if (response.isSuccessful()
                            && response.body() != null
                            && response.body().success
                            && response.body().data != null
                            && !TextUtils.isEmpty(response.body().data.reply)) {
                        DashboardModels.AgronomistChatResponse data = response.body().data;
                        String reply = data.reply.trim();

                        // Always persist answer even if user closed the sheet or switched plants
                        AgronomistChatStore.appendMessage(
                                context,
                                reqThreadKey,
                                reqScanContext,
                                reqThumbUrl,
                                "assistant",
                                reply,
                                data.suggestedFollowUps
                        );

                        if (!dialog.isShowing() || !reqThreadKey.equals(activeThreadKey[0])) {
                            updateSavedBadges.run();
                            return;
                        }

                        history.add(new DashboardModels.AgronomistHistoryItem("assistant", reply));
                        lastRenderedMsgTs[0] = System.currentTimeMillis();
                        updateSavedBadges.run();

                        ImageView speakBtn = addEditorialReply(
                                context,
                                layoutMessages,
                                scrollMessages,
                                reply,
                                false,
                                true,
                                (clickedIcon) -> {
                                    if (voicePlayer.isBusy() && reply.equals(activePlayingTextRef[0])) {
                                        voicePlayer.stop();
                                        return;
                                    }
                                    resetActiveMessagePlayButton.run();
                                    activePlayIconRef[0] = clickedIcon;
                                    activePlayingTextRef[0] = reply;
                                    voicePlayer.speak(reply);
                                }
                        );

                        if (data.suggestedFollowUps != null && !data.suggestedFollowUps.isEmpty()) {
                            renderFollowUpChips.accept(data.suggestedFollowUps);
                        }

                        if (autoSpeakEnabled[0] && speakBtn != null) {
                            resetActiveMessagePlayButton.run();
                            activePlayIconRef[0] = speakBtn;
                            activePlayingTextRef[0] = reply;
                            voicePlayer.speak(reply);
                        } else {
                            // Pre-fetch in background so tapping Speaker starts speaking immediately
                            voicePlayer.prefetch(reply);
                        }
                    } else {
                        if (!dialog.isShowing() || !reqThreadKey.equals(activeThreadKey[0])) return;
                        updateSavedBadges.run();
                        String err = ApiResponse.extractErrorMessage(response, "Could not get a response right now.");
                        addEditorialReply(context, layoutMessages, scrollMessages, err, true, true, null);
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

                    boolean isTimeout = t instanceof SocketTimeoutException;
                    String fallbackReply = buildLocalAgronomistFallback(trimmed, reqScanContext, isTimeout);

                    // Save local fallback guidance under this plant thread as well so the Q&A stays complete
                    AgronomistChatStore.appendMessage(
                            context,
                            reqThreadKey,
                            reqScanContext,
                            reqThumbUrl,
                            "assistant",
                            fallbackReply,
                            null
                    );

                    if (!dialog.isShowing() || !reqThreadKey.equals(activeThreadKey[0])) {
                        updateSavedBadges.run();
                        return;
                    }
                    if (tvStatusLine != null) {
                        tvStatusLine.setText(isTimeout ? "AI busy · Local guidance" : "Offline · Local guidance");
                    }

                    history.add(new DashboardModels.AgronomistHistoryItem("assistant", fallbackReply));
                    lastRenderedMsgTs[0] = System.currentTimeMillis();
                    updateSavedBadges.run();
                    addEditorialReply(
                            context,
                            layoutMessages,
                            scrollMessages,
                            fallbackReply,
                            false,
                            true,
                            (clickedIcon) -> {
                                if (voicePlayer.isBusy() && fallbackReply.equals(activePlayingTextRef[0])) {
                                    voicePlayer.stop();
                                    return;
                                }
                                resetActiveMessagePlayButton.run();
                                activePlayIconRef[0] = clickedIcon;
                                activePlayingTextRef[0] = fallbackReply;
                                voicePlayer.speak(fallbackReply);
                            }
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

    private static View buildStarterPromptChip(
            @NonNull Context context,
            @NonNull String promptText,
            boolean addTopMargin,
            @NonNull Runnable onClick
    ) {
        int padH = UiUtils.dpToPx(context, 16);
        int padV = UiUtils.dpToPx(context, 10);
        int radius = UiUtils.dpToPx(context, 20);
        int stroke = UiUtils.dpToPx(context, 1);

        TextView chip = new TextView(context);
        chip.setText(promptText);
        chip.setTextColor(Color.parseColor("#334155"));
        chip.setTextSize(13f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(padH, padV, padH, padV);
        chip.setClickable(true);
        chip.setFocusable(true);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#CCFFFFFF"));
        bg.setCornerRadius(radius);
        bg.setStroke(stroke, Color.parseColor("#E2E8F0"));
        chip.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        if (addTopMargin) lp.topMargin = UiUtils.dpToPx(context, 8);
        chip.setLayoutParams(lp);

        chip.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            onClick.run();
        });
        return chip;
    }

    private static boolean shouldShowTimeSeparator(long prevTsMs, long nextTsMs) {
        if (nextTsMs <= 0L) return false;
        if (prevTsMs <= 0L) return true;
        if (Math.abs(nextTsMs - prevTsMs) >= 30L * 60L * 1000L) return true;
        Calendar c1 = Calendar.getInstance();
        c1.setTimeInMillis(prevTsMs);
        Calendar c2 = Calendar.getInstance();
        c2.setTimeInMillis(nextTsMs);
        return c1.get(Calendar.YEAR) != c2.get(Calendar.YEAR)
                || c1.get(Calendar.DAY_OF_YEAR) != c2.get(Calendar.DAY_OF_YEAR);
    }

    @NonNull
    private static String formatTimestampHeader(long tsMs) {
        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(tsMs);
        String timeStr = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(tsMs));
        boolean sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR);
        int dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR);
        if (sameYear && dayDiff == 0) {
            return "Today · " + timeStr;
        }
        if (sameYear && dayDiff == 1) {
            return "Yesterday · " + timeStr;
        }
        String dateStr = new SimpleDateFormat("MMM d", Locale.US).format(new Date(tsMs));
        return dateStr + " · " + timeStr;
    }

    @NonNull
    private static String formatRelativeMillis(long tsMs) {
        if (tsMs <= 0L) return "Saved";
        long diffMs = Math.max(0L, System.currentTimeMillis() - tsMs);
        long mins = diffMs / 60_000L;
        if (mins < 1) return "Just now";
        if (mins < 60) return mins + "m ago";
        long hrs = mins / 60L;
        if (hrs < 24) return hrs + "h ago";
        long days = hrs / 24L;
        if (days == 1) return "Yesterday";
        if (days < 7) return days + "d ago";
        return new SimpleDateFormat("MMM d", Locale.US).format(new Date(tsMs));
    }

    private static void addTimestampDivider(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @NonNull String label
    ) {
        if (container == null) return;
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#94A3B8"));
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setFontFeatureSettings("tnum");
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = container.getChildCount() > 0 ? UiUtils.dpToPx(context, 14) : UiUtils.dpToPx(context, 2);
        lp.bottomMargin = UiUtils.dpToPx(context, 10);
        tv.setLayoutParams(lp);
        container.addView(tv);
    }

    private static void addUserBubble(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text,
            boolean animate
    ) {
        if (container == null) return;

        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.HORIZONTAL);
        wrapper.setGravity(Gravity.END);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        wp.topMargin = container.getChildCount() > 0 ? UiUtils.dpToPx(context, 6) : 0;
        wp.bottomMargin = UiUtils.dpToPx(context, 8);
        wrapper.setLayoutParams(wp);

        TextView bubble = new TextView(context);
        bubble.setText(text);
        bubble.setTextColor(Color.parseColor("#111827"));
        bubble.setTextSize(14.5f);
        bubble.setLineSpacing(UiUtils.dpToPx(context, 2), 1f);
        bubble.setBackgroundResource(R.drawable.bg_calc_user_bubble);
        bubble.setPadding(
                UiUtils.dpToPx(context, 16),
                UiUtils.dpToPx(context, 11),
                UiUtils.dpToPx(context, 16),
                UiUtils.dpToPx(context, 11)
        );
        bubble.setMaxWidth((int) (context.getResources().getDisplayMetrics().widthPixels * 0.80f));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bubble.setLayoutParams(bp);

        wrapper.addView(bubble);
        if (animate) animateMessageIn(wrapper);
        container.addView(wrapper);
        if (scrollView != null) scrollToBottom(scrollView);
    }

    private interface PlayToggleCallback {
        void onToggle(@NonNull ImageView iconView);
    }

    @Nullable
    private static ImageView addEditorialReply(
            @NonNull Context context,
            @Nullable LinearLayout container,
            @Nullable NestedScrollView scrollView,
            @NonNull String text,
            boolean isError,
            boolean animate,
            @Nullable PlayToggleCallback onPlayToggle
    ) {
        if (container == null) return null;

        View item = LayoutInflater.from(context).inflate(R.layout.item_agronomist_ai_reply, container, false);
        ImageView ivSparkle = item.findViewById(R.id.ivReplySparkle);
        ImageView btnSpeak = item.findViewById(R.id.btnReplySpeak);
        TextView tvBody = item.findViewById(R.id.tvReplyBody);
        View layoutActions = item.findViewById(R.id.layoutReplyActions);
        ImageView btnCopy = item.findViewById(R.id.btnReplyCopy);
        ImageView btnShare = item.findViewById(R.id.btnReplyShare);

        tvBody.setText(text);
        tvBody.setTextColor(Color.parseColor(isError ? "#DC2626" : "#1F2937"));

        if (isError || onPlayToggle == null) {
            if (ivSparkle != null && isError) {
                ivSparkle.setImageTintList(ColorStateList.valueOf(Color.parseColor("#DC2626")));
            }
            if (btnSpeak != null) btnSpeak.setVisibility(View.GONE);
            if (layoutActions != null) layoutActions.setVisibility(View.GONE);
        } else {
            if (btnSpeak != null) {
                btnSpeak.setVisibility(View.VISIBLE);
                btnSpeak.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    onPlayToggle.onToggle(btnSpeak);
                });
            }
            if (btnCopy != null) {
                btnCopy.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Agronomist Advice", text));
                        btnCopy.setImageTintList(ColorStateList.valueOf(Color.parseColor("#059669")));
                        Toast.makeText(context, "Copied advice", Toast.LENGTH_SHORT).show();
                        btnCopy.postDelayed(() ->
                                btnCopy.setImageTintList(ColorStateList.valueOf(Color.parseColor("#64748B"))),
                                1200L);
                    }
                });
            }
            if (btnShare != null) {
                btnShare.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("text/plain");
                    shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Field Agronomist Advice");
                    shareIntent.putExtra(Intent.EXTRA_TEXT, text);
                    context.startActivity(Intent.createChooser(shareIntent, "Share advice"));
                });
            }
        }

        if (animate) animateMessageIn(item);
        container.addView(item);
        if (scrollView != null) scrollToBottom(scrollView);
        return (!isError && onPlayToggle != null) ? btnSpeak : null;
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
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rp.topMargin = UiUtils.dpToPx(context, 14);
        rp.bottomMargin = UiUtils.dpToPx(context, 16);
        row.setLayoutParams(rp);

        ImageView sparkle = new ImageView(context);
        sparkle.setImageResource(R.drawable.ic_ai_sparkle);
        sparkle.setImageTintList(ColorStateList.valueOf(Color.parseColor("#059669")));
        int size = UiUtils.dpToPx(context, 20);
        sparkle.setLayoutParams(new LinearLayout.LayoutParams(size, size));

        TextView label = new TextView(context);
        label.setText("Thinking...");
        label.setTextColor(Color.parseColor("#64748B"));
        label.setTextSize(14f);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        labelLp.setMarginStart(UiUtils.dpToPx(context, 10));
        label.setLayoutParams(labelLp);

        row.addView(sparkle);
        row.addView(label);

        ObjectAnimator pulse = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 1f, 0.25f);
        pulse.setDuration(650L);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        AnimatorSet set = new AnimatorSet();
        set.play(pulse);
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
    private static String buildLocalAgronomistFallback(
            @NonNull String message,
            @NonNull DashboardModels.AgronomistScanContext ctx,
            boolean isTimeout
    ) {
        String lower = message.toLowerCase(Locale.US);
        String crop = (!TextUtils.isEmpty(ctx.cropType) && !"Unknown Crop".equalsIgnoreCase(ctx.cropType))
                ? ctx.cropType.trim()
                : "your crop";
        String condition = !TextUtils.isEmpty(ctx.condition) ? ctx.condition.trim() : "this scan";
        String primaryRec = (ctx.recommendations != null && !ctx.recommendations.isEmpty()
                && !TextUtils.isEmpty(ctx.recommendations.get(0)))
                ? ctx.recommendations.get(0).trim()
                : null;
        String notePrefix = isTimeout
                ? "(Cloud AI is experiencing high demand — quick field guidance) "
                : "(Offline field guidance) ";

        if (lower.contains("water") || lower.contains("irrigat")) {
            return notePrefix + "Water " + crop + " at the soil base early in the morning (06:00–08:30) to minimize evaporation and keep foliage dry. Avoid overhead evening watering around " + condition + ".";
        }
        if (lower.contains("fertil") || lower.contains("nutrient") || lower.contains("feed") || lower.contains("npk") || lower.contains("urea")) {
            return notePrefix + "Apply granular fertilizer to " + crop + " during calm morning hours onto moist soil (or just ahead of light rain under 8 mm). Avoid heavy nitrogen spikes if active fungal spotting is present.";
        }
        if (lower.contains("spray") || lower.contains("rain") || lower.contains("weather") || lower.contains("when")) {
            return notePrefix + "Only spray " + crop + " during daylight hours (06:00–18:00) when wind is calm, leaves are dry, and no rain is forecast for 4+ hours. Never spray at night due to dew and inversion drift.";
        }
        if (lower.contains("prune") || lower.contains("cut") || lower.contains("remove") || lower.contains("leaves")) {
            return notePrefix + "Trim heavily affected lower " + crop + " leaves into a sealed bag to limit spore spread to healthy upper foliage, and wipe shears with 70% alcohol between plants.";
        }
        if (lower.contains("organic") || lower.contains("fungicide") || lower.contains("treat") || lower.contains("cure")) {
            String rec = primaryRec != null ? primaryRec : "Use a targeted copper or biological fungicide during a dry morning window.";
            return notePrefix + "For " + condition + " on " + crop + ": " + rec + " Re-scan in 48–72 hours to verify recovery.";
        }
        if (primaryRec != null) {
            return notePrefix + "For " + condition + " on " + crop + ", prioritize: " + primaryRec + " Re-scan the same leaf zone in 48–72 hours to confirm progress.";
        }
        return notePrefix + "For " + crop + " (" + condition + "), keep foliage dry overnight, inspect nearby plants for similar symptoms, and take a follow-up scan in 48–72 hours. Ask again in a moment for live cloud AI analysis.";
    }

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
