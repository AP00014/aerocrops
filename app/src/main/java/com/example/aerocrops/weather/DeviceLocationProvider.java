package com.example.aerocrops.weather;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.io.InputStream;
import java.util.List;

/**
 * Lightweight, zero-Play-Services device GPS & EXIF photo location provider.
 * Works across Android 9 (API 28) through Android 15+ using Android's native LocationManager
 * (GPS + Network + Passive) and synchronizes fresh coordinates directly into WeatherRepository.
 */
public final class DeviceLocationProvider {

    private static final String PREFS_NAME = "aerocrop_device_location";
    private static final String KEY_LAT = "last_lat";
    private static final String KEY_LNG = "last_lng";
    private static final String KEY_UPDATED_AT = "last_updated_ms";
    private static final long FRESH_FIX_MAX_AGE_MS = 5 * 60 * 1000L; // 5 minutes

    public static final class Coordinates {
        public final double latitude;
        public final double longitude;
        public final float accuracyMeters;
        public final String source;

        public Coordinates(double latitude, double longitude, float accuracyMeters, @NonNull String source) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
            this.source = source;
        }
    }

    public interface LocationCallback {
        void onLocationResolved(@Nullable Coordinates coords);
    }

    private DeviceLocationProvider() {}

    public static boolean hasLocationPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Returns the freshest valid device coordinates immediately without blocking
     * (checking GPS/Network/Passive lastKnownLocation, then persisted GPS fix, then WeatherAPI resolved coords).
     */
    @Nullable
    @SuppressLint("MissingPermission")
    public static Coordinates getLastBestCoordinates(@NonNull Context context) {
        Context app = context.getApplicationContext();

        if (hasLocationPermission(app)) {
            LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                Location best = null;
                List<String> providers = lm.getProviders(true);
                for (String provider : providers) {
                    try {
                        Location loc = lm.getLastKnownLocation(provider);
                        if (loc == null || !isValid(loc.getLatitude(), loc.getLongitude())) continue;
                        if (best == null || isBetterLocation(loc, best)) {
                            best = loc;
                        }
                    } catch (SecurityException | IllegalArgumentException ignored) {
                    }
                }
                if (best != null) {
                    persistCoordinates(app, best.getLatitude(), best.getLongitude());
                    return new Coordinates(
                            best.getLatitude(),
                            best.getLongitude(),
                            best.getAccuracy(),
                            best.getProvider() != null ? best.getProvider() : "device"
                    );
                }
            }
        }

        // Fall back to last persisted GPS fix
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.contains(KEY_LAT) && prefs.contains(KEY_LNG)) {
            double lat = Double.longBitsToDouble(prefs.getLong(KEY_LAT, 0L));
            double lng = Double.longBitsToDouble(prefs.getLong(KEY_LNG, 0L));
            if (isValid(lat, lng)) {
                return new Coordinates(lat, lng, 500f, "cached_gps");
            }
        }

        // Fall back to WeatherRepository's real resolved coordinates (e.g. from auto:ip)
        WeatherRepository repo = WeatherRepository.getInstance(app);
        Double wLat = repo.getLastKnownLat();
        Double wLng = repo.getLastKnownLng();
        if (wLat != null && wLng != null && isValid(wLat, wLng)) {
            return new Coordinates(wLat, wLng, 2000f, "weather_ip");
        }
        return null;
    }

    /**
     * Requests a fresh single GPS/Network location fix on the main looper with a fast timeout.
     * Immediately updates WeatherRepository when a real fix arrives.
     */
    @SuppressLint("MissingPermission")
    public static void requestFreshCoordinates(
            @NonNull Context context,
            long timeoutMs,
            @NonNull LocationCallback callback
    ) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());

        if (!hasLocationPermission(app)) {
            Coordinates fallback = getLastBestCoordinates(app);
            main.post(() -> callback.onLocationResolved(fallback));
            return;
        }

        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            Coordinates fallback = getLastBestCoordinates(app);
            main.post(() -> callback.onLocationResolved(fallback));
            return;
        }

        // Check if we already have a very fresh (< 5 min) accurate fix
        Location immediateBest = null;
        long now = System.currentTimeMillis();
        for (String provider : lm.getProviders(true)) {
            try {
                Location loc = lm.getLastKnownLocation(provider);
                if (loc != null && isValid(loc.getLatitude(), loc.getLongitude())) {
                    if (immediateBest == null || isBetterLocation(loc, immediateBest)) {
                        immediateBest = loc;
                    }
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        if (immediateBest != null
                && (now - immediateBest.getTime()) < FRESH_FIX_MAX_AGE_MS
                && immediateBest.getAccuracy() <= 150f) {
            persistCoordinates(app, immediateBest.getLatitude(), immediateBest.getLongitude());
            Coordinates coords = new Coordinates(
                    immediateBest.getLatitude(),
                    immediateBest.getLongitude(),
                    immediateBest.getAccuracy(),
                    immediateBest.getProvider() != null ? immediateBest.getProvider() : "device"
            );
            main.post(() -> callback.onLocationResolved(coords));
            return;
        }

        final boolean[] delivered = {false};
        final Location fallbackLoc = immediateBest;

        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                if (delivered[0] || !isValid(location.getLatitude(), location.getLongitude())) return;
                delivered[0] = true;
                try {
                    lm.removeUpdates(this);
                } catch (SecurityException ignored) {
                }
                persistCoordinates(app, location.getLatitude(), location.getLongitude());
                callback.onLocationResolved(new Coordinates(
                        location.getLatitude(),
                        location.getLongitude(),
                        location.getAccuracy(),
                        location.getProvider() != null ? location.getProvider() : "live"
                ));
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {}

            @Override
            public void onProviderEnabled(@NonNull String provider) {}

            @Override
            public void onProviderDisabled(@NonNull String provider) {}
        };

        boolean requestedAny = false;
        String[] preferred = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
        for (String provider : preferred) {
            try {
                if (lm.isProviderEnabled(provider)) {
                    lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper());
                    requestedAny = true;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }

        if (!requestedAny) {
            Coordinates fallback = fallbackLoc != null
                    ? new Coordinates(fallbackLoc.getLatitude(), fallbackLoc.getLongitude(), fallbackLoc.getAccuracy(), "last_known")
                    : getLastBestCoordinates(app);
            main.post(() -> callback.onLocationResolved(fallback));
            return;
        }

        main.postDelayed(() -> {
            if (delivered[0]) return;
            delivered[0] = true;
            try {
                lm.removeUpdates(listener);
            } catch (SecurityException ignored) {
            }
            if (fallbackLoc != null && isValid(fallbackLoc.getLatitude(), fallbackLoc.getLongitude())) {
                persistCoordinates(app, fallbackLoc.getLatitude(), fallbackLoc.getLongitude());
                callback.onLocationResolved(new Coordinates(
                        fallbackLoc.getLatitude(),
                        fallbackLoc.getLongitude(),
                        fallbackLoc.getAccuracy(),
                        "last_known"
                ));
            } else {
                callback.onLocationResolved(getLastBestCoordinates(app));
            }
        }, Math.max(1500L, timeoutMs));
    }

    /**
     * Extracts GPS coordinates directly from a gallery photo's EXIF tags if the camera saved them.
     */
    @Nullable
    public static Coordinates extractExifCoordinates(@NonNull Context context, @NonNull Uri uri) {
        try (InputStream is = context.getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            ExifInterface exif = new ExifInterface(is);
            float[] latLong = new float[2];
            if (exif.getLatLong(latLong) && isValid(latLong[0], latLong[1])) {
                return new Coordinates(latLong[0], latLong[1], 25f, "photo_exif");
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void persistCoordinates(@NonNull Context app, double lat, double lng) {
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAT, Double.doubleToRawLongBits(lat))
                .putLong(KEY_LNG, Double.doubleToRawLongBits(lng))
                .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
                .apply();
        WeatherRepository.getInstance(app).updateDeviceCoordinates(lat, lng);
    }

    private static boolean isBetterLocation(@NonNull Location candidate, @NonNull Location currentBest) {
        long timeDelta = candidate.getTime() - currentBest.getTime();
        if (timeDelta > 2 * 60 * 1000L) return true;
        if (timeDelta < -2 * 60 * 1000L) return false;
        return candidate.getAccuracy() < currentBest.getAccuracy();
    }

    private static boolean isValid(double lat, double lng) {
        return !Double.isNaN(lat)
                && !Double.isNaN(lng)
                && !Double.isInfinite(lat)
                && !Double.isInfinite(lng)
                && lat >= -90.0 && lat <= 90.0
                && lng >= -180.0 && lng <= 180.0
                && !(Math.abs(lat) < 0.0001 && Math.abs(lng) < 0.0001);
    }
}
