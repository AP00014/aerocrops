package com.example.aerocrops.common;

import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Keeps bottom input docks flush above the soft keyboard across all screen sizes and
 * Android versions (API 24 through API 36+), in both Edge-to-Edge Activities and
 * BottomSheetDialogs, without ever double-padding when adjustResize already shrunk the window.
 */
public final class KeyboardInsetsHelper {

    public interface KeyboardVisibilityListener {
        void onKeyboardLayout(boolean imeVisible, int visibleFrameHeight, boolean windowResizedForIme);
    }

    private KeyboardInsetsHelper() {}

    public static void bind(
            @NonNull View rootContainer,
            @NonNull View bottomDock
    ) {
        bind(rootContainer, bottomDock, null);
    }

    public static void bind(
            @NonNull View rootContainer,
            @NonNull View bottomDock,
            @Nullable KeyboardVisibilityListener listener
    ) {
        final int baseBottomPadding = bottomDock.getPaddingBottom();
        final Rect visibleRect = new Rect();
        final int[] location = new int[2];
        final int[] latestImeInset = {0};
        final int[] latestNavInset = {0};
        final boolean[] lastImeVisible = {false};
        final int[] lastVisibleHeight = {-1};

        Runnable applyOverlap = () -> {
            if (!rootContainer.isAttachedToWindow()) return;

            rootContainer.getWindowVisibleDisplayFrame(visibleRect);
            rootContainer.getLocationOnScreen(location);

            int rootHeight = rootContainer.getHeight();
            if (rootHeight <= 0 || visibleRect.bottom <= 0) return;

            int rootBottomOnScreen = location[1] + rootHeight;

            // Exact pixel overlap between the bottom of rootContainer and the top of the IME / nav bar.
            // When adjustResize has already shrunk the window above the keyboard, measuredOverlap is 0.
            int measuredOverlap = Math.max(0, rootBottomOnScreen - visibleRect.bottom);

            int screenHeight = rootContainer.getResources().getDisplayMetrics().heightPixels;
            boolean imeVisible = latestImeInset[0] > 0
                    || (screenHeight - visibleRect.bottom) > Math.round(screenHeight * 0.15f);

            int desiredExtraBottom;
            if (imeVisible) {
                if (measuredOverlap == 0) {
                    // Window already resized cleanly above the soft keyboard -> never double-pad!
                    desiredExtraBottom = 0;
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && latestImeInset[0] > 0) {
                    // Edge-to-Edge on API 30+: take exact overlap (clamped cleanly to IME inset if close)
                    desiredExtraBottom = Math.min(Math.max(measuredOverlap, latestNavInset[0]),
                            Math.max(latestImeInset[0], measuredOverlap));
                } else {
                    desiredExtraBottom = measuredOverlap;
                }
            } else {
                // Keyboard closed: only pad if system navigation bar actually overlaps rootContainer
                if (measuredOverlap > 0) {
                    desiredExtraBottom = Math.max(measuredOverlap, latestNavInset[0]);
                } else {
                    desiredExtraBottom = 0;
                }
            }

            int targetBottom = baseBottomPadding + desiredExtraBottom;
            if (bottomDock.getPaddingBottom() != targetBottom) {
                bottomDock.setPadding(
                        bottomDock.getPaddingLeft(),
                        bottomDock.getPaddingTop(),
                        bottomDock.getPaddingRight(),
                        targetBottom
                );
            }

            if (listener != null && visibleRect.height() > 0) {
                boolean windowResizedForIme = imeVisible && measuredOverlap == 0;
                if (imeVisible != lastImeVisible[0] || visibleRect.height() != lastVisibleHeight[0]) {
                    lastImeVisible[0] = imeVisible;
                    lastVisibleHeight[0] = visibleRect.height();
                    listener.onKeyboardLayout(imeVisible, visibleRect.height(), windowResizedForIme);
                }
            }
        };

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer, (v, insets) -> {
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            latestImeInset[0] = ime.bottom;
            latestNavInset[0] = nav.bottom;
            applyOverlap.run();
            return insets;
        });

        final ViewTreeObserver.OnGlobalLayoutListener globalLayoutListener = applyOverlap::run;
        final View.OnLayoutChangeListener layoutChangeListener =
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (bottom != oldBottom || top != oldTop) {
                        v.post(applyOverlap);
                    }
                };

        rootContainer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                v.getViewTreeObserver().addOnGlobalLayoutListener(globalLayoutListener);
                v.addOnLayoutChangeListener(layoutChangeListener);
                ViewCompat.requestApplyInsets(v);
                v.post(applyOverlap);
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                if (v.getViewTreeObserver().isAlive()) {
                    v.getViewTreeObserver().removeOnGlobalLayoutListener(globalLayoutListener);
                }
                v.removeOnLayoutChangeListener(layoutChangeListener);
            }
        });

        if (rootContainer.isAttachedToWindow()) {
            rootContainer.getViewTreeObserver().addOnGlobalLayoutListener(globalLayoutListener);
            rootContainer.addOnLayoutChangeListener(layoutChangeListener);
            ViewCompat.requestApplyInsets(rootContainer);
            rootContainer.post(applyOverlap);
        }
    }
}
