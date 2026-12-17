package com.example.aerocrops.fields;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.example.aerocrops.R;
import com.example.aerocrops.common.TimeFormatUtils;
import com.example.aerocrops.network.models.DashboardModels;
import com.example.aerocrops.scanner.DiagnosticReportBinder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SectorAdapter extends RecyclerView.Adapter<SectorAdapter.SectorViewHolder> {

    public interface SectorListener {
        void onScanSector(@NonNull DashboardModels.SectorRecord sector);
        void onDeleteSector(@NonNull DashboardModels.SectorRecord sector);
    }

    private final Context context;
    private final SectorListener listener;
    private final List<DashboardModels.SectorRecord> sectors = new ArrayList<>();

    public SectorAdapter(@NonNull Context context, @NonNull SectorListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setSectors(@Nullable List<DashboardModels.SectorRecord> items) {
        sectors.clear();
        if (items != null) {
            sectors.addAll(items);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return sectors.size();
    }

    @NonNull
    @Override
    public SectorViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_sector_card, parent, false);
        return new SectorViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SectorViewHolder holder, int position) {
        DashboardModels.SectorRecord sector = sectors.get(position);
        holder.tvSectorName.setText(!TextUtils.isEmpty(sector.name) ? sector.name : "Field Sector");

        StringBuilder meta = new StringBuilder();
        meta.append(!TextUtils.isEmpty(sector.cropType) ? sector.cropType : "General Crop");
        if (sector.areaHa > 0) {
            meta.append(" • ").append(String.format(Locale.US, "%.1f ha", sector.areaHa));
        }
        if (!TextUtils.isEmpty(sector.gridCode)) {
            meta.append(" • ").append(sector.gridCode);
        }
        holder.tvSectorMeta.setText(meta.toString());

        if (sector.latestNdvi != null && sector.latestNdvi > 0) {
            holder.tvSectorNdvi.setText(String.format(Locale.US, "NDVI %.2f", sector.latestNdvi));
            holder.tvSectorNdvi.setVisibility(View.VISIBLE);
        } else {
            holder.tvSectorNdvi.setText("Not scanned");
            holder.tvSectorNdvi.setVisibility(View.VISIBLE);
        }

        String rel = TimeFormatUtils.formatRelativeTime(sector.lastScannedAt);
        holder.tvSectorLastScanned.setText(TextUtils.isEmpty(rel) ? "No leaf scans yet" : "Scanned " + rel);

        String health = !TextUtils.isEmpty(sector.healthStatus)
                ? sector.healthStatus.toLowerCase(Locale.US)
                : "healthy";
        if ("critical".equals(health)) {
            holder.layoutStatusPill.setBackgroundResource(R.drawable.bg_pill_crimson_risk);
            holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_red);
            holder.tvStatus.setText("Critical");
            holder.tvStatus.setTextColor(Color.parseColor("#DC2626"));
        } else if ("attention".equals(health)) {
            holder.layoutStatusPill.setBackgroundResource(R.drawable.bg_pill_amber_risk);
            holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_amber);
            holder.tvStatus.setText("Attention");
            holder.tvStatus.setTextColor(Color.parseColor("#D97706"));
        } else {
            holder.layoutStatusPill.setBackgroundResource(R.drawable.bg_pill_emerald_risk);
            holder.dotStatus.setBackgroundResource(R.drawable.ic_status_dot_emerald);
            holder.tvStatus.setText("Healthy");
            holder.tvStatus.setTextColor(Color.parseColor("#059669"));
        }

        DiagnosticReportBinder.attachTactileSpring(holder.cardItem, () -> listener.onScanSector(sector));
        DiagnosticReportBinder.attachTactileSpring(holder.btnScanSector, () -> listener.onScanSector(sector));
        DiagnosticReportBinder.attachTactileSpring(holder.btnDeleteSector, () -> listener.onDeleteSector(sector));
    }

    static class SectorViewHolder extends RecyclerView.ViewHolder {
        final View cardItem;
        final TextView tvSectorName;
        final TextView tvSectorMeta;
        final View layoutStatusPill;
        final View dotStatus;
        final TextView tvStatus;
        final TextView tvSectorNdvi;
        final TextView tvSectorLastScanned;
        final View btnScanSector;
        final View btnDeleteSector;

        SectorViewHolder(@NonNull View itemView) {
            super(itemView);
            cardItem = itemView.findViewById(R.id.cardSectorItem);
            tvSectorName = itemView.findViewById(R.id.tvSectorName);
            tvSectorMeta = itemView.findViewById(R.id.tvSectorMeta);
            layoutStatusPill = itemView.findViewById(R.id.layoutSectorStatusPill);
            dotStatus = itemView.findViewById(R.id.dotSectorStatus);
            tvStatus = itemView.findViewById(R.id.tvSectorStatus);
            tvSectorNdvi = itemView.findViewById(R.id.tvSectorNdvi);
            tvSectorLastScanned = itemView.findViewById(R.id.tvSectorLastScanned);
            btnScanSector = itemView.findViewById(R.id.btnScanSector);
            btnDeleteSector = itemView.findViewById(R.id.btnDeleteSector);
        }
    }
}
