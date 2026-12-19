package com.example.aerocrops.network.models;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public final class DashboardModels {

    private DashboardModels() {}

    public static class DashboardData {
        @SerializedName("user")
        public AuthModels.UserProfile user;

        @SerializedName("farmOverview")
        public FarmOverview farmOverview;

        @SerializedName("drone")
        public DroneData drone;

        @SerializedName("leafInspection")
        public LeafInspectionInfo leafInspection;

        @SerializedName("recentLeafScans")
        public List<ScanRecord> recentLeafScans;

        @SerializedName("recentDroneMissions")
        public List<FlightMission> recentDroneMissions;
    }

    public static class FarmOverview {
        @SerializedName("farmId")
        public String farmId;

        @SerializedName("farmName")
        public String farmName;

        @SerializedName("totalAreaHa")
        public double totalAreaHa;

        @SerializedName("scannedAreaHa")
        public double scannedAreaHa;

        @SerializedName("farmPercentage")
        public int farmPercentage;

        @SerializedName("cropHealthNdvi")
        public Double cropHealthNdvi;

        @SerializedName("attentionSectors")
        public int attentionSectors;

        @SerializedName("totalSectors")
        public int totalSectors;

        @SerializedName("totalScans")
        public int totalScans;

        @SerializedName("lastUpdatedAt")
        public String lastUpdatedAt;
    }

    public static class DroneData {
        @SerializedName("id")
        public String id;

        @SerializedName("name")
        public String name;

        @SerializedName("model")
        public String model;

        @SerializedName("sensorType")
        public String sensorType;

        @SerializedName("connected")
        public boolean connected;

        @SerializedName("status")
        public String status;

        @SerializedName("telemetry")
        public DroneTelemetry telemetry;

        @SerializedName("flightReadiness")
        public FlightReadiness flightReadiness;
    }

    public static class DroneTelemetry {
        @SerializedName("batteryPercentage")
        public int batteryPercentage;

        @SerializedName("altitudeM")
        public double altitudeM;

        @SerializedName("windSpeedKmH")
        public double windSpeedKmH;

        @SerializedName("windDirection")
        public String windDirection;

        @SerializedName("visibility")
        public String visibility;

        @SerializedName("visibilityKm")
        public double visibilityKm;

        @SerializedName("rainChancePercent")
        public int rainChancePercent;

        @SerializedName("temperatureCelsius")
        public double temperatureCelsius;

        @SerializedName("updatedAt")
        public String updatedAt;
    }

    public static class FlightReadiness {
        @SerializedName("safeToFly")
        public boolean safeToFly;

        @SerializedName("label")
        public String label;

        @SerializedName("reasons")
        public List<String> reasons;
    }

    public static class LeafInspectionInfo {
        @SerializedName("engineStatus")
        public String engineStatus;

        @SerializedName("aiModel")
        public String aiModel;

        @SerializedName("geminiConfigured")
        public Boolean geminiConfigured;

        @SerializedName("totalLeafScans")
        public int totalLeafScans;

        @SerializedName("healthyLeafScans")
        public int healthyLeafScans;

        @SerializedName("attentionLeafScans")
        public int attentionLeafScans;

        @SerializedName("averageNdvi")
        public Double averageNdvi;

        @SerializedName("supportedPathogens")
        public int supportedPathogens;

        @SerializedName("lightingRecommendation")
        public String lightingRecommendation;
    }

    public static class ScanRecord {
        @SerializedName("id")
        public String id;

        @SerializedName("type")
        public String type;

        @SerializedName("mode")
        public String mode;

        @SerializedName("status")
        public String status;

        @SerializedName("farmId")
        public String farmId;

        @SerializedName("sectorId")
        public String sectorId;

        @SerializedName("sectorName")
        public String sectorName;

        @SerializedName("cropType")
        public String cropType;

        @SerializedName("zoomLevel")
        public String zoomLevel;

        @SerializedName("areaScannedHa")
        public double areaScannedHa;

        @SerializedName("imageUrl")
        public String imageUrl;

        @SerializedName("notes")
        public String notes;

        @SerializedName("severity")
        public String severity;

        @SerializedName("diagnosis")
        public ScanDiagnosis diagnosis;

        @SerializedName("createdAt")
        public String createdAt;
    }

    public static class ScanDiagnosis {
        @SerializedName("engineVersion")
        public String engineVersion;

        @SerializedName("isPlantDetected")
        public Boolean isPlantDetected;

        @SerializedName("targetCropLocked")
        public Boolean targetCropLocked;

        @SerializedName("expectedCrop")
        public String expectedCrop;

        @SerializedName("targetCropMatch")
        public Boolean targetCropMatch;

        @SerializedName("observedSubject")
        public String observedSubject;

        @SerializedName("mismatchReason")
        public String mismatchReason;

        @SerializedName("specimenCategory")
        public String specimenCategory;

        @SerializedName("detectedCrop")
        public String detectedCrop;

        @SerializedName("scientificName")
        public String scientificName;

        @SerializedName("plantFamily")
        public String plantFamily;

        @SerializedName("condition")
        public String condition;

        @SerializedName("pathogen")
        public String pathogen;

        @SerializedName("severity")
        public String severity;

        @SerializedName("confidence")
        public double confidence;

        @SerializedName("ndviEstimate")
        public double ndviEstimate;

        @SerializedName("vigourLabel")
        public String vigourLabel;

        @SerializedName("affectedAreaPercent")
        public Double affectedAreaPercent;

        @SerializedName("summary")
        public String summary;

        @SerializedName("weatherImpact")
        public String weatherImpact;

        @SerializedName("weatherContext")
        public WeatherContextSnapshot weatherContext;

        @SerializedName("recommendations")
        public List<String> recommendations;

        @SerializedName("report")
        public PathologyReport report;

        @SerializedName("visualMetrics")
        public VisualMetrics visualMetrics;
    }

    public static class PathologyReport {
        @SerializedName("verdict")
        public String verdict;

        @SerializedName("visualFindings")
        public String visualFindings;

        @SerializedName("causeExplanation")
        public String causeExplanation;

        @SerializedName("actionSteps")
        public List<ActionStep> actionSteps;

        @SerializedName("preventionNote")
        public String preventionNote;

        @SerializedName("recheckDays")
        public int recheckDays;
    }

    public static class ActionStep {
        @SerializedName("title")
        public String title;

        @SerializedName("timing")
        public String timing;

        @SerializedName("detail")
        public String detail;

        public ActionStep() {}

        public ActionStep(String title, String timing, String detail) {
            this.title = title;
            this.timing = timing;
            this.detail = detail;
        }
    }

    public static class VisualMetrics {
        @SerializedName("leafCoveragePercent")
        public double leafCoveragePercent;

        @SerializedName("healthyGreenPercent")
        public double healthyGreenPercent;

        @SerializedName("chlorosisPercent")
        public double chlorosisPercent;

        @SerializedName("lesionPercent")
        public double lesionPercent;

        @SerializedName("variIndex")
        public double variIndex;

        @SerializedName("lightingQuality")
        public String lightingQuality;

        @SerializedName("sharpnessScore")
        public int sharpnessScore;
    }

    public static class FlightMission {
        @SerializedName("id")
        public String id;

        @SerializedName("droneId")
        public String droneId;

        @SerializedName("droneName")
        public String droneName;

        @SerializedName("sectorName")
        public String sectorName;

        @SerializedName("targetGrid")
        public String targetGrid;

        @SerializedName("altitudeM")
        public double altitudeM;

        @SerializedName("plannedAreaHa")
        public double plannedAreaHa;

        @SerializedName("scannedAreaHa")
        public double scannedAreaHa;

        @SerializedName("coveragePercent")
        public int coveragePercent;

        @SerializedName("averageNdvi")
        public Double averageNdvi;

        @SerializedName("status")
        public String status;

        @SerializedName("createdAt")
        public String createdAt;
    }

    public static class FarmRecord {
        @SerializedName("id")
        public String id;

        @SerializedName("name")
        public String name;

        @SerializedName("region")
        public String region;

        @SerializedName("totalAreaHa")
        public double totalAreaHa;

        @SerializedName("cropTypes")
        public List<String> cropTypes;
    }

    public static class SectorRecord {
        @SerializedName("id")
        public String id;

        @SerializedName("farmId")
        public String farmId;

        @SerializedName("name")
        public String name;

        @SerializedName("gridCode")
        public String gridCode;

        @SerializedName("areaHa")
        public double areaHa;

        @SerializedName("cropType")
        public String cropType;

        @SerializedName("latestNdvi")
        public Double latestNdvi;

        @SerializedName("healthStatus")
        public String healthStatus;

        @SerializedName("lastScannedAt")
        public String lastScannedAt;
    }

    public static class CreateSectorRequest {
        @SerializedName("name")
        public final String name;

        @SerializedName("gridCode")
        public final String gridCode;

        @SerializedName("areaHa")
        public final double areaHa;

        @SerializedName("cropType")
        public final String cropType;

        public CreateSectorRequest(String name, String gridCode, double areaHa, String cropType) {
            this.name = name;
            this.gridCode = gridCode;
            this.areaHa = areaHa;
            this.cropType = cropType;
        }
    }

    public static class AgronomistScanContext {
        @SerializedName("cropType")
        public String cropType;

        @SerializedName("condition")
        public String condition;

        @SerializedName("pathogen")
        public String pathogen;

        @SerializedName("severity")
        public String severity;

        @SerializedName("ndviEstimate")
        public Double ndviEstimate;

        @SerializedName("summary")
        public String summary;

        @SerializedName("weatherImpact")
        public String weatherImpact;

        @SerializedName("weatherContext")
        public WeatherContextSnapshot weatherContext;

        @SerializedName("recommendations")
        public List<String> recommendations;
    }

    public static class WeatherContextSnapshot {
        @SerializedName("locationName")
        public String locationName;

        @SerializedName("region")
        public String region;

        @SerializedName("country")
        public String country;

        @SerializedName("localtime")
        public String localtime;

        @SerializedName("tempC")
        public Double tempC;

        @SerializedName("maxTempC")
        public Double maxTempC;

        @SerializedName("minTempC")
        public Double minTempC;

        @SerializedName("humidity")
        public Double humidity;

        @SerializedName("dewpointC")
        public Double dewpointC;

        @SerializedName("windKph")
        public Double windKph;

        @SerializedName("rainTodayMm")
        public Double rainTodayMm;

        @SerializedName("waterBalanceMm")
        public Double waterBalanceMm;

        @SerializedName("deltaT")
        public Double deltaT;

        @SerializedName("leafWet")
        public Boolean leafWet;

        @SerializedName("leafWetHours")
        public Double leafWetHours;

        @SerializedName("diseaseRisk")
        public String diseaseRisk;

        @SerializedName("smithPeriod")
        public Integer smithPeriod;

        @SerializedName("heatStressHours")
        public Double heatStressHours;

        @SerializedName("frostHours")
        public Double frostHours;

        @SerializedName("sprayStatus")
        public String sprayStatus;

        @SerializedName("sprayReason")
        public String sprayReason;

        @SerializedName("sprayGoodHours")
        public Double sprayGoodHours;

        @SerializedName("stressFlags")
        public List<String> stressFlags;
    }

    public static class AgronomistHistoryItem {
        @SerializedName("role")
        public final String role;

        @SerializedName("text")
        public final String text;

        public AgronomistHistoryItem(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    public static class AgronomistChatRequest {
        @SerializedName("message")
        public final String message;

        @SerializedName("scanContext")
        public final AgronomistScanContext scanContext;

        @SerializedName("history")
        public final List<AgronomistHistoryItem> history;

        public AgronomistChatRequest(
                String message,
                AgronomistScanContext scanContext,
                List<AgronomistHistoryItem> history
        ) {
            this.message = message;
            this.scanContext = scanContext;
            this.history = history;
        }
    }

    public static class AgronomistChatResponse {
        @SerializedName("reply")
        public String reply;

        @SerializedName("source")
        public String source;

        @SerializedName("model")
        public String model;

        @SerializedName("suggestedFollowUps")
        public List<String> suggestedFollowUps;
    }

    public static class AgronomistSpeakRequest {
        @SerializedName("text")
        public final String text;

        @SerializedName("voice")
        public final String voice;

        public AgronomistSpeakRequest(String text, String voice) {
            this.text = text;
            this.voice = voice;
        }
    }

    public static class FarmCalculateRequest {
        @SerializedName("tool")
        public final String tool;

        @SerializedName("prompt")
        public final String prompt;

        @SerializedName("weatherContext")
        public final WeatherContextSnapshot weatherContext;

        @SerializedName("history")
        public final List<AgronomistHistoryItem> history;

        public FarmCalculateRequest(
                String tool,
                String prompt,
                WeatherContextSnapshot weatherContext,
                List<AgronomistHistoryItem> history
        ) {
            this.tool = tool;
            this.prompt = prompt;
            this.weatherContext = weatherContext;
            this.history = history;
        }
    }

    public static class FarmCalculateBreakdownItem {
        @SerializedName("label")
        public String label;

        @SerializedName("value")
        public String value;
    }

    public static class FarmCalculateResponse {
        @SerializedName("tool")
        public String tool;

        @SerializedName("prompt")
        public String prompt;

        @SerializedName("title")
        public String title;

        @SerializedName("headlineValue")
        public String headlineValue;

        @SerializedName("headlineSubtitle")
        public String headlineSubtitle;

        @SerializedName("summary")
        public String summary;

        @SerializedName("breakdown")
        public List<FarmCalculateBreakdownItem> breakdown;

        @SerializedName("applicationTip")
        public String applicationTip;

        @SerializedName("working")
        public List<String> working;

        @SerializedName("assumptions")
        public String assumptions;

        @SerializedName("suggestedFollowUps")
        public List<String> suggestedFollowUps;

        @SerializedName("source")
        public String source;

        @SerializedName("model")
        public String model;
    }
}
