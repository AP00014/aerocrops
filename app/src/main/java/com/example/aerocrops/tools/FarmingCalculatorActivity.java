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
 * Clean, self-explanatory Farming Calculator powered by FarmToolsMath's
 * rectangular/triangular geometry, PLS/TKW seeding, area conversion, and yield engine.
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
    private int selectedPresetIdx = -1;

    private EditText etArea, etRowCm, etPlantCm, etSeedsHill;
    private EditText etGermPct, etTkwG, etYieldTHa;

    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipPatternRect, chipPatternTri;
    private TextView tvRowLabel;
    private View layoutPlantSpacing, layoutMetrics;

    private TextView tvHeroStands, tvHeroDensity;
    private TextView tvStatSeedMass, tvStatSeedsCount, tvStatSeedsLabel, tvStatYield;
    private TextView tvAreaEquiv;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastSummary = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_farming_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootFarmingCalc));

        bindViews();
        buildCropPresets();
        wireControls();
        recalculate();
    }

    private void bindViews() {
        etArea = findViewById(R.id.etFarmArea);
        etRowCm = findViewById(R.id.etFarmRowCm);
        etPlantCm = findViewById(R.id.etFarmPlantCm);
        etSeedsHill = findViewById(R.id.etFarmSeedsHill);
        etGermPct = findViewById(R.id.etFarmGermPct);
        etTkwG = findViewById(R.id.etFarmTkwG);
        etYieldTHa = findViewById(R.id.etFarmYieldTHa);

        chipUnitHa = findViewById(R.id.chipFarmUnitHa);
        chipUnitAc = findViewById(R.id.chipFarmUnitAc);
        chipUnitSqm = findViewById(R.id.chipFarmUnitSqm);
        chipPatternRect = findViewById(R.id.chipPatternRect);
        chipPatternTri = findViewById(R.id.chipPatternTri);

        tvRowLabel = findViewById(R.id.tvFarmRowLabel);
        layoutPlantSpacing = findViewById(R.id.layoutFarmPlantSpacing);
        layoutMetrics = findViewById(R.id.layoutFarmMetrics);

        tvHeroStands = findViewById(R.id.tvFarmHeroStands);
        tvHeroDensity = findViewById(R.id.tvFarmHeroDensity);

        tvStatSeedMass = findViewById(R.id.tvFarmStatSeedMass);
        tvStatSeedsCount = findViewById(R.id.tvFarmStatSeedsCount);
        tvStatSeedsLabel = findViewById(R.id.tvFarmStatSeedsLabel);
        tvStatYield = findViewById(R.id.tvFarmStatYield);
        tvAreaEquiv = findViewById(R.id.tvFarmAreaEquiv);
    }

    private void buildCropPresets() {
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
                selectedPresetIdx = idx;
                if (FarmToolUiHelper.readDouble(etArea) <= 0) {
                    etArea.setText("1");
                }
                etRowCm.setText(FarmToolUiHelper.fmtSmart(p.rowSpacingCm));
                etPlantCm.setText(FarmToolUiHelper.fmtSmart(p.plantSpacingCm));
                etSeedsHill.setText(String.valueOf(p.seedsPerHill));
                etGermPct.setText(FarmToolUiHelper.fmtSmart(p.germinationPct));
                etTkwG.setText(p.tkwGrams > 0 ? FarmToolUiHelper.fmtSmart(p.tkwGrams) : "");
                etYieldTHa.setText(FarmToolUiHelper.fmt1(p.expectedYieldTonsHa));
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
                    BLUE_BG, BLUE, BLUE_BORDER
            );
        }
    }

    private void wireControls() {
        findViewById(R.id.btnFarmBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnFarmCopy).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "Farming Plan", lastSummary);
        });
        findViewById(R.id.btnFarmShare).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "Farming Plan", lastSummary);
        });

        chipUnitHa.setOnClickListener(v -> { selectedUnit = AreaUnit.HECTARES; refreshToggles(); recalculate(); });
        chipUnitAc.setOnClickListener(v -> { selectedUnit = AreaUnit.ACRES; refreshToggles(); recalculate(); });
        chipUnitSqm.setOnClickListener(v -> { selectedUnit = AreaUnit.SQ_METERS; refreshToggles(); recalculate(); });

        chipPatternRect.setOnClickListener(v -> { selectedPattern = PlantingPattern.RECTANGULAR; refreshToggles(); recalculate(); });
        chipPatternTri.setOnClickListener(v -> { selectedPattern = PlantingPattern.TRIANGULAR; refreshToggles(); recalculate(); });

        FarmToolUiHelper.attachTextWatcher(
                this::recalculate,
                etArea, etRowCm, etPlantCm, etSeedsHill, etGermPct, etTkwG, etYieldTHa
        );
        refreshToggles();
    }

    private void refreshToggles() {
        FarmToolUiHelper.styleTabChip(this, chipUnitHa, selectedUnit == AreaUnit.HECTARES, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipUnitAc, selectedUnit == AreaUnit.ACRES, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipUnitSqm, selectedUnit == AreaUnit.SQ_METERS, BLUE);

        FarmToolUiHelper.styleTabChip(this, chipPatternRect, selectedPattern == PlantingPattern.RECTANGULAR, BLUE);
        FarmToolUiHelper.styleTabChip(this, chipPatternTri, selectedPattern == PlantingPattern.TRIANGULAR, BLUE);

        boolean isTri = selectedPattern == PlantingPattern.TRIANGULAR;
        tvRowLabel.setText(isTri ? "Spacing (cm)" : "Row (cm)");
        layoutPlantSpacing.setVisibility(isTri ? View.GONE : View.VISIBLE);
    }

    private void recalculate() {
        double area = FarmToolUiHelper.readDouble(etArea);
        double rowCm = FarmToolUiHelper.readDouble(etRowCm);
        double plantCm = selectedPattern == PlantingPattern.TRIANGULAR
                ? rowCm
                : FarmToolUiHelper.readDouble(etPlantCm);
        int seedsHill = FarmToolUiHelper.readInt(etSeedsHill, 1);
        double germ = FarmToolUiHelper.readDouble(etGermPct);
        if (germ <= 0) germ = 90.0;
        double tkw = FarmToolUiHelper.readDouble(etTkwG);
        double yieldTHa = FarmToolUiHelper.readDouble(etYieldTHa);

        FarmingPlan plan = FarmToolsMath.calculateFarmingPlan(
                area, selectedUnit, selectedPattern,
                rowCm, plantCm, seedsHill,
                germ, 98.0, 5.0, tkw, 0.0, yieldTHa
        );

        if (plan.plantStands <= 0) {
            tvHeroStands.setText("—");
            tvHeroDensity.setText("0 / m²");
            layoutMetrics.setVisibility(View.GONE);
            lastSummary = "";
            return;
        }

        layoutMetrics.setVisibility(View.VISIBLE);
        tvHeroStands.setText(FarmToolUiHelper.fmtInt(plan.plantStands));
        tvHeroDensity.setText(FarmToolUiHelper.fmt2(plan.plantsPerSqM) + " / m²");

        boolean vegetative = tkw <= 0.0;
        tvStatSeedMass.setText(vegetative ? "—" : FarmToolUiHelper.fmtMassSmart(plan.seedMassKg));
        tvStatSeedsCount.setText(FarmToolUiHelper.fmtInt(plan.totalSeedsRequired));
        tvStatSeedsLabel.setText(vegetative ? "Cuttings" : "Seeds");
        tvStatYield.setText(plan.expectedYieldTons <= 0.0
                ? "—"
                : (plan.expectedYieldTons >= 1.0
                        ? FarmToolUiHelper.fmt2(plan.expectedYieldTons) + " t"
                        : FarmToolUiHelper.fmtInt(Math.round(plan.expectedYieldKg)) + " kg"));

        tvAreaEquiv.setText(String.format(
                Locale.US,
                "%.2f ha · %.2f ac · %s m² · %s m rows",
                plan.grossAreaHa,
                plan.grossAreaAcres,
                FarmToolUiHelper.fmtInt(Math.round(plan.grossAreaSqM)),
                FarmToolUiHelper.fmtInt(Math.round(plan.totalRowLengthMeters))
        ));

        lastSummary = String.format(
                Locale.US,
                "Farming Plan (%.2f ha)\nPlants: %s (%.2f / m²)\n%s: %s%s\nRows: %s m%s",
                plan.grossAreaHa,
                FarmToolUiHelper.fmtInt(plan.plantStands), plan.plantsPerSqM,
                vegetative ? "Cuttings" : "Seeds", FarmToolUiHelper.fmtInt(plan.totalSeedsRequired),
                vegetative ? "" : " (" + FarmToolUiHelper.fmtMassSmart(plan.seedMassKg) + ")",
                FarmToolUiHelper.fmtInt(Math.round(plan.totalRowLengthMeters)),
                plan.expectedYieldTons > 0 ? String.format(Locale.US, "\nEst. Yield: %.2f t", plan.expectedYieldTons) : ""
        );
    }
}
