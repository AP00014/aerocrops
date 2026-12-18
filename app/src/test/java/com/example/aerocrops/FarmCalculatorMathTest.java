package com.example.aerocrops;

import com.example.aerocrops.home.FarmCalculatorMath;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FarmCalculatorMathTest {

    @Test
    public void fertilizerCalculator_computesTotalProductAndBags() {
        // 2 ha * 60 kg N/ha with 46% Urea => ~260.87 kg => 6 x 50 kg bags
        FarmCalculatorMath.FertilizerResult r = FarmCalculatorMath.calculateFertilizer(
                2.0,
                FarmCalculatorMath.AreaUnit.HECTARES,
                60.0,
                46.0,
                50.0
        );
        assertEquals(2.0, r.areaHa, 0.001);
        assertEquals(260.87, r.totalProductKg, 0.05);
        assertEquals(6, r.roundedUpBags);
    }

    @Test
    public void pesticideCalculator_computesTankMixAndLoads() {
        // 1 ha * 200 L/ha = 200 L water; 2 mL/L => 400 mL total, 32 mL per 16 L tank, 13 loads
        FarmCalculatorMath.PesticideResult r = FarmCalculatorMath.calculatePesticide(
                1.0,
                FarmCalculatorMath.AreaUnit.HECTARES,
                2.0,
                200.0,
                16.0
        );
        assertEquals(200.0, r.totalWaterLiters, 0.01);
        assertEquals(400.0, r.totalChemicalMl, 0.01);
        assertEquals(32.0, r.chemicalPerTankMl, 0.01);
        assertEquals(13, r.roundedUpTanks);
    }

    @Test
    public void farmingCalculator_computesPlantPopulationAndGerminationBufferedSeeds() {
        // 1000 m² at 50cm x 50cm (0.25 m²/plant) => 4000 plants; 1 seed/hole @ 80% germ => 5000 seeds
        FarmCalculatorMath.FarmingResult r = FarmCalculatorMath.calculateFarming(
                1000.0,
                FarmCalculatorMath.AreaUnit.SQ_METERS,
                50.0,
                50.0,
                1,
                80.0
        );
        assertEquals(0.1, r.areaHa, 0.0001);
        assertEquals(4000L, r.plantPopulation);
        assertEquals(5000L, r.seedsRequired);
        assertEquals(4.0, r.plantsPerSqMeter, 0.001);
    }
}
