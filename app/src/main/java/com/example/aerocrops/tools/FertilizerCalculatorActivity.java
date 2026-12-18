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
 * Clean, self-explanatory Fertilizer Calculator powered by FarmToolsMath's
 * FAO sequential NPK linear solver.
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
    private int selectedPresetIdx = -1;

    private EditText etArea, etN, etP, etK, etBagSize;
    private TextView chipUnitHa, chipUnitAc, chipUnitSqm;
    private TextView chipSoilLow, chipSoilMed, chipSoilHigh;
    private TextView chipProgDap, chipProgNpk15, chipProgTsp;

    private TextView tvHeroTotalKg, tvHeroBags;
    private View layoutBreakdown, rowCompound, rowPhosphorus, rowMop, rowUrea;
    private TextView tvCompoundVal, tvPhosphorusLabel, tvPhosphorusVal, tvMopVal, tvUreaVal;
    private TextView tvBasalKg, tvTop1Kg, tvTop2Kg;

    private final List<TextView> presetChips = new ArrayList<>();
    private String lastSummary = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_fertilizer_calculator);
        FarmToolUiHelper.applyLightSystemBarsAndInsets(this, findViewById(R.id.rootFertilizerCalc));

        bindViews();
        buildCropPresetChips();
        wireControls();
        recalculate();
    }

    private void bindViews() {
        etArea = findViewById(R.id.etFertArea);
        etN = findViewById(R.id.etFertN);
        etP = findViewById(R.id.etFertP);
        etK = findViewById(R.id.etFertK);
        etBagSize = findViewById(R.id.etFertBagSize);

        chipUnitHa = findViewById(R.id.chipFertUnitHa);
        chipUnitAc = findViewById(R.id.chipFertUnitAc);
        chipUnitSqm = findViewById(R.id.chipFertUnitSqm);

        chipSoilLow = findViewById(R.id.chipSoilLow);
        chipSoilMed = findViewById(R.id.chipSoilMed);
        chipSoilHigh = findViewById(R.id.chipSoilHigh);

        chipProgDap = findViewById(R.id.chipProgDap);
        chipProgNpk15 = findViewById(R.id.chipProgNpk15);
        chipProgTsp = findViewById(R.id.chipProgTsp);

        tvHeroTotalKg = findViewById(R.id.tvFertHeroTotalKg);
        tvHeroBags = findViewById(R.id.tvFertHeroBags);

        layoutBreakdown = findViewById(R.id.layoutFertBreakdown);
        rowCompound = findViewById(R.id.rowFertCompound);
        rowPhosphorus = findViewById(R.id.rowFertPhosphorus);
        rowMop = findViewById(R.id.rowFertMop);
        rowUrea = findViewById(R.id.rowFertUrea);

        tvCompoundVal = findViewById(R.id.tvFertCompoundVal);
        tvPhosphorusLabel = findViewById(R.id.tvFertPhosphorusLabel);
        tvPhosphorusVal = findViewById(R.id.tvFertPhosphorusVal);
        tvMopVal = findViewById(R.id.tvFertMopVal);
        tvUreaVal = findViewById(R.id.tvFertUreaVal);

        tvBasalKg = findViewById(R.id.tvFertBasalKg);
        tvTop1Kg = findViewById(R.id.tvFertTop1Kg);
        tvTop2Kg = findViewById(R.id.tvFertTop2Kg);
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
            final int idx = i;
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
                selectedPresetIdx = idx;
                if (FarmToolUiHelper.readDouble(etArea) <= 0) {
                    etArea.setText("1");
                }
                etN.setText(FarmToolUiHelper.fmtSmart(preset.nKgHa));
                etP.setText(FarmToolUiHelper.fmtSmart(preset.p2o5KgHa));
                etK.setText(FarmToolUiHelper.fmtSmart(preset.k2oKgHa));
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
                    EMERALD_BG, EMERALD, EMERALD_BORDER
            );
        }
    }

    private void wireControls() {
        findViewById(R.id.btnFertBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnFertCopy).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.copyPrescription(this, "Fertilizer Plan", lastSummary);
        });
        findViewById(R.id.btnFertShare).setOnClickListener(v -> {
            if (lastSummary.isEmpty()) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            FarmToolUiHelper.sharePrescription(this, "Fertilizer Plan", lastSummary);
        });

        chipUnitHa.setOnClickListener(v -> { selectedUnit = AreaUnit.HECTARES; refreshToggles(); recalculate(); });
        chipUnitAc.setOnClickListener(v -> { selectedUnit = AreaUnit.ACRES; refreshToggles(); recalculate(); });
        chipUnitSqm.setOnClickListener(v -> { selectedUnit = AreaUnit.SQ_METERS; refreshToggles(); recalculate(); });

        chipSoilLow.setOnClickListener(v -> { selectedSoil = SoilFertility.LOW; refreshToggles(); recalculate(); });
        chipSoilMed.setOnClickListener(v -> { selectedSoil = SoilFertility.MEDIUM; refreshToggles(); recalculate(); });
        chipSoilHigh.setOnClickListener(v -> { selectedSoil = SoilFertility.HIGH; refreshToggles(); recalculate(); });

        chipProgDap.setOnClickListener(v -> { selectedProgram = FertilizerProgram.DAP_MOP_UREA; refreshToggles(); recalculate(); });
        chipProgNpk15.setOnClickListener(v -> { selectedProgram = FertilizerProgram.NPK15_TOPUPS; refreshToggles(); recalculate(); });
        chipProgTsp.setOnClickListener(v -> { selectedProgram = FertilizerProgram.TSP_MOP_UREA; refreshToggles(); recalculate(); });

        FarmToolUiHelper.attachTextWatcher(this::recalculate, etArea, etN, etP, etK, etBagSize);
        refreshToggles();
    }

    private void refreshToggles() {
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

        FertilizerPlan plan = FarmToolsMath.solveNpkProgram(
                area, selectedUnit, n, p, k, selectedProgram, selectedSoil, bagSize, 0.0
        );

        if (plan.totalFertilizerKg <= 0.0) {
            tvHeroTotalKg.setText("—");
            tvHeroBags.setText("0 bags");
            layoutBreakdown.setVisibility(View.GONE);
            lastSummary = "";
            return;
        }

        layoutBreakdown.setVisibility(View.VISIBLE);
        tvHeroTotalKg.setText(FarmToolUiHelper.fmtMassSmart(plan.totalFertilizerKg));
        tvHeroBags.setText(plan.totalBagsRoundedUp + (plan.totalBagsRoundedUp == 1 ? " bag" : " bags"));

        rowCompound.setVisibility(plan.compoundNpk15Kg > 0.01 ? View.VISIBLE : View.GONE);
        tvCompoundVal.setText(fmtLine(plan.compoundNpk15Kg, plan.compoundBags));

        rowPhosphorus.setVisibility(plan.dapOrTspKg > 0.01 ? View.VISIBLE : View.GONE);
        tvPhosphorusLabel.setText(selectedProgram == FertilizerProgram.TSP_MOP_UREA ? "TSP" : "DAP");
        tvPhosphorusVal.setText(fmtLine(plan.dapOrTspKg, plan.phosphorusBags));

        rowMop.setVisibility(plan.mopKg > 0.01 ? View.VISIBLE : View.GONE);
        tvMopVal.setText(fmtLine(plan.mopKg, plan.mopBags));

        rowUrea.setVisibility(plan.ureaKg > 0.01 ? View.VISIBLE : View.GONE);
        tvUreaVal.setText(fmtLine(plan.ureaKg, plan.ureaBags));

        tvBasalKg.setText(FarmToolUiHelper.fmtMassSmart(plan.basalTotalKg));
        tvTop1Kg.setText(FarmToolUiHelper.fmtMassSmart(plan.topDress1UreaKg));
        tvTop2Kg.setText(FarmToolUiHelper.fmtMassSmart(plan.topDress2UreaKg));

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "Fertilizer Plan (%.2f ha)\n", plan.areaHa));
        sb.append("Total: ").append(FarmToolUiHelper.fmtMassSmart(plan.totalFertilizerKg))
                .append(" (").append(plan.totalBagsRoundedUp).append(" bags)\n");
        if (plan.compoundNpk15Kg > 0.01) sb.append("NPK 15-15-15: ").append(fmtLine(plan.compoundNpk15Kg, plan.compoundBags)).append("\n");
        if (plan.dapOrTspKg > 0.01) sb.append(plan.phosphorusSourceLabel).append(": ").append(fmtLine(plan.dapOrTspKg, plan.phosphorusBags)).append("\n");
        if (plan.mopKg > 0.01) sb.append("MOP: ").append(fmtLine(plan.mopKg, plan.mopBags)).append("\n");
        if (plan.ureaKg > 0.01) sb.append("Urea: ").append(fmtLine(plan.ureaKg, plan.ureaBags)).append("\n");
        sb.append("Basal: ").append(FarmToolUiHelper.fmtMassSmart(plan.basalTotalKg))
                .append(" | Top 1: ").append(FarmToolUiHelper.fmtMassSmart(plan.topDress1UreaKg))
                .append(" | Top 2: ").append(FarmToolUiHelper.fmtMassSmart(plan.topDress2UreaKg));
        lastSummary = sb.toString();
    }

    private String fmtLine(double kg, int bags) {
        return String.format(Locale.US, "%s · %d %s",
                FarmToolUiHelper.fmtMassSmart(kg), bags, bags == 1 ? "bag" : "bags");
    }
}
