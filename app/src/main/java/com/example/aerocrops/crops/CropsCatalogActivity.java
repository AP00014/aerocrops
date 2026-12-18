package com.example.aerocrops.crops;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.scanner.ScannerActivity;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CropsCatalogActivity extends AppCompatActivity {

    public static void launch(@NonNull Context context) {
        Intent intent = new Intent(context, CropsCatalogActivity.class);
        context.startActivity(intent);
        if (context instanceof AppCompatActivity) {
            ((AppCompatActivity) context).overridePendingTransition(
                    R.anim.slide_in_right,
                    R.anim.slide_out_left
            );
        }
    }

    public static final class CropModel {
        public final String name;
        public final String emoji;
        public final String category;

        public CropModel(String name, String emoji, String category) {
            this.name = name;
            this.emoji = emoji;
            this.category = category;
        }
    }

    private View rootCropsCatalog;
    private View btnBack;
    private View btnClose;
    private RecyclerView rvPopularCrops;
    private RecyclerView rvMoreCrops;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_crops_catalog);

        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        bindViews();
        applyInsets();
        setupBackNavigation();
        setupCropsGrids();
        setupInteractions();
    }

    private void bindViews() {
        rootCropsCatalog = findViewById(R.id.rootCropsCatalog);
        btnBack = findViewById(R.id.btnBack);
        btnClose = findViewById(R.id.btnClose);
        rvPopularCrops = findViewById(R.id.rvPopularCrops);
        rvMoreCrops = findViewById(R.id.rvMoreCrops);
    }

    private void applyInsets() {
        if (rootCropsCatalog != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootCropsCatalog, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishWithSlideAnimation();
            }
        });
    }

    private void finishWithSlideAnimation() {
        finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }

    private void setupInteractions() {
        View.OnClickListener closeAction = v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            finishWithSlideAnimation();
        };

        if (btnBack != null) btnBack.setOnClickListener(closeAction);
        if (btnClose != null) btnClose.setOnClickListener(closeAction);
    }

    private void setupCropsGrids() {
        List<CropModel> popularList = buildPopularCrops();
        List<CropModel> moreList = buildMoreCrops();

        CropsGridAdapter popularAdapter = new CropsGridAdapter(popularList);
        CropsGridAdapter moreAdapter = new CropsGridAdapter(moreList);

        if (rvPopularCrops != null) {
            rvPopularCrops.setLayoutManager(new GridLayoutManager(this, 3));
            rvPopularCrops.setAdapter(popularAdapter);
        }

        if (rvMoreCrops != null) {
            rvMoreCrops.setLayoutManager(new GridLayoutManager(this, 3));
            rvMoreCrops.setAdapter(moreAdapter);
        }
    }

    private List<CropModel> buildPopularCrops() {
        List<CropModel> list = new ArrayList<>();
        list.add(new CropModel("Rice", "🌾", "Popular"));
        list.add(new CropModel("Tomato", "🍅", "Popular"));
        list.add(new CropModel("Capsicum & Chilli", "🫑", "Popular"));
        list.add(new CropModel("Brinjal", "🍆", "Popular"));
        list.add(new CropModel("Maize", "🌽", "Popular"));
        list.add(new CropModel("Okra", "🌿", "Popular"));
        list.add(new CropModel("Cucumber", "🥒", "Popular"));
        list.add(new CropModel("Bitter Gourd", "🍃", "Popular"));
        list.add(new CropModel("Wheat", "🌾", "Popular"));
        list.add(new CropModel("Mango", "🥭", "Popular"));
        list.add(new CropModel("Onion", "🧅", "Popular"));
        list.add(new CropModel("Potato", "🥔", "Popular"));
        list.add(new CropModel("Cotton", "☁️", "Popular"));
        list.add(new CropModel("Banana", "🍌", "Popular"));
        list.add(new CropModel("Citrus", "🍋", "Popular"));
        list.add(new CropModel("Guava", "🍐", "Popular"));
        list.add(new CropModel("Cauliflower", "🥦", "Popular"));
        list.add(new CropModel("Papaya", "🥭", "Popular"));
        return list;
    }

    private List<CropModel> buildMoreCrops() {
        List<CropModel> list = new ArrayList<>();
        list.add(new CropModel("Almond", "🌰", "More"));
        list.add(new CropModel("Apple", "🍎", "More"));
        list.add(new CropModel("Apricot", "🍑", "More"));
        list.add(new CropModel("Barley", "🌾", "More"));
        list.add(new CropModel("Bean", "🫘", "More"));
        list.add(new CropModel("Broad Bean", "🫛", "More"));
        list.add(new CropModel("Cabbage", "🥬", "More"));
        list.add(new CropModel("Canola", "🌼", "More"));
        list.add(new CropModel("Carrot", "🥕", "More"));
        list.add(new CropModel("Chickpea & Gram", "🫘", "More"));
        list.add(new CropModel("Coconut", "🥥", "More"));
        list.add(new CropModel("Coffee", "☕", "More"));
        list.add(new CropModel("Currant", "🫐", "More"));
        list.add(new CropModel("Durian", "🍈", "More"));
        list.add(new CropModel("Ginger", "🫚", "More"));
        list.add(new CropModel("Grape", "🍇", "More"));
        list.add(new CropModel("Guar", "🌿", "More"));
        list.add(new CropModel("Jackfruit", "🍈", "More"));
        list.add(new CropModel("Litchi", "🍒", "More"));
        list.add(new CropModel("Marigold", "🌼", "More"));
        list.add(new CropModel("Melon", "🍉", "More"));
        list.add(new CropModel("Millet", "🌾", "More"));
        list.add(new CropModel("Olive", "🫒", "More"));
        list.add(new CropModel("Ornamental", "🌹", "More"));
        list.add(new CropModel("Pea", "🫛", "More"));
        list.add(new CropModel("Peach", "🍑", "More"));
        list.add(new CropModel("Peanut", "🥜", "More"));
        list.add(new CropModel("Pear", "🍐", "More"));
        list.add(new CropModel("Pineapple", "🍍", "More"));
        list.add(new CropModel("Pistachio", "🥜", "More"));
        list.add(new CropModel("Pomegranate", "🍎", "More"));
        list.add(new CropModel("Pumpkin", "🎃", "More"));
        list.add(new CropModel("Rose", "🌹", "More"));
        list.add(new CropModel("Sesame", "🌱", "More"));
        list.add(new CropModel("Sorghum", "🌾", "More"));
        list.add(new CropModel("Soybean", "🫘", "More"));
        list.add(new CropModel("Strawberry", "🍓", "More"));
        list.add(new CropModel("Sugar Beet", "🌱", "More"));
        list.add(new CropModel("Sunflower", "🌻", "More"));
        list.add(new CropModel("Taro", "🍠", "More"));
        list.add(new CropModel("Tea", "🍃", "More"));
        list.add(new CropModel("Tobacco", "🌿", "More"));
        list.add(new CropModel("Turmeric", "🫚", "More"));
        list.add(new CropModel("Zucchini", "🥒", "More"));
        return list;
    }

    private class CropsGridAdapter extends RecyclerView.Adapter<CropsGridAdapter.CropViewHolder> {

        private final List<CropModel> crops;

        CropsGridAdapter(List<CropModel> crops) {
            this.crops = crops;
        }

        @NonNull
        @Override
        public CropViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_crop_grid_chip, parent, false);
            return new CropViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull CropViewHolder holder, int position) {
            CropModel crop = crops.get(position);
            if (crop == null) return;

            if (holder.tvCropEmoji != null) {
                holder.tvCropEmoji.setText(crop.emoji);
            }
            holder.tvName.setText(crop.name);

            holder.cardBadge.setCardBackgroundColor(Color.parseColor("#FFFFFF"));
            holder.cardBadge.setStrokeColor(Color.parseColor("#CBD5E1"));
            holder.cardBadge.setStrokeWidth(UiUtils.dpToPx(CropsCatalogActivity.this, 1));

            holder.itemView.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                ScannerActivity.launchForTargetCrop(CropsCatalogActivity.this, crop.name);
                finishWithSlideAnimation();
            });
        }

        @Override
        public int getItemCount() {
            return crops.size();
        }

        class CropViewHolder extends RecyclerView.ViewHolder {
            final MaterialCardView cardBadge;
            final TextView tvCropEmoji;
            final TextView tvName;

            CropViewHolder(@NonNull View itemView) {
                super(itemView);
                cardBadge = itemView.findViewById(R.id.cardCropBadge);
                tvCropEmoji = itemView.findViewById(R.id.tvCropEmoji);
                tvName = itemView.findViewById(R.id.tvCropName);
            }
        }
    }

    public static int resolveCropDrawableRes(@Nullable String cropName) {
        if (TextUtils.isEmpty(cropName)) return R.drawable.ic_crop_cassava;
        String lower = cropName.toLowerCase(Locale.US).trim();

        if (lower.contains("rice") || lower.contains("paddy")) {
            return R.drawable.ic_crop_rice;
        } else if (lower.contains("tomato")) {
            return R.drawable.ic_crop_tomato;
        } else if (lower.contains("pepper") || lower.contains("chilli") || lower.contains("capsicum")) {
            return R.drawable.ic_crop_pepper;
        } else if (lower.contains("maize") || lower.contains("corn")) {
            return R.drawable.ic_crop_maize;
        } else if (lower.contains("brinjal") || lower.contains("eggplant")) {
            return R.drawable.ic_crop_brinjal;
        } else if (lower.contains("okra")) {
            return R.drawable.ic_crop_okra;
        } else if (lower.contains("cucumber") || lower.contains("zucchini")) {
            return R.drawable.ic_crop_cucumber;
        } else if (lower.contains("wheat") || lower.contains("barley") || lower.contains("millet") || lower.contains("sorghum")) {
            return R.drawable.ic_crop_wheat;
        } else if (lower.contains("mango")) {
            return R.drawable.ic_crop_mango;
        } else if (lower.contains("onion") || lower.contains("garlic")) {
            return R.drawable.ic_crop_onion;
        } else if (lower.contains("potato") || lower.contains("taro") || lower.contains("yam")) {
            return R.drawable.ic_crop_potato;
        } else if (lower.contains("banana")) {
            return R.drawable.ic_crop_banana;
        } else if (lower.contains("citrus") || lower.contains("lemon") || lower.contains("orange")) {
            return R.drawable.ic_crop_citrus;
        } else if (lower.contains("apple")) {
            return R.drawable.ic_crop_apple;
        } else if (lower.contains("carrot")) {
            return R.drawable.ic_crop_carrot;
        } else {
            return R.drawable.ic_crop_cassava;
        }
    }
}
