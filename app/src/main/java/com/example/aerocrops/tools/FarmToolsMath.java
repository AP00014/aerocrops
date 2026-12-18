package com.example.aerocrops.tools;

import androidx.annotation.NonNull;

import com.example.aerocrops.home.FarmCalculatorMath.AreaUnit;

/**
 * High-precision agronomic mathematics engine for AeroCrop Farm Tools:
 * 1. Fertilizer NPK Linear Algebra Solver (FAO P -> K -> N sequence, compound blend solver,
 *    elemental P/K oxide conversions, split basal/top-dress schedule, 50 kg bag & cost math).
 * 2. Pesticide Sprayer Calibration & Tank-Mix Solver (SI nozzle calibration L/ha = 600*Q/(v*w),
 *    mL/L, product/ha, and active-ingredient g a.i./ha modes, full-tank vs. partial-last-tank split,
 *    ppm & % concentration).
 * 3. Precision Farming Geometry, Pure Live Seed (PLS), TKW Seed Mass, Drip/Row Length,
 *    Multi-Unit Area Converter, and Harvest Yield Estimator.
 */
public final class FarmToolsMath {

    public static final double SQ_METERS_PER_HECTARE = 10000.0;
    public static final double SQ_METERS_PER_ACRE = 4046.8564224;
    /** Standard 50 x 100 ft agricultural/residential plot = 5,000 sq ft = 464.5152 m². */
    public static final double SQ_METERS_PER_STD_PLOT = 464.5152;
    public static final double SQ_METERS_PER_SQ_KM = 1_000_000.0;

    /** Exact oxide-to-elemental conversion constants (FAO / Virginia Tech Extension). */
    public static final double P2O5_TO_ELEMENTAL_P = 0.4364;
    public static final double K2O_TO_ELEMENTAL_K = 0.8301;

    /** Exact hexagonal / equilateral-triangular packing constant: sin(60°) = √3 / 2. */
    public static final double TRIANGULAR_PACKING_FACTOR = Math.sqrt(3.0) / 2.0;

    private FarmToolsMath() {}

    public static double sanitizePositive(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
            return 0.0;
        }
        return value;
    }

    public static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    public static double toHectares(double area, @NonNull AreaUnit unit) {
        double safe = sanitizePositive(area);
        if (safe <= 0.0) return 0.0;
        switch (unit) {
            case ACRES:
                return (safe * SQ_METERS_PER_ACRE) / SQ_METERS_PER_HECTARE;
            case SQ_METERS:
                return safe / SQ_METERS_PER_HECTARE;
            case HECTARES:
            default:
                return safe;
        }
    }

    public static double toSquareMeters(double area, @NonNull AreaUnit unit) {
        return toHectares(area, unit) * SQ_METERS_PER_HECTARE;
    }

    public static double toAcres(double area, @NonNull AreaUnit unit) {
        return toSquareMeters(area, unit) / SQ_METERS_PER_ACRE;
    }

    public static double toStandardPlots(double area, @NonNull AreaUnit unit) {
        return toSquareMeters(area, unit) / SQ_METERS_PER_STD_PLOT;
    }

    // ═════════════════════════════════════════════════════════════════════════
    // 1. FERTILIZER LINEAR ALGEBRA & SPLIT-SCHEDULE ENGINE
    // ═════════════════════════════════════════════════════════════════════════

    public enum FertilizerProgram {
        /** DAP (18-46-0) + MOP (0-0-60) + Urea (46-0-0). FAO standard sequence: P -> K -> N. */
        DAP_MOP_UREA("DAP + MOP + Urea", "18-46-0 · 0-0-60 · 46-0-0"),
        /** NPK 15-15-15 compound base + Urea (46-0-0) + DAP (18-46-0) + MOP (0-0-60) top-up. */
        NPK15_TOPUPS("NPK 15-15-15 + Top-up", "15-15-15 base + Urea/DAP/MOP"),
        /** TSP (0-46-0) + MOP (0-0-60) + Urea (46-0-0). Orthogonal straight fertilizers. */
        TSP_MOP_UREA("TSP + MOP + Urea", "0-46-0 · 0-0-60 · 46-0-0");

        public final String title;
        public final String gradeSummary;

        FertilizerProgram(String title, String gradeSummary) {
            this.title = title;
            this.gradeSummary = gradeSummary;
        }
    }

    public enum SoilFertility {
        LOW("Low Soil", 1.20),
        MEDIUM("Medium", 1.00),
        HIGH("Rich Soil", 0.80);

        public final String label;
        public final double multiplier;

        SoilFertility(String label, double multiplier) {
            this.label = label;
            this.multiplier = multiplier;
        }
    }

    public static final class CropFertilizerPreset {
        public final String name;
        public final double nKgHa;
        public final double p2o5KgHa;
        public final double k2oKgHa;
        public final double basalNFraction;
        public final String agronomicNote;

        public CropFertilizerPreset(
                String name,
                double nKgHa,
                double p2o5KgHa,
                double k2oKgHa,
                double basalNFraction,
                String agronomicNote
        ) {
            this.name = name;
            this.nKgHa = nKgHa;
            this.p2o5KgHa = p2o5KgHa;
            this.k2oKgHa = k2oKgHa;
            this.basalNFraction = basalNFraction;
            this.agronomicNote = agronomicNote;
        }
    }

    public static final CropFertilizerPreset[] CROP_FERTILIZER_PRESETS = new CropFertilizerPreset[]{
            new CropFertilizerPreset("Maize", 120, 60, 40, 0.35,
                    "Apply all P & K plus 1/3 N at planting; split remaining Urea at knee-high (3–4 WAP) and tasseling (6–7 WAP)."),
            new CropFertilizerPreset("Rice", 100, 50, 50, 0.35,
                    "Incorporate basal dose before transplanting; top-dress Urea at active tillering and panicle initiation into shallow water."),
            new CropFertilizerPreset("Tomato", 140, 80, 120, 0.30,
                    "High potassium drives fruit firmness and Brix; avoid excess late N which causes blossom-end rot and rank foliage."),
            new CropFertilizerPreset("Pepper", 100, 60, 100, 0.30,
                    "Side-dress after transplant establishment and again at first fruit set; keep fertilizer 8–10 cm from stems."),
            new CropFertilizerPreset("Onion", 110, 70, 80, 0.35,
                    "Stop nitrogen top-dressing 4 weeks before harvest so bulbs cure tightly without thick necks."),
            new CropFertilizerPreset("Cassava", 75, 40, 100, 0.40,
                    "Potassium is the dominant nutrient for tuber starch bulking; apply basal at 4 WAP and top-dress at 10–12 WAP.")
    };

    public static final class FertilizerPlan {
        public final double areaHa;
        public final FertilizerProgram program;
        public final SoilFertility soilFertility;

        // Adjusted target nutrient rates (kg/ha)
        public final double targetNKgHa;
        public final double targetP2O5KgHa;
        public final double targetK2OKgHa;

        // Elemental nutrients delivered for the entire field (kg)
        public final double totalElementalNKg;
        public final double totalElementalPKg;
        public final double totalElementalKKg;

        // Solved product quantities for the entire field (kg)
        public final double compoundNpk15Kg;
        public final double dapOrTspKg;
        public final String phosphorusSourceLabel;
        public final double mopKg;
        public final double ureaKg;
        public final double totalFertilizerKg;

        // Per-hectare & small-plot metrics
        public final double totalFertilizerKgPerHa;
        public final double totalGramsPer100SqM;

        // Bag counts
        public final double bagSizeKg;
        public final int totalBagsRoundedUp;
        public final double exactTotalBags;
        public final int compoundBags;
        public final int phosphorusBags;
        public final int mopBags;
        public final int ureaBags;

        // Split application schedule (total field kg)
        public final double basalTotalKg;
        public final double basalUreaKg;
        public final double topDress1UreaKg;
        public final double topDress2UreaKg;

        // Budget & diagnostics
        public final double estimatedTotalCost;
        public final double nitrogenCreditFromDapKgHa;
        public final boolean hasNitrogenSurplusFromPhosphorusSource;

        public FertilizerPlan(
                double areaHa,
                FertilizerProgram program,
                SoilFertility soilFertility,
                double targetNKgHa,
                double targetP2O5KgHa,
                double targetK2OKgHa,
                double totalElementalNKg,
                double totalElementalPKg,
                double totalElementalKKg,
                double compoundNpk15Kg,
                double dapOrTspKg,
                String phosphorusSourceLabel,
                double mopKg,
                double ureaKg,
                double totalFertilizerKg,
                double totalFertilizerKgPerHa,
                double totalGramsPer100SqM,
                double bagSizeKg,
                int totalBagsRoundedUp,
                double exactTotalBags,
                int compoundBags,
                int phosphorusBags,
                int mopBags,
                int ureaBags,
                double basalTotalKg,
                double basalUreaKg,
                double topDress1UreaKg,
                double topDress2UreaKg,
                double estimatedTotalCost,
                double nitrogenCreditFromDapKgHa,
                boolean hasNitrogenSurplusFromPhosphorusSource
        ) {
            this.areaHa = areaHa;
            this.program = program;
            this.soilFertility = soilFertility;
            this.targetNKgHa = targetNKgHa;
            this.targetP2O5KgHa = targetP2O5KgHa;
            this.targetK2OKgHa = targetK2OKgHa;
            this.totalElementalNKg = totalElementalNKg;
            this.totalElementalPKg = totalElementalPKg;
            this.totalElementalKKg = totalElementalKKg;
            this.compoundNpk15Kg = compoundNpk15Kg;
            this.dapOrTspKg = dapOrTspKg;
            this.phosphorusSourceLabel = phosphorusSourceLabel;
            this.mopKg = mopKg;
            this.ureaKg = ureaKg;
            this.totalFertilizerKg = totalFertilizerKg;
            this.totalFertilizerKgPerHa = totalFertilizerKgPerHa;
            this.totalGramsPer100SqM = totalGramsPer100SqM;
            this.bagSizeKg = bagSizeKg;
            this.totalBagsRoundedUp = totalBagsRoundedUp;
            this.exactTotalBags = exactTotalBags;
            this.compoundBags = compoundBags;
            this.phosphorusBags = phosphorusBags;
            this.mopBags = mopBags;
            this.ureaBags = ureaBags;
            this.basalTotalKg = basalTotalKg;
            this.basalUreaKg = basalUreaKg;
            this.topDress1UreaKg = topDress1UreaKg;
            this.topDress2UreaKg = topDress2UreaKg;
            this.estimatedTotalCost = estimatedTotalCost;
            this.nitrogenCreditFromDapKgHa = nitrogenCreditFromDapKgHa;
            this.hasNitrogenSurplusFromPhosphorusSource = hasNitrogenSurplusFromPhosphorusSource;
        }
    }

    /**
     * Solves exact commercial fertilizer quantities from N-P₂O₅-K₂O targets using the
     * FAO sequential linear back-substitution method (no nutrient over-application).
     */
    @NonNull
    public static FertilizerPlan solveNpkProgram(
            double area,
            @NonNull AreaUnit unit,
            double baseNKgHa,
            double baseP2O5KgHa,
            double baseK2OKgHa,
            @NonNull FertilizerProgram program,
            @NonNull SoilFertility soilFertility,
            double bagSizeKg,
            double pricePerBag
    ) {
        double areaHa = toHectares(area, unit);
        double safeBag = bagSizeKg > 0 ? bagSizeKg : 50.0;
        double safePrice = sanitizePositive(pricePerBag);

        double nTargetHa = sanitizePositive(baseNKgHa) * soilFertility.multiplier;
        double pTargetHa = sanitizePositive(baseP2O5KgHa) * soilFertility.multiplier;
        double kTargetHa = sanitizePositive(baseK2OKgHa) * soilFertility.multiplier;

        String pLabel = (program == FertilizerProgram.TSP_MOP_UREA) ? "TSP (0-46-0)" : "DAP (18-46-0)";

        if (areaHa <= 0.0 || (nTargetHa <= 0.0 && pTargetHa <= 0.0 && kTargetHa <= 0.0)) {
            return new FertilizerPlan(
                    areaHa, program, soilFertility,
                    nTargetHa, pTargetHa, kTargetHa,
                    0, 0, 0,
                    0, 0, pLabel, 0, 0, 0,
                    0, 0, safeBag, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, false
            );
        }

        double npk15PerHa = 0.0;
        double pSourcePerHa;
        double mopPerHa;
        double ureaPerHa;
        double nCreditDapHa = 0.0;
        boolean nSurplus = false;

        double remN = nTargetHa;
        double remP = pTargetHa;
        double remK = kTargetHa;

        if (program == FertilizerProgram.NPK15_TOPUPS) {
            // Apply NPK 15-15-15 up to the limiting nutrient so nothing is over-applied
            double limiting = Math.min(remN, Math.min(remP, remK));
            if (limiting > 0.0) {
                npk15PerHa = limiting / 0.15;
                remN -= limiting;
                remP -= limiting;
                remK -= limiting;
            }
            // Solve residual P via DAP (18-46-0)
            pSourcePerHa = remP > 0.0 ? (remP / 0.46) : 0.0;
            nCreditDapHa = pSourcePerHa * 0.18;
            if (nCreditDapHa > remN + 1e-6) {
                nSurplus = true;
            }
            remN = Math.max(0.0, remN - nCreditDapHa);
            mopPerHa = remK > 0.0 ? (remK / 0.60) : 0.0;
            ureaPerHa = remN > 0.0 ? (remN / 0.46) : 0.0;
        } else if (program == FertilizerProgram.TSP_MOP_UREA) {
            // Diagonal orthogonal straight fertilizers (0% N in TSP)
            pSourcePerHa = remP > 0.0 ? (remP / 0.46) : 0.0;
            mopPerHa = remK > 0.0 ? (remK / 0.60) : 0.0;
            ureaPerHa = remN > 0.0 ? (remN / 0.46) : 0.0;
        } else {
            // DAP (18-46-0) -> MOP (0-0-60) -> Urea (46-0-0)
            pSourcePerHa = remP > 0.0 ? (remP / 0.46) : 0.0;
            nCreditDapHa = pSourcePerHa * 0.18;
            if (nCreditDapHa > remN + 1e-6) {
                nSurplus = true;
            }
            double remNAfterDap = Math.max(0.0, remN - nCreditDapHa);
            mopPerHa = remK > 0.0 ? (remK / 0.60) : 0.0;
            ureaPerHa = remNAfterDap > 0.0 ? (remNAfterDap / 0.46) : 0.0;
        }

        double npk15Kg = npk15PerHa * areaHa;
        double pSourceKg = pSourcePerHa * areaHa;
        double mopKg = mopPerHa * areaHa;
        double ureaKg = ureaPerHa * areaHa;
        double totalPerHa = npk15PerHa + pSourcePerHa + mopPerHa + ureaPerHa;
        double totalKg = totalPerHa * areaHa;
        double gramsPer100SqM = totalPerHa * 10.0; // (kg/ha * 1000 g/kg) / 100 blocks of 100 m²

        // Delivered elemental nutrients across field (actual applied including any DAP N credit)
        double deliveredNHa = (npk15PerHa * 0.15) + nCreditDapHa + (ureaPerHa * 0.46);
        double deliveredP2O5Ha = (npk15PerHa * 0.15) + (pSourcePerHa * 0.46);
        double deliveredK2OHa = (npk15PerHa * 0.15) + (mopPerHa * 0.60);

        double totalElemN = deliveredNHa * areaHa;
        double totalElemP = deliveredP2O5Ha * P2O5_TO_ELEMENTAL_P * areaHa;
        double totalElemK = deliveredK2OHa * K2O_TO_ELEMENTAL_K * areaHa;

        int compoundBags = npk15Kg > 0.01 ? (int) Math.ceil(npk15Kg / safeBag) : 0;
        int pBags = pSourceKg > 0.01 ? (int) Math.ceil(pSourceKg / safeBag) : 0;
        int mopBags = mopKg > 0.01 ? (int) Math.ceil(mopKg / safeBag) : 0;
        int ureaBags = ureaKg > 0.01 ? (int) Math.ceil(ureaKg / safeBag) : 0;
        double exactBags = totalKg / safeBag;
        int totalBagsPurchase = compoundBags + pBags + mopBags + ureaBags;

        // FAO Split Schedule:
        // Basal: 100% Compound + 100% P source + 100% MOP + 25% of Urea (if DAP/NPK already provides starter N,
        // keep basal Urea at 20% else 35%)
        double basalUreaShare = (npk15Kg > 0.0 || nCreditDapHa > 0.0) ? 0.20 : 0.35;
        double basalUreaKg = ureaKg * basalUreaShare;
        double remainingUreaKg = ureaKg - basalUreaKg;
        double topDress1UreaKg = remainingUreaKg * 0.55;
        double topDress2UreaKg = remainingUreaKg * 0.45;
        double basalTotalKg = npk15Kg + pSourceKg + mopKg + basalUreaKg;

        double totalCost = totalBagsPurchase * safePrice;

        return new FertilizerPlan(
                areaHa, program, soilFertility,
                nTargetHa, pTargetHa, kTargetHa,
                totalElemN, totalElemP, totalElemK,
                npk15Kg, pSourceKg, pLabel, mopKg, ureaKg, totalKg,
                totalPerHa, gramsPer100SqM,
                safeBag, totalBagsPurchase, exactBags,
                compoundBags, pBags, mopBags, ureaBags,
                basalTotalKg, basalUreaKg, topDress1UreaKg, topDress2UreaKg,
                totalCost, nCreditDapHa, nSurplus
        );
    }

    // ═════════════════════════════════════════════════════════════════════════
    // 2. PESTICIDE SPRAYER CALIBRATION & TANK-MIX ENGINE
    // ═════════════════════════════════════════════════════════════════════════

    public enum DosageMode {
        /** Direct label ratio in mL (or g) per liter of water (e.g. 2.0 mL/L). */
        ML_PER_LITER("mL / L Water"),
        /** Label commercial product rate per hectare (e.g. 1.5 L/ha or 1.5 kg/ha). */
        PRODUCT_PER_HA("Product / ha"),
        /** Active ingredient rate (g a.i./ha) divided by formulation strength (g/L or % w/w). */
        ACTIVE_INGREDIENT("Active Ing. (a.i.)");

        public final String label;

        DosageMode(String label) {
            this.label = label;
        }
    }

    public enum FormulationType {
        LIQUID_EC_SC("Liquid (EC/SC)", "mL", "L", "g a.i./L"),
        DRY_WP_WG("Dry (WP/WG)", "g", "kg", "% w/w");

        public final String label;
        public final String smallUnit;
        public final String bulkUnit;
        public final String concentrationUnit;

        FormulationType(String label, String smallUnit, String bulkUnit, String concentrationUnit) {
            this.label = label;
            this.smallUnit = smallUnit;
            this.bulkUnit = bulkUnit;
            this.concentrationUnit = concentrationUnit;
        }
    }

    /**
     * University Extension SI Sprayer Calibration Formula:
     * Spray Volume (L/ha) = (600 * TotalNozzleOutput_L_per_min) / (GroundSpeed_km_per_h * SwathWidth_m)
     */
    public static double calibrateSprayVolumeLPerHa(
            double nozzleFlowLPerMin,
            double groundSpeedKmPerH,
            double swathWidthMeters
    ) {
        double q = sanitizePositive(nozzleFlowLPerMin);
        double v = sanitizePositive(groundSpeedKmPerH);
        double w = sanitizePositive(swathWidthMeters);
        if (q <= 0.0 || v <= 0.0 || w <= 0.0) return 0.0;
        return (600.0 * q) / (v * w);
    }

    public static final class PesticidePlan {
        public final double areaHa;
        public final DosageMode dosageMode;
        public final FormulationType formulationType;

        public final double carrierVolumeLPerHa;
        public final double totalWaterLiters;
        public final double tankCapacityLiters;
        public final double hectaresPerTank;

        /** Total commercial product across entire field in small units (mL for liquid, g for dry). */
        public final double totalProductSmallUnits;
        /** Total commercial product in bulk units (L for liquid, kg for dry). */
        public final double totalProductBulkUnits;
        /** Product rate per hectare in bulk units (L/ha or kg/ha). */
        public final double productRatePerHaBulk;

        /** Exact chemical to pour into each FULL tank (mL or g). */
        public final double productPerFullTankSmall;
        /** Exact number of full tanks. */
        public final int fullTankCount;
        /** Water in the final partial tank (L); 0 if exact integer tanks. */
        public final double partialTankWaterLiters;
        /** Exact chemical to pour into the FINAL PARTIAL tank (mL or g). */
        public final double productForPartialTankSmall;
        /** Total tank loads including partial tank. */
        public final int totalTankLoads;
        public final double exactTanks;

        /** Mix concentration in solution. */
        public final double mixRateSmallPerLiter;
        public final double concentrationPercent;
        public final double concentrationPpm;

        /** Number of standard 1 L bottles or 1 kg packs needed (rounded up). */
        public final int commercialPacksNeeded;

        public PesticidePlan(
                double areaHa,
                DosageMode dosageMode,
                FormulationType formulationType,
                double carrierVolumeLPerHa,
                double totalWaterLiters,
                double tankCapacityLiters,
                double hectaresPerTank,
                double totalProductSmallUnits,
                double totalProductBulkUnits,
                double productRatePerHaBulk,
                double productPerFullTankSmall,
                int fullTankCount,
                double partialTankWaterLiters,
                double productForPartialTankSmall,
                int totalTankLoads,
                double exactTanks,
                double mixRateSmallPerLiter,
                double concentrationPercent,
                double concentrationPpm,
                int commercialPacksNeeded
        ) {
            this.areaHa = areaHa;
            this.dosageMode = dosageMode;
            this.formulationType = formulationType;
            this.carrierVolumeLPerHa = carrierVolumeLPerHa;
            this.totalWaterLiters = totalWaterLiters;
            this.tankCapacityLiters = tankCapacityLiters;
            this.hectaresPerTank = hectaresPerTank;
            this.totalProductSmallUnits = totalProductSmallUnits;
            this.totalProductBulkUnits = totalProductBulkUnits;
            this.productRatePerHaBulk = productRatePerHaBulk;
            this.productPerFullTankSmall = productPerFullTankSmall;
            this.fullTankCount = fullTankCount;
            this.partialTankWaterLiters = partialTankWaterLiters;
            this.productForPartialTankSmall = productForPartialTankSmall;
            this.totalTankLoads = totalTankLoads;
            this.exactTanks = exactTanks;
            this.mixRateSmallPerLiter = mixRateSmallPerLiter;
            this.concentrationPercent = concentrationPercent;
            this.concentrationPpm = concentrationPpm;
            this.commercialPacksNeeded = commercialPacksNeeded;
        }
    }

    /**
     * Computes complete pesticide tank-mix prescription including full-tank vs. partial-last-tank split.
     *
     * @param dosageInput          Mode ML_PER_LITER: mL/L (or g/L);
     *                             Mode PRODUCT_PER_HA: L/ha (or kg/ha);
     *                             Mode ACTIVE_INGREDIENT: g a.i./ha
     * @param aiConcentration      Only used for ACTIVE_INGREDIENT mode:
     *                             LIQUID_EC_SC -> g a.i./L (e.g. 480);
     *                             DRY_WP_WG -> % w/w (e.g. 75)
     */
    @NonNull
    public static PesticidePlan calculatePesticidePlan(
            double area,
            @NonNull AreaUnit unit,
            @NonNull DosageMode dosageMode,
            @NonNull FormulationType formulationType,
            double dosageInput,
            double aiConcentration,
            double carrierVolumeLPerHa,
            double tankCapacityLiters
    ) {
        double areaHa = toHectares(area, unit);
        double safeDose = sanitizePositive(dosageInput);
        double safeWaterHa = sanitizePositive(carrierVolumeLPerHa);
        double safeTank = sanitizePositive(tankCapacityLiters);

        if (areaHa <= 0.0 || safeDose <= 0.0 || safeWaterHa <= 0.0 || safeTank <= 0.0) {
            return new PesticidePlan(
                    areaHa, dosageMode, formulationType, safeWaterHa,
                    0, safeTank, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
            );
        }

        double totalWater = areaHa * safeWaterHa;
        double hectaresPerTank = safeTank / safeWaterHa;

        // Compute product per hectare in bulk units (L/ha for liquid, kg/ha for dry)
        double productPerHaBulk;
        if (dosageMode == DosageMode.ML_PER_LITER) {
            // safeDose is mL/L (or g/L) -> * L/ha / 1000 = L/ha (or kg/ha)
            productPerHaBulk = (safeDose * safeWaterHa) / 1000.0;
        } else if (dosageMode == DosageMode.PRODUCT_PER_HA) {
            productPerHaBulk = safeDose;
        } else {
            // ACTIVE_INGREDIENT: safeDose is g a.i./ha
            double conc = sanitizePositive(aiConcentration);
            if (conc <= 0.0) {
                return new PesticidePlan(
                        areaHa, dosageMode, formulationType, safeWaterHa,
                        totalWater, safeTank, hectaresPerTank,
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
                );
            }
            if (formulationType == FormulationType.LIQUID_EC_SC) {
                // conc is g a.i. per L of commercial product -> (g a.i./ha) / (g a.i./L) = L/ha
                productPerHaBulk = safeDose / conc;
            } else {
                // conc is % w/w (e.g. 75% WP = 750 g a.i. per kg) -> (g a.i./ha) / (conc * 10 g/kg) = kg/ha
                double safePct = clamp(conc, 0.1, 100.0);
                productPerHaBulk = safeDose / (safePct * 10.0);
            }
        }

        double totalProductBulk = productPerHaBulk * areaHa;
        double totalProductSmall = totalProductBulk * 1000.0; // mL or g
        double mixRateSmallPerLiter = totalProductSmall / totalWater; // mL/L or g/L

        double productPerFullTank = mixRateSmallPerLiter * safeTank;

        double exactTanks = totalWater / safeTank;
        int fullTanks = (int) Math.floor(exactTanks + 1e-9);
        double remainderWater = totalWater - (fullTanks * safeTank);
        if (remainderWater < 0.05) {
            remainderWater = 0.0;
        }
        double productForPartialTank = remainderWater > 0.0 ? (mixRateSmallPerLiter * remainderWater) : 0.0;
        int totalTankLoads = fullTanks + (remainderWater > 0.0 ? 1 : 0);

        // Concentration: 1 mL/L = 0.1% v/v = 1000 ppm (approx for aqueous density ~1 kg/L)
        double concentrationPct = mixRateSmallPerLiter / 10.0;
        double concentrationPpm = mixRateSmallPerLiter * 1000.0;

        int packsNeeded = totalProductBulk > 0.001 ? (int) Math.ceil(totalProductBulk) : 0;

        return new PesticidePlan(
                areaHa, dosageMode, formulationType,
                safeWaterHa, totalWater, safeTank, hectaresPerTank,
                totalProductSmall, totalProductBulk, productPerHaBulk,
                productPerFullTank, fullTanks, remainderWater, productForPartialTank,
                totalTankLoads, exactTanks,
                mixRateSmallPerLiter, concentrationPct, concentrationPpm,
                packsNeeded
        );
    }

    // ═════════════════════════════════════════════════════════════════════════
    // 3. PRECISION FARMING GEOMETRY, PLS SEED MASS & YIELD ENGINE
    // ═════════════════════════════════════════════════════════════════════════

    public enum PlantingPattern {
        RECTANGULAR("Row / Grid", "Area ÷ (R × P)"),
        TRIANGULAR("Triangular", "Area ÷ (S² × √3/2)");

        public final String label;
        public final String formulaTag;

        PlantingPattern(String label, String formulaTag) {
            this.label = label;
            this.formulaTag = formulaTag;
        }
    }

    public static final class CropFarmingPreset {
        public final String name;
        public final double rowSpacingCm;
        public final double plantSpacingCm;
        public final int seedsPerHill;
        public final double tkwGrams;
        public final double germinationPct;
        public final double purityPct;
        public final double expectedYieldTonsHa;
        public final boolean isVegetativeCutting;

        public CropFarmingPreset(
                String name,
                double rowSpacingCm,
                double plantSpacingCm,
                int seedsPerHill,
                double tkwGrams,
                double germinationPct,
                double purityPct,
                double expectedYieldTonsHa,
                boolean isVegetativeCutting
        ) {
            this.name = name;
            this.rowSpacingCm = rowSpacingCm;
            this.plantSpacingCm = plantSpacingCm;
            this.seedsPerHill = seedsPerHill;
            this.tkwGrams = tkwGrams;
            this.germinationPct = germinationPct;
            this.purityPct = purityPct;
            this.expectedYieldTonsHa = expectedYieldTonsHa;
            this.isVegetativeCutting = isVegetativeCutting;
        }
    }

    public static final CropFarmingPreset[] CROP_FARMING_PRESETS = new CropFarmingPreset[]{
            new CropFarmingPreset("Maize", 75, 25, 1, 300.0, 92, 98, 6.5, false),
            new CropFarmingPreset("Rice", 20, 20, 2, 25.0, 88, 97, 5.2, false),
            new CropFarmingPreset("Tomato", 100, 45, 1, 3.3, 90, 99, 35.0, false),
            new CropFarmingPreset("Pepper", 80, 40, 1, 5.5, 85, 98, 18.0, false),
            new CropFarmingPreset("Onion", 25, 10, 1, 3.8, 85, 98, 28.0, false),
            new CropFarmingPreset("Cassava", 100, 100, 1, 0.0, 90, 100, 22.0, true)
    };

    public static final class FarmingPlan {
        public final double grossAreaHa;
        public final double grossAreaAcres;
        public final double grossAreaSqM;
        public final double grossAreaStdPlots;
        public final double usableAreaHa;
        public final double usableAreaSqM;
        public final double headlandMarginPct;

        public final PlantingPattern pattern;
        public final double rowSpacingCm;
        public final double plantSpacingCm;

        public final long plantStands;
        public final double plantsPerSqM;
        public final double triangularGainPercent;

        public final double pureLiveSeedPct;
        public final double fieldEstablishmentPct;
        public final long totalSeedsRequired;
        public final double seedMassKg;
        public final double seedMassGrams;
        public final double seedingRateKgPerHa;

        public final double totalRowLengthMeters;
        public final double expectedYieldTons;
        public final double expectedYieldKg;

        public FarmingPlan(
                double grossAreaHa,
                double grossAreaAcres,
                double grossAreaSqM,
                double grossAreaStdPlots,
                double usableAreaHa,
                double usableAreaSqM,
                double headlandMarginPct,
                PlantingPattern pattern,
                double rowSpacingCm,
                double plantSpacingCm,
                long plantStands,
                double plantsPerSqM,
                double triangularGainPercent,
                double pureLiveSeedPct,
                double fieldEstablishmentPct,
                long totalSeedsRequired,
                double seedMassKg,
                double seedMassGrams,
                double seedingRateKgPerHa,
                double totalRowLengthMeters,
                double expectedYieldTons,
                double expectedYieldKg
        ) {
            this.grossAreaHa = grossAreaHa;
            this.grossAreaAcres = grossAreaAcres;
            this.grossAreaSqM = grossAreaSqM;
            this.grossAreaStdPlots = grossAreaStdPlots;
            this.usableAreaHa = usableAreaHa;
            this.usableAreaSqM = usableAreaSqM;
            this.headlandMarginPct = headlandMarginPct;
            this.pattern = pattern;
            this.rowSpacingCm = rowSpacingCm;
            this.plantSpacingCm = plantSpacingCm;
            this.plantStands = plantStands;
            this.plantsPerSqM = plantsPerSqM;
            this.triangularGainPercent = triangularGainPercent;
            this.pureLiveSeedPct = pureLiveSeedPct;
            this.fieldEstablishmentPct = fieldEstablishmentPct;
            this.totalSeedsRequired = totalSeedsRequired;
            this.seedMassKg = seedMassKg;
            this.seedMassGrams = seedMassGrams;
            this.seedingRateKgPerHa = seedingRateKgPerHa;
            this.totalRowLengthMeters = totalRowLengthMeters;
            this.expectedYieldTons = expectedYieldTons;
            this.expectedYieldKg = expectedYieldKg;
        }
    }

    /**
     * Solves precision planting geometry, Pure Live Seed (PLS), TKW bulk seed weight,
     * total linear row/drip-tape length, multi-unit area equivalents, and harvest yield.
     */
    @NonNull
    public static FarmingPlan calculateFarmingPlan(
            double area,
            @NonNull AreaUnit unit,
            @NonNull PlantingPattern pattern,
            double rowSpacingCm,
            double plantSpacingCm,
            int seedsPerHill,
            double germinationPct,
            double purityPct,
            double fieldLossPct,
            double tkwGrams,
            double headlandMarginPct,
            double expectedYieldTonsPerHa
    ) {
        double grossHa = toHectares(area, unit);
        double grossSqM = grossHa * SQ_METERS_PER_HECTARE;
        double grossAcres = grossSqM / SQ_METERS_PER_ACRE;
        double grossPlots = grossSqM / SQ_METERS_PER_STD_PLOT;

        double safeMargin = clamp(headlandMarginPct, 0.0, 40.0);
        double usableSqM = grossSqM * (1.0 - safeMargin / 100.0);
        double usableHa = usableSqM / SQ_METERS_PER_HECTARE;

        double safeRow = sanitizePositive(rowSpacingCm);
        double safePlant = sanitizePositive(plantSpacingCm);
        if (usableSqM <= 0.0 || safeRow <= 0.0 || safePlant <= 0.0) {
            return new FarmingPlan(
                    grossHa, grossAcres, grossSqM, grossPlots,
                    usableHa, usableSqM, safeMargin, pattern, safeRow, safePlant,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
            );
        }

        double rowM = safeRow / 100.0;
        double plantM = safePlant / 100.0;

        double areaPerPlantSqM;
        double effectiveRowM;
        double triGainPct = 0.0;
        if (pattern == PlantingPattern.TRIANGULAR) {
            // Equilateral triangular packing: row spacing compressed by sin(60°) = √3/2
            double spacingM = Math.max(rowM, plantM);
            effectiveRowM = spacingM * TRIANGULAR_PACKING_FACTOR;
            areaPerPlantSqM = spacingM * spacingM * TRIANGULAR_PACKING_FACTOR;
            triGainPct = ((1.0 / TRIANGULAR_PACKING_FACTOR) - 1.0) * 100.0; // +15.47%
        } else {
            effectiveRowM = rowM;
            areaPerPlantSqM = rowM * plantM;
        }

        double plantsPerSqM = 1.0 / areaPerPlantSqM;
        long stands = Math.round(usableSqM / areaPerPlantSqM);

        int safeSeedsPerHill = Math.max(1, seedsPerHill);
        double safeGerm = clamp(germinationPct > 0 ? germinationPct : 90.0, 10.0, 100.0);
        double safePurity = clamp(purityPct > 0 ? purityPct : 98.0, 10.0, 100.0);
        double safeFieldLoss = clamp(fieldLossPct, 0.0, 50.0);

        // ISTA Pure Live Seed (PLS) & field establishment rate
        double plsPct = (safePurity * safeGerm) / 100.0;
        double establishmentPct = Math.max(5.0, plsPct * (1.0 - safeFieldLoss / 100.0));

        long totalSeeds = (long) Math.ceil((stands * (double) safeSeedsPerHill) * (100.0 / establishmentPct));
        double safeTkw = sanitizePositive(tkwGrams);
        double seedGrams = (totalSeeds * safeTkw) / 1000.0;
        double seedKg = seedGrams / 1000.0;
        double seedingRateKgHa = usableHa > 0.0 ? (seedKg / usableHa) : 0.0;

        double totalRowLengthM = usableSqM / effectiveRowM;
        double safeYieldTonsHa = sanitizePositive(expectedYieldTonsPerHa);
        double expectedTons = usableHa * safeYieldTonsHa;
        double expectedKg = expectedTons * 1000.0;

        return new FarmingPlan(
                grossHa, grossAcres, grossSqM, grossPlots,
                usableHa, usableSqM, safeMargin, pattern, safeRow, safePlant,
                stands, plantsPerSqM, triGainPct,
                plsPct, establishmentPct, totalSeeds,
                seedKg, seedGrams, seedingRateKgHa,
                totalRowLengthM, expectedTons, expectedKg
        );
    }
}
