package com.example.aerocrops.tools;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;

/**
 * Conversational AI Farming Calculator.
 * Handles spacing, plant counts, seed weight, cuttings, area conversion, and yield estimates
 * from a plain prompt or voice note, with hidden expandable step-by-step working.
 */
public class FarmingCalculatorActivity extends BaseAiCalculatorActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, FarmingCalculatorActivity.class));
    }

    @NonNull
    @Override
    protected ToolConfig getToolConfig() {
        return new ToolConfig(
                "farming",
                "Farming",
                "What should we\ncalculate today?",
                "Ask Farming AI",
                new String[]{
                        "Maize plants & seed for 3 acres at 75×25 cm",
                        "Cassava cuttings for 2 ha at 1 m × 1 m",
                        "Convert 4.5 acres to hectares & tomato yield"
                },
                Color.parseColor("#2563EB"),
                Color.parseColor("#E0F2FE"),
                Color.parseColor("#1E40AF"),
                R.drawable.bg_calc_glow_farming
        );
    }
}
