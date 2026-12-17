package com.example.aerocrops.scanner.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Low-latency Gemini 2.5 Neural TTS voice player:
 * 1. Sentence-chunked pipelining: synthesizes the opening 1–2 sentences first so speech starts fast
 *    while subsequent chunks download in the background.
 * 2. Background prefetch + in-flight coalescing: screens call prefetch() as soon as text appears
 *    so tapping Play starts from local WAV cache immediately (< 30ms).
 * 3. Graceful neural-scored local Android TTS fallback only when genuinely offline.
 */
public final class AgronomistVoicePlayer {

    public interface PlaybackListener {
        void onLoading(@NonNull String voiceName);
        void onPlaying(@NonNull String voiceLabel);
        void onCompleted();
        void onStopped();
        void onError(@NonNull String message);
    }

    private interface ChunkCallback {
        void onReady(@NonNull File wavFile);
        void onFailed();
    }

    private static final int FIRST_CHUNK_MAX_CHARS = 135;
    private static final int NEXT_CHUNK_MAX_CHARS = 340;
    private static final int MAX_TOTAL_CHARS = 1200;

    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Map<String, List<ChunkCallback>> IN_FLIGHT = new ConcurrentHashMap<>();

    private final Context appContext;
    private final AeroCropApiService apiService;
    private final SessionManager sessionManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private final PlaybackListener listener;

    @Nullable
    private MediaPlayer mediaPlayer;
    @Nullable
    private AudioManager audioManager;
    @Nullable
    private AudioFocusRequest audioFocusRequest;
    @Nullable
    private TextToSpeech fallbackTts;
    private boolean fallbackTtsReady = false;
    @Nullable
    private String pendingFallbackText;
    private int playbackGeneration = 0;
    private boolean isLoading = false;
    private boolean isPlaying = false;
    private boolean released = false;

    public AgronomistVoicePlayer(@NonNull Context context, @Nullable PlaybackListener listener) {
        this.appContext = context.getApplicationContext();
        this.apiService = ApiClient.getService(appContext);
        this.sessionManager = ApiClient.getSessionManager(appContext);
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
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

    /**
     * Silently pre-warms the opening chunk (and then chunk 2) into local WAV cache so tapping Play
     * starts speaking immediately with zero perceived wait.
     */
    public void prefetch(@Nullable String rawText) {
        if (released || TextUtils.isEmpty(rawText)) return;
        String clean = sanitizeText(rawText);
        if (clean.isEmpty()) return;

        List<String> chunks = splitIntoNaturalChunks(clean);
        if (chunks.isEmpty()) return;

        String voice = sessionManager.getPreferredAiVoice();
        fetchChunk(voice, chunks.get(0), new ChunkCallback() {
            @Override
            public void onReady(@NonNull File wavFile) {
                if (!released && chunks.size() > 1) {
                    fetchChunk(voice, chunks.get(1), null);
                }
            }

            @Override
            public void onFailed() {
                // Silent prefetch failure; real tap will retry or fall back
            }
        });
    }

    public void speak(@Nullable String rawText) {
        if (released || TextUtils.isEmpty(rawText)) return;

        String clean = sanitizeText(rawText);
        if (clean.isEmpty()) return;

        stopInternal(false);
        final int gen = ++playbackGeneration;
        final String voice = sessionManager.getPreferredAiVoice();
        final List<String> chunks = splitIntoNaturalChunks(clean);

        playChunkAt(gen, voice, chunks, 0, clean);
    }

    public void stop() {
        stopInternal(true);
    }

    private void stopInternal(boolean notify) {
        playbackGeneration++;
        isLoading = false;
        isPlaying = false;
        pendingFallbackText = null;
        releaseMediaPlayer();
        abandonAudioFocus();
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

    private void playChunkAt(
            int gen,
            @NonNull String voice,
            @NonNull List<String> chunks,
            int index,
            @NonNull String fullFallbackText
    ) {
        if (released || gen != playbackGeneration) return;
        if (index >= chunks.size()) {
            isLoading = false;
            isPlaying = false;
            abandonAudioFocus();
            if (listener != null) listener.onCompleted();
            return;
        }

        String chunkText = chunks.get(index);
        File cached = resolveCacheFile(voice, chunkText);

        // Immediately start pre-fetching the NEXT chunk in parallel so transitions are gapless
        if (index + 1 < chunks.size()) {
            fetchChunk(voice, chunks.get(index + 1), null);
        }

        if (cached != null && cached.exists() && cached.length() > 64) {
            isLoading = true;
            playWavChunk(gen, voice, chunks, index, cached);
            return;
        }

        if (index == 0) {
            isLoading = true;
            if (listener != null) listener.onLoading(voice);
        }

        fetchChunk(voice, chunkText, new ChunkCallback() {
            @Override
            public void onReady(@NonNull File wavFile) {
                if (released || gen != playbackGeneration) return;
                playWavChunk(gen, voice, chunks, index, wavFile);
            }

            @Override
            public void onFailed() {
                if (released || gen != playbackGeneration) return;
                if (index == 0) {
                    speakWithLocalFallback(gen, fullFallbackText);
                } else {
                    isLoading = false;
                    isPlaying = false;
                    if (listener != null) listener.onCompleted();
                }
            }
        });
    }

    private void playWavChunk(
            int gen,
            @NonNull String voice,
            @NonNull List<String> chunks,
            int index,
            @NonNull File wavFile
    ) {
        if (released || gen != playbackGeneration) return;
        releaseMediaPlayer();

        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(wavFile.getAbsolutePath());
            mp.setOnPreparedListener(player -> {
                if (released || gen != playbackGeneration) {
                    player.release();
                    return;
                }
                isLoading = false;
                isPlaying = true;
                requestAudioFocus();
                player.setVolume(1.0f, 1.0f);
                player.start();
                if (index == 0 && listener != null) {
                    listener.onPlaying(voice + " AI");
                }
            });
            mp.setOnCompletionListener(player -> {
                releaseMediaPlayer();
                if (released || gen != playbackGeneration) return;
                playChunkAt(gen, voice, chunks, index + 1, "");
            });
            mp.setOnErrorListener((player, what, extra) -> {
                isLoading = false;
                isPlaying = false;
                releaseMediaPlayer();
                if (!released && gen == playbackGeneration && listener != null) {
                    listener.onError("Audio playback interrupted");
                }
                return true;
            });
            mediaPlayer = mp;
            mp.prepareAsync();
        } catch (Exception e) {
            isLoading = false;
            isPlaying = false;
            releaseMediaPlayer();
            if (!released && gen == playbackGeneration && listener != null) {
                listener.onError("Unable to play audio clip");
            }
        }
    }

    private void fetchChunk(
            @NonNull String voice,
            @NonNull String chunkText,
            @Nullable ChunkCallback callback
    ) {
        File cacheFile = resolveCacheFile(voice, chunkText);
        if (cacheFile != null && cacheFile.exists() && cacheFile.length() > 64) {
            if (callback != null) {
                mainHandler.post(() -> callback.onReady(cacheFile));
            }
            return;
        }

        String key = voice + "|" + chunkText;
        List<ChunkCallback> existing = IN_FLIGHT.get(key);
        if (existing != null) {
            if (callback != null) existing.add(callback);
            return;
        }

        List<ChunkCallback> waiters = new CopyOnWriteArrayList<>();
        if (callback != null) waiters.add(callback);
        List<ChunkCallback> raced = IN_FLIGHT.putIfAbsent(key, waiters);
        if (raced != null) {
            if (callback != null) raced.add(callback);
            return;
        }

        DashboardModels.AgronomistSpeakRequest req = new DashboardModels.AgronomistSpeakRequest(chunkText, voice);
        apiService.speakAgronomist(req).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(@NonNull Call<ResponseBody> call, @NonNull Response<ResponseBody> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    notifyWaitersFailure(key);
                    return;
                }
                ResponseBody body = response.body();
                IO_EXECUTOR.execute(() -> {
                    try {
                        byte[] bytes = body.bytes();
                        body.close();
                        if (bytes.length <= 44) {
                            notifyWaitersFailure(key);
                            return;
                        }
                        File target = cacheFile != null
                                ? cacheFile
                                : new File(appContext.getCacheDir(), "aerocrop_voice_tmp_" + System.currentTimeMillis() + ".wav");
                        File tmp = new File(target.getParentFile(), target.getName() + ".part");
                        try (FileOutputStream fos = new FileOutputStream(tmp)) {
                            fos.write(bytes);
                        }
                        if (!tmp.renameTo(target)) {
                            try (FileOutputStream fos = new FileOutputStream(target)) {
                                fos.write(bytes);
                            }
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                        }
                        notifyWaitersSuccess(key, target);
                    } catch (Exception e) {
                        notifyWaitersFailure(key);
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Call<ResponseBody> call, @NonNull Throwable t) {
                notifyWaitersFailure(key);
            }
        });
    }

    private void notifyWaitersSuccess(@NonNull String key, @NonNull File wavFile) {
        List<ChunkCallback> waiters = IN_FLIGHT.remove(key);
        if (waiters == null || waiters.isEmpty()) return;
        mainHandler.post(() -> {
            for (ChunkCallback cb : waiters) {
                if (cb != null) cb.onReady(wavFile);
            }
        });
    }

    private void notifyWaitersFailure(@NonNull String key) {
        List<ChunkCallback> waiters = IN_FLIGHT.remove(key);
        if (waiters == null || waiters.isEmpty()) return;
        mainHandler.post(() -> {
            for (ChunkCallback cb : waiters) {
                if (cb != null) cb.onFailed();
            }
        });
    }

    /**
     * Splits text on sentence boundaries so chunk 0 is short (~185 chars) for instant start
     * and remaining chunks are ~360 chars to minimize network calls.
     */
    @NonNull
    public static List<String> splitIntoNaturalChunks(@NonNull String cleanText) {
        List<String> result = new ArrayList<>();
        if (cleanText.length() <= FIRST_CHUNK_MAX_CHARS + 50) {
            result.add(cleanText);
            return result;
        }

        List<String> sentences = splitSentences(cleanText);
        StringBuilder current = new StringBuilder();
        int limit = FIRST_CHUNK_MAX_CHARS;

        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (trimmed.isEmpty()) continue;

            if (current.length() > 0 && current.length() + 1 + trimmed.length() > limit) {
                result.add(current.toString().trim());
                current.setLength(0);
                limit = NEXT_CHUNK_MAX_CHARS;
            }
            if (current.length() > 0) current.append(' ');
            current.append(trimmed);
        }

        if (current.length() > 0) {
            result.add(current.toString().trim());
        }
        return result;
    }

    @NonNull
    private static List<String> splitSentences(@NonNull String text) {
        List<String> out = new ArrayList<>();
        int len = text.length();
        int start = 0;
        for (int i = 0; i < len; i++) {
            char c = text.charAt(i);
            if ((c == '.' || c == '!' || c == '?')
                    && i + 1 < len
                    && Character.isWhitespace(text.charAt(i + 1))) {
                out.add(text.substring(start, i + 1).trim());
                int next = i + 1;
                while (next < len && Character.isWhitespace(text.charAt(next))) {
                    next++;
                }
                start = next;
                i = next - 1;
            }
        }
        if (start < len) {
            String tail = text.substring(start).trim();
            if (!tail.isEmpty()) out.add(tail);
        }
        return out;
    }

    @NonNull
    private static String sanitizeText(@NonNull String raw) {
        String clean = raw.replaceAll("\\s+", " ").trim();
        if (clean.length() > MAX_TOTAL_CHARS) {
            clean = clean.substring(0, MAX_TOTAL_CHARS);
        }
        return clean;
    }

    private void speakWithLocalFallback(int gen, @NonNull String text) {
        if (released || gen != playbackGeneration) return;
        isLoading = false;
        if (fallbackTts == null) {
            pendingFallbackText = text;
            fallbackTts = new TextToSpeech(appContext, status -> {
                if (released || gen != playbackGeneration) return;
                if (status == TextToSpeech.SUCCESS && fallbackTts != null) {
                    fallbackTts.setLanguage(Locale.US);
                    selectBestLocalVoice(fallbackTts);
                    fallbackTts.setPitch(1.0f);
                    fallbackTts.setSpeechRate(0.95f);
                    fallbackTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String utteranceId) {
                            mainHandler.post(() -> {
                                if (!released && gen == playbackGeneration) {
                                    isPlaying = true;
                                    if (listener != null) listener.onPlaying("Offline Voice");
                                }
                            });
                        }

                        @Override
                        public void onDone(String utteranceId) {
                            mainHandler.post(() -> {
                                isPlaying = false;
                                if (!released && gen == playbackGeneration && listener != null) {
                                    listener.onCompleted();
                                }
                            });
                        }

                        @Override
                        public void onError(String utteranceId) {
                            mainHandler.post(() -> {
                                isPlaying = false;
                                if (!released && gen == playbackGeneration && listener != null) {
                                    listener.onError("Voice playback failed");
                                }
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
            byte[] digest = md.digest((voice + "|v2|" + text).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                hex.append(String.format(Locale.US, "%02x", digest[i]));
            }
            return new File(appContext.getCacheDir(), "aerocrop_voice_" + hex + ".wav");
        } catch (Exception e) {
            return null;
        }
    }

    private void requestAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build();
                audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(attrs)
                        .build();
                audioManager.requestAudioFocus(audioFocusRequest);
            } else {
                //noinspection deprecation
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
        } catch (Exception ignored) {
        }
    }

    private void abandonAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                audioManager.abandonAudioFocusRequest(audioFocusRequest);
                audioFocusRequest = null;
            } else {
                //noinspection deprecation
                audioManager.abandonAudioFocus(null);
            }
        } catch (Exception ignored) {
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
