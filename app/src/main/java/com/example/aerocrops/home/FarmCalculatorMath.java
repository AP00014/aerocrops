package com.example.aerocrops.home;

import androidx.annotation.NonNull;

/**
 * Pure agronomic calculation engine powering the Home Farm Tools calculators:
 * 1. Fertilizer Calculator (area unit conversion, product kg, bags, small-plot grams)
 * 2. Pesticide Calculator (knapsack tank loads, mL per tank, total chemical & water volume)
 * 3. Farming Calculator (plant population from row x plant spacing, germination-adjusted seed count, area conversion)
 */
public final class FarmCalculatorMath {

    public enum AreaUnit {
        HECTARES("ha"),
        ACRES("ac"),
        SQ_METERS("m²");

        public final String shortLabel;

        AreaUnit(String shortLabel) {
            this.shortLabel = shortLabel;
        }
    }

    public static final double SQ_METERS_PER_HECTARE = 10000.0;
    public static final double SQ_METERS_PER_ACRE = 4046.8564224;

    private FarmCalculatorMath() {}

    public static double toHectares(double area, @NonNull AreaUnit unit) {
        if (area <= 0 || Double.isNaN(area) || Double.isInfinite(area)) return 0.0;
        switch (unit) {
            case ACRES:
                return (area * SQ_METERS_PER_ACRE) / SQ_METERS_PER_HECTARE;
            case SQ_METERS:
                return area / SQ_METERS_PER_HECTARE;
            case HECTARES:
            default:
                return area;
        }
    }

    public static double toSquareMeters(double area, @NonNull AreaUnit unit) {
        return toHectares(area, unit) * SQ_METERS_PER_HECTARE;
    }

    public static double toAcres(double area, @NonNull AreaUnit unit) {
        return toSquareMeters(area, unit) / SQ_METERS_PER_ACRE;
    }

    public static final class FertilizerResult {
        public final double areaHa;
        public final double totalProductKg;
        public final double productPerHectareKg;
        public final double gramsPer100SqM;
        public final double exactBags;
        public final int roundedUpBags;

        public FertilizerResult(
                double areaHa,
                double totalProductKg,
                double productPerHectareKg,
                double gramsPer100SqM,
                double exactBags,
                int roundedUpBags
        ) {
            this.areaHa = areaHa;
            this.totalProductKg = totalProductKg;
            this.productPerHectareKg = productPerHectareKg;
            this.gramsPer100SqM = gramsPer100SqM;
            this.exactBags = exactBags;
            this.roundedUpBags = roundedUpBags;
        }
    }

    /**
     * Computes fertilizer product required.
     *
     * @param area              field area in the selected unit
     * @param unit              area unit (ha, acres, m²)
     * @param targetRateKgPerHa target nutrient or product application rate (kg/ha)
     * @param nutrientPercent   percentage of active nutrient in product (use 100 for direct product rate, 46 for Urea)
     * @param bagSizeKg         commercial bag weight in kg (e.g. 50)
     */
    @NonNull
    public static FertilizerResult calculateFertilizer(
            double area,
            @NonNull AreaUnit unit,
            double targetRateKgPerHa,
            double nutrientPercent,
            double bagSizeKg
    ) {
        double areaHa = toHectares(area, unit);
        if (areaHa <= 0 || targetRateKgPerHa <= 0 || nutrientPercent <= 0) {
            return new FertilizerResult(areaHa, 0, 0, 0, 0, 0);
        }
        double safePct = Math.min(100.0, nutrientPercent);
        double productPerHa = targetRateKgPerHa * (100.0 / safePct);
        double totalKg = productPerHa * areaHa;
        double gramsPer100SqM = (productPerHa * 1000.0) / 100.0; // 1 ha = 100 blocks of 100m²
        double safeBag = bagSizeKg > 0 ? bagSizeKg : 50.0;
        double exactBags = totalKg / safeBag;
        int roundedBags = totalKg > 0 ? (int) Math.ceil(exactBags) : 0;

        return new FertilizerResult(areaHa, totalKg, productPerHa, gramsPer100SqM, exactBags, roundedBags);
    }

    public static final class PesticideResult {
        public final double areaHa;
        public final double totalWaterLiters;
        public final double totalChemicalMl;
        public final double chemicalPerTankMl;
        public final double exactTanks;
        public final int roundedUpTanks;

        public PesticideResult(
                double areaHa,
                double totalWaterLiters,
                double totalChemicalMl,
                double chemicalPerTankMl,
                double exactTanks,
                int roundedUpTanks
        ) {
            this.areaHa = areaHa;
            this.totalWaterLiters = totalWaterLiters;
            this.totalChemicalMl = totalChemicalMl;
            this.chemicalPerTankMl = chemicalPerTankMl;
            this.exactTanks = exactTanks;
            this.roundedUpTanks = roundedUpTanks;
        }
    }

    /**
     * Computes sprayer tank mix amounts.
     *
     * @param area               target area in the selected unit
     * @param unit               area unit
     * @param dosageMlPerLiter   label concentration in mL of product per liter of water (e.g. 2.0 mL/L)
     * @param waterLitersPerHa   carrier spray volume per hectare (standard knapsack ~200 L/ha)
     * @param tankCapacityLiters sprayer tank volume in liters (e.g. 16 L or 20 L)
     */
    @NonNull
    public static PesticideResult calculatePesticide(
            double area,
            @NonNull AreaUnit unit,
            double dosageMlPerLiter,
            double waterLitersPerHa,
            double tankCapacityLiters
    ) {
        double areaHa = toHectares(area, unit);
        if (areaHa <= 0 || dosageMlPerLiter <= 0 || waterLitersPerHa <= 0 || tankCapacityLiters <= 0) {
            return new PesticideResult(areaHa, 0, 0, 0, 0, 0);
        }
        double totalWater = areaHa * waterLitersPerHa;
        double totalChemMl = totalWater * dosageMlPerLiter;
        double chemPerTankMl = tankCapacityLiters * dosageMlPerLiter;
        double exactTanks = totalWater / tankCapacityLiters;
        int roundedTanks = totalWater > 0 ? (int) Math.ceil(exactTanks) : 0;

        return new PesticideResult(areaHa, totalWater, totalChemMl, chemPerTankMl, exactTanks, roundedTanks);
    }

    public static final class FarmingResult {
        public final double areaHa;
        public final double areaAcres;
        public final double areaSqMeters;
        public final long plantPopulation;
        public final long seedsRequired;
        public final double plantsPerSqMeter;

        public FarmingResult(
                double areaHa,
                double areaAcres,
                double areaSqMeters,
                long plantPopulation,
                long seedsRequired,
                double plantsPerSqMeter
        ) {
            this.areaHa = areaHa;
            this.areaAcres = areaAcres;
            this.areaSqMeters = areaSqMeters;
            this.plantPopulation = plantPopulation;
            this.seedsRequired = seedsRequired;
            this.plantsPerSqMeter = plantsPerSqMeter;
        }
    }

    /**
     * Computes plant stand population, germination-adjusted seed count, and exact area equivalents.
     *
     * @param area               field/bed area
     * @param unit               area unit
     * @param rowSpacingCm       distance between rows in cm
     * @param plantSpacingCm     distance between plants in a row in cm
     * @param seedsPerHole       number of seeds sown per stand/hole
     * @param germinationPercent expected germination percentage (1..100)
     */
    @NonNull
    public static FarmingResult calculateFarming(
            double area,
            @NonNull AreaUnit unit,
            double rowSpacingCm,
            double plantSpacingCm,
            int seedsPerHole,
            double germinationPercent
    ) {
        double areaHa = toHectares(area, unit);
        double areaSqM = toSquareMeters(area, unit);
        double areaAc = toAcres(area, unit);
        if (areaSqM <= 0 || rowSpacingCm <= 0 || plantSpacingCm <= 0) {
            return new FarmingResult(areaHa, areaAc, areaSqM, 0, 0, 0);
        }

        double spacingSqM = (rowSpacingCm / 100.0) * (plantSpacingCm / 100.0);
        double plantsPerSqM = 1.0 / spacingSqM;
        long stands = Math.round(areaSqM / spacingSqM);
        int safeSeedsPerHole = Math.max(1, seedsPerHole);
        double safeGerm = Math.max(10.0, Math.min(100.0, germinationPercent > 0 ? germinationPercent : 90.0));
        long seedsNeeded = (long) Math.ceil((stands * (double) safeSeedsPerHole) * (100.0 / safeGerm));

        return new FarmingResult(areaHa, areaAc, areaSqM, stands, seedsNeeded, plantsPerSqM);
    }
}
