package com.example.aerocrops.splash;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.aerocrops.R;
import com.example.aerocrops.auth.loginPage;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.home.MainActivity;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.weather.DeviceLocationProvider;
import com.example.aerocrops.weather.WeatherApiModels;
import com.example.aerocrops.weather.WeatherRepository;

/**
 * Kinetic botanical launch loader for Farmvix:
 * 6 signature crops orbit, spiral inward, and settle cleanly into the official Farmvix
 * emblem and wordmark before seamlessly transitioning into the app.
 */
public class FarmvixSplashActivity extends AppCompatActivity {

    private final PathInterpolator quintOut = new PathInterpolator(0.22f, 1f, 0.36f, 1f);

    private View layoutStage;
    private FarmvixLaunchLoaderView loaderView;
    private TextView tvBrand;
    private View progressTrack;
    private View progressFill;
    private View layoutFooter;
    @Nullable
    private ValueAnimator trackingAnimator;
    private boolean footerFadedOut = false;
    private boolean hasNavigated = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // If the app is already alive in the background and the user taps the launcher icon,
        // immediately resume their existing screen instead of restarting the loader.
        if (!isTaskRoot()) {
            Intent launchIntent = getIntent();
            if (launchIntent != null
                    && launchIntent.hasCategory(Intent.CATEGORY_LAUNCHER)
                    && Intent.ACTION_MAIN.equals(launchIntent.getAction())) {
                finish();
                return;
            }
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_splash);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        View rootSplash = findViewById(R.id.rootSplash);
        layoutStage = findViewById(R.id.layoutSplashStage);
        loaderView = findViewById(R.id.viewFarmvixLoader);
        tvBrand = findViewById(R.id.tvSplashBrand);
        progressTrack = findViewById(R.id.frameSplashProgressTrack);
        progressFill = findViewById(R.id.viewSplashProgressFill);
        layoutFooter = findViewById(R.id.layoutSplashFooter);

        if (rootSplash != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootSplash, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        // Non-blocking warm-up of cached location & weather while the loader plays
        prewarmAppServices();

        float slideBrandPx = UiUtils.dpToPx(this, 7);
        if (tvBrand != null) {
            tvBrand.setAlpha(0f);
            tvBrand.setTranslationY(slideBrandPx);
            tvBrand.setLetterSpacing(0.04f);
        }

        if (loaderView != null) {
            loaderView.setOnTimelineListener(new FarmvixLaunchLoaderView.OnTimelineListener() {
                @Override
                public void onLogoFormed() {
                    revealBrandWordmark();
                }

                @Override
                public void onProgressUpdated(float progress01) {
                    updateProgressBar(progress01);
                }

                @Override
                public void onSequenceComplete() {
                    transitionIntoApp();
                }
            });
            loaderView.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    loaderView.startSequence();
                }
            });
        } else {
            transitionIntoApp();
        }
    }

    @Override
    protected void onDestroy() {
        if (trackingAnimator != null) {
            trackingAnimator.cancel();
            trackingAnimator = null;
        }
        if (loaderView != null) {
            loaderView.cancelSequence();
        }
        super.onDestroy();
    }

    private void prewarmAppServices() {
        try {
            SessionManager session = ApiClient.getSessionManager(this);
            if (session.isLoggedIn()) {
                WeatherRepository repo = WeatherRepository.getInstance(this);
                DeviceLocationProvider.Coordinates coords = DeviceLocationProvider.getLastBestCoordinates(this);
                if (coords != null) {
                    repo.updateDeviceCoordinates(coords.latitude, coords.longitude);
                }
                if (!repo.isCacheFresh()) {
                    repo.fetchForecast(false, new WeatherRepository.WeatherCallback() {
                        @Override public void onSuccess(@NonNull WeatherApiModels.AgricultureResponse data) {}
                        @Override public void onError(@NonNull String message) {}
                    });
                }
            }
        } catch (Throwable ignored) {
            // Best-effort non-blocking warm-up
        }
    }

    private void revealBrandWordmark() {
        if (tvBrand != null) {
            tvBrand.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(460L)
                    .setInterpolator(quintOut)
                    .start();

            if (trackingAnimator != null) trackingAnimator.cancel();
            trackingAnimator = ValueAnimator.ofFloat(0.04f, -0.03f);
            trackingAnimator.setDuration(520L);
            trackingAnimator.setInterpolator(quintOut);
            trackingAnimator.addUpdateListener(anim -> {
                if (tvBrand != null) {
                    tvBrand.setLetterSpacing((float) anim.getAnimatedValue());
                }
            });
            trackingAnimator.start();
        }
    }

    private void updateProgressBar(float progress01) {
        if (progressTrack == null || progressFill == null) return;
        int trackW = progressTrack.getWidth();
        if (trackW <= 0) return;
        int targetW = Math.max(0, Math.min(trackW, Math.round(trackW * progress01)));
        ViewGroup.LayoutParams lp = progressFill.getLayoutParams();
        if (lp != null && lp.width != targetW) {
            lp.width = targetW;
            progressFill.setLayoutParams(lp);
        }
        if (!footerFadedOut && progress01 >= 0.995f && layoutFooter != null) {
            footerFadedOut = true;
            layoutFooter.animate()
                    .alpha(0f)
                    .setDuration(240L)
                    .setInterpolator(quintOut)
                    .start();
        }
    }

    private void transitionIntoApp() {
        if (hasNavigated || isFinishing() || isDestroyed()) return;
        hasNavigated = true;

        if (layoutFooter != null) {
            layoutFooter.animate()
                    .alpha(0f)
                    .setDuration(180L)
                    .start();
        }

        if (layoutStage != null) {
            layoutStage.animate()
                    .alpha(0f)
                    .scaleX(1.025f)
                    .scaleY(1.025f)
                    .setDuration(240L)
                    .setInterpolator(quintOut)
                    .withEndAction(this::launchDestination)
                    .start();
        } else {
            launchDestination();
        }
    }

    private void launchDestination() {
        if (isFinishing() || isDestroyed()) return;

        SessionManager sessionManager = ApiClient.getSessionManager(this);
        Class<?> destination = (sessionManager.isLoggedIn() && sessionManager.isRemembered())
                ? MainActivity.class
                : loginPage.class;

        Intent intent = new Intent(this, destination);
        startActivity(intent);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                    OVERRIDE_TRANSITION_OPEN,
                    R.anim.splash_enter_reveal,
                    R.anim.splash_exit_dissolve
            );
        } else {
            overridePendingTransition(R.anim.splash_enter_reveal, R.anim.splash_exit_dissolve);
        }
        finish();
    }
}
