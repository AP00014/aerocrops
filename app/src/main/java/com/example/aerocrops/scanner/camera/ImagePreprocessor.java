package com.example.aerocrops.scanner.camera;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Memory-safe EXIF-aware image preprocessor for field crop scans.
 * Downscales camera/gallery photos to <= 1280px JPEG @ 86% (~150-350 KB).
 */
public final class ImagePreprocessor {

    private static final int MAX_DIMENSION_PX = 1280;
    private static final int JPEG_QUALITY = 86;

    private ImagePreprocessor() {}

    public static final class ProcessedImage {
        public final File uploadFile;
        public final Bitmap previewBitmap;
        public final int width;
        public final int height;
        public final long sizeBytes;

        public ProcessedImage(File uploadFile, Bitmap previewBitmap, int width, int height, long sizeBytes) {
            this.uploadFile = uploadFile;
            this.previewBitmap = previewBitmap;
            this.width = width;
            this.height = height;
            this.sizeBytes = sizeBytes;
        }
    }

    @NonNull
    public static ProcessedImage processCapturedFile(@NonNull Context context, @NonNull File rawFile)
            throws IOException {
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try {
            ExifInterface exif = new ExifInterface(rawFile.getAbsolutePath());
            orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
        } catch (IOException ignored) {
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(rawFile.getAbsolutePath(), bounds);

        BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
        decodeOpts.inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX);
        decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap decoded = BitmapFactory.decodeFile(rawFile.getAbsolutePath(), decodeOpts);
        if (decoded == null) {
            throw new IOException("Failed to decode captured image");
        }

        return finalizeBitmap(context, decoded, orientation);
    }

    @NonNull
    public static ProcessedImage processGalleryUri(@NonNull Context context, @NonNull Uri uri)
            throws IOException {
        ContentResolver resolver = context.getContentResolver();

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream exifStream = resolver.openInputStream(uri)) {
            if (exifStream != null) {
                ExifInterface exif = new ExifInterface(exifStream);
                orientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                );
            }
        } catch (Exception ignored) {
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream boundsStream = resolver.openInputStream(uri)) {
            if (boundsStream == null) throw new IOException("Unable to read selected image");
            BitmapFactory.decodeStream(boundsStream, null, bounds);
        }

        BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
        decodeOpts.inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX);
        decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap decoded;
        try (InputStream imgStream = resolver.openInputStream(uri)) {
            if (imgStream == null) throw new IOException("Unable to open selected image");
            decoded = BitmapFactory.decodeStream(imgStream, null, decodeOpts);
        }

        if (decoded == null) {
            throw new IOException("Unsupported or corrupted image file");
        }

        return finalizeBitmap(context, decoded, orientation);
    }

    private static ProcessedImage finalizeBitmap(
            @NonNull Context context,
            @NonNull Bitmap decoded,
            int exifOrientation
    ) throws IOException {
        Bitmap oriented = applyExifOrientation(decoded, exifOrientation);
        if (oriented != decoded) decoded.recycle();

        Bitmap scaled = scaleDownIfNeeded(oriented, MAX_DIMENSION_PX);
        if (scaled != oriented) oriented.recycle();

        File outFile = new File(context.getCacheDir(), "aerocrop_opt_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)) {
                throw new IOException("Failed to compress JPEG");
            }
            fos.flush();
        }

        Bitmap preview = scaleDownIfNeeded(scaled, 512);
        int finalW = scaled.getWidth();
        int finalH = scaled.getHeight();
        if (preview != scaled) scaled.recycle();

        return new ProcessedImage(outFile, preview, finalW, finalH, outFile.length());
    }

    private static int computeInSampleSize(int width, int height, int maxDim) {
        int sampleSize = 1;
        int longest = Math.max(width, height);
        while (longest / (sampleSize * 2) >= maxDim) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    private static Bitmap scaleDownIfNeeded(@NonNull Bitmap src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        int longest = Math.max(w, h);
        if (longest <= maxDim) return src;

        float ratio = (float) maxDim / longest;
        int newW = Math.max(1, Math.round(w * ratio));
        int newH = Math.max(1, Math.round(h * ratio));
        return Bitmap.createScaledBitmap(src, newW, newH, true);
    }

    private static Bitmap applyExifOrientation(@NonNull Bitmap src, int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270f);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.postScale(1f, -1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270f);
                matrix.postScale(-1f, 1f);
                break;
            default:
                return src;
        }
        return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
    }
}
