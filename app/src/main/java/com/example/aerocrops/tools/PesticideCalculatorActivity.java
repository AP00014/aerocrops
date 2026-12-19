package com.example.aerocrops.tools;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;

/**
 * Conversational AI Pesticide Tank-Mix Calculator.
 * Farmers type or speak their field size, sprayer tank, and dose rate; AI computes
 * per-tank dosage, tank loads, and total chemical with hidden expandable working.
 */
public class PesticideCalculatorActivity extends BaseAiCalculatorActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, PesticideCalculatorActivity.class));
    }

    @NonNull
    @Override
    protected ToolConfig getToolConfig() {
        return new ToolConfig(
                "pesticide",
                "Pesticide",
                "What are we\nspraying today?",
                "Ask Pesticide AI",
                new String[]{
                        "1.5 acres tomato, 2 ml/L in 16 L knapsack",
                        "500 ml/ha rate in 20 L tank for 3 acres",
                        "Fungicide at 2.5 g/L for 2 acres potato"
                },
                Color.parseColor("#D97706"),
                Color.parseColor("#FEF3C7"),
                Color.parseColor("#92400E"),
                R.drawable.bg_calc_glow_pesticide
        );
    }
}
