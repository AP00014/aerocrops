package com.example.aerocrops.home;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.AuthModels;
import com.example.aerocrops.network.models.DashboardModels;

import java.util.Locale;

/**
 * Pure View Binder responsible for rendering cached profile and live DashboardData onto activity_main.xml.
 */
public final class DashboardBinder {

    private final TextView tvWeatherTemp;
    private final TextView tvUserInitials;
    private final TextView tvWelcomeName;
    private final TextView tvPilotName;
    private final TextView tvLeafEngineStatus;
    private final TextView tvLeafPathogensCount;
    private final TextView tvLeafScanTitle;
    private final TextView tvLeafScanTime;
    private final TextView tvLeafScanSubtitle;
    private final TextView tvLeafScanNdvi;
    private final TextView tvDroneScanTitle;
    private final TextView tvDroneScanTime;
    private final TextView tvDroneScanSubtitle;
    private final TextView tvDroneScanStatus;

    public DashboardBinder(@NonNull Activity activity) {
        tvWeatherTemp = activity.findViewById(R.id.tv_weather_temp);
        tvUserInitials = activity.findViewById(R.id.tv_user_initials);
        tvWelcomeName = activity.findViewById(R.id.tv_welcome_name);
        tvPilotName = activity.findViewById(R.id.tv_pilot_name);
        tvLeafEngineStatus = activity.findViewById(R.id.tv_leaf_engine_status);
        tvLeafPathogensCount = activity.findViewById(R.id.tv_leaf_pathogens_count);
        tvLeafScanTitle = activity.findViewById(R.id.tv_leaf_scan_title);
        tvLeafScanTime = activity.findViewById(R.id.tv_leaf_scan_time);
        tvLeafScanSubtitle = activity.findViewById(R.id.tv_leaf_scan_subtitle);
        tvLeafScanNdvi = activity.findViewById(R.id.tv_leaf_scan_ndvi);
        tvDroneScanTitle = activity.findViewById(R.id.tv_drone_scan_title);
        tvDroneScanTime = activity.findViewById(R.id.tv_drone_scan_time);
        tvDroneScanSubtitle = activity.findViewById(R.id.tv_drone_scan_subtitle);
        tvDroneScanStatus = activity.findViewById(R.id.tv_drone_scan_status);
    }

    public void bindCachedProfile(@NonNull SessionManager sessionManager) {
        String name = sessionManager.getFullName();
        String initials = sessionManager.getInitials();
        if (!TextUtils.isEmpty(name)) {
            if (tvWelcomeName != null) tvWelcomeName.setText("Welcome, " + name);
            if (tvPilotName != null) tvPilotName.setText(name);
        }
        if (!TextUtils.isEmpty(initials) && tvUserInitials != null) {
            tvUserInitials.setText(initials);
        }
    }

    public void bindDashboard(
            @NonNull DashboardModels.DashboardData data,
            @NonNull SessionManager sessionManager
    ) {
        bindUser(data.user, sessionManager);
        bindWeather(data.drone);
        bindLeafEngine(data.leafInspection);
        bindLatestLeafScan(data);
        bindLatestDroneMission(data);
    }

    private void bindUser(AuthModels.UserProfile user, SessionManager sessionManager) {
        if (user == null) return;
        sessionManager.saveProfile(user);
        if (!TextUtils.isEmpty(user.fullName)) {
            if (tvWelcomeName != null) tvWelcomeName.setText("Welcome, " + user.fullName);
            if (tvPilotName != null) tvPilotName.setText(user.fullName);
        }
        if (!TextUtils.isEmpty(user.initials) && tvUserInitials != null) {
            tvUserInitials.setText(user.initials);
        }
    }

    private void bindWeather(DashboardModels.DroneData drone) {
        if (drone != null && drone.telemetry != null && tvWeatherTemp != null) {
            int tempC = (int) Math.round(drone.telemetry.temperatureCelsius);
            tvWeatherTemp.setText("☀️  " + tempC + "°C");
        }
    }

    private void bindLeafEngine(DashboardModels.LeafInspectionInfo info) {
        if (info == null) return;
        if (tvLeafEngineStatus != null && !TextUtils.isEmpty(info.engineStatus)) {
            tvLeafEngineStatus.setText(info.engineStatus);
        }
        if (tvLeafPathogensCount != null && info.supportedPathogens > 0) {
            tvLeafPathogensCount.setText(info.supportedPathogens + " Pathogens");
        }
    }

    private void bindLatestLeafScan(DashboardModels.DashboardData data) {
        if (data.recentLeafScans != null && !data.recentLeafScans.isEmpty()) {
            DashboardModels.ScanRecord latest = data.recentLeafScans.get(0);
            if (tvLeafScanTitle != null) {
                tvLeafScanTitle.setText(!TextUtils.isEmpty(latest.sectorName) ? latest.sectorName : "Leaf Scan");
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
                if (latest.diagnosis != null) {
                    tvLeafScanNdvi.setText(String.format(Locale.US, "•  %.2f NDVI", latest.diagnosis.ndviEstimate));
                } else {
                    tvLeafScanNdvi.setText("•  Completed");
                }
            }
        } else {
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
                String droneLabel = data.drone != null && !TextUtils.isEmpty(data.drone.name)
                        ? data.drone.name + " standing by"
                        : "Register a drone to start aerial surveys";
                tvDroneScanSubtitle.setText(droneLabel);
            }
            if (tvDroneScanStatus != null) tvDroneScanStatus.setText("•  Standby");
        }
    }
}
