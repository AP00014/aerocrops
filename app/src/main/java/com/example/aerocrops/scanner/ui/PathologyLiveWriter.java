package com.example.aerocrops.scanner.ui;

import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.aerocrops.common.UiUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Choreographs live, sequential word-by-word writing across editorial pathology report sections
 * with a clean moving emerald caret, section fade-ins, instant Skip support, and leak-free cleanup.
 */
public final class PathologyLiveWriter {

    public interface Listener {
        void onWritingStarted();
        void onWritingFinished();
    }

    private static final class Segment {
        @Nullable
        final View revealView;
        @NonNull
        final TextView target;
        @NonNull
        final String fullText;
        @NonNull
        final String[] tokens;
        final long intervalMs;

        Segment(@Nullable View revealView, @NonNull TextView target, @NonNull String fullText, long intervalMs) {
            this.revealView = revealView;
            this.target = target;
            this.fullText = fullText;
            this.tokens = tokenizeWords(fullText);
            this.intervalMs = intervalMs;
        }
    }

    /**
     * Splits text into word tokens preserving trailing whitespace without regex look-behinds
     * (Android's ICU regex engine rejects variable-length look-behind patterns like (?<=\s+)).
     */
    @NonNull
    public static String[] tokenizeWords(@NonNull String text) {
        if (text.isEmpty()) {
            return new String[0];
        }
        List<String> result = new ArrayList<>();
        int len = text.length();
        int i = 0;
        while (i < len) {
            int start = i;
            while (i < len && !Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            while (i < len && Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            result.add(text.substring(start, i));
        }
        return result.toArray(new String[0]);
    }

    private static final FastOutSlowInInterpolator EASE = new FastOutSlowInInterpolator();
    private static final int CARET_COLOR = 0xFF10B981;
    private static final String CARET_GLYPH = " \u258D"; // subtle thin block cursor

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Segment> segments = new ArrayList<>();
    @Nullable
    private final Listener listener;

    private int currentSegmentIdx = 0;
    private int currentTokenIdx = 0;
    private boolean running = false;
    private boolean cancelled = false;

    public PathologyLiveWriter(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void addSection(
            @Nullable View revealContainer,
            @Nullable TextView targetView,
            @Nullable String text,
            long msPerWord
    ) {
        if (targetView == null || TextUtils.isEmpty(text)) return;
        String clean = text.trim();
        if (clean.isEmpty()) return;

        targetView.setText("");
        if (revealContainer != null) {
            revealContainer.setVisibility(View.GONE);
        }
        segments.add(new Segment(revealContainer, targetView, clean, Math.max(12L, msPerWord)));
    }

    public void start() {
        if (cancelled) return;
        if (segments.isEmpty()) {
            if (listener != null) listener.onWritingFinished();
            return;
        }
        running = true;
        currentSegmentIdx = 0;
        currentTokenIdx = 0;
        if (listener != null) listener.onWritingStarted();
        stepNext();
    }

    /**
     * Immediately renders all remaining sections cleanly with no caret left behind.
     */
    public void skipToEnd() {
        if (cancelled) return;
        handler.removeCallbacksAndMessages(null);
        running = false;
        for (Segment seg : segments) {
            if (seg.revealView != null) {
                seg.revealView.animate().cancel();
                seg.revealView.setAlpha(1f);
                seg.revealView.setTranslationY(0f);
                seg.revealView.setVisibility(View.VISIBLE);
            }
            seg.target.setText(seg.fullText);
        }
        if (listener != null) listener.onWritingFinished();
    }

    public boolean isRunning() {
        return running;
    }

    public void cancel() {
        cancelled = true;
        running = false;
        handler.removeCallbacksAndMessages(null);
    }

    private void stepNext() {
        if (cancelled || !running) return;
        if (currentSegmentIdx >= segments.size()) {
            running = false;
            if (listener != null) listener.onWritingFinished();
            return;
        }

        Segment seg = segments.get(currentSegmentIdx);
        if (currentTokenIdx == 0 && seg.revealView != null && seg.revealView.getVisibility() != View.VISIBLE) {
            revealSmoothly(seg.revealView);
        }

        currentTokenIdx++;
        if (currentTokenIdx >= seg.tokens.length) {
            // Segment finished — remove caret and advance cleanly to next section
            seg.target.setText(seg.fullText);
            currentSegmentIdx++;
            currentTokenIdx = 0;
            handler.postDelayed(this::stepNext, 130L);
            return;
        }

        StringBuilder partial = new StringBuilder();
        for (int i = 0; i < currentTokenIdx; i++) {
            partial.append(seg.tokens[i]);
        }

        SpannableStringBuilder styled = new SpannableStringBuilder(partial.toString().trim());
        int start = styled.length();
        styled.append(CARET_GLYPH);
        styled.setSpan(
                new ForegroundColorSpan(CARET_COLOR),
                start,
                styled.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        seg.target.setText(styled);

        // Slight natural pause at sentence-ending punctuation so cadence feels human
        String lastToken = seg.tokens[currentTokenIdx - 1].trim();
        long delay = seg.intervalMs;
        if (lastToken.endsWith(".") || lastToken.endsWith("!") || lastToken.endsWith("?")) {
            delay += 65L;
        } else if (lastToken.endsWith(",") || lastToken.endsWith("—") || lastToken.endsWith(":")) {
            delay += 30L;
        }
        handler.postDelayed(this::stepNext, delay);
    }

    private void revealSmoothly(@NonNull View view) {
        view.setVisibility(View.VISIBLE);
        view.setAlpha(0f);
        view.setTranslationY(UiUtils.dpToPx(view.getContext(), 6));
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200L)
                .setInterpolator(EASE)
                .start();
    }
}
