/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.sdl.SDL_AudioSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.diaoyugan.music_player.client.config.MusicPlayerConfig;
import top.diaoyugan.music_player.client.library.MusicAlbumLoader;
import top.diaoyugan.music_player.client.library.MusicTrack;
import top.diaoyugan.music_player.client.ui.MusicPlayerScreenMarker;
import top.diaoyugan.music_player.client.ui.MusicPlayerToast;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ConcurrentHashMap;

import static org.lwjgl.sdl.SDLAudio.SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK;
import static org.lwjgl.sdl.SDLAudio.SDL_AUDIO_S16;
import static org.lwjgl.sdl.SDLAudio.SDL_ClearAudioStream;
import static org.lwjgl.sdl.SDLAudio.SDL_DestroyAudioStream;
import static org.lwjgl.sdl.SDLAudio.SDL_FlushAudioStream;
import static org.lwjgl.sdl.SDLAudio.SDL_GetAudioStreamQueued;
import static org.lwjgl.sdl.SDLAudio.SDL_GetCurrentAudioDriver;
import static org.lwjgl.sdl.SDLAudio.SDL_OpenAudioDeviceStream;
import static org.lwjgl.sdl.SDLAudio.SDL_PauseAudioStreamDevice;
import static org.lwjgl.sdl.SDLAudio.SDL_PutAudioStreamData;
import static org.lwjgl.sdl.SDLAudio.SDL_ResumeAudioStreamDevice;
import static org.lwjgl.sdl.SDLAudio.SDL_SetAudioStreamGain;
import static org.lwjgl.sdl.SDLError.SDL_GetError;
import static org.lwjgl.sdl.SDLInit.SDL_INIT_AUDIO;
import static org.lwjgl.sdl.SDLInit.SDL_InitSubSystem;
import static org.lwjgl.sdl.SDLInit.SDL_QuitSubSystem;

public final class SdlMusicPlayer implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger("music_player");
    private static final int DECODE_CHUNK_BYTES = 64 * 1024;
    private static final int MAX_QUEUED_BYTES = 512 * 1024;

    private volatile boolean running;
    private volatile boolean paused;
    private volatile boolean pauseRequested;
    private volatile int requestedIndex = -1;
    private volatile int currentIndex = -1;
    private volatile long activeStream;
    private volatile int volumePercent;
    private volatile String lastError;
    private volatile double requestedSeek = -1.0D;
    private volatile long decodedFrames;
    private volatile long audibleFrames;
    private volatile long totalFrames;
    private volatile float sampleRate;
    private volatile int bytesPerFrame;
    private volatile PlaybackMode playbackMode;
    private volatile MusicTrack activeTrack;
    private final java.util.Map<net.minecraft.resources.Identifier, Long> durationCache = new ConcurrentHashMap<>();

    private Minecraft minecraft;
    private volatile List<MusicTrack> playlist = List.of();
    private volatile List<MusicTrack> playbackQueue = List.of();
    private MusicAlbumLoader albumLoader;
    private Thread playbackThread;
    private int pendingStartIndex = -1;
    private boolean closing;

    private final MusicPlayerConfig config;

    public SdlMusicPlayer(MusicPlayerConfig config) {
        this.config = config;
        this.volumePercent = config.volume();
        this.playbackMode = config.playbackMode();
    }

    public void initialize(Minecraft minecraft) {
        synchronized (this) {
            this.minecraft = minecraft;
            this.albumLoader = new MusicAlbumLoader(minecraft);
        }
        refreshPlaylist();
    }

    public void refreshPlaylist() {
        Minecraft client = minecraft;
        if (client == null) {
            return;
        }
        refreshPlaylist(client.getResourceManager());
    }

    public void refreshPlaylist(ResourceManager resources) {
        if (minecraft == null || albumLoader == null) {
            return;
        }
        stop();
        synchronized (this) {
            playlist = scanMusic(resources);
            playbackQueue = playlist;
            currentIndex = -1;
            activeTrack = null;
            lastError = playlist.isEmpty() ? "No supported music found" : null;
        }
        LOGGER.info("Created music playlist with {} tracks", playlist.size());
    }

    public List<MusicTrack> playlist() {
        return playlist;
    }

    public MusicTrack currentTrack() {
        return activeTrack;
    }

    public Component currentTrackName() {
        MusicTrack track = currentTrack();
        return track == null
                ? Component.translatableWithFallback("music_player.player.none", "No track selected")
                : track.displayName();
    }

    public Component statusText() {
        if (lastError != null) {
            return Component.translatableWithFallback("music_player.player.error", "Unavailable");
        }
        if (!running) {
            return Component.translatableWithFallback("music_player.player.stopped", "Stopped");
        }
        return paused
                ? Component.translatableWithFallback("music_player.player.paused", "Paused")
                : Component.translatableWithFallback("music_player.player.playing", "Playing");
    }

    public int statusColor() {
        if (lastError != null) {
            return 0xFF8B3A3A;
        }
        if (!running) {
            return 0xFF666666;
        }
        return paused ? 0xFF8A6D2F : 0xFF3C6E47;
    }

    public String lastError() {
        return lastError;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isPaused() {
        return paused;
    }

    public int volumePercent() {
        return volumePercent;
    }

    public PlaybackMode playbackMode() {
        return playbackMode;
    }

    public void setPlaybackMode(PlaybackMode mode) {
        playbackMode = mode == null ? PlaybackMode.ALL_LOOP : mode;
        config.setPlaybackMode(playbackMode);
    }

    public synchronized void setPlaybackQueue(List<MusicTrack> tracks) {
        List<MusicTrack> nextQueue = List.copyOf(tracks);
        if (running && activeTrack != null && !nextQueue.contains(activeTrack)) {
            List<MusicTrack> withCurrent = new ArrayList<>(nextQueue.size() + 1);
            withCurrent.add(activeTrack);
            withCurrent.addAll(nextQueue);
            nextQueue = List.copyOf(withCurrent);
        }
        playbackQueue = nextQueue;
        int nextIndex = activeTrack == null ? -1 : nextQueue.indexOf(activeTrack);
        if (!running || nextIndex >= 0) {
            currentIndex = nextIndex;
        }
    }

    public double progress() {
        long total = totalFrames;
        if (!running || total <= 0L) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(1.0D, audibleFrames / (double) total));
    }

    public Duration duration() {
        long frames = totalFrames;
        float rate = sampleRate;
        if (!running || frames <= 0L || rate <= 0.0F) {
            return Duration.ZERO;
        }
        return Duration.ofMillis(Math.max(0L, Math.round(frames * 1_000.0D / rate)));
    }

    public synchronized void seek(double progress) {
        if (!running || currentIndex < 0) {
            return;
        }
        requestedSeek = Math.max(0.0D, Math.min(1.0D, progress));
        audibleFrames = totalFrames > 0L ? Math.round(totalFrames * requestedSeek) : 0L;
        requestedIndex = currentIndex;
    }

    public void setVolumePercent(int value) {
        volumePercent = Math.max(0, Math.min(100, value));
        config.setVolume(volumePercent);
    }

    private List<MusicTrack> scanMusic(ResourceManager resources) {
        List<MusicTrack> tracks = new ArrayList<>(resources.listResources("sounds", id -> {
                    String path = id.getPath();
                    return path.endsWith(".ogg")
                            && (path.startsWith("sounds/music/") || path.startsWith("sounds/records/"));
                })
                .keySet()
                .stream()
                .map(MusicTrack::fromVanillaResource)
                .toList());
        Path externalRoot = FabricLoader.getInstance().getGameDir().resolve("music_player");
        tracks.addAll(albumLoader.load(resources, externalRoot));
        tracks.sort(MusicTrack::compareTo);
        return List.copyOf(tracks);
    }

    public synchronized void play(MusicTrack track) {
        int index = playbackQueue.indexOf(track);
        if (index < 0) {
            playbackQueue = playlist;
            index = playbackQueue.indexOf(track);
        }
        if (index >= 0) {
            play(index);
        }
    }

    public synchronized void playFirstOrTogglePause() {
        if (!running) {
            play(currentIndex >= 0 ? currentIndex : 0);
        } else {
            if (paused) {
                resume();
            } else {
                pause();
            }
        }
    }

    public synchronized void previous() {
        List<MusicTrack> queue = playbackQueue;
        if (queue.isEmpty()) {
            return;
        }
        int base = currentIndex >= 0 ? currentIndex : 0;
        if (playbackMode == PlaybackMode.SHUFFLE && queue.size() > 1) {
            play(randomIndex(queue.size(), base));
        } else {
            play((base - 1 + queue.size()) % queue.size());
        }
    }

    public synchronized void next() {
        List<MusicTrack> queue = playbackQueue;
        if (queue.isEmpty()) {
            return;
        }
        int base = currentIndex >= 0 ? currentIndex : -1;
        if (playbackMode == PlaybackMode.SHUFFLE && queue.size() > 1) {
            play(randomIndex(queue.size(), base));
        } else if (playbackMode == PlaybackMode.SEQUENTIAL && base + 1 >= queue.size()) {
            stop();
        } else {
            play((base + 1) % queue.size());
        }
    }

    private void play(int index) {
        List<MusicTrack> queue = playbackQueue;
        if (queue.isEmpty() || index < 0 || index >= queue.size()) {
            return;
        }
        lastError = null;
        requestedSeek = -1.0D;
        if (running) {
            requestedIndex = index;
            if (paused) {
                pauseRequested = false;
                paused = false;
            }
            return;
        }
        Thread existing = playbackThread;
        if (existing != null && existing.isAlive()) {
            pendingStartIndex = index;
            existing.interrupt();
            return;
        }
        startPlaybackThread(index);
    }

    private void startPlaybackThread(int index) {
        running = true;
        pauseRequested = false;
        paused = false;
        requestedIndex = index;
        playbackThread = new Thread(this::playbackLoop, "Music Player - SDL playback");
        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    public void pause() {
        if (running) {
            pauseRequested = true;
            paused = true;
        }
    }

    public void resume() {
        if (running) {
            pauseRequested = false;
            paused = false;
        }
    }

    private void playbackLoop() {
        Thread owner = Thread.currentThread();
        int index = 0;
        boolean initialized = false;
        try {
            if (!SDL_InitSubSystem(SDL_INIT_AUDIO)) {
                lastError = SDL_GetError();
                LOGGER.error("Could not initialize SDL audio: {}", lastError);
                running = false;
                return;
            }
            initialized = true;
            while (running) {
                double seekProgress = -1.0D;
                int requested = requestedIndex;
                if (requested >= 0) {
                    index = requested;
                    requestedIndex = -1;
                    seekProgress = requestedSeek;
                    requestedSeek = -1.0D;
                }
                if (seekProgress >= 0.0D) {
                    // Slider drags can emit many seeks. Wait briefly so only the
                    // most recent position reopens and decodes the stream.
                    sleepBriefly(75L);
                    if (requestedIndex >= 0 || !running) {
                        continue;
                    }
                }
                List<MusicTrack> currentQueue = playbackQueue;
                if (currentQueue.isEmpty()) {
                    running = false;
                    break;
                }
                index = Math.floorMod(index, currentQueue.size());
                currentIndex = index;
                MusicTrack track = currentQueue.get(index);
                activeTrack = track;
                try {
                    playTrack(track, seekProgress);
                } catch (InterruptedIOException ignored) {
                    // A seek, stop, or reload cancelled the current decoder.
                } catch (IOException | RuntimeException exception) {
                    if (running && requestedIndex < 0) {
                        lastError = exception.getMessage();
                        LOGGER.error("Could not play {}", track.id(), exception);
                    }
                }
                if (requestedIndex < 0 && running) {
                    List<MusicTrack> nextQueue = playbackQueue;
                    int base = nextQueue.indexOf(track);
                    if (nextQueue.isEmpty()) {
                        running = false;
                    } else if (playbackMode == PlaybackMode.SINGLE_LOOP && base >= 0) {
                        index = base;
                    } else if (playbackMode == PlaybackMode.SHUFFLE) {
                        index = randomIndex(nextQueue.size(), base);
                    } else if (playbackMode == PlaybackMode.SEQUENTIAL && base + 1 >= nextQueue.size()) {
                        running = false;
                    } else {
                        index = (Math.max(-1, base) + 1) % nextQueue.size();
                    }
                }
            }
        } finally {
            running = false;
            pauseRequested = false;
            paused = false;
            activeStream = 0L;
            if (initialized) {
                SDL_QuitSubSystem(SDL_INIT_AUDIO);
            }
            schedulePendingStart(owner);
        }
    }

    private void schedulePendingStart(Thread owner) {
        int pending;
        synchronized (this) {
            if (playbackThread == owner) {
                playbackThread = null;
            }
            pending = closing ? -1 : pendingStartIndex;
            pendingStartIndex = -1;
        }
        if (pending >= 0 && minecraft != null) {
            int requested = pending;
            minecraft.execute(() -> {
                synchronized (SdlMusicPlayer.this) {
                    if (!closing && !running && (playbackThread == null || !playbackThread.isAlive())) {
                        startPlaybackThread(requested);
                    }
                }
            });
        }
    }

    private static int randomIndex(int size, int excluding) {
        if (size <= 1) {
            return 0;
        }
        int candidate = ThreadLocalRandom.current().nextInt(size - 1);
        return candidate >= excluding && excluding >= 0 ? candidate + 1 : candidate;
    }

    private void playTrack(MusicTrack track, double seekProgress) throws IOException {
        byte[] encoded;
        try (InputStream input = track.open(minecraft.getResourceManager())) {
            encoded = input.readAllBytes();
        }

        long knownDuration = durationCache.getOrDefault(track.id(), -1L);
        try (PcmAudioDecoder decoder = PcmAudioDecoder.open(
                encoded, track.fileName(), knownDuration, this::cancelRequested
        )) {
            AudioFormat format = decoder.format();
            sampleRate = format.getSampleRate();
            bytesPerFrame = Math.max(1, format.getFrameSize());
            totalFrames = decoder.totalFrames();
            if (totalFrames > 0L) {
                durationCache.put(track.id(), totalFrames);
            }
            decodedFrames = 0L;
            audibleFrames = 0L;
            if (seekProgress >= 0.0D && totalFrames > 0L) {
                skipTo(decoder, Math.round(totalFrames * seekProgress));
            }
            if (cancelRequested()) {
                throw new InterruptedIOException("Playback request superseded");
            }
            try (SDL_AudioSpec spec = SDL_AudioSpec.calloc()) {
                spec.set(SDL_AUDIO_S16, format.getChannels(), Math.round(format.getSampleRate()));
                long stream = SDL_OpenAudioDeviceStream(SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK, spec, null, 0L);
                if (stream == 0L) {
                    throw new IOException("Could not open SDL audio stream: " + SDL_GetError());
                }

                activeStream = stream;
                try {
                    StreamControls controls = new StreamControls();
                    applyStreamControls(stream, controls);
                    lastError = null;
                    LOGGER.info(
                            "Playing {} ({} Hz, {} channels) through SDL driver {}",
                            track.id(), Math.round(format.getSampleRate()),
                            format.getChannels(), SDL_GetCurrentAudioDriver()
                    );
                    if (seekProgress < 0.0D) {
                        showNowPlaying(track);
                    }
                    feed(decoder, stream, controls);
                } finally {
                    activeStream = 0L;
                    SDL_DestroyAudioStream(stream);
                }
            }
        }
    }

    private void feed(PcmAudioDecoder decoder, long stream, StreamControls controls) throws IOException {
        while (running && requestedIndex < 0) {
            applyStreamControls(stream, controls);
            int queuedBytes = Math.max(0, SDL_GetAudioStreamQueued(stream));
            updateAudibleFrames(queuedBytes);
            while (running && requestedIndex < 0 && queuedBytes >= MAX_QUEUED_BYTES) {
                sleepBriefly(10L);
                applyStreamControls(stream, controls);
                queuedBytes = Math.max(0, SDL_GetAudioStreamQueued(stream));
                updateAudibleFrames(queuedBytes);
            }
            if (!running || requestedIndex >= 0) {
                SDL_ClearAudioStream(stream);
                return;
            }

            int decodeBytes = DECODE_CHUNK_BYTES;
            long duration = totalFrames;
            if (duration > 0L) {
                long remainingFrames = duration - decodedFrames;
                if (remainingFrames <= 0L) {
                    break;
                }
                decodeBytes = (int) Math.min(
                        DECODE_CHUNK_BYTES,
                        remainingFrames * Math.max(1, bytesPerFrame)
                );
            }
            ByteBuffer pcm = decoder.read(decodeBytes);
            if (!pcm.hasRemaining()) {
                break;
            }
            if (cancelRequested()) {
                SDL_ClearAudioStream(stream);
                return;
            }
            decodedFrames += pcm.remaining() / Math.max(1, bytesPerFrame);
            if (!SDL_PutAudioStreamData(stream, pcm)) {
                throw new IOException("Could not queue SDL audio: " + SDL_GetError());
            }
        }

        if (!running || requestedIndex >= 0) {
            SDL_ClearAudioStream(stream);
            return;
        }
        if (!SDL_FlushAudioStream(stream)) {
            throw new IOException("Could not flush SDL audio: " + SDL_GetError());
        }
        while (running && requestedIndex < 0 && SDL_GetAudioStreamQueued(stream) > 0) {
            applyStreamControls(stream, controls);
            updateAudibleFrames(Math.max(0, SDL_GetAudioStreamQueued(stream)));
            sleepBriefly(10L);
        }
        audibleFrames = Math.max(audibleFrames, decodedFrames);
    }

    private void applyStreamControls(long stream, StreamControls controls) throws IOException {
        int desiredVolume = volumePercent;
        if (controls.volume != desiredVolume) {
            if (!SDL_SetAudioStreamGain(stream, desiredVolume / 100.0F)) {
                throw new IOException("Could not set SDL audio gain: " + SDL_GetError());
            }
            controls.volume = desiredVolume;
        }
        boolean desiredPause = pauseRequested;
        if (controls.paused != desiredPause) {
            boolean success = desiredPause
                    ? SDL_PauseAudioStreamDevice(stream)
                    : SDL_ResumeAudioStreamDevice(stream);
            if (!success) {
                throw new IOException("Could not change SDL pause state: " + SDL_GetError());
            }
            controls.paused = desiredPause;
        }
    }

    private void updateAudibleFrames(int queuedBytes) {
        audibleFrames = Math.max(0L, decodedFrames - queuedBytes / Math.max(1, bytesPerFrame));
    }

    private boolean cancelRequested() {
        return !running || requestedIndex >= 0 || Thread.currentThread().isInterrupted();
    }

    private void skipTo(PcmAudioDecoder decoder, long targetFrames) throws IOException {
        long remaining = Math.max(0L, targetFrames);
        int frameSize = Math.max(1, bytesPerFrame);
        while (running && requestedIndex < 0 && remaining > 0L) {
            int requestedBytes = (int) Math.min(DECODE_CHUNK_BYTES, remaining * frameSize);
            ByteBuffer pcm = decoder.read(Math.max(frameSize, requestedBytes));
            if (!pcm.hasRemaining()) {
                break;
            }
            long frames = pcm.remaining() / frameSize;
            remaining -= frames;
            decodedFrames += frames;
        }
    }

    private void showNowPlaying(MusicTrack track) {
        minecraft.execute(() -> {
            if (!(minecraft.gui.screen() instanceof MusicPlayerScreenMarker)) {
                minecraft.gui.toastManager().addToast(new MusicPlayerToast(track.displayName()));
            }
        });
    }

    private static void sleepBriefly(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException ignored) {
            // Interruption is only a wake-up signal; volatile request flags are authoritative.
        }
    }

    public void stop() {
        Thread thread;
        synchronized (this) {
            running = false;
            pauseRequested = false;
            paused = false;
            requestedIndex = -1;
            requestedSeek = -1.0D;
            pendingStartIndex = -1;
            decodedFrames = 0L;
            audibleFrames = 0L;
            totalFrames = 0L;
            sampleRate = 0.0F;
            thread = playbackThread;
        }
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(1_000L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        synchronized (this) {
            if (thread != null && !thread.isAlive() && playbackThread == thread) {
                playbackThread = null;
            } else if (thread != null && thread.isAlive()) {
                LOGGER.warn("Playback thread is still stopping; new playback will wait for it");
            }
        }
    }

    @Override
    public void close() {
        synchronized (this) {
            closing = true;
        }
        stop();
    }

    private static final class StreamControls {
        private int volume = -1;
        // SDL device streams start paused.
        private boolean paused = true;
    }
}
