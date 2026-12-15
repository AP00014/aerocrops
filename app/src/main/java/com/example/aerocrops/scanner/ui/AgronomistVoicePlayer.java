package com.example.aerocrops.scanner.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.aerocrops.network.AeroCropApiService;
import com.example.aerocrops.network.ApiClient;
import com.example.aerocrops.network.SessionManager;
import com.example.aerocrops.network.models.DashboardModels;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Natural neural AI voice player backed by Gemini 2.5 Flash Preview TTS (POST /api/v1/agronomist/speak).
 * Caches synthesized 24kHz WAV clips on disk for instant replay and falls back cleanly to the
 * highest-quality local Android neural TTS voice only when offline.
 */
public final class AgronomistVoicePlayer {

    public interface PlaybackListener {
        void onLoading(@NonNull String voiceName);
        void onPlaying(@NonNull String voiceLabel);
        void onCompleted();
        void onStopped();
        void onError(@NonNull String message);
    }

    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor();

    private final Context appContext;
    private final AeroCropApiService apiService;
    private final SessionManager sessionManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private final PlaybackListener listener;

    @Nullable
    private Call<ResponseBody> activeCall;
    @Nullable
    private MediaPlayer mediaPlayer;
    @Nullable
    private TextToSpeech fallbackTts;
    private boolean fallbackTtsReady = false;
    @Nullable
    private String pendingFallbackText;
    private boolean isLoading = false;
    private boolean isPlaying = false;
    private boolean released = false;

    public AgronomistVoicePlayer(@NonNull Context context, @Nullable PlaybackListener listener) {
        this.appContext = context.getApplicationContext();
        this.apiService = ApiClient.getService(appContext);
        this.sessionManager = ApiClient.getSessionManager(appContext);
        this.listener = listener;
    }

    public boolean isPlaying() {
        return isPlaying;
    }

    public boolean isLoading() {
        return isLoading;
    }

    public boolean isBusy() {
        return isLoading || isPlaying;
    }

    public void speak(@Nullable String rawText) {
        if (released || TextUtils.isEmpty(rawText)) return;

        String text = rawText.replaceAll("\\s+", " ").trim();
        if (text.length() > 1350) {
            text = text.substring(0, 1350);
        }

        stopInternal(false);

        String voice = sessionManager.getPreferredAiVoice();
        File cachedFile = resolveCacheFile(voice, text);

        if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 64) {
            playWavFile(cachedFile, voice + " AI");
            return;
        }

        isLoading = true;
        if (listener != null) listener.onLoading(voice);

        final String finalText = text;
        DashboardModels.AgronomistSpeakRequest request = new DashboardModels.AgronomistSpeakRequest(finalText, voice);
        activeCall = apiService.speakAgronomist(request);
        activeCall.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                if (released || call.isCanceled()) return;
                if (response.isSuccessful() && response.body() != null) {
                    ResponseBody body = response.body();
                    IO_EXECUTOR.execute(() -> {
                        try {
                            byte[] bytes = body.bytes();
                            body.close();
                            if (bytes.length <= 44) {
                                mainHandler.post(() -> speakWithLocalFallback(finalText));
                                return;
                            }
                            File target = cachedFile != null
                                    ? cachedFile
                                    : new File(appContext.getCacheDir(), "agronomist_tts_tmp.wav");
                            try (FileOutputStream fos = new FileOutputStream(target)) {
                                fos.write(bytes);
                            }
                            mainHandler.post(() -> {
                                if (!released && !call.isCanceled()) {
                                    playWavFile(target, voice + " AI");
                                }
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                if (!released && !call.isCanceled()) {
                                    speakWithLocalFallback(finalText);
                                }
                            });
                        }
                    });
                } else {
                    speakWithLocalFallback(finalText);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                if (released || call.isCanceled()) return;
                speakWithLocalFallback(finalText);
            }
        });
    }

    public void stop() {
        stopInternal(true);
    }

    private void stopInternal(boolean notify) {
        isLoading = false;
        isPlaying = false;
        pendingFallbackText = null;

        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
        }
        releaseMediaPlayer();
        if (fallbackTts != null) {
            try {
                fallbackTts.stop();
            } catch (Exception ignored) {
            }
        }
        if (notify && listener != null) {
            listener.onStopped();
        }
    }

    private void playWavFile(@NonNull File wavFile, @NonNull String voiceLabel) {
        if (released) return;
        releaseMediaPlayer();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(wavFile.getAbsolutePath());
            mp.setOnPreparedListener(player -> {
                if (released) {
                    player.release();
                    return;
                }
                isLoading = false;
                isPlaying = true;
                player.start();
                if (listener != null) listener.onPlaying(voiceLabel);
            });
            mp.setOnCompletionListener(player -> {
                isLoading = false;
                isPlaying = false;
                releaseMediaPlayer();
                if (!released && listener != null) listener.onCompleted();
            });
            mp.setOnErrorListener((player, what, extra) -> {
                isLoading = false;
                isPlaying = false;
                releaseMediaPlayer();
                if (!released && listener != null) listener.onError("Audio playback interrupted");
                return true;
            });
            mediaPlayer = mp;
            mp.prepareAsync();
        } catch (Exception e) {
            isLoading = false;
            isPlaying = false;
            releaseMediaPlayer();
            if (listener != null) listener.onError("Unable to play audio clip");
        }
    }

    private void speakWithLocalFallback(@NonNull String text) {
        if (released) return;
        isLoading = false;
        if (fallbackTts == null) {
            pendingFallbackText = text;
            fallbackTts = new TextToSpeech(appContext, status -> {
                if (released) return;
                if (status == TextToSpeech.SUCCESS && fallbackTts != null) {
                    fallbackTts.setLanguage(Locale.US);
                    selectBestLocalVoice(fallbackTts);
                    fallbackTts.setPitch(1.0f);
                    fallbackTts.setSpeechRate(0.95f);
                    fallbackTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            mainHandler.post(() -> {
                                if (!released) {
                                    isPlaying = true;
                                    if (listener != null) listener.onPlaying("Device Voice");
                                }
                            });
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            mainHandler.post(() -> {
                                isPlaying = false;
                                if (!released && listener != null) listener.onCompleted();
                            });
                        }

                        @Override
                        public void onError(String utteranceId) {
                            mainHandler.post(() -> {
                                isPlaying = false;
                                if (!released && listener != null) listener.onError("Voice playback failed");
                            });
                        }
                    });
                    fallbackTtsReady = true;
                    if (!TextUtils.isEmpty(pendingFallbackText)) {
                        String toSpeak = pendingFallbackText;
                        pendingFallbackText = null;
                        fallbackTts.speak(toSpeak, TextToSpeech.QUEUE_FLUSH, null, "aerocrop_fallback_tts");
                    }
                } else if (listener != null) {
                    listener.onError("Voice playback unavailable");
                }
            });
            return;
        }

        if (fallbackTtsReady) {
            fallbackTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aerocrop_fallback_tts");
        } else {
            pendingFallbackText = text;
        }
    }

    private static void selectBestLocalVoice(@NonNull TextToSpeech tts) {
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null || voices.isEmpty()) return;

            Voice best = null;
            int bestScore = Integer.MIN_VALUE;
            for (Voice v : voices) {
                if (v == null || v.getLocale() == null) continue;
                if (!"en".equalsIgnoreCase(v.getLocale().getLanguage())) continue;

                int score = v.getQuality();
                if ("US".equalsIgnoreCase(v.getLocale().getCountry())) score += 80;
                if (!v.isNetworkConnectionRequired()) score += 40;
                String name = v.getName() != null ? v.getName().toLowerCase(Locale.US) : "";
                if (name.contains("neural") || name.contains("wavenet") || name.contains("tpf") || name.contains("sfg")) {
                    score += 120;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = v;
                }
            }
            if (best != null) {
                tts.setVoice(best);
            }
        } catch (Exception ignored) {
        }
    }

    @Nullable
    private File resolveCacheFile(@NonNull String voice, @NonNull String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((voice + "|" + text).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                hex.append(String.format(Locale.US, "%02x", digest[i]));
            }
            return new File(appContext.getCacheDir(), "aerocrop_voice_" + hex + ".wav");
        } catch (Exception e) {
            return null;
        }
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    public void release() {
        released = true;
        stopInternal(false);
        if (fallbackTts != null) {
            try {
                fallbackTts.shutdown();
            } catch (Exception ignored) {
            }
            fallbackTts = null;
        }
    }
}
