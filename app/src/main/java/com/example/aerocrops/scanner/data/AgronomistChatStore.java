package com.example.aerocrops.scanner.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.network.models.DashboardModels;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Persistent on-device store for Field Agronomist conversations, organized per plant/crop
 * (or per scan when the plant species is unknown) so growers can revisit prior prompts and
 * advice whenever they reopen that crop or browse saved plant chats.
 */
public final class AgronomistChatStore {

    private static final String PREFS_NAME = "farmvix_agronomist_chats";
    private static final String KEY_THREADS_JSON = "crop_chat_threads_v1";
    private static final int MAX_MESSAGES_PER_THREAD = 60;
    private static final int MAX_THREADS = 40;

    private static final Gson GSON = new Gson();
    private static final Type THREAD_MAP_TYPE = new TypeToken<Map<String, CropChatThread>>() {}.getType();

    public static final class SavedMessage {
        public String role; // "user" or "assistant"
        public String text;
        public long timestampMs;
        public String conditionTag;

        public SavedMessage() {}

        public SavedMessage(@NonNull String role, @NonNull String text, long timestampMs, @Nullable String conditionTag) {
            this.role = role;
            this.text = text;
            this.timestampMs = timestampMs;
            this.conditionTag = conditionTag;
        }
    }

    public static final class CropChatThread {
        public String threadKey;
        public String plantName;
        public String lastCondition;
        public String lastSeverity;
        public Double lastNdvi;
        public String lastThumbUrl;
        public String lastPathogen;
        public String lastSummary;
        public List<String> lastRecommendations;
        public List<String> savedFollowUps;
        public long updatedAtMs;
        public List<SavedMessage> messages = new ArrayList<>();

        @NonNull
        public DashboardModels.AgronomistScanContext toScanContext() {
            DashboardModels.AgronomistScanContext ctx = new DashboardModels.AgronomistScanContext();
            ctx.cropType = plantName;
            ctx.condition = lastCondition;
            ctx.severity = lastSeverity;
            ctx.ndviEstimate = lastNdvi;
            ctx.pathogen = lastPathogen;
            ctx.summary = lastSummary;
            ctx.recommendations = lastRecommendations;
            return ctx;
        }
    }

    private AgronomistChatStore() {}

    /**
     * Resolves a stable, case-insensitive thread key for a plant/crop (e.g. "crop:tomato"),
     * falling back to scan ID when the crop name is unknown.
     */
    @NonNull
    public static String resolveThreadKey(
            @Nullable DashboardModels.AgronomistScanContext ctx,
            @Nullable String scanId
    ) {
        String cleanPlant = extractCleanPlantName(ctx != null ? ctx.cropType : null);
        if (!cleanPlant.isEmpty()) {
            String normalized = cleanPlant.toLowerCase(Locale.US)
                    .replaceAll("[^a-z0-9]+", "_")
                    .replaceAll("^_+|_+$", "");
            if (!normalized.isEmpty()) {
                return "crop:" + normalized;
            }
        }
        if (!TextUtils.isEmpty(scanId)) {
            return "scan:" + scanId.trim();
        }
        String condition = ctx != null && !TextUtils.isEmpty(ctx.condition) ? ctx.condition.trim() : "";
        if (!condition.isEmpty()) {
            String normalized = condition.toLowerCase(Locale.US)
                    .replaceAll("[^a-z0-9]+", "_")
                    .replaceAll("^_+|_+$", "");
            if (!normalized.isEmpty()) {
                return "cond:" + normalized;
            }
        }
        return "general";
    }

    @NonNull
    public static String extractCleanPlantName(@Nullable String rawCrop) {
        if (TextUtils.isEmpty(rawCrop)) return "";
        String trimmed = rawCrop.trim();
        if (trimmed.isEmpty()
                || "Unknown Crop".equalsIgnoreCase(trimmed)
                || "Unknown".equalsIgnoreCase(trimmed)
                || "Auto".equalsIgnoreCase(trimmed)) {
            return "";
        }
        return trimmed;
    }

    @NonNull
    public static String resolveDisplayTitle(
            @Nullable DashboardModels.AgronomistScanContext ctx,
            @Nullable String fallbackTitle
    ) {
        String clean = extractCleanPlantName(ctx != null ? ctx.cropType : null);
        if (!clean.isEmpty()) return clean;
        if (!TextUtils.isEmpty(fallbackTitle)) return fallbackTitle.trim();
        if (ctx != null && !TextUtils.isEmpty(ctx.condition)) return ctx.condition.trim();
        return "General Field";
    }

    @Nullable
    public static synchronized CropChatThread getThread(@NonNull Context context, @NonNull String threadKey) {
        Map<String, CropChatThread> map = loadAllMap(context);
        return map.get(threadKey);
    }

    public static synchronized int getMessageCount(@NonNull Context context, @NonNull String threadKey) {
        CropChatThread thread = getThread(context, threadKey);
        return (thread != null && thread.messages != null) ? thread.messages.size() : 0;
    }

    @NonNull
    public static synchronized List<CropChatThread> listAllThreads(@NonNull Context context) {
        Map<String, CropChatThread> map = loadAllMap(context);
        List<CropChatThread> list = new ArrayList<>();
        for (CropChatThread t : map.values()) {
            if (t != null && t.messages != null && !t.messages.isEmpty()) {
                list.add(t);
            }
        }
        Collections.sort(list, (a, b) -> Long.compare(b.updatedAtMs, a.updatedAtMs));
        return list;
    }

    public static synchronized void appendMessage(
            @NonNull Context context,
            @NonNull String threadKey,
            @NonNull DashboardModels.AgronomistScanContext ctx,
            @Nullable String thumbUrl,
            @NonNull String role,
            @NonNull String text,
            @Nullable List<String> followUps
    ) {
        if (TextUtils.isEmpty(threadKey) || TextUtils.isEmpty(text)) return;
        Map<String, CropChatThread> map = loadAllMap(context);
        CropChatThread thread = map.get(threadKey);
        if (thread == null) {
            thread = new CropChatThread();
            thread.threadKey = threadKey;
            thread.messages = new ArrayList<>();
            map.put(threadKey, thread);
        }

        String displayTitle = resolveDisplayTitle(ctx, thread.plantName);
        thread.plantName = displayTitle;
        if (!TextUtils.isEmpty(ctx.condition)) thread.lastCondition = ctx.condition.trim();
        if (!TextUtils.isEmpty(ctx.severity)) thread.lastSeverity = ctx.severity.trim();
        if (ctx.ndviEstimate != null && ctx.ndviEstimate > 0) thread.lastNdvi = ctx.ndviEstimate;
        if (!TextUtils.isEmpty(thumbUrl)) thread.lastThumbUrl = thumbUrl;
        if (!TextUtils.isEmpty(ctx.pathogen)) thread.lastPathogen = ctx.pathogen.trim();
        if (!TextUtils.isEmpty(ctx.summary)) thread.lastSummary = ctx.summary.trim();
        if (ctx.recommendations != null && !ctx.recommendations.isEmpty()) {
            thread.lastRecommendations = new ArrayList<>(ctx.recommendations);
        }
        if (followUps != null && !followUps.isEmpty()) {
            thread.savedFollowUps = new ArrayList<>(followUps);
        }

        long now = System.currentTimeMillis();
        thread.updatedAtMs = now;
        if (thread.messages == null) thread.messages = new ArrayList<>();
        thread.messages.add(new SavedMessage(role, text.trim(), now, thread.lastCondition));

        while (thread.messages.size() > MAX_MESSAGES_PER_THREAD) {
            thread.messages.remove(0);
        }

        pruneIfNeeded(map);
        saveAllMap(context, map);
    }

    public static synchronized void clearThread(@NonNull Context context, @NonNull String threadKey) {
        Map<String, CropChatThread> map = loadAllMap(context);
        if (map.remove(threadKey) != null) {
            saveAllMap(context, map);
        }
    }

    private static void pruneIfNeeded(@NonNull Map<String, CropChatThread> map) {
        if (map.size() <= MAX_THREADS) return;
        List<CropChatThread> all = new ArrayList<>(map.values());
        Collections.sort(all, (a, b) -> Long.compare(a.updatedAtMs, b.updatedAtMs));
        int toRemove = map.size() - MAX_THREADS;
        for (int i = 0; i < toRemove && i < all.size(); i++) {
            CropChatThread oldest = all.get(i);
            if (oldest != null && oldest.threadKey != null) {
                map.remove(oldest.threadKey);
            }
        }
    }

    @NonNull
    private static Map<String, CropChatThread> loadAllMap(@NonNull Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_THREADS_JSON, null);
        if (TextUtils.isEmpty(raw)) return new HashMap<>();
        try {
            Map<String, CropChatThread> parsed = GSON.fromJson(raw, THREAD_MAP_TYPE);
            return parsed != null ? new HashMap<>(parsed) : new HashMap<>();
        } catch (Throwable ignored) {
            return new HashMap<>();
        }
    }

    private static void saveAllMap(@NonNull Context context, @NonNull Map<String, CropChatThread> map) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_THREADS_JSON, GSON.toJson(map)).apply();
    }
}
