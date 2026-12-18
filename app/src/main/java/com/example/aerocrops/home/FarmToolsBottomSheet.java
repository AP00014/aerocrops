package com.example.aerocrops.home;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;
import com.example.aerocrops.common.KeyboardInsetsHelper;
import com.example.aerocrops.common.UiUtils;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Interactive light-themed Farm Tools bottom sheet supporting:
 * - Fertilizer Calculator
 * - Pesticide Calculator
 * - Farming Calculator (Plant Spacing, Seed Rate & Area Converter)
 */
public final class FarmToolsBottomSheet {

    public enum ToolType {
        FERTILIZER,
        PESTICIDE,
        FARMING
    }

    private static final class Preset {
        final String label;
        final String v1;
        final String v2;
        final String v3;
        final String v4;

        Preset(String label, String v1, String v2, String v3, String v4) {
            this.label = label;
            this.v1 = v1;
            this.v2 = v2;
            this.v3 = v3;
            this.v4 = v4;
        }
    }

    private FarmToolsBottomSheet() {}

    public static void show(@NonNull Context context, @NonNull ToolType toolType) {
        BottomSheetDialog dialog = new BottomSheetDialog(context, R.style.ThemeOverlay_Aerocrops_BottomSheetDialog);
        View sheet = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_farm_calculator, null);
        dialog.setContentView(sheet);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        View layoutBody = sheet.findViewById(R.id.layoutCalcBody);
        if (layoutBody != null) {
            KeyboardInsetsHelper.bind(sheet, layoutBody);
        }

        dialog.setOnShowListener(di -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        MaterialCardView cardIcon = sheet.findViewById(R.id.cardCalcIconBadge);
        ImageView ivIcon = sheet.findViewById(R.id.ivCalcIcon);
        TextView tvTitle = sheet.findViewById(R.id.tvCalcTitle);
        TextView tvSubtitle = sheet.findViewById(R.id.tvCalcSubtitle);
        View btnClose = sheet.findViewById(R.id.btnCalcClose);

        LinearLayout layoutPresets = sheet.findViewById(R.id.layoutCalcPresets);
        TextView btnUnitHa = sheet.findViewById(R.id.btnUnitHa);
        TextView btnUnitAcres = sheet.findViewById(R.id.btnUnitAcres);
        TextView btnUnitSqM = sheet.findViewById(R.id.btnUnitSqM);

        EditText etArea = sheet.findViewById(R.id.etCalcArea);
        TextView tvLabel1 = sheet.findViewById(R.id.tvLabelInput1);
        EditText et1 = sheet.findViewById(R.id.etCalcInput1);
        TextView tvLabel2 = sheet.findViewById(R.id.tvLabelInput2);
        EditText et2 = sheet.findViewById(R.id.etCalcInput2);
        TextView tvLabel3 = sheet.findViewById(R.id.tvLabelInput3);
        EditText et3 = sheet.findViewById(R.id.etCalcInput3);
        View col4 = sheet.findViewById(R.id.colInput4);
        TextView tvLabel4 = sheet.findViewById(R.id.tvLabelInput4);
        EditText et4 = sheet.findViewById(R.id.etCalcInput4);

        TextView tvPrimaryLabel = sheet.findViewById(R.id.tvResultPrimaryLabel);
        TextView tvPrimaryValue = sheet.findViewById(R.id.tvResultPrimaryValue);
        TextView tvSub1Val = sheet.findViewById(R.id.tvSubMetric1Value);
        TextView tvSub1Lbl = sheet.findViewById(R.id.tvSubMetric1Label);
        TextView tvSub2Val = sheet.findViewById(R.id.tvSubMetric2Value);
        TextView tvSub2Lbl = sheet.findViewById(R.id.tvSubMetric2Label);
        TextView tvSub3Val = sheet.findViewById(R.id.tvSubMetric3Value);
        TextView tvSub3Lbl = sheet.findViewById(R.id.tvSubMetric3Label);
        TextView tvTip = sheet.findViewById(R.id.tvCalcTip);
        View btnCopyContainer = sheet.findViewById(R.id.btnCalcCopyContainer);
        TextView btnCopy = sheet.findViewById(R.id.btnCalcCopyResult);

        if (btnClose != null) btnClose.setOnClickListener(v -> dialog.dismiss());

        final FarmCalculatorMath.AreaUnit[] activeUnit = {FarmCalculatorMath.AreaUnit.HECTARES};
        final String[] latestCopySummary = {""};

        Preset[] presets;
        switch (toolType) {
            case FERTILIZER:
                cardIcon.setCardBackgroundColor(Color.parseColor("#ECFDF5"));
                ivIcon.setImageResource(R.drawable.ic_tool_fertilizer);
                tvTitle.setText("Fertilizer Calculator");
                tvSubtitle.setText("Total dosage, commercial bags & per-plot rate");
                tvLabel1.setText("Target Rate (kg/ha)");
                tvLabel2.setText("Active Nutrient (%)");
                tvLabel3.setText("Bag Size (kg)");
                col4.setVisibility(View.GONE);
                et1.setText("200");
                et2.setText("100");
                et3.setText("50");
                tvPrimaryLabel.setText("TOTAL FERTILIZER NEEDED");
                tvSub1Val.setTextColor(Color.parseColor("#059669"));
                presets = new Preset[]{
                        new Preset("NPK 15-15-15", "200", "100", "50", ""),
                        new Preset("Urea (46% N)", "60", "46", "50", ""),
                        new Preset("DAP (46% P)", "50", "46", "50", ""),
                        new Preset("Organic Compost", "500", "100", "25", "")
                };
                break;

            case PESTICIDE:
                cardIcon.setCardBackgroundColor(Color.parseColor("#FEF3C7"));
                ivIcon.setImageResource(R.drawable.ic_tool_pesticide);
                tvTitle.setText("Pesticide Calculator");
                tvSubtitle.setText("Exact tank mix ratio, water volume & loads");
                tvLabel1.setText("Label Dose (mL / L)");
                tvLabel2.setText("Spray Volume (L/ha)");
                tvLabel3.setText("Tank Size (L)");
                col4.setVisibility(View.GONE);
                et1.setText("2.0");
                et2.setText("200");
                et3.setText("16");
                tvPrimaryLabel.setText("CHEMICAL PER SPRAYER TANK");
                tvSub1Val.setTextColor(Color.parseColor("#D97706"));
                presets = new Preset[]{
                        new Preset("Fungicide 2 mL/L", "2.0", "200", "16", ""),
                        new Preset("Insecticide 1.5 mL/L", "1.5", "200", "16", ""),
                        new Preset("Neem Oil 5 mL/L", "5.0", "250", "16", ""),
                        new Preset("20L Knapsack", "2.5", "200", "20", "")
                };
                break;

            case FARMING:
            default:
                cardIcon.setCardBackgroundColor(Color.parseColor("#EFF6FF"));
                ivIcon.setImageResource(R.drawable.ic_tool_farming);
                tvTitle.setText("Farming Calculator");
                tvSubtitle.setText("Plant population, seed count & area converter");
                tvLabel1.setText("Row Spacing (cm)");
                tvLabel2.setText("Plant Spacing (cm)");
                tvLabel3.setText("Seeds / Hole");
                col4.setVisibility(View.VISIBLE);
                tvLabel4.setText("Germination (%)");
                et1.setText("75");
                et2.setText("25");
                et3.setText("1");
                et4.setText("90");
                tvPrimaryLabel.setText("ESTIMATED PLANT POPULATION");
                tvSub1Val.setTextColor(Color.parseColor("#2563EB"));
                presets = new Preset[]{
                        new Preset("Maize 75×25", "75", "25", "1", "90"),
                        new Preset("Tomato 90×45", "90", "45", "1", "85"),
                        new Preset("Cassava 100×100", "100", "100", "1", "95"),
                        new Preset("Flowers 30×30", "30", "30", "1", "85")
                };
                break;
        }

        NumberFormat intFmt = NumberFormat.getIntegerInstance(Locale.US);

        Runnable recalculate = () -> {
            double area = parseDouble(etArea);
            double v1 = parseDouble(et1);
            double v2 = parseDouble(et2);
            double v3 = parseDouble(et3);
            double v4 = parseDouble(et4);

            if (toolType == ToolType.FERTILIZER) {
                double bagSize = v3 > 0 ? v3 : 50.0;
                FarmCalculatorMath.FertilizerResult r = FarmCalculatorMath.calculateFertilizer(
                        area, activeUnit[0], v1, v2, bagSize
                );
                if (r.totalProductKg < 1.0 && r.totalProductKg > 0) {
                    tvPrimaryValue.setText(String.format(Locale.US, "%.0f g", r.totalProductKg * 1000.0));
                } else {
                    tvPrimaryValue.setText(String.format(Locale.US, "%.1f kg", r.totalProductKg));
                }
                tvSub1Val.setText(r.roundedUpBags + (r.roundedUpBags == 1 ? " bag" : " bags"));
                tvSub1Lbl.setText(String.format(Locale.US, "%.0f kg bags (%.1f)", bagSize, r.exactBags));

                if (r.gramsPer100SqM >= 1000.0) {
                    tvSub2Val.setText(String.format(Locale.US, "%.2f kg", r.gramsPer100SqM / 1000.0));
                } else {
                    tvSub2Val.setText(String.format(Locale.US, "%.0f g", r.gramsPer100SqM));
                }
                tvSub2Lbl.setText("Per 100 m²");

                tvSub3Val.setText(String.format(Locale.US, "%.2f ha", r.areaHa));
                tvSub3Lbl.setText(String.format(Locale.US, "%.2f acres", FarmCalculatorMath.toAcres(area, activeUnit[0])));

                tvTip.setText("Apply onto moist soil in 2 split applications (basal + top-dress) to minimize runoff and root burn.");
                latestCopySummary[0] = String.format(
                        Locale.US,
                        "Fertilizer Estimate (%.2f %s): %.1f kg total (%d × %.0f kg bags), %.0f g per 100 m².",
                        area, activeUnit[0].shortLabel, r.totalProductKg, r.roundedUpBags, bagSize, r.gramsPer100SqM
                );
            } else if (toolType == ToolType.PESTICIDE) {
                FarmCalculatorMath.PesticideResult r = FarmCalculatorMath.calculatePesticide(
                        area, activeUnit[0], v1, v2, v3
                );
                tvPrimaryValue.setText(String.format(Locale.US, "%.0f mL / tank", r.chemicalPerTankMl));

                tvSub1Val.setText(r.roundedUpTanks + (r.roundedUpTanks == 1 ? " load" : " loads"));
                tvSub1Lbl.setText(String.format(Locale.US, "%.0f L tanks (%.1f)", v3, r.exactTanks));

                if (r.totalChemicalMl >= 1000.0) {
                    tvSub2Val.setText(String.format(Locale.US, "%.2f L", r.totalChemicalMl / 1000.0));
                } else {
                    tvSub2Val.setText(String.format(Locale.US, "%.0f mL", r.totalChemicalMl));
                }
                tvSub2Lbl.setText("Total chemical");

                tvSub3Val.setText(String.format(Locale.US, "%.0f L", r.totalWaterLiters));
                tvSub3Lbl.setText("Total water");

                tvTip.setText("Fill tank half with clean water first, add measured product, then top up. Spray early morning in calm wind.");
                latestCopySummary[0] = String.format(
                        Locale.US,
                        "Spray Mix (%.2f %s): %.0f mL per %.0f L tank • %.0f mL chemical total • %.0f L water (%d loads).",
                        area, activeUnit[0].shortLabel, r.chemicalPerTankMl, v3, r.totalChemicalMl, r.totalWaterLiters, r.roundedUpTanks
                );
            } else {
                int seedsPerHole = Math.max(1, (int) Math.round(v3));
                FarmCalculatorMath.FarmingResult r = FarmCalculatorMath.calculateFarming(
                        area, activeUnit[0], v1, v2, seedsPerHole, v4
                );
                tvPrimaryValue.setText(intFmt.format(r.plantPopulation) + " plants");

                tvSub1Val.setText(intFmt.format(r.seedsRequired));
                tvSub1Lbl.setText("Seeds needed");

                tvSub2Val.setText(String.format(Locale.US, "%.1f / m²", r.plantsPerSqMeter));
                tvSub2Lbl.setText("Stand density");

                tvSub3Val.setText(String.format(Locale.US, "%.2f ac", r.areaAcres));
                tvSub3Lbl.setText(String.format(Locale.US, "%s m²", intFmt.format(Math.round(r.areaSqMeters))));

                tvTip.setText("Seed total includes buffer for expected germination rate so your final field stand stays uniform.");
                latestCopySummary[0] = String.format(
                        Locale.US,
                        "Farming Plan (%.2f %s = %.2f ac / %s m²): %s plants, %s seeds needed (%.1f plants/m²).",
                        area, activeUnit[0].shortLabel, r.areaAcres, intFmt.format(Math.round(r.areaSqMeters)),
                        intFmt.format(r.plantPopulation), intFmt.format(r.seedsRequired), r.plantsPerSqMeter
                );
            }
        };

        Runnable updateUnitButtons = () -> {
            styleUnitButton(btnUnitHa, activeUnit[0] == FarmCalculatorMath.AreaUnit.HECTARES);
            styleUnitButton(btnUnitAcres, activeUnit[0] == FarmCalculatorMath.AreaUnit.ACRES);
            styleUnitButton(btnUnitSqM, activeUnit[0] == FarmCalculatorMath.AreaUnit.SQ_METERS);
            recalculate.run();
        };

        btnUnitHa.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            activeUnit[0] = FarmCalculatorMath.AreaUnit.HECTARES;
            updateUnitButtons.run();
        });
        btnUnitAcres.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            activeUnit[0] = FarmCalculatorMath.AreaUnit.ACRES;
            updateUnitButtons.run();
        });
        btnUnitSqM.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            activeUnit[0] = FarmCalculatorMath.AreaUnit.SQ_METERS;
            updateUnitButtons.run();
        });

        // Render preset chips
        int padH = UiUtils.dpToPx(context, 12);
        int padV = UiUtils.dpToPx(context, 7);
        int gap = UiUtils.dpToPx(context, 8);
        for (Preset p : presets) {
            TextView chip = new TextView(context);
            chip.setText(p.label);
            chip.setTextColor(Color.parseColor("#334155"));
            chip.setTextSize(12f);
            chip.setBackgroundResource(R.drawable.bg_chat_action_pill);
            chip.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.rightMargin = gap;
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                et1.setText(p.v1);
                et2.setText(p.v2);
                et3.setText(p.v3);
                if (!TextUtils.isEmpty(p.v4)) et4.setText(p.v4);
                recalculate.run();
            });
            layoutPresets.addView(chip);
        }

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recalculate.run();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        };
        etArea.addTextChangedListener(watcher);
        et1.addTextChangedListener(watcher);
        et2.addTextChangedListener(watcher);
        et3.addTextChangedListener(watcher);
        et4.addTextChangedListener(watcher);

        View copyTarget = btnCopyContainer != null ? btnCopyContainer : btnCopy;
        if (copyTarget != null && btnCopy != null) {
            copyTarget.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && !TextUtils.isEmpty(latestCopySummary[0])) {
                    cm.setPrimaryClip(ClipData.newPlainText("AeroCrop Calculator", latestCopySummary[0]));
                    btnCopy.setText("Copied");
                    btnCopy.setTextColor(Color.parseColor("#059669"));
                    btnCopy.postDelayed(() -> {
                        btnCopy.setText("Copy");
                        btnCopy.setTextColor(Color.parseColor("#475569"));
                    }, 1400L);
                }
            });
        }

        updateUnitButtons.run();
        dialog.show();
    }

    private static void styleUnitButton(@NonNull TextView tv, boolean active) {
        if (active) {
            tv.setBackgroundResource(R.drawable.bg_chat_action_pill);
            tv.setTextColor(Color.parseColor("#059669"));
            tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        } else {
            tv.setBackground(null);
            tv.setTextColor(Color.parseColor("#64748B"));
            tv.setTypeface(null, android.graphics.Typeface.NORMAL);
        }
    }

    private static double parseDouble(@NonNull EditText et) {
        if (et.getText() == null) return 0.0;
        String raw = et.getText().toString().trim();
        if (raw.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
