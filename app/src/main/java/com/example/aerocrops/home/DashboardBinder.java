package com.example.aerocrops.home;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.example.aerocrops.R;
import com.example.aerocrops.common.RemoteImageLoader;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.AuthModels;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.weather.WeatherApiModels;
import com.example.aerocrops.weather.WeatherFormatter;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure View Binder responsible for rendering cached profile and live DashboardData onto activity_main.xml.
 */
public final class DashboardBinder {

    private final android.view.View cardWeather;
    private final android.view.View progressWeatherPill;
    private final TextView tvWeatherTemp;
    private final TextView tvUserInitials;
    private final TextView tvWelcomeName;
    private final TextView tvPilotName;
    private final TextView tvLeafEngineStatus;
    private final TextView tvAiReadyBadge;
    private final TextView tvLeafPathogensCount;
    private final TextView tvAiModelSubtitle;
    private final ImageView ivLeafScanThumb;
    private final TextView tvLeafScanTitle;
    private final TextView tvLeafScanTime;
    private final TextView tvLeafScanSubtitle;
    private final TextView tvLeafScanNdvi;
    private final TextView tvDroneScanTitle;
    private final TextView tvDroneScanTime;
    private final TextView tvDroneScanSubtitle;
    private final TextView tvDroneScanStatus;

    public DashboardBinder(@NonNull Activity activity) {
        cardWeather = activity.findViewById(R.id.card_weather);
        progressWeatherPill = activity.findViewById(R.id.progress_weather_pill);
        tvWeatherTemp = activity.findViewById(R.id.tv_weather_temp);
        tvUserInitials = null;
        tvWelcomeName = null;
        tvPilotName = activity.findViewById(R.id.tv_pilot_name);
        tvLeafEngineStatus = null;
        tvAiReadyBadge = null;
        tvLeafPathogensCount = activity.findViewById(R.id.tv_leaf_pathogens_count);
        tvAiModelSubtitle = activity.findViewById(R.id.tv_ai_model_subtitle);
        ivLeafScanThumb = activity.findViewById(R.id.iv_leaf_scan_thumb);
        tvLeafScanTitle = activity.findViewById(R.id.tv_leaf_scan_title);
        tvLeafScanTime = activity.findViewById(R.id.tv_leaf_scan_time);
        tvLeafScanSubtitle = activity.findViewById(R.id.tv_leaf_scan_subtitle);
        tvLeafScanNdvi = activity.findViewById(R.id.tv_leaf_scan_ndvi);
        tvDroneScanTitle = activity.findViewById(R.id.tv_drone_scan_title);
        tvDroneScanTime = activity.findViewById(R.id.tv_drone_scan_time);
        tvDroneScanSubtitle = activity.findViewById(R.id.tv_drone_scan_subtitle);
        tvDroneScanStatus = activity.findViewById(R.id.tv_drone_scan_status);
    }

    private static final long GREETING_HOLD_MS = 3000L;
    private static final long FULL_NAME_HOLD_MS = 3000L;
    private static final FastOutSlowInInterpolator HEADLINE_EASE = new FastOutSlowInInterpolator();

    private enum HeadlinePhase { IDLE, GREETING, FULL_NAME, DISMISSED }

    private HeadlinePhase headlinePhase = HeadlinePhase.IDLE;
    @Nullable
    private String activeRealName = null;
    @Nullable
    private Runnable pendingSwapRunnable = null;

    public void bindCachedProfile(@NonNull SessionManager sessionManager) {
        String cachedName = sanitizeName(sessionManager.getFullName());
        startGreeting(cachedName);
    }

    public void refreshNameFromCache(@NonNull SessionManager sessionManager) {
        String cachedName = sanitizeName(sessionManager.getFullName());
        if (cachedName != null) {
            applyUpdatedName(cachedName);
        }
    }

    public void detach() {
        cancelPendingHeadlineAnimation();
    }

    public void bindDashboard(
            @NonNull DashboardModels.DashboardData data,
            @NonNull SessionManager sessionManager
    ) {
        bindUser(data.user, sessionManager);
        bindFarmAndLeafCards(data.leafInspection, data.farmOverview);
        bindLatestLeafScan(data);
        bindLatestDroneMission(data);
    }

    public void showWeatherPillLoading() {
        if (progressWeatherPill != null) {
            progressWeatherPill.setVisibility(android.view.View.VISIBLE);
        }
        if (tvWeatherTemp != null) {
            tvWeatherTemp.setVisibility(android.view.View.GONE);
        }
    }

    public void bindAgricultureWeatherPill(@Nullable WeatherApiModels.AgricultureResponse weather) {
        if (tvWeatherTemp == null || weather == null) return;
        if (progressWeatherPill != null) {
            progressWeatherPill.setVisibility(android.view.View.GONE);
        }
        tvWeatherTemp.setVisibility(android.view.View.VISIBLE);
        tvWeatherTemp.setText(WeatherFormatter.formatHomePillText(weather));
        tvWeatherTemp.setTextColor(Color.parseColor("#0F172A"));
    }

    public void bindWeatherPillOffline() {
        if (progressWeatherPill != null) {
            progressWeatherPill.setVisibility(android.view.View.GONE);
        }
        if (tvWeatherTemp == null) return;
        tvWeatherTemp.setVisibility(android.view.View.VISIBLE);
        tvWeatherTemp.setText("Offline");
        tvWeatherTemp.setTextColor(Color.parseColor("#64748B"));
    }

    private void bindUser(AuthModels.UserProfile user, SessionManager sessionManager) {
        if (user == null) return;
        sessionManager.saveProfile(user);
        String freshName = sanitizeName(user.fullName);
        if (freshName != null) {
            applyUpdatedName(freshName);
        }
    }

    private void startGreeting(@Nullable String realName) {
        if (tvPilotName == null) return;
        if (headlinePhase != HeadlinePhase.IDLE) {
            if (realName != null) applyUpdatedName(realName);
            return;
        }
        headlinePhase = HeadlinePhase.GREETING;
        activeRealName = realName;

        tvPilotName.setVisibility(android.view.View.VISIBLE);
        tvPilotName.setText(buildGreetingLine(realName));
        tvPilotName.setAlpha(1f);
        tvPilotName.setTranslationY(0f);
        if (cardWeather != null) {
            cardWeather.animate().cancel();
            cardWeather.setVisibility(android.view.View.GONE);
            cardWeather.setAlpha(0f);
            cardWeather.setTranslationY(0f);
        }

        if (realName != null) {
            scheduleShowFullName(realName, GREETING_HOLD_MS);
        } else {
            scheduleFadeOut(GREETING_HOLD_MS);
        }
    }

    private void applyUpdatedName(@NonNull String realName) {
        if (tvPilotName == null) return;
        if (headlinePhase == HeadlinePhase.IDLE) {
            startGreeting(realName);
            return;
        }

        boolean nameChanged = !realName.equals(activeRealName);
        if (!nameChanged) return;

        boolean hadNoRealName = (activeRealName == null);
        activeRealName = realName;

        if (headlinePhase == HeadlinePhase.GREETING) {
            if (hadNoRealName) {
                animateHeadlineSwap(buildGreetingLine(realName), () ->
                        scheduleShowFullName(realName, GREETING_HOLD_MS));
            } else {
                scheduleShowFullName(realName, GREETING_HOLD_MS);
            }
        } else if (headlinePhase == HeadlinePhase.FULL_NAME) {
            animateHeadlineSwap(realName, () -> scheduleFadeOut(FULL_NAME_HOLD_MS));
        }
    }

    private void scheduleShowFullName(@NonNull String fullName, long delayMs) {
        if (tvPilotName == null) return;
        cancelPendingHeadlineAnimation();
        pendingSwapRunnable = () -> {
            pendingSwapRunnable = null;
            if (tvPilotName == null || !tvPilotName.isAttachedToWindow()) return;
            headlinePhase = HeadlinePhase.FULL_NAME;
            String target = !TextUtils.isEmpty(activeRealName) ? activeRealName : fullName;
            animateHeadlineSwap(target, () -> scheduleFadeOut(FULL_NAME_HOLD_MS));
        };
        tvPilotName.postDelayed(pendingSwapRunnable, delayMs);
    }

    private void scheduleFadeOut(long delayMs) {
        if (tvPilotName == null) return;
        cancelPendingHeadlineAnimation();
        pendingSwapRunnable = () -> {
            pendingSwapRunnable = null;
            if (tvPilotName == null || !tvPilotName.isAttachedToWindow()) return;
            headlinePhase = HeadlinePhase.DISMISSED;
            float slidePx = UiUtils.dpToPx(tvPilotName.getContext(), 6);
            tvPilotName.animate().cancel();
            tvPilotName.animate()
                    .alpha(0f)
                    .translationY(-slidePx)
                    .setDuration(320L)
                    .setInterpolator(HEADLINE_EASE)
                    .withEndAction(() -> {
                        if (tvPilotName != null && tvPilotName.isAttachedToWindow()) {
                            tvPilotName.setVisibility(android.view.View.GONE);
                        }
                        revealWeatherPill(slidePx);
                    })
                    .start();
        };
        tvPilotName.postDelayed(pendingSwapRunnable, delayMs);
    }

    private void revealWeatherPill(float slidePx) {
        if (cardWeather == null || !cardWeather.isAttachedToWindow()) return;
        cardWeather.animate().cancel();
        cardWeather.setAlpha(0f);
        cardWeather.setTranslationY(slidePx);
        cardWeather.setVisibility(android.view.View.VISIBLE);
        cardWeather.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(320L)
                .setInterpolator(HEADLINE_EASE)
                .start();
    }

    private void animateHeadlineSwap(@NonNull String nextText, @Nullable Runnable onSettled) {
        if (tvPilotName == null) return;
        if (nextText.contentEquals(tvPilotName.getText())) {
            if (onSettled != null) onSettled.run();
            return;
        }
        float slidePx = UiUtils.dpToPx(tvPilotName.getContext(), 6);
        tvPilotName.animate().cancel();
        tvPilotName.animate()
                .alpha(0f)
                .translationY(-slidePx)
                .setDuration(220L)
                .setInterpolator(HEADLINE_EASE)
                .withEndAction(() -> {
                    if (tvPilotName == null || !tvPilotName.isAttachedToWindow()) return;
                    tvPilotName.setText(nextText);
                    tvPilotName.setTranslationY(slidePx);
                    tvPilotName.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(260L)
                            .setInterpolator(HEADLINE_EASE)
                            .withEndAction(() -> {
                                if (onSettled != null) onSettled.run();
                            })
                            .start();
                })
                .start();
    }

    private void cancelPendingHeadlineAnimation() {
        if (tvPilotName != null) {
            if (pendingSwapRunnable != null) {
                tvPilotName.removeCallbacks(pendingSwapRunnable);
            }
            tvPilotName.animate().cancel();
        }
        if (cardWeather != null) {
            cardWeather.animate().cancel();
        }
        pendingSwapRunnable = null;
    }

    @Nullable
    private static String sanitizeName(@Nullable String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        String cleaned = raw.trim().replaceAll("\\s+", " ");
        if (cleaned.isEmpty()
                || "AeroCrop Pilot".equalsIgnoreCase(cleaned)
                || "Cropvix Pilot".equalsIgnoreCase(cleaned)
                || "Farmvix Pilot".equalsIgnoreCase(cleaned)) {
            return null;
        }
        return cleaned;
    }

    private static String buildGreetingLine(@Nullable String fullName) {
        String prefix = buildGreetingPrefix();
        String firstName = extractFirstName(fullName);
        return !TextUtils.isEmpty(firstName) ? prefix + ", " + firstName : prefix;
    }

    private static String buildGreetingPrefix() {
        Calendar phoneTime = Calendar.getInstance(TimeZone.getDefault());
        int hour = phoneTime.get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) {
            return "Good morning";
        } else if (hour >= 12 && hour < 17) {
            return "Good afternoon";
        } else if (hour >= 17 && hour < 22) {
            return "Good evening";
        } else {
            return "Welcome back";
        }
    }

    private static String extractFirstName(@Nullable String fullName) {
        if (TextUtils.isEmpty(fullName)) return "";
        String trimmed = fullName.trim();
        int spaceIndex = trimmed.indexOf(' ');
        return spaceIndex > 0 ? trimmed.substring(0, spaceIndex) : trimmed;
    }

    private void bindFarmAndLeafCards(
            DashboardModels.LeafInspectionInfo info,
            DashboardModels.FarmOverview overview
    ) {
        if (info != null) {
            if (tvLeafEngineStatus != null && !TextUtils.isEmpty(info.engineStatus)) {
                tvLeafEngineStatus.setText(info.engineStatus);
            }
        }
    }

    private void bindLatestLeafScan(DashboardModels.DashboardData data) {
        if (data.recentLeafScans != null && !data.recentLeafScans.isEmpty()) {
            DashboardModels.ScanRecord latest = data.recentLeafScans.get(0);

            if (ivLeafScanThumb != null) {
                RemoteImageLoader.load(ivLeafScanThumb, latest.imageUrl, 256, 0);
            }

            if (tvLeafScanTitle != null) {
                String crop = (latest.diagnosis != null
                        && !TextUtils.isEmpty(latest.diagnosis.detectedCrop)
                        && !"Unknown Crop".equalsIgnoreCase(latest.diagnosis.detectedCrop))
                        ? latest.diagnosis.detectedCrop
                        : (!TextUtils.isEmpty(latest.cropType) && !"Unknown Crop".equalsIgnoreCase(latest.cropType)
                                ? latest.cropType
                                : null);
                String sector = !TextUtils.isEmpty(latest.sectorName) ? latest.sectorName : "Leaf Scan";
                tvLeafScanTitle.setText(!TextUtils.isEmpty(crop) ? crop + " • " + sector : sector);
            }
            if (tvLeafScanTime != null) {
                tvLeafScanTime.setText(TimeFormatUtils.formatRelativeTime(latest.createdAt));
            }
            if (tvLeafScanSubtitle != null) {
                String vigour = latest.diagnosis != null && !TextUtils.isEmpty(latest.diagnosis.vigourLabel)
                        ? latest.diagnosis.vigourLabel
                        : "Analyzed";
                String condition = latest.diagnosis != null && !TextUtils.isEmpty(latest.diagnosis.condition)
                        ? latest.diagnosis.condition
                        : latest.mode;
                tvLeafScanSubtitle.setText(condition + " • " + vigour);
            }
            if (tvLeafScanNdvi != null) {
                if (latest.diagnosis != null && latest.diagnosis.ndviEstimate > 0) {
                    tvLeafScanNdvi.setText(String.format(Locale.US, "•  %.2f NDVI", latest.diagnosis.ndviEstimate));
                } else {
                    tvLeafScanNdvi.setText("•  Completed");
                }
            }
        } else {
            if (ivLeafScanThumb != null) ivLeafScanThumb.setImageDrawable(null);
            if (tvLeafScanTitle != null) tvLeafScanTitle.setText("No leaf scans yet");
            if (tvLeafScanTime != null) tvLeafScanTime.setText("");
            if (tvLeafScanSubtitle != null) {
                tvLeafScanSubtitle.setText("Tap the green Scan button below to analyze a leaf");
            }
            if (tvLeafScanNdvi != null) tvLeafScanNdvi.setText("•  Ready to Scan");
        }
    }

    private void bindLatestDroneMission(DashboardModels.DashboardData data) {
        if (data.recentDroneMissions != null && !data.recentDroneMissions.isEmpty()) {
            DashboardModels.FlightMission mission = data.recentDroneMissions.get(0);
            if (tvDroneScanTitle != null) {
                tvDroneScanTitle.setText(!TextUtils.isEmpty(mission.sectorName) ? mission.sectorName : "Autonomous Run");
            }
            if (tvDroneScanTime != null) {
                tvDroneScanTime.setText(TimeFormatUtils.formatRelativeTime(mission.createdAt));
            }
            if (tvDroneScanSubtitle != null) {
                tvDroneScanSubtitle.setText(String.format(
                        Locale.US,
                        "%.0f ha • %d%% Coverage",
                        mission.scannedAreaHa > 0 ? mission.scannedAreaHa : mission.plannedAreaHa,
                        mission.coveragePercent
                ));
            }
            if (tvDroneScanStatus != null) {
                String statusLabel = !TextUtils.isEmpty(mission.status)
                        ? mission.status.replace('_', ' ')
                        : "Completed";
                tvDroneScanStatus.setText("•  " + UiUtils.capitalizeWords(statusLabel));
            }
        } else {
            if (tvDroneScanTitle != null) tvDroneScanTitle.setText("No flight missions yet");
            if (tvDroneScanTime != null) tvDroneScanTime.setText("");
            if (tvDroneScanSubtitle != null) {
                tvDroneScanSubtitle.setText("Drone surveys will be enabled in a future release");
            }
            if (tvDroneScanStatus != null) tvDroneScanStatus.setText("•  Deferred");
        }
    }
}
