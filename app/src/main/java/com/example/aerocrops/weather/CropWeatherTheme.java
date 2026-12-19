package com.example.aerocrops.weather;

import android.graphics.Color;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Complete 62-crop botanical theme + FAO-56 agronomic model registry matching CropsCatalogActivity.
 * Every crop carries its own botanical hero artwork, top-to-bottom color palette, catalog emoji,
 * and real FAO-56 thermal/water parameters (GDD base/upper, crop coefficient Kc, heat threshold).
 */
public final class CropWeatherTheme {

    public static final List<String> DEFAULT_ACTIVE_KEYS = Collections.unmodifiableList(Arrays.asList(
            "wheat", "maize", "rice", "tomato", "potato",
            "onion", "pepper", "soybean", "sunflower", "grape"
    ));

    public final String key;
    public final String label;
    public final String catalogEmoji;
    public final String category;
    @DrawableRes public final int heroImageRes;

    // FAO-56 Agronomic Model
    public final String apiCrop;
    public final boolean recomputeLocalModel;
    public final double gddBase;
    public final double gddUpper;
    public final double kc;
    public final double heatThreshold;

    // Top-to-bottom atmospheric canvas gradient
    @ColorInt public final int canvasStart;
    @ColorInt public final int canvasCenter;
    @ColorInt public final int canvasEnd;

    // Surfaces & borders
    @ColorInt public final int pillBg;
    @ColorInt public final int cardBg;
    @ColorInt public final int cardSelectedBg;
    @ColorInt public final int cardStroke;
    @ColorInt public final int dividerColor;
    @ColorInt public final int iconCircleBg;

    // Accents & typography
    @ColorInt public final int accentPrimary;
    @ColorInt public final int accentDeep;
    @ColorInt public final int mutedText;
    @ColorInt public final int progressTrack;
    @ColorInt public final int rippleColor;

    private static final class Palette {
        final String canvasStart, canvasCenter, canvasEnd;
        final String pillBg, cardBg, cardSelectedBg, cardStroke, dividerColor, iconCircleBg;
        final String accentPrimary, accentDeep, mutedText, progressTrack, rippleColor;

        Palette(
                String canvasStart, String canvasCenter, String canvasEnd,
                String pillBg, String cardBg, String cardSelectedBg,
                String cardStroke, String dividerColor, String iconCircleBg,
                String accentPrimary, String accentDeep, String mutedText,
                String progressTrack, String rippleColor
        ) {
            this.canvasStart = canvasStart;
            this.canvasCenter = canvasCenter;
            this.canvasEnd = canvasEnd;
            this.pillBg = pillBg;
            this.cardBg = cardBg;
            this.cardSelectedBg = cardSelectedBg;
            this.cardStroke = cardStroke;
            this.dividerColor = dividerColor;
            this.iconCircleBg = iconCircleBg;
            this.accentPrimary = accentPrimary;
            this.accentDeep = accentDeep;
            this.mutedText = mutedText;
            this.progressTrack = progressTrack;
            this.rippleColor = rippleColor;
        }
    }

    // Curated high-craft sunlit botanical palettes
    private static final Palette P_GOLDEN_WHEAT = new Palette(
            "#FDECD0", "#FFFBF4", "#FFF5E6",
            "#D9FFFDF8", "#FFFDF9", "#FFF6E5", "#F2E4CC", "#F3E8D6", "#FCE4BF",
            "#D97706", "#9A6B2F", "#7A7267", "#FDE6C4", "#1AD97706"
    );
    private static final Palette P_HARVEST_GOLD = new Palette(
            "#FEF0B3", "#FFFCF0", "#F4FBE8",
            "#D9FFFDF5", "#FFFDF7", "#FEF9D7", "#EDE2B8", "#EFE6C6", "#FDE68A",
            "#CA8A04", "#854D0E", "#6B654B", "#FEF08A", "#1ACA8A04"
    );
    private static final Palette P_PADDY_MINT = new Palette(
            "#D1F5E3", "#F5FDF9", "#E7F9EF",
            "#D9FAFFFC", "#FAFFFC", "#E6FBF0", "#C6EBD8", "#D3EFE0", "#BBF7D0",
            "#059669", "#065F46", "#4E6B5E", "#A7F3D0", "#1A059669"
    );
    private static final Palette P_TOMATO_CORAL = new Palette(
            "#FFD8CE", "#FFF9F7", "#FFEBE5",
            "#D9FFFCFB", "#FFFCFB", "#FFF0EB", "#F7D1C6", "#F7DCD5", "#FECACA",
            "#DC2626", "#991B1B", "#7A5954", "#FECACA", "#1ADC2626"
    );
    private static final Palette P_RUSSET_EARTH = new Palette(
            "#ECDFC9", "#FAF7F2", "#F2E8D8",
            "#D9FCFBF8", "#FCFBF8", "#F6EFE2", "#E2D4BE", "#E8DCC9", "#E7D3B3",
            "#9A6324", "#784A1A", "#6E6254", "#E5D2B5", "#1A9A6324"
    );
    private static final Palette P_AMETHYST_ROSE = new Palette(
            "#F1D6EA", "#FDF8FC", "#F8E8F4",
            "#D9FEFBFE", "#FEFBFE", "#FAECF7", "#E9CBE1", "#EED7E8", "#F3C4E8",
            "#A21CAF", "#701A75", "#72596D", "#F0ABFC", "#1AA21CAF"
    );
    private static final Palette P_GARDEN_EMERALD = new Palette(
            "#D6F3CB", "#F7FDF4", "#E8F8E0",
            "#D9FBFFF9", "#FBFFF9", "#ECFAE5", "#CCE6C0", "#D8EDD0", "#C7F0B6",
            "#16A34A", "#166534", "#526B4D", "#BBF7D0", "#1A16A34A"
    );
    private static final Palette P_PISTACHIO_OLIVE = new Palette(
            "#E0F0C7", "#F9FCF3", "#ECF6DC",
            "#D9FCFFF8", "#FCFFF8", "#F1F9E4", "#D4E4BA", "#DFEBC9", "#D5EBAD",
            "#65A30D", "#3F6212", "#5E6B4C", "#D9F99D", "#1A65A30D"
    );
    private static final Palette P_SUNFLOWER_HONEY = new Palette(
            "#FFE59E", "#FFFDF2", "#FFF3CC",
            "#D9FFFEF8", "#FFFEF9", "#FFF7D6", "#F5DF9C", "#F7E5AE", "#FDE047",
            "#D97706", "#92400E", "#756544", "#FDE68A", "#1AD97706"
    );
    private static final Palette P_VINEYARD_PLUM = new Palette(
            "#E5D8FA", "#FAF8FF", "#EFE6FC",
            "#D9FDFCFF", "#FDFCFF", "#F3ECFE", "#DCCCF5", "#E4D7F7", "#DDD6FE",
            "#7C3AED", "#5B21B6", "#645978", "#DDD6FE", "#1A7C3AED"
    );
    private static final Palette P_MANGO_SUNSET = new Palette(
            "#FFE0B8", "#FFFAF3", "#FFF0DC",
            "#D9FFFCF8", "#FFFCF8", "#FFF3E0", "#F5D9B5", "#F7E1C4", "#FED7AA",
            "#EA580C", "#9A3412", "#7A6252", "#FED7AA", "#1AEA580C"
    );
    private static final Palette P_COTTON_SKY = new Palette(
            "#DCEEFF", "#F7FBFF", "#EAF4FF",
            "#D9FBFDFF", "#FCFEFF", "#EDF6FF", "#CBE0F5", "#D7E8F8", "#BAE6FD",
            "#0284C7", "#075985", "#52687A", "#BAE6FD", "#1A0284C7"
    );
    private static final Palette P_LEMON_ZEST = new Palette(
            "#FDF5B8", "#FFFEF2", "#FAF8D8",
            "#D9FFFFF7", "#FFFFF8", "#FEFBE0", "#EFE7B4", "#F2ECC3", "#FEF08A",
            "#CA8A04", "#713F12", "#6E6A4C", "#FEF08A", "#1ACA8A04"
    );
    private static final Palette P_BERRY_BLUSH = new Palette(
            "#FFD6E2", "#FFF8FA", "#FFE8EF",
            "#D9FFFBFC", "#FFFCFD", "#FFF0F4", "#F5CBD7", "#F7D9E2", "#FBCFE8",
            "#E11D48", "#9F1239", "#785762", "#FBCFE8", "#1AE11D48"
    );
    private static final Palette P_COFFEE_ROAST = new Palette(
            "#E6D5C3", "#FAF6F2", "#F1E5D8",
            "#D9FCF9F6", "#FCF9F6", "#F4EAE0", "#DECAB6", "#E5D5C5", "#E2C8B0",
            "#854D27", "#5C3317", "#6B5B4E", "#DFC6AE", "#1A854D27"
    );
    private static final Palette P_COASTAL_PALM = new Palette(
            "#CDEEEB", "#F5FCFB", "#E2F7F5",
            "#D9FAFEFE", "#FAFEFE", "#E8F9F7", "#BFE5E1", "#CEEBE8", "#99F6E4",
            "#0D9488", "#115E59", "#4D6B68", "#99F6E4", "#1A0D9488"
    );
    private static final Palette P_PEACH_ORCHARD = new Palette(
            "#FFE1D1", "#FFF9F5", "#FFEDE3",
            "#D9FFFCFA", "#FFFCFA", "#FFF2EB", "#F5D4C4", "#F7DFD3", "#FED7C3",
            "#E05A2B", "#9A3412", "#785E53", "#FED7C3", "#1AE05A2B"
    );
    private static final Palette P_DEEP_BLUEBERRY = new Palette(
            "#D8E0FA", "#F7F9FF", "#E8EDFC",
            "#D9FBFCFF", "#FBFCFF", "#EEF2FE", "#CBD5F5", "#D8E0F8", "#C7D2FE",
            "#4F46E5", "#3730A3", "#585F78", "#C7D2FE", "#1A4F46E5"
    );

    private CropWeatherTheme(
            String key,
            String label,
            String catalogEmoji,
            String category,
            @DrawableRes int heroImageRes,
            String apiCrop,
            boolean recomputeLocalModel,
            double gddBase,
            double gddUpper,
            double kc,
            double heatThreshold,
            Palette p
    ) {
        this.key = key;
        this.label = label;
        this.catalogEmoji = catalogEmoji;
        this.category = category;
        this.heroImageRes = heroImageRes;
        this.apiCrop = apiCrop;
        this.recomputeLocalModel = recomputeLocalModel;
        this.gddBase = gddBase;
        this.gddUpper = gddUpper;
        this.kc = kc;
        this.heatThreshold = heatThreshold;

        this.canvasStart = Color.parseColor(p.canvasStart);
        this.canvasCenter = Color.parseColor(p.canvasCenter);
        this.canvasEnd = Color.parseColor(p.canvasEnd);
        this.pillBg = Color.parseColor(p.pillBg);
        this.cardBg = Color.parseColor(p.cardBg);
        this.cardSelectedBg = Color.parseColor(p.cardSelectedBg);
        this.cardStroke = Color.parseColor(p.cardStroke);
        this.dividerColor = Color.parseColor(p.dividerColor);
        this.iconCircleBg = Color.parseColor(p.iconCircleBg);
        this.accentPrimary = Color.parseColor(p.accentPrimary);
        this.accentDeep = Color.parseColor(p.accentDeep);
        this.mutedText = Color.parseColor(p.mutedText);
        this.progressTrack = Color.parseColor(p.progressTrack);
        this.rippleColor = Color.parseColor(p.rippleColor);
    }

    public static final CropWeatherTheme[] ALL = new CropWeatherTheme[]{
            // ── Primary 10 Signature Weather Crops ────────────────────────────────────────
            new CropWeatherTheme("wheat", "Wheat", "🌾", "Popular", R.drawable.img_weather_wheat, "wheat", false, 0.0, 30.0, 1.15, 30.0, P_GOLDEN_WHEAT),
            new CropWeatherTheme("maize", "Maize", "🌽", "Popular", R.drawable.img_weather_maize, "maize", false, 10.0, 30.0, 1.20, 35.0, P_HARVEST_GOLD),
            new CropWeatherTheme("rice", "Rice", "🌾", "Popular", R.drawable.img_weather_rice, "rice", false, 10.0, 30.0, 1.20, 35.0, P_PADDY_MINT),
            new CropWeatherTheme("tomato", "Tomato", "🍅", "Popular", R.drawable.img_weather_tomato, "tomato", false, 10.0, 30.0, 1.15, 32.0, P_TOMATO_CORAL),
            new CropWeatherTheme("potato", "Potato", "🥔", "Popular", R.drawable.img_weather_potato, "potato", false, 7.0, 30.0, 1.15, 30.0, P_RUSSET_EARTH),
            new CropWeatherTheme("onion", "Onion", "🧅", "Popular", R.drawable.img_weather_onion, "potato", true, 5.0, 30.0, 1.05, 32.0, P_AMETHYST_ROSE),
            new CropWeatherTheme("pepper", "Capsicum & Chilli", "🫑", "Popular", R.drawable.img_weather_pepper, "tomato", true, 10.0, 32.0, 1.05, 32.0, P_GARDEN_EMERALD),
            new CropWeatherTheme("soybean", "Soybean", "🫘", "More", R.drawable.img_weather_soybean, "soybean", false, 10.0, 30.0, 1.15, 35.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("sunflower", "Sunflower", "🌻", "More", R.drawable.img_weather_sunflower, "sunflower", false, 6.7, 30.0, 1.00, 35.0, P_SUNFLOWER_HONEY),
            new CropWeatherTheme("grape", "Grape", "🍇", "More", R.drawable.img_weather_grape, "grape", false, 10.0, 35.0, 0.85, 35.0, P_VINEYARD_PLUM),

            // ── Remaining Popular Catalog Crops ───────────────────────────────────────────
            new CropWeatherTheme("brinjal", "Brinjal", "🍆", "Popular", R.drawable.img_weather_brinjal, "tomato", true, 12.0, 32.0, 1.05, 35.0, P_VINEYARD_PLUM),
            new CropWeatherTheme("okra", "Okra", "🌿", "Popular", R.drawable.img_weather_okra, "maize", true, 12.0, 35.0, 1.05, 36.0, P_GARDEN_EMERALD),
            new CropWeatherTheme("cucumber", "Cucumber", "🥒", "Popular", R.drawable.img_weather_cucumber, "tomato", true, 10.0, 30.0, 1.00, 32.0, P_PADDY_MINT),
            new CropWeatherTheme("bitter_gourd", "Bitter Gourd", "🍃", "Popular", R.drawable.img_weather_bitter_gourd, "tomato", true, 12.0, 34.0, 1.00, 35.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("mango", "Mango", "🥭", "Popular", R.drawable.img_weather_mango, "maize", true, 12.0, 36.0, 0.90, 38.0, P_MANGO_SUNSET),
            new CropWeatherTheme("cotton", "Cotton", "☁️", "Popular", R.drawable.img_weather_cotton, "cotton", false, 15.6, 32.0, 1.20, 35.0, P_COTTON_SKY),
            new CropWeatherTheme("banana", "Banana", "🍌", "Popular", R.drawable.img_weather_banana, "rice", true, 14.0, 35.0, 1.15, 36.0, P_LEMON_ZEST),
            new CropWeatherTheme("citrus", "Citrus", "🍋", "Popular", R.drawable.img_weather_citrus, "grape", true, 12.8, 35.0, 0.75, 36.0, P_SUNFLOWER_HONEY),
            new CropWeatherTheme("guava", "Guava", "🍐", "Popular", R.drawable.img_weather_guava, "tomato", true, 10.0, 34.0, 0.85, 36.0, P_PADDY_MINT),
            new CropWeatherTheme("cauliflower", "Cauliflower", "🥦", "Popular", R.drawable.img_weather_cauliflower, "potato", true, 4.5, 25.0, 1.05, 28.0, P_COASTAL_PALM),
            new CropWeatherTheme("papaya", "Papaya", "🥭", "Popular", R.drawable.img_weather_papaya, "maize", true, 15.0, 35.0, 1.00, 37.0, P_PEACH_ORCHARD),

            // ── Remaining More Catalog Crops ──────────────────────────────────────────────
            new CropWeatherTheme("almond", "Almond", "🌰", "More", R.drawable.img_weather_almond, "grape", true, 7.0, 32.0, 0.90, 35.0, P_RUSSET_EARTH),
            new CropWeatherTheme("apple", "Apple", "🍎", "More", R.drawable.img_weather_apple, "wheat", true, 4.4, 30.0, 0.95, 32.0, P_TOMATO_CORAL),
            new CropWeatherTheme("apricot", "Apricot", "🍑", "More", R.drawable.img_weather_apricot, "grape", true, 5.0, 30.0, 0.90, 33.0, P_PEACH_ORCHARD),
            new CropWeatherTheme("barley", "Barley", "🌾", "More", R.drawable.img_weather_barley, "barley", false, 0.0, 30.0, 1.15, 30.0, P_GOLDEN_WHEAT),
            new CropWeatherTheme("bean", "Bean", "🫘", "More", R.drawable.img_weather_bean, "soybean", true, 10.0, 30.0, 1.05, 32.0, P_GARDEN_EMERALD),
            new CropWeatherTheme("broad_bean", "Broad Bean", "🫛", "More", R.drawable.img_weather_broad_bean, "potato", true, 4.0, 26.0, 1.15, 28.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("cabbage", "Cabbage", "🥬", "More", R.drawable.img_weather_cabbage, "potato", true, 4.5, 25.0, 1.05, 28.0, P_PADDY_MINT),
            new CropWeatherTheme("canola", "Canola", "🌼", "More", R.drawable.img_weather_canola, "sunflower", true, 5.0, 30.0, 1.10, 30.0, P_LEMON_ZEST),
            new CropWeatherTheme("carrot", "Carrot", "🥕", "More", R.drawable.img_weather_carrot, "potato", true, 4.5, 28.0, 1.05, 30.0, P_MANGO_SUNSET),
            new CropWeatherTheme("chickpea", "Chickpea & Gram", "🫘", "More", R.drawable.img_weather_chickpea, "wheat", true, 5.0, 30.0, 1.00, 33.0, P_GOLDEN_WHEAT),
            new CropWeatherTheme("coconut", "Coconut", "🥥", "More", R.drawable.img_weather_coconut, "rice", true, 15.0, 36.0, 1.00, 38.0, P_COASTAL_PALM),
            new CropWeatherTheme("coffee", "Coffee", "☕", "More", R.drawable.img_weather_coffee, "tomato", true, 10.0, 30.0, 0.95, 32.0, P_COFFEE_ROAST),
            new CropWeatherTheme("currant", "Currant", "🫐", "More", R.drawable.img_weather_currant, "wheat", true, 4.0, 28.0, 0.90, 30.0, P_DEEP_BLUEBERRY),
            new CropWeatherTheme("durian", "Durian", "🍈", "More", R.drawable.img_weather_durian, "rice", true, 15.0, 36.0, 1.05, 37.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("ginger", "Ginger", "🫚", "More", R.drawable.img_weather_ginger, "rice", true, 12.0, 34.0, 1.05, 35.0, P_RUSSET_EARTH),
            new CropWeatherTheme("guar", "Guar", "🌿", "More", R.drawable.img_weather_guar, "soybean", true, 12.0, 36.0, 0.85, 38.0, P_GARDEN_EMERALD),
            new CropWeatherTheme("jackfruit", "Jackfruit", "🍈", "More", R.drawable.img_weather_jackfruit, "maize", true, 14.0, 36.0, 0.95, 38.0, P_HARVEST_GOLD),
            new CropWeatherTheme("litchi", "Litchi", "🍒", "More", R.drawable.img_weather_litchi, "tomato", true, 10.0, 34.0, 0.95, 36.0, P_BERRY_BLUSH),
            new CropWeatherTheme("marigold", "Marigold", "🌼", "More", R.drawable.img_weather_marigold, "sunflower", true, 8.0, 32.0, 0.90, 34.0, P_MANGO_SUNSET),
            new CropWeatherTheme("melon", "Melon", "🍉", "More", R.drawable.img_weather_melon, "maize", true, 10.0, 34.0, 1.00, 36.0, P_BERRY_BLUSH),
            new CropWeatherTheme("millet", "Millet", "🌾", "More", R.drawable.img_weather_millet, "maize", true, 10.0, 36.0, 1.00, 38.0, P_GOLDEN_WHEAT),
            new CropWeatherTheme("olive", "Olive", "🫒", "More", R.drawable.img_weather_olive, "grape", true, 7.0, 35.0, 0.70, 38.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("ornamental", "Ornamental", "🌹", "More", R.drawable.img_weather_ornamental, "tomato", true, 6.0, 30.0, 0.95, 32.0, P_AMETHYST_ROSE),
            new CropWeatherTheme("pea", "Pea", "🫛", "More", R.drawable.img_weather_pea, "potato", true, 4.4, 26.0, 1.15, 28.0, P_GARDEN_EMERALD),
            new CropWeatherTheme("peach", "Peach", "🍑", "More", R.drawable.img_weather_peach, "grape", true, 5.0, 32.0, 0.90, 34.0, P_PEACH_ORCHARD),
            new CropWeatherTheme("peanut", "Peanut", "🥜", "More", R.drawable.img_weather_peanut, "soybean", true, 13.0, 34.0, 1.15, 36.0, P_RUSSET_EARTH),
            new CropWeatherTheme("pear", "Pear", "🍐", "More", R.drawable.img_weather_pear, "wheat", true, 4.4, 30.0, 0.95, 32.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("pineapple", "Pineapple", "🍍", "More", R.drawable.img_weather_pineapple, "maize", true, 12.0, 35.0, 0.50, 36.0, P_SUNFLOWER_HONEY),
            new CropWeatherTheme("pistachio", "Pistachio", "🥜", "More", R.drawable.img_weather_pistachio, "grape", true, 7.0, 36.0, 1.05, 38.0, P_PISTACHIO_OLIVE),
            new CropWeatherTheme("pomegranate", "Pomegranate", "🍎", "More", R.drawable.img_weather_pomegranate, "grape", true, 10.0, 36.0, 0.85, 38.0, P_TOMATO_CORAL),
            new CropWeatherTheme("pumpkin", "Pumpkin", "🎃", "More", R.drawable.img_weather_pumpkin, "maize", true, 10.0, 32.0, 1.00, 34.0, P_MANGO_SUNSET),
            new CropWeatherTheme("rose", "Rose", "🌹", "More", R.drawable.img_weather_rose, "tomato", true, 5.0, 30.0, 0.95, 32.0, P_BERRY_BLUSH),
            new CropWeatherTheme("sesame", "Sesame", "🌱", "More", R.drawable.img_weather_sesame, "soybean", true, 12.0, 36.0, 1.05, 38.0, P_HARVEST_GOLD),
            new CropWeatherTheme("sorghum", "Sorghum", "🌾", "More", R.drawable.img_weather_sorghum, "maize", true, 10.0, 36.0, 1.05, 38.0, P_RUSSET_EARTH),
            new CropWeatherTheme("strawberry", "Strawberry", "🍓", "More", R.drawable.img_weather_strawberry, "potato", true, 4.0, 28.0, 0.85, 29.0, P_BERRY_BLUSH),
            new CropWeatherTheme("sugar_beet", "Sugar Beet", "🌱", "More", R.drawable.img_weather_sugar_beet, "potato", true, 3.0, 28.0, 1.20, 30.0, P_COASTAL_PALM),
            new CropWeatherTheme("taro", "Taro", "🍠", "More", R.drawable.img_weather_taro, "rice", true, 12.0, 34.0, 1.15, 36.0, P_AMETHYST_ROSE),
            new CropWeatherTheme("tea", "Tea", "🍃", "More", R.drawable.img_weather_tea, "rice", true, 10.0, 30.0, 1.00, 32.0, P_PADDY_MINT),
            new CropWeatherTheme("tobacco", "Tobacco", "🌿", "More", R.drawable.img_weather_tobacco, "tomato", true, 10.0, 34.0, 1.10, 35.0, P_COFFEE_ROAST),
            new CropWeatherTheme("turmeric", "Turmeric", "🫚", "More", R.drawable.img_weather_turmeric, "rice", true, 12.0, 35.0, 1.05, 36.0, P_SUNFLOWER_HONEY),
            new CropWeatherTheme("zucchini", "Zucchini", "🥒", "More", R.drawable.img_weather_zucchini, "tomato", true, 10.0, 32.0, 0.95, 33.0, P_GARDEN_EMERALD)
    };

    @NonNull
    public static CropWeatherTheme forKey(@Nullable String cropKey) {
        if (cropKey != null) {
            String normalized = cropKey.trim().toLowerCase(Locale.US);
            for (CropWeatherTheme theme : ALL) {
                if (theme.key.equals(normalized) || theme.label.toLowerCase(Locale.US).equals(normalized)) {
                    return theme;
                }
            }
        }
        return ALL[0];
    }

    public static boolean exists(@Nullable String cropKey) {
        if (cropKey == null) return false;
        String normalized = cropKey.trim().toLowerCase(Locale.US);
        for (CropWeatherTheme theme : ALL) {
            if (theme.key.equals(normalized)) return true;
        }
        return false;
    }
}
