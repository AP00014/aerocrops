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
import com.example.aerocrops.tools.FarmToolsMath.CropFarmingPreset;
import com.example.aerocrops.tools.FarmToolsMath.FarmingPlan;
import com.example.aerocrops.tools.FarmToolsMath.PlantingPattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen Precision Farming Calculator featuring rectangular & equilateral-triangular
 * planting geometry, ISTA Pure Live Seed (PLS) & TKW seed-weight calculation, linear
 * row/drip-tape length, 4-unit land area conversion, and harvest yield estimation.
 */
public class FarmingCalculatorActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, FarmingCalculatorActivity.class));
    }

    private static final int BLUE = Color.parseColor("#2563EB");
    private static final int BLUE_BG = Color.parseColor("#EFF6FF");
    private static final int BLUE_BORDER = Color.parseColor("#BFDBFE");

    private AreaUnit selectedUnit = AreaUnit.HECTARES;
    private PlantingPattern selectedPattern = PlantingPattern.RECTANGULAR;
    private int selectedPresetIdx = 0;

    private EditText etArea, etMarginPct, etRowCm, etPlantCm, etSeedsHill;
    private EditText etGermPct, etPurityPct, etLossPct, etTkwG, etYieldTHa;

    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipPatternRect, chipPatternTri;
    private TextView tvRowLabel;
    private View layoutPlantSpacing;

    private TextView tvHeroSub, tvHeroStands, tvHeroDensity;
    private TextView tvStatSeedMass, tvStatSeedsCount, tvStatSeedsLabel, tvStatYield;
    private TextView tvPlsVal, tvRowMeters, tvTriangularBadge, tvAreaEquiv, tvFormulaProof;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastPrescriptionText = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_farming_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootFarmingCalc));

        bindViews();
        buildCropPresetChips();
        wireControls();
        applyCropPreset(0, false);
        recalculate();
    }

    private void bindViews() {
        etArea = findViewById(R.id.etFarmArea);
        etMarginPct = findViewById(R.id.etFarmMarginPct);
        etRowCm = findViewById(R.id.etFarmRowCm);
        etPlantCm = findViewById(R.id.etFarmPlantCm);
        etSeedsHill = findViewById(R.id.etFarmSeedsHill);
        etGermPct = findViewById(R.id.etFarmGermPct);
        etPurityPct = findViewById(R.id.etFarmPurityPct);
        etLossPct = findViewById(R.id.etFarmLossPct);
        etTkwG = findViewById(R.id.etFarmTkwG);
        etYieldTHa = findViewById(R.id.etFarmYieldTHa);

        chipUnitHa = findViewById(R.id.chipFarmUnitHa);
        chipUnitAc = findViewById(R.id.chipFarmUnitAc);
        chipUnitSqm = findViewById(R.id.chipFarmUnitSqm);
        chipPatternRect = findViewById(R.id.chipPatternRect);
        chipPatternTri = findViewById(R.id.chipPatternTri);

        tvRowLabel = findViewById(R.id.tvFarmRowLabel);
        layoutPlantSpacing = findViewById(R.id.layoutFarmPlantSpacing);

        tvHeroSub = findViewById(R.id.tvFarmHeroSub);
        tvHeroStands = findViewById(R.id.tvFarmHeroStands);
        tvHeroDensity = findViewById(R.id.tvFarmHeroDensity);

        tvStatSeedMass = findViewById(R.id.tvFarmStatSeedMass);
        tvStatSeedsCount = findViewById(R.id.tvFarmStatSeedsCount);
        tvStatSeedsLabel = findViewById(R.id.tvFarmStatSeedsLabel);
        tvStatYield = findViewById(R.id.tvFarmStatYield);

        tvPlsVal = findViewById(R.id.tvFarmPlsVal);
        tvRowMeters = findViewById(R.id.tvFarmRowMeters);
        tvTriangularBadge = findViewById(R.id.tvFarmTriangularBadge);
        tvAreaEquiv = findViewById(R.id.tvFarmAreaEquiv);
        tvFormulaProof = findViewById(R.id.tvFarmFormulaProof);
    }

    private void buildCropPresetChips() {
        LinearLayout container = findViewById(R.id.layoutFarmCropPresets);
        if (container == null) return;
        container.removeAllViews();
        presetChips.clear();

        int padH = UiUtils.dpToPx(this, 14);
        int padV = UiUtils.dpToPx(this, 8);
        int gap = UiUtils.dpToPx(this, 8);

        for (int i = 0; i < FarmToolsMath.CROP_FARMING_PRESETS.length; i++) {
            final int idx = i;
            CropFarmingPreset p = FarmToolsMath.CROP_FARMING_PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(p.name);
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
                applyCropPreset(idx, true);
            });
            container.addView(chip);
            presetChips.add(chip);
        }
    }

    private void applyCropPreset(int idx, boolean triggerRecalc) {
        selectedPresetIdx = idx;
        CropFarmingPreset p = FarmToolsMath.CROP_FARMING_PRESETS[idx];
        etRowCm.setText(FarmToolUiHelper.fmtSmart(p.rowSpacingCm));
        etPlantCm.setText(FarmToolUiHelper.fmtSmart(p.plantSpacingCm));
        etSeedsHill.setText(String.valueOf(p.seedsPerHill));
        etGermPct.setText(FarmToolUiHelper.fmtSmart(p.germinationPct));
        etPurityPct.setText(FarmToolUiHelper.fmtSmart(p.purityPct));
        etTkwG.setText(p.tkwGrams > 0 ? FarmToolUiHelper.fmtSmart(p.tkwGrams) : "0");
        etYieldTHa.setText(FarmToolUiHelper.fmt1(p.expectedYieldTonsHa));
        refreshPresetStyles();
        if (triggerRecalc) recalculate();
    }

    private void refreshPresetStyles() {
        for (int i = 0; i < presetChips.size(); i++) {
            FarmToolUiHelper.styleSegmentChip(
                    this, presetChips.get(i), i == selectedPresetIdx,
                    BLUE_BG, BLUE, BLUE_BORDER
            );
        }
    }

    private void wireControls() {
        findViewById(R.id.btnFarmBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnFarmCopy).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "AeroCrop Farming Plan", lastPrescriptionText);
        });
        findViewById(R.id.btnFarmShare).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "AeroCrop Farming Plan", lastPrescriptionText);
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

        chipPatternRect.setOnClickListener(v -> {
            selectedPattern = PlantingPattern.RECTANGULAR;
            refreshToggleStyles();
            recalculate();
        });
        chipPatternTri.setOnClickListener(v -> {
            selectedPattern = PlantingPattern.TRIANGULAR;
            refreshToggleStyles();
            recalculate();
        });

        FarmToolUiHelper.attachTextWatcher(
                this::recalculate,
                etArea, etMarginPct, etRowCm, etPlantCm, etSeedsHill,
                etGermPct, etPurityPct, etLossPct, etTkwG, etYieldTHa
        );
        refreshToggleStyles();
    }

    private void refreshToggleStyles() {
        FarmToolUiHelper.styleTabChip(this, chipUnitHa, selectedUnit == AreaUnit.HECTARES, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipUnitAc, selectedUnit == AreaUnit.ACRES, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipUnitSqm, selectedUnit == AreaUnit.SQ_METERS, BLUE);

        FarmToolUiHelper.styleTabChip(this, chipPatternRect, selectedPattern == PlantingPattern.RECTANGULAR, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipPatternTri, selectedPattern == PlantingPattern.TRIANGULAR, BLUE);

        boolean isTri = selectedPattern == PlantingPattern.TRIANGULAR;
        tvRowLabel.setText(isTri ? "Equilateral Spacing (cm)" : "Row Spacing (cm)");
        layoutPlantSpacing.setVisibility(isTri ? View.GONE : View.VISIBLE);
    }

    private void recalculate() {
        double area = FarmToolUiHelper.readDouble(etArea);
        double margin = FarmToolUiHelper.readDouble(etMarginPct);
        double rowCm = FarmToolUiHelper.readDouble(etRowCm);
        double plantCm = selectedPattern == PlantingPattern.TRIANGULAR
                ? rowCm
                : FarmToolUiHelper.readDouble(etPlantCm);
        int seedsHill = FarmToolUiHelper.readInt(etSeedsHill, 1);
        double germ = FarmToolUiHelper.readDouble(etGermPct);
        double purity = FarmToolUiHelper.readDouble(etPurityPct);
        double loss = FarmToolUiHelper.readDouble(etLossPct);
        double tkw = FarmToolUiHelper.readDouble(etTkwG);
        double yieldTHa = FarmToolUiHelper.readDouble(etYieldTHa);

        FarmingPlan plan = FarmToolsMath.calculateFarmingPlan(
                area, selectedUnit, selectedPattern,
                rowCm, plantCm, seedsHill,
                germ, purity, loss, tkw, margin, yieldTHa
        );

        String spacingDesc = selectedPattern == PlantingPattern.TRIANGULAR
                ? String.format(Locale.US, "Triangular %.0f cm", plan.rowSpacingCm)
                : String.format(Locale.US, "Row %.0f × %.0f cm", plan.rowSpacingCm, plan.plantSpacingCm);
        tvHeroSub.setText(String.format(
                Locale.US, "%s · %.2f ha usable", spacingDesc, plan.usableAreaHa
        ));
        tvHeroStands.setText(FarmToolUiHelper.fmtInt(plan.plantStands) + " plants");
        tvHeroDensity.setText(FarmToolUiHelper.fmt2(plan.plantsPerSqM) + " / m²");

        boolean vegetative = tkw <= 0.0;
        tvStatSeedMass.setText(vegetative
                ? "Cuttings"
                : FarmToolUiHelper.fmtMassSmart(plan.seedMassKg));
        tvStatSeedsCount.setText(FarmToolUiHelper.fmtInt(plan.totalSeedsRequired));
        tvStatSeedsLabel.setText(vegetative ? "Stem Cuttings" : "Total Seeds");
        tvStatYield.setText(plan.expectedYieldTons >= 1.0
                ? FarmToolUiHelper.fmt2(plan.expectedYieldTons) + " t"
                : FarmToolUiHelper.fmtInt(Math.round(plan.expectedYieldKg)) + " kg");

        tvPlsVal.setText(String.format(
                Locale.US, "%.1f%% · Estab %.1f%%",
                plan.pureLiveSeedPct, plan.fieldEstablishmentPct
        ));
        tvRowMeters.setText(FarmToolUiHelper.fmtInt(Math.round(plan.totalRowLengthMeters)) + " m");

        tvTriangularBadge.setVisibility(
                selectedPattern == PlantingPattern.TRIANGULAR && plan.plantStands > 0
                        ? View.VISIBLE
                        : View.GONE
        );

        tvAreaEquiv.setText(String.format(
                Locale.US,
                "%.2f ha  =  %.2f ac  =  %s m²  =  %.1f plots (50×100 ft)",
                plan.grossAreaHa, plan.grossAreaAcres,
                FarmToolUiHelper.fmtInt(Math.round(plan.grossAreaSqM)),
                plan.grossAreaStdPlots
        ));

        String geomLine = selectedPattern == PlantingPattern.TRIANGULAR
                ? String.format(Locale.US, "Stands = %.0f m² ÷ (%.2f² × 0.8660) = %s",
                plan.usableAreaSqM, plan.rowSpacingCm / 100.0, FarmToolUiHelper.fmtInt(plan.plantStands))
                : String.format(Locale.US, "Stands = %.0f m² ÷ (%.2f m × %.2f m) = %s",
                plan.usableAreaSqM, plan.rowSpacingCm / 100.0, plan.plantSpacingCm / 100.0,
                FarmToolUiHelper.fmtInt(plan.plantStands));

        String massLine = vegetative
                ? "Vegetative crop (TKW = 0 g): count stem cuttings directly"
                : String.format(Locale.US, "Seed Mass = (%s × %.1f g) ÷ 1,000,000 = %s (%.2f kg/ha)",
                FarmToolUiHelper.fmtInt(plan.totalSeedsRequired), tkw,
                FarmToolUiHelper.fmtMassSmart(plan.seedMassKg), plan.seedingRateKgPerHa);

        tvFormulaProof.setText(String.format(
                Locale.US,
                "%s\nPLS = (%.0f%% × %.0f%%) ÷ 100 = %.1f%% → Estab = %.1f%%\n%s\nRow Length = %.0f m² ÷ %.2f m = %s m",
                geomLine,
                purity > 0 ? purity : 98.0, germ > 0 ? germ : 90.0,
                plan.pureLiveSeedPct, plan.fieldEstablishmentPct,
                massLine,
                plan.usableAreaSqM,
                selectedPattern == PlantingPattern.TRIANGULAR
                        ? (plan.rowSpacingCm / 100.0) * FarmToolsMath.TRIANGULAR_PACKING_FACTOR
                        : (plan.rowSpacingCm / 100.0),
                FarmToolUiHelper.fmtInt(Math.round(plan.totalRowLengthMeters))
        ));

        lastPrescriptionText = String.format(
                Locale.US,
                "AeroCrop Precision Farming Plan\n"
                        + "Area: %.2f ha (%.2f ac | %s m²) · Usable: %.2f ha\n"
                        + "Pattern: %s\n\n"
                        + "• Plant Population: %s stands (%.2f / m²)\n"
                        + "• Pure Live Seed (PLS): %.1f%% (Field Estab: %.1f%%)\n"
                        + "• Total %s: %s\n"
                        + "• Bulk Seed Mass: %s\n"
                        + "• Linear Row / Drip Tape: %s m\n"
                        + "• Expected Harvest: %.2f tons (%s kg)",
                plan.grossAreaHa, plan.grossAreaAcres, FarmToolUiHelper.fmtInt(Math.round(plan.grossAreaSqM)),
                plan.usableAreaHa, spacingDesc,
                FarmToolUiHelper.fmtInt(plan.plantStands), plan.plantsPerSqM,
                plan.pureLiveSeedPct, plan.fieldEstablishmentPct,
                vegetative ? "Cuttings" : "Seeds", FarmToolUiHelper.fmtInt(plan.totalSeedsRequired),
                vegetative ? "N/A (Vegetative)" : FarmToolUiHelper.fmtMassSmart(plan.seedMassKg),
                FarmToolUiHelper.fmtInt(Math.round(plan.totalRowLengthMeters)),
                plan.expectedYieldTons, FarmToolUiHelper.fmtInt(Math.round(plan.expectedYieldKg))
        );
    }
}
