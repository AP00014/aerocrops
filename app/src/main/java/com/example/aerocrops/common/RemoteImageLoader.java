package com.example.aerocrops.common;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Lightweight, RecyclerView-safe asynchronous remote image loader backed by OkHttp + LruCache.
 * Decodes with inSampleSize to prevent OOM and prevents view-recycling flicker via tag verification.
 */
public final class RemoteImageLoader {

    private static final int MAX_MEMORY_KB = (int) (Runtime.getRuntime().maxMemory() / 1024L);
    private static final int CACHE_SIZE_KB = Math.max(4096, MAX_MEMORY_KB / 8);

    private static final LruCache<String, Bitmap> MEMORY_CACHE = new LruCache<String, Bitmap>(CACHE_SIZE_KB) {
        @Override
        protected int sizeOf(@NonNull String key, @NonNull Bitmap bitmap) {
            return bitmap.getByteCount() / 1024;
        }
    };

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(4);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build();

    private RemoteImageLoader() {}

    public static void load(
            @Nullable ImageView target,
            @Nullable String url,
            int maxDimPx,
            @DrawableRes int fallbackRes
    ) {
        if (target == null) return;

        target.animate().cancel();
        target.setTag(url);
        if (TextUtils.isEmpty(url)) {
            if (fallbackRes != 0) {
                target.setImageResource(fallbackRes);
            } else {
                target.setImageDrawable(null);
            }
            target.setAlpha(1f);
            return;
        }

        String cacheKey = url + "#" + maxDimPx;
        Bitmap cached = MEMORY_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            target.setAlpha(1f);
            return;
        }

        // Clear any recycled image from previous ViewHolder binding while loading
        target.setImageDrawable(null);

        EXECUTOR.execute(() -> {
            Bitmap decoded = fetchAndDecode(url, maxDimPx);
            if (decoded != null) {
                MEMORY_CACHE.put(cacheKey, decoded);
            }
            MAIN_HANDLER.post(() -> {
                Object currentTag = target.getTag();
                if (!url.equals(currentTag)) return;

                if (decoded != null && !decoded.isRecycled()) {
                    target.setAlpha(0f);
                    target.setImageBitmap(decoded);
                    target.animate().alpha(1f).setDuration(180L).start();
                } else if (fallbackRes != 0) {
                    target.setImageResource(fallbackRes);
                    target.setAlpha(1f);
                }
            });
        });
    }

    @Nullable
    private static Bitmap fetchAndDecode(@NonNull String url, int maxDimPx) {
        Request request = new Request.Builder().url(url).get().build();
        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) return null;
            ResponseBody body = response.body();
            if (body == null) return null;

            byte[] bytes = body.bytes();
            if (bytes.length == 0) return null;

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;

            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int computeInSampleSize(int width, int height, int maxDimPx) {
        int sample = 1;
        int longest = Math.max(width, height);
        while (longest / (sample * 2) >= maxDimPx) {
            sample *= 2;
        }
        return sample;
    }
}
