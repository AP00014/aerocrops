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
import android.widget.Toast;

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
 * Full-screen Precision Pesticide Calculator with SI sprayer nozzle calibration,
 * EC/SC liquid & WP/WG dry formulation support, active-ingredient back-calculation,
 * concentration (ppm / %), and full-tank vs. partial-last-tank safety split.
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
            new SprayerPreset("Knapsack 16 L", 16, 200),
            new SprayerPreset("Motorized 20 L", 20, 250),
            new SprayerPreset("Boom 200 L", 200, 300),
            new SprayerPreset("Mist / ULV 10 L", 10, 80)
    };

    private AreaUnit selectedUnit = AreaUnit.HECTARES;
    private FormulationType selectedFormulation = FormulationType.LIQUID_EC_SC;
    private DosageMode selectedMode = DosageMode.ML_PER_LITER;
    private int selectedPresetIdx = 0;

    private EditText etArea, etDose, etAiConc, etWaterHa, etTankL;
    private EditText etCalFlow, etCalSpeed, etCalSwath;

    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipFormLiquid, chipFormDry;
    private TextView chipDoseRatio, chipDosePerHa, chipDoseAi;

    private View layoutAiConc, layoutCalibrationPanel;
    private TextView tvDoseLabel, tvAiConcLabel, tvCalPreview;

    private TextView tvHeroSub, tvHeroPerTank, tvHeroTanks;
    private TextView tvStatTotalChem, tvStatTotalWater, tvStatAreaPerTank;
    private TextView tvFullTanksLabel, tvFullTankDose, tvPartialTankLabel, tvPartialTankDose;
    private TextView tvConcSummary, tvFormulaProof;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastPrescriptionText = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_pesticide_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootPesticideCalc));

        bindViews();
        buildSprayerPresets();
        wireControls();
        refreshToggleStyles();
        updateDosageInputLabels();
        updateCalibrationPreview();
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
        tvDoseLabel = findViewById(R.id.tvPestDoseLabel);
        tvAiConcLabel = findViewById(R.id.tvPestAiConcLabel);
        tvCalPreview = findViewById(R.id.tvCalPreview);

        tvHeroSub = findViewById(R.id.tvPestHeroSub);
        tvHeroPerTank = findViewById(R.id.tvPestHeroPerTank);
        tvHeroTanks = findViewById(R.id.tvPestHeroTanks);

        tvStatTotalChem = findViewById(R.id.tvPestStatTotalChem);
        tvStatTotalWater = findViewById(R.id.tvPestStatTotalWater);
        tvStatAreaPerTank = findViewById(R.id.tvPestStatAreaPerTank);

        tvFullTanksLabel = findViewById(R.id.tvPestFullTanksLabel);
        tvFullTankDose = findViewById(R.id.tvPestFullTankDose);
        tvPartialTankLabel = findViewById(R.id.tvPestPartialTankLabel);
        tvPartialTankDose = findViewById(R.id.tvPestPartialTankDose);

        tvConcSummary = findViewById(R.id.tvPestConcSummary);
        tvFormulaProof = findViewById(R.id.tvPestFormulaProof);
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
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "AeroCrop Tank-Mix Prescription", lastPrescriptionText);
        });
        findViewById(R.id.btnPestShare).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "AeroCrop Tank-Mix Prescription", lastPrescriptionText);
        });

        chipUnitHa.setOnClickListener(v -> {
            selectedUnit = AreaUnit.HECTARES;
            refreshToggleStyles();
            recalculate();
        });
        chipUnitAc.setOnClickListener(v -> {
            selectedUnit = AreaUnit.ACRES;
            refreshToggleStyles();
            recalculate();
        });
        chipUnitSqm.setOnClickListener(v -> {
            selectedUnit = AreaUnit.SQ_METERS;
            refreshToggleStyles();
            recalculate();
        });

        chipFormLiquid.setOnClickListener(v -> {
            selectedFormulation = FormulationType.LIQUID_EC_SC;
            if (selectedMode == DosageMode.ACTIVE_INGREDIENT) {
                etAiConc.setText("480");
            }
            refreshToggleStyles();
            updateDosageInputLabels();
            recalculate();
        });
        chipFormDry.setOnClickListener(v -> {
            selectedFormulation = FormulationType.DRY_WP_WG;
            if (selectedMode == DosageMode.ACTIVE_INGREDIENT) {
                etAiConc.setText("75");
            }
            refreshToggleStyles();
            updateDosageInputLabels();
            recalculate();
        });

        chipDoseRatio.setOnClickListener(v -> switchMode(DosageMode.ML_PER_LITER, "2.0"));
        chipDosePerHa.setOnClickListener(v -> switchMode(DosageMode.PRODUCT_PER_HA, "1.5"));
        chipDoseAi.setOnClickListener(v -> switchMode(DosageMode.ACTIVE_INGREDIENT, "720"));

        TextView btnToggleCal = findViewById(R.id.btnToggleCalibration);
        btnToggleCal.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            boolean show = layoutCalibrationPanel.getVisibility() != View.VISIBLE;
            layoutCalibrationPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            btnToggleCal.setText(show ? "Hide Calibrator" : "Calibrate Nozzle");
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
                Toast.makeText(this, "Applied " + FarmToolUiHelper.fmt1(calLHa) + " L/ha carrier volume", Toast.LENGTH_SHORT).show();
                recalculate();
            }
        });

        FarmToolUiHelper.attachTextWatcher(this::recalculate, etArea, etDose, etAiConc, etWaterHa, etTankL);
        FarmToolUiHelper.attachTextWatcher(this::updateCalibrationPreview, etCalFlow, etCalSpeed, etCalSwath);
    }

    private void switchMode(DosageMode mode, String sensibleDefault) {
        selectedMode = mode;
        etDose.setText(sensibleDefault);
        if (mode == DosageMode.ACTIVE_INGREDIENT) {
            etAiConc.setText(selectedFormulation == FormulationType.LIQUID_EC_SC ? "480" : "75");
        }
        refreshToggleStyles();
        updateDosageInputLabels();
        recalculate();
    }

    private void refreshToggleStyles() {
        FarmToolUiHelper.styleTabChip(this, chipUnitHa, selectedUnit == AreaUnit.HECTARES, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipUnitAc, selectedUnit == AreaUnit.ACRES, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipUnitSqm, selectedUnit == AreaUnit.SQ_METERS, AMBER);

        FarmToolUiHelper.styleTabChip(this, chipFormLiquid, selectedFormulation == FormulationType.LIQUID_EC_SC, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipFormDry, selectedFormulation == FormulationType.DRY_WP_WG, AMBER);

        FarmToolUiHelper.styleTabChip(this, chipDoseRatio, selectedMode == DosageMode.ML_PER_LITER, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipDosePerHa, selectedMode == DosageMode.PRODUCT_PER_HA, AMBER);
        FarmToolUiHelper.styleTabChip(this, chipDoseAi, selectedMode == DosageMode.ACTIVE_INGREDIENT, AMBER);
    }

    private void updateDosageInputLabels() {
        String sUnit = selectedFormulation.smallUnit;
        String bUnit = selectedFormulation.bulkUnit;
        chipDoseRatio.setText(sUnit + " / L");

        if (selectedMode == DosageMode.ML_PER_LITER) {
            tvDoseLabel.setText("Label Ratio (" + sUnit + " / L water)");
            layoutAiConc.setVisibility(View.GONE);
        } else if (selectedMode == DosageMode.PRODUCT_PER_HA) {
            tvDoseLabel.setText("Commercial Rate (" + bUnit + " / ha)");
            layoutAiConc.setVisibility(View.GONE);
        } else {
            tvDoseLabel.setText("Active Ingredient (g a.i. / ha)");
            tvAiConcLabel.setText("Label Strength (" + selectedFormulation.concentrationUnit + ")");
            layoutAiConc.setVisibility(View.VISIBLE);
        }
    }

    private void updateCalibrationPreview() {
        double q = FarmToolUiHelper.readDouble(etCalFlow);
        double v = FarmToolUiHelper.readDouble(etCalSpeed);
        double w = FarmToolUiHelper.readDouble(etCalSwath);
        double lHa = FarmToolsMath.calibrateSprayVolumeLPerHa(q, v, w);
        tvCalPreview.setText(lHa > 0
                ? String.format(Locale.US, "Calibrated: %.1f L/ha", lHa)
                : "Enter Q, speed & swath > 0");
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

        String sUnit = selectedFormulation.smallUnit;
        String bUnit = selectedFormulation.bulkUnit;

        tvHeroSub.setText(String.format(
                Locale.US, "%s L tank · %s L/ha · %.2f ha",
                FarmToolUiHelper.fmtSmart(plan.tankCapacityLiters),
                FarmToolUiHelper.fmtSmart(plan.carrierVolumeLPerHa),
                plan.areaHa
        ));
        tvHeroPerTank.setText(FarmToolUiHelper.fmtLiquidSmart(plan.productPerFullTankSmall, sUnit, bUnit));
        tvHeroTanks.setText(plan.totalTankLoads + (plan.totalTankLoads == 1 ? " load" : " loads"));

        tvStatTotalChem.setText(FarmToolUiHelper.fmtLiquidSmart(plan.totalProductSmallUnits, sUnit, bUnit));
        tvStatTotalWater.setText(FarmToolUiHelper.fmtSmart(plan.totalWaterLiters) + " L");
        tvStatAreaPerTank.setText(FarmToolUiHelper.fmt2(plan.hectaresPerTank) + " ha");

        // Full vs Partial tank split
        tvFullTanksLabel.setText(String.format(
                Locale.US, "%d Full %s (%s L)",
                plan.fullTankCount,
                plan.fullTankCount == 1 ? "Tank" : "Tanks",
                FarmToolUiHelper.fmtSmart(plan.tankCapacityLiters)
        ));
        tvFullTankDose.setText(plan.fullTankCount > 0
                ? FarmToolUiHelper.fmtLiquidSmart(plan.productPerFullTankSmall, sUnit, bUnit) + " each"
                : "None (partial only)");

        if (plan.partialTankWaterLiters > 0.0) {
            tvPartialTankLabel.setText(String.format(
                    Locale.US, "Last Tank (%.1f L water)", plan.partialTankWaterLiters
            ));
            tvPartialTankDose.setText(
                    FarmToolUiHelper.fmtLiquidSmart(plan.productForPartialTankSmall, sUnit, bUnit) + " exact"
            );
        } else {
            tvPartialTankLabel.setText("Last Tank Split");
            tvPartialTankDose.setText("Exact full loads");
        }

        String packLabel = selectedFormulation == FormulationType.LIQUID_EC_SC ? "1 L bottle" : "1 kg pack";
        tvConcSummary.setText(String.format(
                Locale.US,
                "Concentration: %.2f %s/L · %.3f%% · %s ppm · Buy %d × %s%s",
                plan.mixRateSmallPerLiter, sUnit,
                plan.concentrationPercent,
                FarmToolUiHelper.fmtInt(Math.round(plan.concentrationPpm)),
                plan.commercialPacksNeeded, packLabel,
                plan.commercialPacksNeeded == 1 ? "" : "s"
        ));

        // Formula proof
        String modeLine;
        if (selectedMode == DosageMode.ACTIVE_INGREDIENT) {
            modeLine = String.format(
                    Locale.US,
                    "Product/ha = a.i. ÷ Conc = %.2f %s/ha",
                    plan.productRatePerHaBulk, bUnit
            );
        } else if (selectedMode == DosageMode.PRODUCT_PER_HA) {
            modeLine = String.format(
                    Locale.US,
                    "Product/Tank = (Tank ÷ L/ha) × Rate = %.2f × %.2f",
                    plan.hectaresPerTank, plan.productRatePerHaBulk
            );
        } else {
            modeLine = String.format(
                    Locale.US,
                    "Product/Tank = %.1f L × %.2f %s/L",
                    plan.tankCapacityLiters, plan.mixRateSmallPerLiter, sUnit
            );
        }
        tvFormulaProof.setText(String.format(
                Locale.US,
                "Total Water = %.2f ha × %.1f L/ha = %.1f L\n"
                        + "%s\n"
                        + "Loads = %.1f ÷ %.1f = %.2f (%d full + %.1f L last tank)",
                plan.areaHa, plan.carrierVolumeLPerHa, plan.totalWaterLiters,
                modeLine,
                plan.totalWaterLiters, plan.tankCapacityLiters, plan.exactTanks,
                plan.fullTankCount, plan.partialTankWaterLiters
        ));

        // Exportable prescription
        lastPrescriptionText = String.format(
                Locale.US,
                "AeroCrop Pesticide Tank-Mix Plan\n"
                        + "Area: %.2f ha | Formulation: %s\n"
                        + "Carrier Volume: %.1f L/ha | Tank Size: %.1f L\n\n"
                        + "• Total Water: %.1f L (%d loads)\n"
                        + "• Total Product: %s (%d × %s)\n"
                        + "• Full Tanks (%d × %.1f L): %s per tank\n"
                        + "• Partial Last Tank (%.1f L): %s exact\n"
                        + "• Mix Concentration: %.2f %s/L (%s ppm)",
                plan.areaHa, selectedFormulation.label,
                plan.carrierVolumeLPerHa, plan.tankCapacityLiters,
                plan.totalWaterLiters, plan.totalTankLoads,
                FarmToolUiHelper.fmtLiquidSmart(plan.totalProductSmallUnits, sUnit, bUnit),
                plan.commercialPacksNeeded, packLabel,
                plan.fullTankCount, plan.tankCapacityLiters,
                FarmToolUiHelper.fmtLiquidSmart(plan.productPerFullTankSmall, sUnit, bUnit),
                plan.partialTankWaterLiters,
                FarmToolUiHelper.fmtLiquidSmart(plan.productForPartialTankSmall, sUnit, bUnit),
                plan.mixRateSmallPerLiter, sUnit,
                FarmToolUiHelper.fmtInt(Math.round(plan.concentrationPpm))
        );
    }
}
