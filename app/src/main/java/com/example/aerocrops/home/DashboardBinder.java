package com.example.aerocrops.home;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.example.aerocrops.common.RemoteImageLoader;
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
    private final TextView tvFarmHealthBadge;
    private final TextView tvFarmNdviValue;
    private final TextView tvFarmScansSummary;
    private final TextView tvFarmSectorsFooter;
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
        tvWeatherTemp = activity.findViewById(R.id.tv_weather_temp);
        tvUserInitials = activity.findViewById(R.id.tv_user_initials);
        tvWelcomeName = activity.findViewById(R.id.tv_welcome_name);
        tvPilotName = activity.findViewById(R.id.tv_pilot_name);
        tvLeafEngineStatus = activity.findViewById(R.id.tv_leaf_engine_status);
        tvFarmHealthBadge = activity.findViewById(R.id.tv_farm_health_badge);
        tvFarmNdviValue = activity.findViewById(R.id.tv_farm_ndvi_value);
        tvFarmScansSummary = activity.findViewById(R.id.tv_farm_scans_summary);
        tvFarmSectorsFooter = activity.findViewById(R.id.tv_farm_sectors_footer);
        tvAiReadyBadge = activity.findViewById(R.id.tv_ai_ready_badge);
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
        bindHeaderStatusPill(data.leafInspection, data.farmOverview);
        bindFarmAndLeafCards(data.leafInspection, data.farmOverview);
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

    private void bindHeaderStatusPill(
            DashboardModels.LeafInspectionInfo info,
            DashboardModels.FarmOverview overview
    ) {
        if (tvWeatherTemp == null) return;
        boolean geminiLive = info != null && Boolean.TRUE.equals(info.geminiConfigured);
        if (geminiLive) {
            tvWeatherTemp.setText("●  Gemini Vision Live");
            tvWeatherTemp.setTextColor(Color.parseColor("#047857"));
        } else if (overview != null && !TextUtils.isEmpty(overview.farmName)) {
            tvWeatherTemp.setText("●  " + overview.farmName);
            tvWeatherTemp.setTextColor(Color.parseColor("#0F172A"));
        } else {
            tvWeatherTemp.setText("●  Spectral CV Online");
            tvWeatherTemp.setTextColor(Color.parseColor("#0F172A"));
        }
    }

    private void bindFarmAndLeafCards(
            DashboardModels.LeafInspectionInfo info,
            DashboardModels.FarmOverview overview
    ) {
        if (info != null) {
            if (tvLeafEngineStatus != null && !TextUtils.isEmpty(info.engineStatus)) {
                tvLeafEngineStatus.setText(info.engineStatus);
            }
            if (tvAiReadyBadge != null) {
                boolean geminiLive = Boolean.TRUE.equals(info.geminiConfigured);
                tvAiReadyBadge.setText(geminiLive ? "Gemini" : "Spectral");
            }
            if (tvLeafPathogensCount != null) {
                if (Boolean.TRUE.equals(info.geminiConfigured)) {
                    tvLeafPathogensCount.setText("Gemini Vision");
                } else {
                    tvLeafPathogensCount.setText("Spectral CV");
                }
            }
            if (tvAiModelSubtitle != null) {
                int count = info.totalLeafScans;
                if (count > 0) {
                    tvAiModelSubtitle.setText(count + (count == 1 ? " Leaf Scan" : " Leaf Scans"));
                } else if (!TextUtils.isEmpty(info.aiModel)) {
                    tvAiModelSubtitle.setText(info.aiModel);
                } else {
                    tvAiModelSubtitle.setText("Ready for first scan");
                }
            }
        }

        Double avgNdvi = (info != null && info.averageNdvi != null)
                ? info.averageNdvi
                : (overview != null ? overview.cropHealthNdvi : null);
        if (tvFarmNdviValue != null) {
            tvFarmNdviValue.setText(avgNdvi != null && avgNdvi > 0
                    ? String.format(Locale.US, "%.2f NDVI", avgNdvi)
                    : "No Scans Yet");
        }

        int attention = info != null ? info.attentionLeafScans : (overview != null ? overview.attentionSectors : 0);
        int healthy = info != null ? info.healthyLeafScans : 0;
        if (tvFarmHealthBadge != null) {
            if (attention > 0) {
                tvFarmHealthBadge.setText(attention + (attention == 1 ? " Alert" : " Alerts"));
                tvFarmHealthBadge.setTextColor(Color.parseColor("#B45309"));
                tvFarmHealthBadge.setBackgroundColor(Color.parseColor("#FEF3C7"));
            } else if (healthy > 0) {
                tvFarmHealthBadge.setText("Healthy");
                tvFarmHealthBadge.setTextColor(Color.parseColor("#10B981"));
                tvFarmHealthBadge.setBackgroundColor(Color.parseColor("#E6F4EA"));
            } else {
                tvFarmHealthBadge.setText("Ready");
                tvFarmHealthBadge.setTextColor(Color.parseColor("#10B981"));
                tvFarmHealthBadge.setBackgroundColor(Color.parseColor("#E6F4EA"));
            }
        }

        if (tvFarmScansSummary != null) {
            if (healthy > 0 || attention > 0) {
                tvFarmScansSummary.setText(healthy + " Healthy • " + attention + " Attention");
            } else {
                tvFarmScansSummary.setText("Scan a leaf to measure vigour");
            }
        }

        if (tvFarmSectorsFooter != null) {
            int sectors = overview != null ? overview.totalSectors : 0;
            tvFarmSectorsFooter.setText(sectors > 0
                    ? sectors + (sectors == 1 ? " Sector →" : " Sectors →")
                    : "Manage Sectors →");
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
