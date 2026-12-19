package com.example.aerocrops.tools;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;

import androidx.annotation.NonNull;

import com.example.aerocrops.R;

/**
 * Conversational AI Fertilizer Calculator styled after clean modern AI assistants.
 * Farmers type or speak their crop, area, and fertilizer; AI computes exact kg, bags,
 * and split timing with step-by-step working hidden unless expanded.
 */
public class FertilizerCalculatorActivity extends BaseAiCalculatorActivity {

    public static void launch(@NonNull Context context) {
        context.startActivity(new Intent(context, FertilizerCalculatorActivity.class));
    }

    @NonNull
    @Override
    protected ToolConfig getToolConfig() {
        return new ToolConfig(
                "fertilizer",
                "Fertilizer",
                "What are we\nfertilizing today?",
                "Ask Fertilizer AI",
                new String[]{
                        "2 acres of maize with DAP and Urea",
                        "50 kg NPK bags for 1 ha of tomatoes",
                        "Fertilizer plan for half an acre of rice"
                },
                Color.parseColor("#059669"),
                Color.parseColor("#ECFDF5"),
                Color.parseColor("#065F46"),
                R.drawable.bg_calc_glow_fertilizer
        );
    }
}
