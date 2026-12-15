package com.example.aerocrops.auth;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ScrollView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.aerocrops.R;

import java.util.List;

public final class AuthMotionHelper {

    private static final long ENTRANCE_DURATION_MS = 350L;
    private static final long FIELD_STAGGER_MS = 45L;
    private static final FastOutSlowInInterpolator FAST_OUT_SLOW_IN = new FastOutSlowInInterpolator();

    private AuthMotionHelper() {}

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * Staggered entrance choreography:
     * 1. Background leaf image settles 1.04f -> 1.0f
     * 2. Header fades in + slides up 12dp -> 0dp
     * 3. Form inputs cascade with 45ms stagger per field
     * 4. Primary CTA and footer fade in cleanly last
     */
    public static void playEntrance(
            @Nullable View backgroundImage,
            @Nullable View headerGroup,
            List<View> fieldGroups,
            @Nullable View ctaView,
            @Nullable View footerView
    ) {
        if (backgroundImage != null) {
            backgroundImage.setScaleX(1.04f);
            backgroundImage.setScaleY(1.04f);
            backgroundImage.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(550L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }

        float slidePx = headerGroup != null ? dp(headerGroup.getContext(), 12f) : 24f;
        long delay = 40L;

        if (headerGroup != null) {
            animateIn(headerGroup, slidePx, delay);
            delay += 75L;
        }

        if (fieldGroups != null) {
            for (View field : fieldGroups) {
                if (field != null) {
                    animateIn(field, slidePx, delay);
                    delay += FIELD_STAGGER_MS;
                }
            }
        }

        if (ctaView != null) {
            animateIn(ctaView, slidePx * 0.75f, delay + 20L);
            delay += 55L;
        }

        if (footerView != null) {
            animateIn(footerView, slidePx * 0.5f, delay + 25L);
        }
    }

    private static void animateIn(View view, float startTranslationY, long startDelay) {
        view.setAlpha(0f);
        view.setTranslationY(startTranslationY);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(startDelay)
                .setDuration(ENTRANCE_DURATION_MS)
                .setInterpolator(FAST_OUT_SLOW_IN)
                .start();
    }

    /**
     * Wires translucent glass focus illumination, icon emerald tinting,
     * optional password visibility toggle, and automatic scroll-into-view on focus/click.
     */
    public static void bindGlassField(
            View fieldContainer,
            EditText editText,
            @Nullable ImageView leadingIcon,
            @Nullable ImageView passwordToggleIcon,
            @Nullable ScrollView scrollView
    ) {
        Context context = fieldContainer.getContext();
        int emerald = ContextCompat.getColor(context, R.color.aero_emerald);
        int idleTint = ContextCompat.getColor(context, R.color.aero_text_label);

        if (leadingIcon != null) {
            leadingIcon.setColorFilter(idleTint);
        }

        View.OnClickListener clickListener = v -> {
            editText.requestFocus();
            if (editText.getText() != null) {
                editText.setSelection(editText.getText().length());
            }
            if (scrollView != null) {
                View targetToScroll = fieldContainer;
                if (fieldContainer.getParent() instanceof View) {
                    targetToScroll = (View) fieldContainer.getParent();
                }
                final View finalTarget = targetToScroll;
                scrollView.postDelayed(() -> scrollFieldIntoView(scrollView, finalTarget), 100L);
            }
        };

        fieldContainer.setOnClickListener(clickListener);
        editText.setOnClickListener(clickListener);

        editText.setOnFocusChangeListener((v, hasFocus) -> {
            fieldContainer.setActivated(hasFocus);
            if (leadingIcon != null) {
                leadingIcon.setColorFilter(hasFocus ? emerald : idleTint);
            }
            if (hasFocus && scrollView != null) {
                View targetToScroll = fieldContainer;
                if (fieldContainer.getParent() instanceof View) {
                    targetToScroll = (View) fieldContainer.getParent();
                }
                final View finalTarget = targetToScroll;
                scrollView.postDelayed(() -> scrollFieldIntoView(scrollView, finalTarget), 120L);
                scrollView.postDelayed(() -> scrollFieldIntoView(scrollView, finalTarget), 260L);
            }
        });

        if (passwordToggleIcon != null) {
            passwordToggleIcon.setColorFilter(idleTint);
            final boolean[] visible = {false};
            passwordToggleIcon.setOnClickListener(v -> {
                visible[0] = !visible[0];
                int selStart = editText.getSelectionStart();
                int selEnd = editText.getSelectionEnd();
                if (visible[0]) {
                    editText.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                    passwordToggleIcon.setImageResource(R.drawable.ic_auth_eye_off);
                    passwordToggleIcon.setColorFilter(emerald);
                } else {
                    editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
                    passwordToggleIcon.setImageResource(R.drawable.ic_auth_eye);
                    passwordToggleIcon.setColorFilter(idleTint);
                }
                if (selStart >= 0 && selEnd >= 0) {
                    editText.setSelection(selStart, selEnd);
                }
            });
        }
    }

    public static void scrollFieldIntoView(ScrollView scrollView, View target) {
        if (scrollView == null || target == null) return;
        Rect rect = new Rect();
        target.getDrawingRect(rect);
        try {
            scrollView.offsetDescendantRectToMyCoords(target, rect);
        } catch (IllegalArgumentException ignored) {
            return;
        }

        int imeBottom = 0;
        int sysBottom = 0;
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(scrollView);
        if (insets != null) {
            imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sysBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
        }
        int bottomInset = Math.max(imeBottom, sysBottom);

        int actualVisibleHeight = scrollView.getHeight() - bottomInset;
        if (actualVisibleHeight <= 0) {
            actualVisibleHeight = scrollView.getHeight();
        }

        int breathingRoom = dp(scrollView.getContext(), 48f);
        int visibleTop = scrollView.getScrollY();
        int visibleBottom = visibleTop + actualVisibleHeight;

        int desiredBottom = rect.bottom + breathingRoom;
        int desiredTop = rect.top - breathingRoom;

        if (desiredBottom > visibleBottom) {
            int scrollDelta = desiredBottom - visibleBottom;
            scrollView.smoothScrollBy(0, scrollDelta);
        } else if (desiredTop < visibleTop) {
            scrollView.smoothScrollTo(0, Math.max(0, desiredTop));
        }
    }

    /**
     * Handles edge-to-edge system bars + live IME padding and subtle header compression
     * when the soft keyboard opens so every input stays reachable with one thumb.
     */
    public static void setupKeyboardBehavior(
            View rootView,
            ScrollView scrollView,
            View scrollContent,
            @Nullable View topSpacer,
            @Nullable View brandHeader,
            int expandedSpacerDp,
            int compactSpacerDp
    ) {
        Context context = rootView.getContext();
        int horizontalPad = dp(context, 24f);
        int baseBottomPad = dp(context, 28f);
        int expandedSpacerPx = dp(context, expandedSpacerDp);
        int compactSpacerPx = dp(context, compactSpacerDp);

        final boolean[] wasImeOpen = {false};

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());

            int bottomInset = Math.max(sysBars.bottom, ime.bottom);
            scrollContent.setPadding(
                    horizontalPad + sysBars.left,
                    sysBars.top + dp(context, imeVisible ? 4f : 12f),
                    horizontalPad + sysBars.right,
                    bottomInset + baseBottomPad
            );

            if (imeVisible != wasImeOpen[0]) {
                wasImeOpen[0] = imeVisible;

                if (topSpacer != null) {
                    ViewGroup.LayoutParams lp = topSpacer.getLayoutParams();
                    lp.height = imeVisible ? compactSpacerPx : expandedSpacerPx;
                    topSpacer.setLayoutParams(lp);
                }

                if (brandHeader != null) {
                    brandHeader.animate()
                            .scaleX(imeVisible ? 0.88f : 1f)
                            .scaleY(imeVisible ? 0.88f : 1f)
                            .alpha(imeVisible ? 0.82f : 1f)
                            .setDuration(220L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                }

                if (imeVisible) {
                    Runnable doScroll = () -> {
                        View focused = rootView.findFocus();
                        if (focused != null) {
                            View targetToScroll = focused;
                            if (focused.getParent() instanceof View) {
                                View parent = (View) focused.getParent();
                                if (parent.getParent() instanceof View) {
                                    targetToScroll = (View) parent.getParent();
                                } else {
                                    targetToScroll = parent;
                                }
                            }
                            scrollFieldIntoView(scrollView, targetToScroll);
                        }
                    };
                    scrollView.postDelayed(doScroll, 120L);
                    scrollView.postDelayed(doScroll, 260L);
                }
            }

            return insets;
        });
    }

    /**
     * Subtle flagship press-scale animation (0.98f) on primary CTA buttons.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachPressScale(View button) {
        button.setOnTouchListener((v, event) -> {
            if (!v.isEnabled()) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.98f)
                            .scaleY(0.98f)
                            .setDuration(90L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(140L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }
}
