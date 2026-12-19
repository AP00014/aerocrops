package com.example.aerocrops.tools;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.aerocrops.R;
import com.example.aerocrops.auth.loginPage;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.ApiResponse;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.ui.AgronomistVoicePlayer;
import com.example.aerocrops.weather.WeatherApiModels;
import com.example.aerocrops.weather.WeatherFormatter;
import com.example.aerocrops.weather.WeatherRepository;
import com.google.android.material.button.MaterialButton;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Gemini-inspired conversational AI calculator base for Fertilizer, Pesticide, and Farming pages.
 * Features a clean prompt + Calculate-only bottom pill, multi-turn conversation memory,
 * smart 1-tap follow-up suggestions, neural read-aloud TTS, and step-by-step working
 * hidden behind an expandable "Show working" toggle.
 */
public abstract class BaseAiCalculatorActivity extends AppCompatActivity {

    protected static final class ToolConfig {
        final String toolKey;
        final String screenTitle;
        final String welcomeHeadline;
        final String composerHint;
        final String[] examplePrompts;
        final int accentColor;
        final int accentSoftBg;
        final int accentDarkText;
        @DrawableRes
        final int welcomeGlowRes;

        ToolConfig(
                @NonNull String toolKey,
                @NonNull String screenTitle,
                @NonNull String welcomeHeadline,
                @NonNull String composerHint,
                @NonNull String[] examplePrompts,
                int accentColor,
                int accentSoftBg,
                int accentDarkText,
                @DrawableRes int welcomeGlowRes
        ) {
            this.toolKey = toolKey;
            this.screenTitle = screenTitle;
            this.welcomeHeadline = welcomeHeadline;
            this.composerHint = composerHint;
            this.examplePrompts = examplePrompts;
            this.accentColor = accentColor;
            this.accentSoftBg = accentSoftBg;
            this.accentDarkText = accentDarkText;
            this.welcomeGlowRes = welcomeGlowRes;
        }
    }

    @NonNull
    protected abstract ToolConfig getToolConfig();

    private ToolConfig config;
    private AeroCropApiService apiService;
    private SessionManager sessionManager;
    private WeatherRepository weatherRepository;
    private AgronomistVoicePlayer voicePlayer;

    private View viewWelcomeGlow;
    private TextView tvTopTitle;
    private TextView btnCalcNew;
    private View layoutWelcome;
    private ImageView ivWelcomeSparkle;
    private TextView tvWelcomeHeadline;
    private LinearLayout layoutExamples;

    private NestedScrollView scrollThread;
    private LinearLayout layoutMessages;

    private EditText etPrompt;
    private MaterialButton btnSubmit;

    @Nullable
    private Call<ApiResponse<DashboardModels.FarmCalculateResponse>> activeCall;
    @Nullable
    private View activeThinkingView;
    @Nullable
    private ObjectAnimator thinkingPulseAnim;
    @Nullable
    private ImageView activeSpeakerIcon;
    @Nullable
    private View activeFollowUpsContainer;

    private final List<DashboardModels.AgronomistHistoryItem> conversationHistory = new ArrayList<>();
    private boolean isInConversation = false;
    private boolean isCalculating = false;
    private int requestGeneration = 0;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_ai_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootAiCalc));

        config = getToolConfig();
        apiService = ApiClient.getService(this);
        sessionManager = ApiClient.getSessionManager(this);
        weatherRepository = WeatherRepository.getInstance(this);

        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        voicePlayer = new AgronomistVoicePlayer(this, new AgronomistVoicePlayer.PlaybackListener() {
            @Override
            public void onLoading(@NonNull String voiceName) {
                if (!isFinishing() && !isDestroyed() && activeSpeakerIcon != null) {
                    activeSpeakerIcon.setImageTintList(ColorStateList.valueOf(config.accentColor));
                    activeSpeakerIcon.setAlpha(0.55f);
                }
            }

            @Override
            public void onPlaying(@NonNull String voiceLabel) {
                if (!isFinishing() && !isDestroyed() && activeSpeakerIcon != null) {
                    activeSpeakerIcon.setImageTintList(ColorStateList.valueOf(config.accentColor));
                    activeSpeakerIcon.setAlpha(1f);
                }
            }

            @Override
            public void onCompleted() {
                resetActiveSpeakerTint();
            }

            @Override
            public void onStopped() {
                resetActiveSpeakerTint();
            }

            @Override
            public void onError(@NonNull String message) {
                resetActiveSpeakerTint();
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(BaseAiCalculatorActivity.this, message, Toast.LENGTH_SHORT).show();
                }
            }
        });

        bindViews();
        applyToolTheme();
        buildStarterChips();
        wireInteractions();
        updateSubmitButtonState();
    }

    @Override
    protected void onDestroy() {
        cancelInFlightCall();
        stopThinkingAnimation();
        if (voicePlayer != null) {
            voicePlayer.release();
            voicePlayer = null;
        }
        super.onDestroy();
    }

    private void bindViews() {
        viewWelcomeGlow = findViewById(R.id.viewCalcWelcomeGlow);
        tvTopTitle = findViewById(R.id.tvCalcTitle);
        btnCalcNew = findViewById(R.id.btnCalcNew);
        layoutWelcome = findViewById(R.id.layoutCalcWelcome);
        ivWelcomeSparkle = findViewById(R.id.ivWelcomeSparkle);
        tvWelcomeHeadline = findViewById(R.id.tvWelcomeHeadline);
        layoutExamples = findViewById(R.id.layoutCalcExamples);

        scrollThread = findViewById(R.id.scrollCalcThread);
        layoutMessages = findViewById(R.id.layoutCalcMessages);

        etPrompt = findViewById(R.id.etCalcPrompt);
        btnSubmit = findViewById(R.id.btnCalcSubmit);
    }

    private void applyToolTheme() {
        if (viewWelcomeGlow != null) {
            viewWelcomeGlow.setBackgroundResource(config.welcomeGlowRes);
        }
        if (tvTopTitle != null) {
            tvTopTitle.setText(config.screenTitle);
        }
        if (ivWelcomeSparkle != null) {
            ivWelcomeSparkle.setImageTintList(ColorStateList.valueOf(config.accentColor));
        }
        if (tvWelcomeHeadline != null) {
            tvWelcomeHeadline.setText(config.welcomeHeadline);
        }
        if (etPrompt != null) {
            etPrompt.setHint(config.composerHint);
        }
        if (btnSubmit != null) {
            btnSubmit.setBackgroundTintList(ColorStateList.valueOf(config.accentColor));
        }

        if (btnCalcNew != null) {
            GradientDrawable newBg = new GradientDrawable();
            newBg.setColor(config.accentSoftBg);
            newBg.setCornerRadius(UiUtils.dpToPx(this, 16));
            btnCalcNew.setBackground(newBg);
            btnCalcNew.setTextColor(config.accentDarkText);
        }
    }

    private void buildStarterChips() {
        if (layoutExamples == null) return;
        layoutExamples.removeAllViews();

        int padH = UiUtils.dpToPx(this, 16);
        int padV = UiUtils.dpToPx(this, 10);
        int gap = UiUtils.dpToPx(this, 8);
        int radius = UiUtils.dpToPx(this, 20);
        int stroke = UiUtils.dpToPx(this, 1);

        for (int i = 0; i < config.examplePrompts.length; i++) {
            final String sample = config.examplePrompts[i];
            TextView chip = new TextView(this);
            chip.setText(sample);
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
            if (i > 0) lp.topMargin = gap;
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                submitPrompt(sample);
            });

            layoutExamples.addView(chip);
        }
    }

    private void wireInteractions() {
        findViewById(R.id.btnCalcBack).setOnClickListener(v -> finish());

        if (btnCalcNew != null) {
            btnCalcNew.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                resetToWelcomeState();
            });
        }

        if (btnSubmit != null) {
            btnSubmit.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                handleSubmitClick();
            });
        }

        if (etPrompt != null) {
            etPrompt.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    updateSubmitButtonState();
                }
            });

            etPrompt.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    handleSubmitClick();
                    return true;
                }
                return false;
            });
        }
    }

    private void handleSubmitClick() {
        if (isCalculating) return;
        String text = etPrompt != null && etPrompt.getText() != null
                ? etPrompt.getText().toString().trim()
                : "";
        if (text.length() < 2) {
            Toast.makeText(this, "Type what you want to calculate", Toast.LENGTH_SHORT).show();
            if (etPrompt != null) etPrompt.requestFocus();
            return;
        }
        submitPrompt(text);
    }

    private void updateSubmitButtonState() {
        if (btnSubmit == null) return;
        String text = etPrompt != null && etPrompt.getText() != null
                ? etPrompt.getText().toString().trim()
                : "";
        boolean hasEnough = text.length() >= 2;
        if (isCalculating) {
            btnSubmit.setEnabled(false);
            btnSubmit.setText("Working...");
            btnSubmit.setAlpha(0.75f);
        } else {
            btnSubmit.setEnabled(true);
            btnSubmit.setText("Calculate");
            btnSubmit.setAlpha(hasEnough ? 1f : 0.65f);
        }
    }

    private void enterConversationMode() {
        if (isInConversation) return;
        isInConversation = true;
        if (layoutWelcome != null) {
            layoutWelcome.setVisibility(View.GONE);
        }
        if (scrollThread != null) {
            scrollThread.setVisibility(View.VISIBLE);
        }
        if (btnCalcNew != null) {
            btnCalcNew.setVisibility(View.VISIBLE);
        }
        if (viewWelcomeGlow != null) {
            viewWelcomeGlow.animate()
                    .alpha(0f)
                    .setDuration(280L)
                    .setInterpolator(new FastOutSlowInInterpolator())
                    .start();
        }
    }

    private void resetToWelcomeState() {
        cancelInFlightCall();
        stopThinkingAnimation();
        if (voicePlayer != null) voicePlayer.stop();
        isInConversation = false;
        isCalculating = false;
        conversationHistory.clear();
        activeFollowUpsContainer = null;

        if (layoutMessages != null) layoutMessages.removeAllViews();
        if (scrollThread != null) scrollThread.setVisibility(View.GONE);
        if (layoutWelcome != null) layoutWelcome.setVisibility(View.VISIBLE);
        if (btnCalcNew != null) btnCalcNew.setVisibility(View.GONE);
        if (tvTopTitle != null) tvTopTitle.setText(config.screenTitle);
        if (etPrompt != null) etPrompt.setText("");
        if (viewWelcomeGlow != null) {
            viewWelcomeGlow.animate()
                    .alpha(1f)
                    .setDuration(260L)
                    .setInterpolator(new FastOutSlowInInterpolator())
                    .start();
        }
        updateSubmitButtonState();
    }

    private void submitPrompt(@NonNull String rawPrompt) {
        String prompt = rawPrompt.trim();
        if (prompt.length() < 2 || isCalculating) return;

        hideKeyboard();
        if (voicePlayer != null && voicePlayer.isBusy()) {
            voicePlayer.stop();
        }
        if (etPrompt != null) etPrompt.setText("");
        if (activeFollowUpsContainer != null) {
            activeFollowUpsContainer.setVisibility(View.GONE);
            activeFollowUpsContainer = null;
        }

        enterConversationMode();
        appendUserBubble(prompt);
        appendThinkingRow();
        scrollToBottom();

        List<DashboardModels.AgronomistHistoryItem> historySnapshot =
                new ArrayList<>(conversationHistory);

        cancelInFlightCall();
        final int generation = ++requestGeneration;
        isCalculating = true;
        updateSubmitButtonState();

        DashboardModels.FarmCalculateRequest body = new DashboardModels.FarmCalculateRequest(
                config.toolKey,
                prompt,
                buildCachedWeatherSnapshot(),
                historySnapshot
        );

        Call<ApiResponse<DashboardModels.FarmCalculateResponse>> call =
                apiService.calculateWithAgronomist(body);
        activeCall = call;

        call.enqueue(new Callback<ApiResponse<DashboardModels.FarmCalculateResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<ApiResponse<DashboardModels.FarmCalculateResponse>> call,
                    @NonNull Response<ApiResponse<DashboardModels.FarmCalculateResponse>> response
            ) {
                if (isFinishing() || isDestroyed() || generation != requestGeneration) return;
                activeCall = null;
                isCalculating = false;
                removeThinkingRow();
                updateSubmitButtonState();

                if (response.code() == 401) {
                    sessionManager.clear();
                    Toast.makeText(BaseAiCalculatorActivity.this, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
                    redirectToLogin();
                    return;
                }

                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().success
                        && response.body().data != null) {
                    DashboardModels.FarmCalculateResponse data = response.body().data;
                    if (!TextUtils.isEmpty(data.title) && tvTopTitle != null) {
                        tvTopTitle.setText(data.title);
                    }
                    recordTurnInHistory(prompt, data);
                    appendAiResponse(data);
                    scrollToBottom();
                } else {
                    String errMsg = ApiResponse.extractErrorMessage(response, "Could not complete calculation.");
                    appendErrorRow(errMsg, prompt);
                    scrollToBottom();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ApiResponse<DashboardModels.FarmCalculateResponse>> call,
                    @NonNull Throwable t
            ) {
                if (call.isCanceled() || isFinishing() || isDestroyed() || generation != requestGeneration) return;
                activeCall = null;
                isCalculating = false;
                removeThinkingRow();
                updateSubmitButtonState();
                boolean isTimeout = t instanceof SocketTimeoutException;
                String msg = isTimeout
                        ? "The AI server took too long to respond. Tap Retry to try again."
                        : "Check your internet connection and tap Retry.";
                appendErrorRow(msg, prompt);
                scrollToBottom();
            }
        });
    }

    private void recordTurnInHistory(
            @NonNull String userPrompt,
            @NonNull DashboardModels.FarmCalculateResponse data
    ) {
        conversationHistory.add(new DashboardModels.AgronomistHistoryItem("user", trimForHistory(userPrompt)));
        conversationHistory.add(new DashboardModels.AgronomistHistoryItem("assistant", trimForHistory(buildCompactContext(data))));
        while (conversationHistory.size() > 10) {
            conversationHistory.remove(0);
        }
    }

    @NonNull
    private static String trimForHistory(@NonNull String s) {
        String trimmed = s.trim();
        return trimmed.length() > 900 ? trimmed.substring(0, 900) : trimmed;
    }

    private void appendUserBubble(@NonNull String prompt) {
        if (layoutMessages == null) return;
        FrameLayout wrapper = new FrameLayout(this);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        wrapLp.topMargin = layoutMessages.getChildCount() > 0 ? UiUtils.dpToPx(this, 8) : 0;
        wrapper.setLayoutParams(wrapLp);

        TextView bubble = new TextView(this);
        bubble.setText(prompt);
        bubble.setTextColor(Color.parseColor("#111827"));
        bubble.setTextSize(14.5f);
        bubble.setLineSpacing(UiUtils.dpToPx(this, 2), 1f);
        bubble.setBackgroundResource(R.drawable.bg_calc_user_bubble);
        bubble.setPadding(
                UiUtils.dpToPx(this, 16),
                UiUtils.dpToPx(this, 11),
                UiUtils.dpToPx(this, 16),
                UiUtils.dpToPx(this, 11)
        );
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.80f));

        FrameLayout.LayoutParams bubbleLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END
        );
        bubble.setLayoutParams(bubbleLp);
        wrapper.addView(bubble);
        layoutMessages.addView(wrapper);
    }

    private void appendThinkingRow() {
        removeThinkingRow();
        if (layoutMessages == null) return;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = UiUtils.dpToPx(this, 16);
        lp.bottomMargin = UiUtils.dpToPx(this, 12);
        row.setLayoutParams(lp);

        ImageView sparkle = new ImageView(this);
        sparkle.setImageResource(R.drawable.ic_ai_sparkle);
        sparkle.setImageTintList(ColorStateList.valueOf(config.accentColor));
        int size = UiUtils.dpToPx(this, 20);
        sparkle.setLayoutParams(new LinearLayout.LayoutParams(size, size));

        TextView label = new TextView(this);
        label.setText("Calculating...");
        label.setTextColor(Color.parseColor("#64748B"));
        label.setTextSize(14f);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        labelLp.setMarginStart(UiUtils.dpToPx(this, 10));
        label.setLayoutParams(labelLp);

        row.addView(sparkle);
        row.addView(label);
        layoutMessages.addView(row);
        activeThinkingView = row;

        thinkingPulseAnim = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 1f, 0.25f);
        thinkingPulseAnim.setDuration(650L);
        thinkingPulseAnim.setRepeatMode(ValueAnimator.REVERSE);
        thinkingPulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        thinkingPulseAnim.start();
    }

    private void removeThinkingRow() {
        stopThinkingAnimation();
        if (activeThinkingView != null && layoutMessages != null) {
            layoutMessages.removeView(activeThinkingView);
            activeThinkingView = null;
        }
    }

    private void stopThinkingAnimation() {
        if (thinkingPulseAnim != null) {
            thinkingPulseAnim.cancel();
            thinkingPulseAnim = null;
        }
    }

    private void appendAiResponse(@NonNull DashboardModels.FarmCalculateResponse data) {
        if (layoutMessages == null) return;

        View item = LayoutInflater.from(this).inflate(R.layout.item_calc_ai_response, layoutMessages, false);
        ViewGroup rootItem = item.findViewById(R.id.rootAiResponseItem);
        ImageView ivSparkle = item.findViewById(R.id.ivAiSparkle);
        ImageView btnSpeak = item.findViewById(R.id.btnAiSpeak);
        TextView tvHeadline = item.findViewById(R.id.tvAiHeadline);
        TextView tvSubtitle = item.findViewById(R.id.tvAiSubtitle);
        TextView tvSummary = item.findViewById(R.id.tvAiSummary);
        LinearLayout layoutBreakdown = item.findViewById(R.id.layoutAiBreakdown);
        TextView tvTip = item.findViewById(R.id.tvAiTip);

        View layoutWorkingSection = item.findViewById(R.id.layoutAiWorkingSection);
        View btnToggleWorking = item.findViewById(R.id.btnAiToggleWorking);
        TextView tvToggleWorkingLabel = item.findViewById(R.id.tvAiToggleWorkingLabel);
        ImageView ivWorkingChevron = item.findViewById(R.id.ivAiWorkingChevron);
        View layoutWorkingBody = item.findViewById(R.id.layoutAiWorkingBody);
        LinearLayout layoutWorkingSteps = item.findViewById(R.id.layoutAiWorkingSteps);
        TextView tvAssumptions = item.findViewById(R.id.tvAiAssumptions);

        View btnCopy = item.findViewById(R.id.btnAiCopy);
        View btnShare = item.findViewById(R.id.btnAiShare);
        View scrollFollowUps = item.findViewById(R.id.scrollAiFollowUps);
        LinearLayout layoutFollowUps = item.findViewById(R.id.layoutAiFollowUps);

        ivSparkle.setImageTintList(ColorStateList.valueOf(config.accentColor));

        tvHeadline.setText(!TextUtils.isEmpty(data.headlineValue) ? data.headlineValue : "Done");
        if (!TextUtils.isEmpty(data.headlineSubtitle)) {
            tvSubtitle.setText(data.headlineSubtitle);
            tvSubtitle.setVisibility(View.VISIBLE);
        } else {
            tvSubtitle.setVisibility(View.GONE);
        }

        tvSummary.setText(!TextUtils.isEmpty(data.summary) ? data.summary : "");

        layoutBreakdown.removeAllViews();
        if (data.breakdown != null && !data.breakdown.isEmpty()) {
            layoutBreakdown.setVisibility(View.VISIBLE);
            int rowGap = UiUtils.dpToPx(this, 8);
            for (int i = 0; i < data.breakdown.size(); i++) {
                DashboardModels.FarmCalculateBreakdownItem b = data.breakdown.get(i);
                if (b == null || TextUtils.isEmpty(b.label) || TextUtils.isEmpty(b.value)) continue;

                SpannableStringBuilder line = new SpannableStringBuilder();
                line.append(b.label).append(": ");
                line.setSpan(new StyleSpan(Typeface.BOLD), 0, b.label.length() + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                line.setSpan(new ForegroundColorSpan(Color.parseColor("#0F172A")), 0, b.label.length() + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                line.append(b.value);

                TextView tv = new TextView(this);
                tv.setText(line);
                tv.setTextColor(Color.parseColor("#1F2937"));
                tv.setTextSize(14.5f);
                tv.setLineSpacing(UiUtils.dpToPx(this, 2), 1f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                if (i > 0) lp.topMargin = rowGap;
                tv.setLayoutParams(lp);
                layoutBreakdown.addView(tv);
            }
        } else {
            layoutBreakdown.setVisibility(View.GONE);
        }

        if (!TextUtils.isEmpty(data.applicationTip)) {
            tvTip.setText(data.applicationTip);
            tvTip.setVisibility(View.VISIBLE);
        } else {
            tvTip.setVisibility(View.GONE);
        }

        // Hidden-by-default "Show working" toggle pill
        boolean hasSteps = data.working != null && !data.working.isEmpty();
        boolean hasAssumptions = !TextUtils.isEmpty(data.assumptions);
        if (hasSteps || hasAssumptions) {
            layoutWorkingSection.setVisibility(View.VISIBLE);

            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.parseColor("#F8FAFC"));
            pillBg.setCornerRadius(UiUtils.dpToPx(this, 18));
            pillBg.setStroke(UiUtils.dpToPx(this, 1), Color.parseColor("#E2E8F0"));
            btnToggleWorking.setBackground(pillBg);

            layoutWorkingSteps.removeAllViews();
            if (hasSteps) {
                int stepGap = UiUtils.dpToPx(this, 7);
                for (int i = 0; i < data.working.size(); i++) {
                    String step = data.working.get(i);
                    if (TextUtils.isEmpty(step)) continue;
                    TextView tvStep = new TextView(this);
                    tvStep.setText(step);
                    tvStep.setTextColor(Color.parseColor("#334155"));
                    tvStep.setTextSize(13f);
                    tvStep.setLineSpacing(UiUtils.dpToPx(this, 2), 1f);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                    );
                    if (i > 0) slp.topMargin = stepGap;
                    tvStep.setLayoutParams(slp);
                    layoutWorkingSteps.addView(tvStep);
                }
            }

            if (hasAssumptions) {
                tvAssumptions.setText(data.assumptions);
                tvAssumptions.setVisibility(View.VISIBLE);
            } else {
                tvAssumptions.setVisibility(View.GONE);
            }

            final boolean[] expanded = {false};
            btnToggleWorking.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                expanded[0] = !expanded[0];
                AutoTransition transition = new AutoTransition();
                transition.setDuration(200L);
                TransitionManager.beginDelayedTransition(rootItem, transition);
                layoutWorkingBody.setVisibility(expanded[0] ? View.VISIBLE : View.GONE);
                tvToggleWorkingLabel.setText(expanded[0] ? "Hide working" : "Show working");
                ivWorkingChevron.animate()
                        .rotation(expanded[0] ? 180f : 0f)
                        .setDuration(200L)
                        .start();
            });
        } else {
            layoutWorkingSection.setVisibility(View.GONE);
        }

        // Smart 1-tap follow-up suggestion chips
        layoutFollowUps.removeAllViews();
        if (data.suggestedFollowUps != null && !data.suggestedFollowUps.isEmpty()) {
            scrollFollowUps.setVisibility(View.VISIBLE);
            activeFollowUpsContainer = scrollFollowUps;

            int padH = UiUtils.dpToPx(this, 13);
            int padV = UiUtils.dpToPx(this, 7);
            int gap = UiUtils.dpToPx(this, 8);
            int radius = UiUtils.dpToPx(this, 16);
            int stroke = UiUtils.dpToPx(this, 1);

            for (int i = 0; i < data.suggestedFollowUps.size(); i++) {
                final String suggestion = data.suggestedFollowUps.get(i);
                if (TextUtils.isEmpty(suggestion)) continue;

                TextView chip = new TextView(this);
                chip.setText(suggestion);
                chip.setTextColor(config.accentDarkText);
                chip.setTextSize(12.5f);
                chip.setPadding(padH, padV, padH, padV);
                chip.setClickable(true);
                chip.setFocusable(true);

                GradientDrawable chipBg = new GradientDrawable();
                chipBg.setColor(config.accentSoftBg);
                chipBg.setCornerRadius(radius);
                chipBg.setStroke(stroke, Color.parseColor("#E2E8F0"));
                chip.setBackground(chipBg);

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                if (i > 0) clp.setMarginStart(gap);
                chip.setLayoutParams(clp);

                chip.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    submitPrompt(suggestion);
                });
                layoutFollowUps.addView(chip);
            }
        } else {
            scrollFollowUps.setVisibility(View.GONE);
        }

        // Prefetch neural TTS so speaker plays almost instantly on tap
        final String spokenText = buildSpokenText(data);
        if (voicePlayer != null && !TextUtils.isEmpty(spokenText)) {
            voicePlayer.prefetch(spokenText);
        }
        btnSpeak.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (voicePlayer == null || TextUtils.isEmpty(spokenText)) return;
            if (activeSpeakerIcon == btnSpeak && voicePlayer.isBusy()) {
                voicePlayer.stop();
                resetActiveSpeakerTint();
            } else {
                resetActiveSpeakerTint();
                activeSpeakerIcon = btnSpeak;
                voicePlayer.speak(spokenText);
            }
        });

        final String shareable = buildShareText(data);
        btnCopy.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, config.screenTitle + " Plan", shareable);
        });
        btnShare.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, config.screenTitle + " Plan", shareable);
        });

        item.setAlpha(0f);
        layoutMessages.addView(item);
        item.animate()
                .alpha(1f)
                .setDuration(240L)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();
    }

    private void appendErrorRow(@NonNull String message, @NonNull String retryPrompt) {
        if (layoutMessages == null) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiUtils.dpToPx(this, 14);
        row.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#FFF1F2"));
        bg.setCornerRadius(UiUtils.dpToPx(this, 16));
        bg.setStroke(UiUtils.dpToPx(this, 1), Color.parseColor("#FECDD3"));
        row.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = UiUtils.dpToPx(this, 12);
        lp.bottomMargin = UiUtils.dpToPx(this, 12);
        row.setLayoutParams(lp);

        TextView tv = new TextView(this);
        tv.setText(message);
        tv.setTextColor(Color.parseColor("#9F1239"));
        tv.setTextSize(13.5f);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnRetry = new TextView(this);
        btnRetry.setText("Retry");
        btnRetry.setTextColor(Color.parseColor("#BE123C"));
        btnRetry.setTextSize(13.5f);
        btnRetry.setTypeface(null, Typeface.BOLD);
        btnRetry.setPadding(UiUtils.dpToPx(this, 10), UiUtils.dpToPx(this, 4), UiUtils.dpToPx(this, 4), UiUtils.dpToPx(this, 4));
        btnRetry.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            layoutMessages.removeView(row);
            submitPrompt(retryPrompt);
        });

        row.addView(tv);
        row.addView(btnRetry);
        layoutMessages.addView(row);
    }

    private void resetActiveSpeakerTint() {
        if (activeSpeakerIcon != null) {
            activeSpeakerIcon.setImageTintList(ColorStateList.valueOf(Color.parseColor("#475569")));
            activeSpeakerIcon.setAlpha(1f);
            activeSpeakerIcon = null;
        }
    }

    private void scrollToBottom() {
        if (scrollThread != null) {
            scrollThread.post(() -> scrollThread.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void cancelInFlightCall() {
        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
        }
    }

    @NonNull
    private String buildCompactContext(@NonNull DashboardModels.FarmCalculateResponse data) {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(data.title)) sb.append(data.title).append(". ");
        if (!TextUtils.isEmpty(data.headlineValue)) sb.append("Result: ").append(data.headlineValue);
        if (!TextUtils.isEmpty(data.headlineSubtitle)) sb.append(" (").append(data.headlineSubtitle).append(")");
        if (!TextUtils.isEmpty(data.summary)) sb.append(". ").append(data.summary);
        if (data.breakdown != null && !data.breakdown.isEmpty()) {
            sb.append(" Breakdown: ");
            for (int i = 0; i < data.breakdown.size(); i++) {
                DashboardModels.FarmCalculateBreakdownItem item = data.breakdown.get(i);
                if (item != null && !TextUtils.isEmpty(item.label) && !TextUtils.isEmpty(item.value)) {
                    if (i > 0) sb.append("; ");
                    sb.append(item.label).append("=").append(item.value);
                }
            }
        }
        return sb.toString().trim();
    }

    @NonNull
    private String buildSpokenText(@NonNull DashboardModels.FarmCalculateResponse data) {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(data.headlineValue)) sb.append(data.headlineValue).append(". ");
        if (!TextUtils.isEmpty(data.summary)) sb.append(data.summary).append(' ');
        if (!TextUtils.isEmpty(data.applicationTip)) sb.append(data.applicationTip);
        return sb.toString().trim();
    }

    @NonNull
    private String buildShareText(@NonNull DashboardModels.FarmCalculateResponse data) {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(data.title)) sb.append(data.title).append('\n');
        if (!TextUtils.isEmpty(data.headlineValue)) {
            sb.append(data.headlineValue);
            if (!TextUtils.isEmpty(data.headlineSubtitle)) {
                sb.append(" (").append(data.headlineSubtitle).append(')');
            }
            sb.append('\n');
        }
        if (!TextUtils.isEmpty(data.summary)) sb.append('\n').append(data.summary).append('\n');
        if (data.breakdown != null && !data.breakdown.isEmpty()) {
            sb.append('\n');
            for (DashboardModels.FarmCalculateBreakdownItem item : data.breakdown) {
                if (item != null && !TextUtils.isEmpty(item.label) && !TextUtils.isEmpty(item.value)) {
                    sb.append(item.label).append(": ").append(item.value).append('\n');
                }
            }
        }
        if (!TextUtils.isEmpty(data.applicationTip)) {
            sb.append("\nTip: ").append(data.applicationTip).append('\n');
        }
        if (data.working != null && !data.working.isEmpty()) {
            sb.append("\nWorking:\n");
            for (String step : data.working) {
                if (!TextUtils.isEmpty(step)) sb.append(step).append('\n');
            }
        }
        return sb.toString().trim();
    }

    @Nullable
    private DashboardModels.WeatherContextSnapshot buildCachedWeatherSnapshot() {
        if (weatherRepository == null) return null;
        WeatherApiModels.AgricultureResponse cached = weatherRepository.getCachedForecast();
        if (cached == null || cached.location == null) return null;

        DashboardModels.WeatherContextSnapshot snap = new DashboardModels.WeatherContextSnapshot();
        snap.locationName = cached.location.name;
        snap.region = cached.location.region;
        snap.country = cached.location.country;
        snap.localtime = cached.location.localtime;

        WeatherApiModels.HourPoint hour = WeatherFormatter.findCurrentHour(cached);
        if (hour != null) {
            snap.tempC = hour.tempC;
            snap.humidity = hour.humidity;
            snap.dewpointC = hour.dewpointC;
            snap.windKph = hour.windKph;
            snap.deltaT = hour.deltaT;
            snap.leafWet = hour.leafWet == 1;
            snap.sprayStatus = hour.spray;
            snap.sprayReason = hour.sprayReason;
        }
        if (cached.forecast != null
                && cached.forecast.forecastday != null
                && !cached.forecast.forecastday.isEmpty()
                && cached.forecast.forecastday.get(0).day != null) {
            WeatherApiModels.DaySummary d = cached.forecast.forecastday.get(0).day;
            snap.maxTempC = d.maxTempC;
            snap.minTempC = d.minTempC;
            snap.rainTodayMm = d.rainMm;
            snap.waterBalanceMm = d.waterBalanceMm;
            snap.leafWetHours = d.leafWetHours;
            snap.diseaseRisk = d.diseaseRisk;
            snap.smithPeriod = d.smithPeriod;
            snap.heatStressHours = d.heatStressHours;
            snap.frostHours = d.frostHours;
            snap.sprayGoodHours = d.sprayGoodHours;
        }
        return snap;
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, loginPage.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
