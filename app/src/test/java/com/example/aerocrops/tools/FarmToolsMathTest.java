package com.example.aerocrops.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.aerocrops.home.FarmCalculatorMath.AreaUnit;
import com.example.aerocrops.tools.FarmToolsMath.DosageMode;
import com.example.aerocrops.tools.FarmToolsMath.FarmingPlan;
import com.example.aerocrops.tools.FarmToolsMath.FertilizerPlan;
import com.example.aerocrops.tools.FarmToolsMath.FertilizerProgram;
import com.example.aerocrops.tools.FarmToolsMath.FormulationType;
import com.example.aerocrops.tools.FarmToolsMath.PesticidePlan;
import com.example.aerocrops.tools.FarmToolsMath.PlantingPattern;
import com.example.aerocrops.tools.FarmToolsMath.SoilFertility;

import org.junit.Test;

public class FarmToolsMathTest {

    @Test
    public void solveNpkProgram_faoDapMopUreaSequence_exactBackSubstitution() {
        // Classic FAO example: 100-60-40 kg/ha on 1 ha
        // DAP = 60 / 0.46 = 130.4348 kg (supplies 23.4783 kg N)
        // MOP = 40 / 0.60 = 66.6667 kg
        // Remaining N = 100 - 23.4783 = 76.5217 kg -> Urea = 76.5217 / 0.46 = 166.3516 kg
        FertilizerPlan plan = FarmToolsMath.solveNpkProgram(
                1.0, AreaUnit.HECTARES,
                100, 60, 40,
                FertilizerProgram.DAP_MOP_UREA,
                SoilFertility.MEDIUM,
                50.0, 40.0
        );

        assertEquals(130.43, plan.dapOrTspKg, 0.05);
        assertEquals(66.67, plan.mopKg, 0.05);
        assertEquals(166.35, plan.ureaKg, 0.05);
        assertEquals(23.48, plan.nitrogenCreditFromDapKgHa, 0.05);
        assertFalse(plan.hasNitrogenSurplusFromPhosphorusSource);

        // Elemental verification: 100 kg N, 60*0.4364 = 26.184 kg P, 40*0.8301 = 33.204 kg K
        assertEquals(100.0, plan.totalElementalNKg, 0.1);
        assertEquals(26.18, plan.totalElementalPKg, 0.05);
        assertEquals(33.20, plan.totalElementalKKg, 0.05);

        // Split schedule sum must equal total fertilizer kg
        assertEquals(plan.totalFertilizerKg, plan.basalTotalKg + plan.topDress1UreaKg + plan.topDress2UreaKg, 0.01);
        assertEquals(3, plan.phosphorusBags);
        assertEquals(2, plan.mopBags);
        assertEquals(4, plan.ureaBags);
        assertEquals(9, plan.totalBagsRoundedUp);
        assertEquals(360.0, plan.estimatedTotalCost, 0.01);
    }

    @Test
    public void solveNpkProgram_npk15CompoundBlend_noOverApplication() {
        // Target 120-60-60: limiting = 60 -> 400 kg NPK 15-15-15 covers 60-60-60;
        // Remaining = 60-0-0 -> 130.43 kg Urea; 0 DAP, 0 MOP
        FertilizerPlan plan = FarmToolsMath.solveNpkProgram(
                1.0, AreaUnit.HECTARES,
                120, 60, 60,
                FertilizerProgram.NPK15_TOPUPS,
                SoilFertility.MEDIUM,
                50.0, 0.0
        );
        assertEquals(400.0, plan.compoundNpk15Kg, 0.05);
        assertEquals(0.0, plan.dapOrTspKg, 0.01);
        assertEquals(0.0, plan.mopKg, 0.01);
        assertEquals(130.43, plan.ureaKg, 0.05);
    }

    @Test
    public void solveNpkProgram_dapNitrogenSurplusFlaggedWhenNLow() {
        FertilizerPlan plan = FarmToolsMath.solveNpkProgram(
                1.0, AreaUnit.HECTARES,
                10, 100, 0,
                FertilizerProgram.DAP_MOP_UREA,
                SoilFertility.MEDIUM,
                50.0, 0.0
        );
        assertTrue(plan.hasNitrogenSurplusFromPhosphorusSource);
        assertEquals(0.0, plan.ureaKg, 0.001);
    }

    @Test
    public void calibrateSprayVolume_universityExtensionFormula() {
        // Q = 1.2 L/min, v = 4.0 km/h, w = 0.9 m -> (600 * 1.2) / (4.0 * 0.9) = 720 / 3.6 = 200.0 L/ha
        double lHa = FarmToolsMath.calibrateSprayVolumeLPerHa(1.2, 4.0, 0.9);
        assertEquals(200.0, lHa, 0.001);
    }

    @Test
    public void calculatePesticidePlan_activeIngredientWpAndPartialLastTank() {
        // 1.5 kg a.i./ha = 1500 g a.i./ha using 75% WP -> 2.0 kg/ha product
        // On 1.0 ha at 200 L/ha water with 16 L knapsack:
        // Total water = 200 L -> 12 full tanks (192 L) + 1 partial tank (8 L)
        // Mix rate = 2000 g / 200 L = 10 g/L -> 160 g per full tank, 80 g for partial 8 L tank!
        PesticidePlan plan = FarmToolsMath.calculatePesticidePlan(
                1.0, AreaUnit.HECTARES,
                DosageMode.ACTIVE_INGREDIENT,
                FormulationType.DRY_WP_WG,
                1500.0, 75.0,
                200.0, 16.0
        );

        assertEquals(2.0, plan.productRatePerHaBulk, 0.001);
        assertEquals(2000.0, plan.totalProductSmallUnits, 0.01);
        assertEquals(12, plan.fullTankCount);
        assertEquals(8.0, plan.partialTankWaterLiters, 0.01);
        assertEquals(13, plan.totalTankLoads);
        assertEquals(160.0, plan.productPerFullTankSmall, 0.01);
        assertEquals(80.0, plan.productForPartialTankSmall, 0.01);
        assertEquals(10000.0, plan.concentrationPpm, 0.1);
        assertEquals(2, plan.commercialPacksNeeded);
    }

    @Test
    public void calculateFarmingPlan_rectangularAndTriangularPackingAndPlsSeedMass() {
        // Maize: 1 ha, 75 x 25 cm -> 10,000 / (0.75 * 0.25) = 53,333 stands
        // Germ 90%, Purity 100%, Field loss 0% -> PLS 90%, Seeds = ceil(53333 / 0.9) = 59,259
        // TKW 300g -> 59,259 * 300 / 1,000,000 = 17.7777 kg
        FarmingPlan rect = FarmToolsMath.calculateFarmingPlan(
                1.0, AreaUnit.HECTARES,
                PlantingPattern.RECTANGULAR,
                75.0, 25.0, 1,
                90.0, 100.0, 0.0,
                300.0, 0.0, 6.5
        );
        assertEquals(53333L, rect.plantStands);
        assertEquals(90.0, rect.pureLiveSeedPct, 0.01);
        assertEquals(17.78, rect.seedMassKg, 0.05);
        assertEquals(13333.3, rect.totalRowLengthMeters, 1.0);
        assertEquals(6.5, rect.expectedYieldTons, 0.01);

        // Triangular 100 cm vs Square 100 cm: 10,000 stands vs 11,547 stands (+15.47%)
        FarmingPlan tri = FarmToolsMath.calculateFarmingPlan(
                1.0, AreaUnit.HECTARES,
                PlantingPattern.TRIANGULAR,
                100.0, 100.0, 1,
                100.0, 100.0, 0.0,
                0.0, 0.0, 22.0
        );
        assertEquals(11547L, tri.plantStands);
        assertEquals(15.47, tri.triangularGainPercent, 0.05);
    }

    @Test
    public void zeroOrNegativeInputs_neverProduceNaN() {
        FertilizerPlan fp = FarmToolsMath.solveNpkProgram(
                0, AreaUnit.HECTARES, 120, 60, 40,
                FertilizerProgram.DAP_MOP_UREA, SoilFertility.MEDIUM, 50, 0
        );
        assertEquals(0.0, fp.totalFertilizerKg, 0.001);

        PesticidePlan pp = FarmToolsMath.calculatePesticidePlan(
                -1, AreaUnit.ACRES, DosageMode.ML_PER_LITER, FormulationType.LIQUID_EC_SC,
                2.0, 0, 200, 16
        );
        assertEquals(0.0, pp.totalWaterLiters, 0.001);

        FarmingPlan gp = FarmToolsMath.calculateFarmingPlan(
                0, AreaUnit.SQ_METERS, PlantingPattern.RECTANGULAR,
                75, 25, 1, 90, 98, 5, 300, 0, 5
        );
        assertEquals(0L, gp.plantStands);
    }
}
