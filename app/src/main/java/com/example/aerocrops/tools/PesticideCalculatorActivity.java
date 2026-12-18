package com.example.aerocrops.tools;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.home.FarmCalculatorMath.AreaUnit;
import com.example.aerocrops.tools.FarmToolsMath.DosageMode;
import com.example.aerocrops.tools.FarmToolsMath.FormulationType;
import com.example.aerocrops.tools.FarmToolsMath.PesticidePlan;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Clean, self-explanatory Pesticide Tank-Mix Calculator with SI nozzle calibration
 * and automatic partial last-tank dose scaling.
 */
public class PesticideCalculatorActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, PesticideCalculatorActivity.class));
    }

    private static final int AMBER = Color.parseColor("#D97706");
    private static final int AMBER_BG = Color.parseColor("#FEF3C7");
    private static final int AMBER_BORDER = Color.parseColor("#FDE68A");

    private static final class SprayerPreset {
        final String label;
        final double tankL;
        final double waterLHa;

        SprayerPreset(String label, double tankL, double waterLHa) {
            this.label = label;
            this.tankL = tankL;
            this.waterLHa = waterLHa;
        }
    }

    private static final SprayerPreset[] SPRAYER_PRESETS = new SprayerPreset[]{
            new SprayerPreset("16 L Knapsack", 16, 200),
            new SprayerPreset("20 L Motor", 20, 250),
            new SprayerPreset("200 L Boom", 200, 300),
            new SprayerPreset("10 L Mist", 10, 80)
    };

    private AreaUnit selectedUnit = AreaUnit.HECTARES;
    private FormulationType selectedFormulation = FormulationType.LIQUID_EC_SC;
    private DosageMode selectedMode = DosageMode.ML_PER_LITER;
    private int selectedPresetIdx = -1;

    private EditText etArea, etDose, etAiConc, etWaterHa, etTankL;
    private EditText etCalFlow, etCalSpeed, etCalSwath;

    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipFormLiquid, chipFormDry;
    private TextView chipDoseRatio, chipDosePerHa, chipDoseAi;

    private View layoutAiConc, layoutCalibrationPanel, layoutMetrics;
    private TextView tvDoseLabel, tvAiConcLabel, tvCalPreview;

    private TextView tvHeroPerTank, tvHeroTanks;
    private TextView tvStatTotalChem, tvStatTotalWater, tvStatLastTank, tvStatLastLabel;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastSummary = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_pesticide_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootPesticideCalc));

        bindViews();
        buildSprayerPresets();
        wireControls();
        refreshToggles();
        updateDosageLabels();
        recalculate();
    }

    private void bindViews() {
        etArea = findViewById(R.id.etPestArea);
        etDose = findViewById(R.id.etPestDose);
        etAiConc = findViewById(R.id.etPestAiConc);
        etWaterHa = findViewById(R.id.etPestWaterHa);
        etTankL = findViewById(R.id.etPestTankL);

        etCalFlow = findViewById(R.id.etCalFlow);
        etCalSpeed = findViewById(R.id.etCalSpeed);
        etCalSwath = findViewById(R.id.etCalSwath);

        chipUnitHa = findViewById(R.id.chipPestUnitHa);
        chipUnitAc = findViewById(R.id.chipPestUnitAc);
        chipUnitSqm = findViewById(R.id.chipPestUnitSqm);

        chipFormLiquid = findViewById(R.id.chipFormLiquid);
        chipFormDry = findViewById(R.id.chipFormDry);

        chipDoseRatio = findViewById(R.id.chipDoseRatio);
        chipDosePerHa = findViewById(R.id.chipDosePerHa);
        chipDoseAi = findViewById(R.id.chipDoseAi);

        layoutAiConc = findViewById(R.id.layoutPestAiConc);
        layoutCalibrationPanel = findViewById(R.id.layoutCalibrationPanel);
        layoutMetrics = findViewById(R.id.layoutPestMetrics);

        tvDoseLabel = findViewById(R.id.tvPestDoseLabel);
        tvAiConcLabel = findViewById(R.id.tvPestAiConcLabel);
        tvCalPreview = findViewById(R.id.tvCalPreview);

        tvHeroPerTank = findViewById(R.id.tvPestHeroPerTank);
        tvHeroTanks = findViewById(R.id.tvPestHeroTanks);

        tvStatTotalChem = findViewById(R.id.tvPestStatTotalChem);
        tvStatTotalWater = findViewById(R.id.tvPestStatTotalWater);
        tvStatLastTank = findViewById(R.id.tvPestStatLastTank);
        tvStatLastLabel = findViewById(R.id.tvPestStatLastLabel);
    }

    private void buildSprayerPresets() {
        LinearLayout container = findViewById(R.id.layoutPestSprayerPresets);
        if (container == null) return;
        container.removeAllViews();
        presetChips.clear();

        int padH = UiUtils.dpToPx(this, 13);
        int padV = UiUtils.dpToPx(this, 8);
        int gap = UiUtils.dpToPx(this, 8);

        for (int i = 0; i < SPRAYER_PRESETS.length; i++) {
            final int idx = i;
            SprayerPreset p = SPRAYER_PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(p.label);
            chip.setTextSize(12f);
            chip.setPadding(padH, padV, padH, padV);
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) lp.setMarginStart(gap);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                selectedPresetIdx = idx;
                etTankL.setText(FarmToolUiHelper.fmtSmart(p.tankL));
                etWaterHa.setText(FarmToolUiHelper.fmtSmart(p.waterLHa));
                refreshPresetStyles();
                recalculate();
            });
            container.addView(chip);
            presetChips.add(chip);
        }
        refreshPresetStyles();
    }

    private void refreshPresetStyles() {
        for (int i = 0; i < presetChips.size(); i++) {
            FarmToolUiHelper.styleSegmentChip(
                    this, presetChips.get(i), i == selectedPresetIdx,
                    AMBER_BG, AMBER, AMBER_BORDER
            );
        }
    }

    private void wireControls() {
        findViewById(R.id.btnPestBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnPestCopy).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "Pesticide Tank Mix", lastSummary);
        });
        findViewById(R.id.btnPestShare).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "Pesticide Tank Mix", lastSummary);
        });

        chipUnitHa.setOnClickListener(v -> { selectedUnit = AreaUnit.HECTARES; refreshToggles(); recalculate(); });
        chipUnitAc.setOnClickListener(v -> { selectedUnit = AreaUnit.ACRES; refreshToggles(); recalculate(); });
        chipUnitSqm.setOnClickListener(v -> { selectedUnit = AreaUnit.SQ_METERS; refreshToggles(); recalculate(); });

        chipFormLiquid.setOnClickListener(v -> {
            selectedFormulation = FormulationType.LIQUID_EC_SC;
            refreshToggles();
            updateDosageLabels();
            recalculate();
        });
        chipFormDry.setOnClickListener(v -> {
            selectedFormulation = FormulationType.DRY_WP_WG;
            refreshToggles();
            updateDosageLabels();
            recalculate();
        });

        chipDoseRatio.setOnClickListener(v -> { selectedMode = DosageMode.ML_PER_LITER; refreshToggles(); updateDosageLabels(); recalculate(); });
        chipDosePerHa.setOnClickListener(v -> { selectedMode = DosageMode.PRODUCT_PER_HA; refreshToggles(); updateDosageLabels(); recalculate(); });
        chipDoseAi.setOnClickListener(v -> { selectedMode = DosageMode.ACTIVE_INGREDIENT; refreshToggles(); updateDosageLabels(); recalculate(); });

        TextView btnToggleCal = findViewById(R.id.btnToggleCalibration);
        btnToggleCal.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            boolean show = layoutCalibrationPanel.getVisibility() != View.VISIBLE;
            layoutCalibrationPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            btnToggleCal.setText(show ? "Hide calibrator" : "Calibrate nozzle ›");
        });

        findViewById(R.id.btnApplyCalibration).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            double calLHa = FarmToolsMath.calibrateSprayVolumeLPerHa(
                    FarmToolUiHelper.readDouble(etCalFlow),
                    FarmToolUiHelper.readDouble(etCalSpeed),
                    FarmToolUiHelper.readDouble(etCalSwath)
            );
            if (calLHa > 0) {
                etWaterHa.setText(FarmToolUiHelper.fmt1(calLHa));
                recalculate();
            }
        });

        FarmToolUiHelper.attachTextWatcher(this::recalculate, etArea, etDose, etAiConc, etWaterHa, etTankL);
        FarmToolUiHelper.attachTextWatcher(this::updateCalibrationPreview, etCalFlow, etCalSpeed, etCalSwath);
    }

    private void refreshToggles() {
        FarmToolUiHelper.styleTabChip(this, chipUnitHa, selectedUnit == AreaUnit.HECTARES, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipUnitAc, selectedUnit == AreaUnit.ACRES, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipUnitSqm, selectedUnit == AreaUnit.SQ_METERS, AMBER);

        FarmToolUiHelper.styleTabChip(this, chipFormLiquid, selectedFormulation == FormulationType.LIQUID_EC_SC, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipFormDry, selectedFormulation == FormulationType.DRY_WP_WG, AMBER);

        FarmToolUiHelper.styleTabChip(this, chipDoseRatio, selectedMode == DosageMode.ML_PER_LITER, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipDosePerHa, selectedMode == DosageMode.PRODUCT_PER_HA, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipDoseAi, selectedMode == DosageMode.ACTIVE_INGREDIENT, AMBER);
    }

    private void updateDosageLabels() {
        String sUnit = selectedFormulation.smallUnit;
        String bUnit = selectedFormulation.bulkUnit;
        chipDoseRatio.setText(sUnit + " / L");

        if (selectedMode == DosageMode.ML_PER_LITER) {
            tvDoseLabel.setText("Dose (" + sUnit + "/L)");
            layoutAiConc.setVisibility(View.GONE);
        } else if (selectedMode == DosageMode.PRODUCT_PER_HA) {
            tvDoseLabel.setText("Rate (" + bUnit + "/ha)");
            layoutAiConc.setVisibility(View.GONE);
        } else {
            tvDoseLabel.setText("Active Ing. (g/ha)");
            tvAiConcLabel.setText("Strength (" + selectedFormulation.concentrationUnit + ")");
            layoutAiConc.setVisibility(View.VISIBLE);
        }
    }

    private void updateCalibrationPreview() {
        double lHa = FarmToolsMath.calibrateSprayVolumeLPerHa(
                FarmToolUiHelper.readDouble(etCalFlow),
                FarmToolUiHelper.readDouble(etCalSpeed),
                FarmToolUiHelper.readDouble(etCalSwath)
        );
        tvCalPreview.setText(lHa > 0 ? String.format(Locale.US, "%.1f L/ha", lHa) : "—");
    }

    private void recalculate() {
        double area = FarmToolUiHelper.readDouble(etArea);
        double dose = FarmToolUiHelper.readDouble(etDose);
        double aiConc = FarmToolUiHelper.readDouble(etAiConc);
        double waterHa = FarmToolUiHelper.readDouble(etWaterHa);
        double tankL = FarmToolUiHelper.readDouble(etTankL);

        PesticidePlan plan = FarmToolsMath.calculatePesticidePlan(
                area, selectedUnit, selectedMode, selectedFormulation,
                dose, aiConc, waterHa, tankL
        );

        if (plan.totalProductSmallUnits <= 0.0) {
            tvHeroPerTank.setText("—");
            tvHeroTanks.setText("0 tanks");
            layoutMetrics.setVisibility(View.GONE);
            lastSummary = "";
            return;
        }

        String sUnit = selectedFormulation.smallUnit;
        String bUnit = selectedFormulation.bulkUnit;

        layoutMetrics.setVisibility(View.VISIBLE);
        tvHeroPerTank.setText(FarmToolUiHelper.fmtLiquidSmart(plan.productPerFullTankSmall, sUnit, bUnit));
        tvHeroTanks.setText(plan.totalTankLoads + (plan.totalTankLoads == 1 ? " tank" : " tanks"));

        tvStatTotalChem.setText(FarmToolUiHelper.fmtLiquidSmart(plan.totalProductSmallUnits, sUnit, bUnit));
        tvStatTotalWater.setText(FarmToolUiHelper.fmtSmart(plan.totalWaterLiters) + " L");

        if (plan.partialTankWaterLiters > 0.0) {
            tvStatLastTank.setText(FarmToolUiHelper.fmtLiquidSmart(plan.productForPartialTankSmall, sUnit, bUnit));
            tvStatLastLabel.setText(String.format(Locale.US, "Last (%.1f L)", plan.partialTankWaterLiters));
        } else {
            tvStatLastTank.setText("Full");
            tvStatLastLabel.setText("Last Tank");
        }

        lastSummary = String.format(
                Locale.US,
                "Pesticide Mix (%.2f ha)\nPer Tank (%s L): %s\nTotal Dose: %s | Water: %s L (%d tanks)%s",
                plan.areaHa,
                FarmToolUiHelper.fmtSmart(plan.tankCapacityLiters),
                FarmToolUiHelper.fmtLiquidSmart(plan.productPerFullTankSmall, sUnit, bUnit),
                FarmToolUiHelper.fmtLiquidSmart(plan.totalProductSmallUnits, sUnit, bUnit),
                FarmToolUiHelper.fmtSmart(plan.totalWaterLiters),
                plan.totalTankLoads,
                plan.partialTankWaterLiters > 0.0
                        ? String.format(Locale.US, "\nLast Tank (%.1f L): %s",
                        plan.partialTankWaterLiters,
                        FarmToolUiHelper.fmtLiquidSmart(plan.productForPartialTankSmall, sUnit, bUnit))
                        : ""
        );
    }
}
