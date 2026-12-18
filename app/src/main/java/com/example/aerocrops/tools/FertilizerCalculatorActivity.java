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
import com.example.aerocrops.tools.FarmToolsMath.CropFertilizerPreset;
import com.example.aerocrops.tools.FarmToolsMath.FertilizerPlan;
import com.example.aerocrops.tools.FarmToolsMath.FertilizerProgram;
import com.example.aerocrops.tools.FarmToolsMath.SoilFertility;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen Precision Fertilizer Calculator featuring FAO sequential NPK linear solving,
 * compound NPK 15-15-15 top-up blending, elemental P/K oxide conversions, split-application
 * scheduling, and 50 kg bag + budget estimation.
 */
public class FertilizerCalculatorActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, FertilizerCalculatorActivity.class));
    }

    private static final int EMERALD = Color.parseColor("#059669");
    private static final int EMERALD_BG = Color.parseColor("#ECFDF5");
    private static final int EMERALD_BORDER = Color.parseColor("#A7F3D0");

    private AreaUnit selectedUnit = AreaUnit.HECTARES;
    private SoilFertility selectedSoil = SoilFertility.MEDIUM;
    private FertilizerProgram selectedProgram = FertilizerProgram.DAP_MOP_UREA;
    private int selectedPresetIdx = 0;

    private EditText etArea, etN, etP, etK, etBagSize, etBagPrice;
    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipSoilLow, chipSoilMed, chipSoilHigh;
    private TextView chipProgDap, chipProgNpk15, chipProgTsp;

    private TextView tvProgramTag, tvHeroTotalKg, tvHeroBags;
    private TextView tvStatPerHa, tvStat100m2, tvStatCost;
    private View rowCompound, rowPhosphorus, rowMop, rowUrea;
    private TextView tvCompoundVal, tvPhosphorusLabel, tvPhosphorusVal, tvMopVal, tvUreaVal;
    private TextView tvElementalSummary, tvSurplusWarning;
    private TextView tvBasalDetail, tvBasalKg, tvTop1Kg, tvTop2Kg;
    private TextView tvFormulaProof, tvAgronomicNote;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastPrescriptionText = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_fertilizer_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootFertilizerCalc));

        bindViews();
        buildCropPresetChips();
        wireControls();
        applyCropPreset(0, false);
        recalculate();
    }

    private void bindViews() {
        etArea = findViewById(R.id.etFertArea);
        etN = findViewById(R.id.etFertN);
        etP = findViewById(R.id.etFertP);
        etK = findViewById(R.id.etFertK);
        etBagSize = findViewById(R.id.etFertBagSize);
        etBagPrice = findViewById(R.id.etFertBagPrice);

        chipUnitHa = findViewById(R.id.chipFertUnitHa);
        chipUnitAc = findViewById(R.id.chipFertUnitAc);
        chipUnitSqm = findViewById(R.id.chipFertUnitSqm);

        chipSoilLow = findViewById(R.id.chipSoilLow);
        chipSoilMed = findViewById(R.id.chipSoilMed);
        chipSoilHigh = findViewById(R.id.chipSoilHigh);

        chipProgDap = findViewById(R.id.chipProgDap);
        chipProgNpk15 = findViewById(R.id.chipProgNpk15);
        chipProgTsp = findViewById(R.id.chipProgTsp);

        tvProgramTag = findViewById(R.id.tvFertProgramTag);
        tvHeroTotalKg = findViewById(R.id.tvFertHeroTotalKg);
        tvHeroBags = findViewById(R.id.tvFertHeroBags);
        tvStatPerHa = findViewById(R.id.tvFertStatPerHa);
        tvStat100m2 = findViewById(R.id.tvFertStat100m2);
        tvStatCost = findViewById(R.id.tvFertStatCost);

        rowCompound = findViewById(R.id.rowFertCompound);
        rowPhosphorus = findViewById(R.id.rowFertPhosphorus);
        rowMop = findViewById(R.id.rowFertMop);
        rowUrea = findViewById(R.id.rowFertUrea);

        tvCompoundVal = findViewById(R.id.tvFertCompoundVal);
        tvPhosphorusLabel = findViewById(R.id.tvFertPhosphorusLabel);
        tvPhosphorusVal = findViewById(R.id.tvFertPhosphorusVal);
        tvMopVal = findViewById(R.id.tvFertMopVal);
        tvUreaVal = findViewById(R.id.tvFertUreaVal);

        tvElementalSummary = findViewById(R.id.tvFertElementalSummary);
        tvSurplusWarning = findViewById(R.id.tvFertSurplusWarning);

        tvBasalDetail = findViewById(R.id.tvFertBasalDetail);
        tvBasalKg = findViewById(R.id.tvFertBasalKg);
        tvTop1Kg = findViewById(R.id.tvFertTop1Kg);
        tvTop2Kg = findViewById(R.id.tvFertTop2Kg);

        tvFormulaProof = findViewById(R.id.tvFertFormulaProof);
        tvAgronomicNote = findViewById(R.id.tvFertAgronomicNote);
    }

    private void buildCropPresetChips() {
        LinearLayout container = findViewById(R.id.layoutFertCropPresets);
        if (container == null) return;
        container.removeAllViews();
        presetChips.clear();

        int padH = UiUtils.dpToPx(this, 14);
        int padV = UiUtils.dpToPx(this, 8);
        int gap = UiUtils.dpToPx(this, 8);

        for (int i = 0; i < FarmToolsMath.CROP_FERTILIZER_PRESETS.length; i++) {
            final int index = i;
            CropFertilizerPreset preset = FarmToolsMath.CROP_FERTILIZER_PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(preset.name);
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
                applyCropPreset(index, true);
            });
            container.addView(chip);
            presetChips.add(chip);
        }
    }

    private void applyCropPreset(int index, boolean triggerRecalc) {
        selectedPresetIdx = index;
        CropFertilizerPreset preset = FarmToolsMath.CROP_FERTILIZER_PRESETS[index];
        etN.setText(FarmToolUiHelper.fmtSmart(preset.nKgHa));
        etP.setText(FarmToolUiHelper.fmtSmart(preset.p2o5KgHa));
        etK.setText(FarmToolUiHelper.fmtSmart(preset.k2oKgHa));
        tvAgronomicNote.setText(preset.name + " Agronomy: " + preset.agronomicNote);
        refreshPresetChipStyles();
        if (triggerRecalc) recalculate();
    }

    private void refreshPresetChipStyles() {
        for (int i = 0; i < presetChips.size(); i++) {
            FarmToolUiHelper.styleSegmentChip(
                    this, presetChips.get(i), i == selectedPresetIdx,
                    EMERALD_BG, EMERALD, EMERALD_BORDER
            );
        }
    }

    private void wireControls() {
        findViewById(R.id.btnFertBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnFertCopy).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "AeroCrop Fertilizer Prescription", lastPrescriptionText);
        });
        findViewById(R.id.btnFertShare).setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "AeroCrop Fertilizer Prescription", lastPrescriptionText);
        });

        chipUnitHa.setOnClickListener(v -> selectUnit(AreaUnit.HECTARES));
        chipUnitAc.setOnClickListener(v -> selectUnit(AreaUnit.ACRES));
        chipUnitSqm.setOnClickListener(v -> selectUnit(AreaUnit.SQ_METERS));

        chipSoilLow.setOnClickListener(v -> selectSoil(SoilFertility.LOW));
        chipSoilMed.setOnClickListener(v -> selectSoil(SoilFertility.MEDIUM));
        chipSoilHigh.setOnClickListener(v -> selectSoil(SoilFertility.HIGH));

        chipProgDap.setOnClickListener(v -> selectProgram(FertilizerProgram.DAP_MOP_UREA));
        chipProgNpk15.setOnClickListener(v -> selectProgram(FertilizerProgram.NPK15_TOPUPS));
        chipProgTsp.setOnClickListener(v -> selectProgram(FertilizerProgram.TSP_MOP_UREA));

        FarmToolUiHelper.attachTextWatcher(this::recalculate, etArea, etN, etP, etK, etBagSize, etBagPrice);
        refreshToggleStyles();
    }

    private void selectUnit(AreaUnit unit) {
        selectedUnit = unit;
        refreshToggleStyles();
        recalculate();
    }

    private void selectSoil(SoilFertility soil) {
        selectedSoil = soil;
        refreshToggleStyles();
        recalculate();
    }

    private void selectProgram(FertilizerProgram program) {
        selectedProgram = program;
        refreshToggleStyles();
        recalculate();
    }

    private void refreshToggleStyles() {
        FarmToolUiHelper.styleTabChip(this, chipUnitHa, selectedUnit == AreaUnit.HECTARES, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipUnitAc, selectedUnit == AreaUnit.ACRES, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipUnitSqm, selectedUnit == AreaUnit.SQ_METERS, EMERALD);

        FarmToolUiHelper.styleTabChip(this, chipSoilLow, selectedSoil == SoilFertility.LOW, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipSoilMed, selectedSoil == SoilFertility.MEDIUM, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipSoilHigh, selectedSoil == SoilFertility.HIGH, EMERALD);

        FarmToolUiHelper.styleTabChip(this, chipProgDap, selectedProgram == FertilizerProgram.DAP_MOP_UREA, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipProgNpk15, selectedProgram == FertilizerProgram.NPK15_TOPUPS, EMERALD);
        FarmToolUiHelper.styleTabChip(this, chipProgTsp, selectedProgram == FertilizerProgram.TSP_MOP_UREA, EMERALD);
    }

    private void recalculate() {
        double area = FarmToolUiHelper.readDouble(etArea);
        double n = FarmToolUiHelper.readDouble(etN);
        double p = FarmToolUiHelper.readDouble(etP);
        double k = FarmToolUiHelper.readDouble(etK);
        double bagSize = FarmToolUiHelper.readDouble(etBagSize);
        if (bagSize <= 0) bagSize = 50.0;
        double bagPrice = FarmToolUiHelper.readDouble(etBagPrice);

        FertilizerPlan plan = FarmToolsMath.solveNpkProgram(
                area, selectedUnit, n, p, k, selectedProgram, selectedSoil, bagSize, bagPrice
        );

        tvProgramTag.setText(String.format(
                Locale.US, "%s · %.2f ha (%s)",
                selectedProgram.title, plan.areaHa, selectedSoil.label
        ));
        tvHeroTotalKg.setText(FarmToolUiHelper.fmtMassSmart(plan.totalFertilizerKg));
        tvHeroBags.setText(String.format(
                Locale.US, "%d × %s kg bags",
                plan.totalBagsRoundedUp, FarmToolUiHelper.fmtSmart(plan.bagSizeKg)
        ));

        tvStatPerHa.setText(FarmToolUiHelper.fmt1(plan.totalFertilizerKgPerHa) + " kg/ha");
        tvStat100m2.setText(FarmToolUiHelper.fmtInt(Math.round(plan.totalGramsPer100SqM)) + " g");
        tvStatCost.setText(plan.estimatedTotalCost > 0
                ? FarmToolUiHelper.fmtSmart(plan.estimatedTotalCost)
                : "—");

        // Commercial breakdown rows
        rowCompound.setVisibility(plan.compoundNpk15Kg > 0.01 ? View.VISIBLE : View.GONE);
        tvCompoundVal.setText(formatProductLine(plan.compoundNpk15Kg, plan.compoundBags));

        rowPhosphorus.setVisibility(plan.dapOrTspKg > 0.01 ? View.VISIBLE : View.GONE);
        tvPhosphorusLabel.setText(plan.phosphorusSourceLabel);
        tvPhosphorusVal.setText(formatProductLine(plan.dapOrTspKg, plan.phosphorusBags));

        rowMop.setVisibility(plan.mopKg > 0.01 ? View.VISIBLE : View.GONE);
        tvMopVal.setText(formatProductLine(plan.mopKg, plan.mopBags));

        rowUrea.setVisibility(plan.ureaKg > 0.01 ? View.VISIBLE : View.GONE);
        tvUreaVal.setText(formatProductLine(plan.ureaKg, plan.ureaBags));

        tvElementalSummary.setText(String.format(
                Locale.US,
                "Elemental nutrients: %.1f kg N · %.1f kg P · %.1f kg K  (P = P₂O₅×0.4364, K = K₂O×0.8301)",
                plan.totalElementalNKg, plan.totalElementalPKg, plan.totalElementalKKg
        ));

        tvSurplusWarning.setVisibility(plan.hasNitrogenSurplusFromPhosphorusSource ? View.VISIBLE : View.GONE);

        // Split application schedule
        tvBasalDetail.setText(String.format(
                Locale.US,
                "All P & K sources + %s starter Urea",
                FarmToolUiHelper.fmtMassSmart(plan.basalUreaKg)
        ));
        tvBasalKg.setText(FarmToolUiHelper.fmtMassSmart(plan.basalTotalKg));
        tvTop1Kg.setText(FarmToolUiHelper.fmtMassSmart(plan.topDress1UreaKg));
        tvTop2Kg.setText(FarmToolUiHelper.fmtMassSmart(plan.topDress2UreaKg));

        // Mathematical derivation proof
        String proof;
        if (selectedProgram == FertilizerProgram.NPK15_TOPUPS) {
            proof = String.format(
                    Locale.US,
                    "Adjusted Target: %.0f-%.0f-%.0f kg/ha (×%.2f)\n"
                            + "NPK 15-15-15 = min(N,P₂O₅,K₂O) ÷ 0.15\n"
                            + "Residual DAP = rem P₂O₅ ÷ 0.46  (N credit = %.1f kg/ha)\n"
                            + "Residual Urea = max(0, rem N − N_credit) ÷ 0.46\n"
                            + "Residual MOP  = rem K₂O ÷ 0.60",
                    plan.targetNKgHa, plan.targetP2O5KgHa, plan.targetK2OKgHa,
                    selectedSoil.multiplier, plan.nitrogenCreditFromDapKgHa
            );
        } else if (selectedProgram == FertilizerProgram.TSP_MOP_UREA) {
            proof = String.format(
                    Locale.US,
                    "Adjusted Target: %.0f-%.0f-%.0f kg/ha (×%.2f)\n"
                            + "TSP  = %.1f ÷ 0.46 × %.2f ha\n"
                            + "MOP  = %.1f ÷ 0.60 × %.2f ha\n"
                            + "Urea = %.1f ÷ 0.46 × %.2f ha",
                    plan.targetNKgHa, plan.targetP2O5KgHa, plan.targetK2OKgHa, selectedSoil.multiplier,
                    plan.targetP2O5KgHa, plan.areaHa,
                    plan.targetK2OKgHa, plan.areaHa,
                    plan.targetNKgHa, plan.areaHa
            );
        } else {
            proof = String.format(
                    Locale.US,
                    "Adjusted Target: %.0f-%.0f-%.0f kg/ha (×%.2f)\n"
                            + "1) DAP  = %.1f ÷ 0.46  (supplies %.1f kg N/ha)\n"
                            + "2) MOP  = %.1f ÷ 0.60\n"
                            + "3) Urea = max(0, %.1f − %.1f) ÷ 0.46",
                    plan.targetNKgHa, plan.targetP2O5KgHa, plan.targetK2OKgHa, selectedSoil.multiplier,
                    plan.targetP2O5KgHa, plan.nitrogenCreditFromDapKgHa,
                    plan.targetK2OKgHa,
                    plan.targetNKgHa, plan.nitrogenCreditFromDapKgHa
            );
        }
        tvFormulaProof.setText(proof);

        // Build exportable prescription text
        StringBuilder sb = new StringBuilder();
        sb.append("AeroCrop Fertilizer Prescription\n")
                .append(String.format(Locale.US, "Area: %.2f ha | Soil: %s | Program: %s\n",
                        plan.areaHa, selectedSoil.label, selectedProgram.title))
                .append(String.format(Locale.US, "Adjusted NPK Target: %.0f-%.0f-%.0f kg/ha\n\n",
                        plan.targetNKgHa, plan.targetP2O5KgHa, plan.targetK2OKgHa))
                .append("Commercial Blend:\n");
        if (plan.compoundNpk15Kg > 0.01) {
            sb.append("• NPK 15-15-15: ").append(formatProductLine(plan.compoundNpk15Kg, plan.compoundBags)).append("\n");
        }
        if (plan.dapOrTspKg > 0.01) {
            sb.append("• ").append(plan.phosphorusSourceLabel).append(": ")
                    .append(formatProductLine(plan.dapOrTspKg, plan.phosphorusBags)).append("\n");
        }
        if (plan.mopKg > 0.01) {
            sb.append("• MOP (0-0-60): ").append(formatProductLine(plan.mopKg, plan.mopBags)).append("\n");
        }
        if (plan.ureaKg > 0.01) {
            sb.append("• Urea (46-0-0): ").append(formatProductLine(plan.ureaKg, plan.ureaBags)).append("\n");
        }
        sb.append(String.format(Locale.US, "Total: %s (%d × %s kg bags)\n\n",
                FarmToolUiHelper.fmtMassSmart(plan.totalFertilizerKg),
                plan.totalBagsRoundedUp, FarmToolUiHelper.fmtSmart(plan.bagSizeKg)))
                .append("FAO Split Schedule:\n")
                .append("1. Basal (Planting): ").append(FarmToolUiHelper.fmtMassSmart(plan.basalTotalKg)).append("\n")
                .append("2. Top-Dress 1 (3–4 WAP): ").append(FarmToolUiHelper.fmtMassSmart(plan.topDress1UreaKg)).append(" Urea\n")
                .append("3. Top-Dress 2 (6–7 WAP): ").append(FarmToolUiHelper.fmtMassSmart(plan.topDress2UreaKg)).append(" Urea");
        lastPrescriptionText = sb.toString();
    }

    private String formatProductLine(double kg, int bags) {
        return String.format(Locale.US, "%s · %d %s",
                FarmToolUiHelper.fmtMassSmart(kg),
                bags,
                bags == 1 ? "bag" : "bags");
    }
}
