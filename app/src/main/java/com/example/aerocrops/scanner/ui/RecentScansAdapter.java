package com.example.aerocrops.scanner.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.RemoteImageLoader;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.common.UiUtils;
import com.example.aerocrops.network.models.DashboardModels;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class RecentScansAdapter extends RecyclerView.Adapter<RecentScansAdapter.ScanViewHolder> {

    private static final FastOutSlowInInterpolator FAST_OUT_SLOW_IN = new FastOutSlowInInterpolator();

    public interface ScanClickListener {
        void onScanClick(@NonNull DashboardModels.ScanRecord scan);
        void onScanLongClick(@NonNull DashboardModels.ScanRecord scan);
        void onSelectionChanged(int selectedCount);
    }

    private final Context context;
    private final List<DashboardModels.ScanRecord> scanList = new ArrayList<>();
    private final Set<String> selectedScanIds = new HashSet<>();
    private boolean isSelectionMode = false;
    private int lastAnimatedPosition = -1;
    private final ScanClickListener listener;

    public RecentScansAdapter(@NonNull Context context, @Nullable ScanClickListener listener) {
        this.context = context;
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        if (position >= 0 && position < scanList.size()) {
            DashboardModels.ScanRecord scan = scanList.get(position);
            if (scan != null && scan.id != null) {
                return scan.id.hashCode();
            }
        }
        return position;
    }

    public void setScanList(@Nullable List<DashboardModels.ScanRecord> scans) {
        this.scanList.clear();
        Set<String> validIds = new HashSet<>();
        if (scans != null) {
            for (DashboardModels.ScanRecord s : scans) {
                if (s != null) {
                    this.scanList.add(s);
                    if (!TextUtils.isEmpty(s.id)) {
                        validIds.add(s.id);
                    }
                }
            }
        }
        selectedScanIds.retainAll(validIds);
        notifyDataSetChanged();
        if (listener != null && isSelectionMode) {
            listener.onSelectionChanged(selectedScanIds.size());
        }
    }

    public void setSelectionMode(boolean selectionMode) {
        if (this.isSelectionMode != selectionMode) {
            this.isSelectionMode = selectionMode;
            if (!selectionMode) {
                selectedScanIds.clear();
            }
            notifyDataSetChanged();
            if (listener != null) {
                listener.onSelectionChanged(selectedScanIds.size());
            }
        }
    }

    public boolean isSelectionMode() {
        return isSelectionMode;
    }

    public int getSelectedCount() {
        return selectedScanIds.size();
    }

    public boolean isAllSelected() {
        if (scanList.isEmpty()) return false;
        int selectableCount = 0;
        for (DashboardModels.ScanRecord s : scanList) {
            if (s != null && !TextUtils.isEmpty(s.id)) {
                selectableCount++;
            }
        }
        return selectableCount > 0 && selectedScanIds.size() >= selectableCount;
    }

    public void selectAll() {
        selectedScanIds.clear();
        for (DashboardModels.ScanRecord s : scanList) {
            if (s != null && !TextUtils.isEmpty(s.id)) {
                selectedScanIds.add(s.id);
            }
        }
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged(selectedScanIds.size());
        }
    }

    @NonNull
    public List<DashboardModels.ScanRecord> getSelectedScans() {
        List<DashboardModels.ScanRecord> result = new ArrayList<>();
        for (DashboardModels.ScanRecord s : scanList) {
            if (s != null && s.id != null && selectedScanIds.contains(s.id)) {
                result.add(s);
            }
        }
        return result;
    }

    public void clearSelection() {
        selectedScanIds.clear();
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged(0);
        }
    }

    @Override
    public int getItemCount() {
        return scanList.size();
    }

    @NonNull
    @Override
    public ScanViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_recent_scan_card, parent, false);
        return new ScanViewHolder(view);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull ScanViewHolder holder, int position) {
        DashboardModels.ScanRecord scan = scanList.get(position);
        if (scan == null) return;

        // Deterministic Masonry Height Staggering (fixed per scan ID, no shifting)
        int[] heights = new int[]{240, 165, 205, 275, 175, 225};
        int hash = scan.id != null ? Math.abs(scan.id.hashCode()) : position;
        int targetHeightPx = UiUtils.dpToPx(context, heights[hash % heights.length]);
        ViewGroup.LayoutParams params = holder.cardContainer.getLayoutParams();
        if (params != null && params.height != targetHeightPx) {
            params.height = targetHeightPx;
            holder.cardContainer.setLayoutParams(params);
        }

        // 1. Stream real user photo from Supabase Storage
        RemoteImageLoader.load(holder.ivScanThumb, scan.imageUrl, 512, 0);

        // 2. Primary Crop Name + Secondary Sector / Mode Line
        if (holder.tvCropName != null) {
            holder.tvCropName.setText(resolveCropName(scan));
        }

        if (holder.tvSectorLabel != null) {
            String sectorLabel = resolveLocationLabel(scan);
            if (TextUtils.isEmpty(sectorLabel)) {
                holder.tvSectorLabel.setVisibility(View.GONE);
            } else {
                holder.tvSectorLabel.setVisibility(View.VISIBLE);
                holder.tvSectorLabel.setText(sectorLabel);
            }
        }

        // 3. Relative Timestamp & Precision Metric Micro-Pill (NDVI / Confidence)
        if (holder.tvTimeAgo != null) {
            String relTime = TimeFormatUtils.formatRelativeTime(scan.createdAt);
            holder.tvTimeAgo.setText(TextUtils.isEmpty(relTime) ? "Just now" : relTime);
        }

        if (holder.tvMetricBadge != null) {
            String metricLabel = resolveMetricBadge(scan);
            if (TextUtils.isEmpty(metricLabel)) {
                holder.tvMetricBadge.setVisibility(View.GONE);
            } else {
                holder.tvMetricBadge.setVisibility(View.VISIBLE);
                holder.tvMetricBadge.setText(metricLabel);
            }
        }

        // 4. 3-Tier Semantic Severity Status Pill
        if (holder.tvStatusText != null && holder.dotStatus != null) {
            String severity = resolveSeverity(scan);
            String condition = scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.condition)
                    ? scan.diagnosis.condition.trim()
                    : "Healthy";

            String lowerSev = severity.toLowerCase(Locale.US);
            boolean isHealthy = "healthy".equals(lowerSev) || "none".equals(lowerSev)
                    || "healthy".equalsIgnoreCase(condition)
                    || "healthy foliage".equalsIgnoreCase(condition);

            if (isHealthy) {
                holder.tvStatusText.setText("Healthy");
                holder.tvStatusText.setTextColor(Color.parseColor("#059669"));
                holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_emerald);
            } else {
                holder.tvStatusText.setText(condition);
                holder.tvStatusText.setTextColor(UiUtils.getSeverityColor(severity));
                if ("critical".equals(lowerSev) || "high".equals(lowerSev)) {
                    holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_red);
                } else {
                    holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_amber);
                }
            }
        }

        // 5. Selection Mode Overlay, Animated Badge & Emerald Stroke Feedback
        boolean isSelected = scan.id != null && selectedScanIds.contains(scan.id);

        if (isSelectionMode) {
            if (holder.layoutSelectionCheck != null) {
                holder.layoutSelectionCheck.setVisibility(View.VISIBLE);
                if (isSelected) {
                    holder.cardContainer.setStrokeColor(Color.parseColor("#059669"));
                    holder.cardContainer.setStrokeWidth(UiUtils.dpToPx(context, 3));
                    holder.layoutSelectionCheck.setBackgroundResource(R.drawable.bg_selection_check_selected);
                    
                    if (holder.ivCheckIcon != null) {
                        if (holder.ivCheckIcon.getVisibility() != View.VISIBLE) {
                            holder.ivCheckIcon.setVisibility(View.VISIBLE);
                            holder.ivCheckIcon.setScaleX(0.3f);
                            holder.ivCheckIcon.setScaleY(0.3f);
                            holder.ivCheckIcon.animate()
                                    .scaleX(1.0f)
                                    .scaleY(1.0f)
                                    .setDuration(180L)
                                    .setInterpolator(FAST_OUT_SLOW_IN)
                                    .start();
                        } else {
                            holder.ivCheckIcon.setVisibility(View.VISIBLE);
                            holder.ivCheckIcon.setScaleX(1.0f);
                            holder.ivCheckIcon.setScaleY(1.0f);
                        }
                    }

                    if (holder.viewSelectionScrim != null) {
                        holder.viewSelectionScrim.setVisibility(View.VISIBLE);
                        holder.viewSelectionScrim.setAlpha(1.0f);
                    }
                } else {
                    holder.cardContainer.setStrokeWidth(0);
                    holder.layoutSelectionCheck.setBackgroundResource(R.drawable.bg_selection_check_unselected);
                    if (holder.ivCheckIcon != null) {
                        holder.ivCheckIcon.setVisibility(View.GONE);
                    }
                    if (holder.viewSelectionScrim != null) {
                        holder.viewSelectionScrim.setVisibility(View.GONE);
                    }
                }
            }
        } else {
            if (holder.layoutSelectionCheck != null) {
                holder.layoutSelectionCheck.setVisibility(View.GONE);
            }
            if (holder.ivCheckIcon != null) {
                holder.ivCheckIcon.setVisibility(View.GONE);
            }
            if (holder.viewSelectionScrim != null) {
                holder.viewSelectionScrim.setVisibility(View.GONE);
            }
            holder.cardContainer.setStrokeWidth(0);
        }

        // 6. Tactile 0.97f Press-Scale Spring & Click Handlers
        holder.cardContainer.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.97f)
                            .scaleY(0.97f)
                            .setDuration(90L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(160L)
                            .setInterpolator(FAST_OUT_SLOW_IN)
                            .start();
                    break;
                default:
                    break;
            }
            return false;
        });

        holder.cardContainer.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (isSelectionMode) {
                toggleSelection(scan);
            } else if (listener != null) {
                listener.onScanClick(scan);
            }
        });

        holder.cardContainer.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (!isSelectionMode) {
                setSelectionMode(true);
                toggleSelection(scan);
            }
            if (listener != null) {
                listener.onScanLongClick(scan);
            }
            return true;
        });

        // 7. Gentle Staggered Entrance Cascade on First Appearance
        int adapterPos = holder.getBindingAdapterPosition();
        if (adapterPos > lastAnimatedPosition && adapterPos < 10) {
            lastAnimatedPosition = adapterPos;
            holder.itemView.setAlpha(0f);
            holder.itemView.setTranslationY(UiUtils.dpToPx(context, 14));
            holder.itemView.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(adapterPos * 35L)
                    .setDuration(280L)
                    .setInterpolator(FAST_OUT_SLOW_IN)
                    .start();
        }
    }

    @NonNull
    private String resolveCropName(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.detectedCrop)
                && !"Unknown".equalsIgnoreCase(scan.diagnosis.detectedCrop)
                && !"Unknown Crop".equalsIgnoreCase(scan.diagnosis.detectedCrop)) {
            return scan.diagnosis.detectedCrop.trim();
        }
        if (!TextUtils.isEmpty(scan.cropType)
                && !"Unknown".equalsIgnoreCase(scan.cropType)
                && !"Unknown Crop".equalsIgnoreCase(scan.cropType)) {
            return scan.cropType.trim();
        }
        return "Crop Specimen";
    }

    @Nullable
    private String resolveLocationLabel(@NonNull DashboardModels.ScanRecord scan) {
        String sector = !TextUtils.isEmpty(scan.sectorName) ? scan.sectorName.trim() : null;
        String mode = !TextUtils.isEmpty(scan.mode)
                ? UiUtils.capitalizeWords(scan.mode.replace('_', ' '))
                : null;

        if (!TextUtils.isEmpty(sector) && !TextUtils.isEmpty(mode)
                && !sector.equalsIgnoreCase(mode)) {
            return sector + " • " + mode;
        }
        if (!TextUtils.isEmpty(sector)) return sector;
        if (!TextUtils.isEmpty(scan.notes)) return scan.notes.trim();
        if (!TextUtils.isEmpty(mode)) return mode;
        if (!TextUtils.isEmpty(scan.type)) return UiUtils.capitalizeWords(scan.type) + " Scan";
        return null;
    }

    @Nullable
    private String resolveMetricBadge(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis == null) return null;
        if (scan.diagnosis.confidence > 0.0) {
            int pct = (int) Math.round(scan.diagnosis.confidence * 100.0);
            if (pct > 0 && pct <= 100) {
                return pct + "%";
            }
        }
        if (scan.diagnosis.ndviEstimate > 0.0) {
            return String.format(Locale.US, "NDVI %.2f", scan.diagnosis.ndviEstimate);
        }
        return null;
    }

    @NonNull
    private String resolveSeverity(@NonNull DashboardModels.ScanRecord scan) {
        if (scan.diagnosis != null && !TextUtils.isEmpty(scan.diagnosis.severity)) {
            return scan.diagnosis.severity.trim();
        }
        if (!TextUtils.isEmpty(scan.severity)) {
            return scan.severity.trim();
        }
        return "healthy";
    }

    private void toggleSelection(DashboardModels.ScanRecord scan) {
        if (scan == null || scan.id == null) return;
        int index = scanList.indexOf(scan);
        if (selectedScanIds.contains(scan.id)) {
            selectedScanIds.remove(scan.id);
        } else {
            selectedScanIds.add(scan.id);
        }
        if (index >= 0) {
            notifyItemChanged(index);
        } else {
            notifyDataSetChanged();
        }
        if (listener != null) {
            listener.onSelectionChanged(selectedScanIds.size());
        }
    }

    static class ScanViewHolder extends RecyclerView.ViewHolder {
        final MaterialCardView cardContainer;
        final ImageView ivScanThumb;
        final View viewSelectionScrim;
        final View layoutSelectionCheck;
        final ImageView ivCheckIcon;
        final View dotStatus;
        final TextView tvStatusText;
        final TextView tvCropName;
        final TextView tvSectorLabel;
        final TextView tvTimeAgo;
        final TextView tvMetricBadge;

        ScanViewHolder(@NonNull View itemView) {
            super(itemView);
            cardContainer = itemView.findViewById(R.id.cardScanContainer);
            ivScanThumb = itemView.findViewById(R.id.ivScanThumb);
            viewSelectionScrim = itemView.findViewById(R.id.viewSelectionScrim);
            layoutSelectionCheck = itemView.findViewById(R.id.layoutSelectionCheck);
            ivCheckIcon = itemView.findViewById(R.id.ivCheckIcon);
            dotStatus = null;
            tvStatusText = null;
            tvCropName = null;
            tvSectorLabel = null;
            tvTimeAgo = null;
            tvMetricBadge = null;
        }
    }
}
