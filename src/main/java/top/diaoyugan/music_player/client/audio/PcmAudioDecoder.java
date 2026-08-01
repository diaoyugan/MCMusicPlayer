/*
 * SPDX-FileCopyrightText: 2026 diaoyugan (钓鱼竿呀)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package top.diaoyugan.music_player.client.audio;

import net.minecraft.client.sounds.JOrbisAudioStream;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Header;
import org.jflac.FLACDecoder;
import org.jflac.frame.Frame;
import org.jflac.metadata.StreamInfo;
import org.jflac.util.ByteData;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

interface PcmAudioDecoder extends AutoCloseable {

    AudioFormat format();

    long totalFrames();

    ByteBuffer read(int requestedBytes) throws IOException;

    @Override
    void close() throws IOException;

    static PcmAudioDecoder open(
            byte[] encoded, String fileName, long knownTotalFrames, BooleanSupplier cancelled
    ) throws IOException {
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".ogg")) {
            return new VorbisDecoder(encoded, cancelled);
        }
        if (lowerName.endsWith(".flac")) {
            return new FlacDecoder(encoded, cancelled);
        }
        if (lowerName.endsWith(".mp3")) {
            return new JavaSoundDecoder(encoded, true, knownTotalFrames, cancelled);
        }
        throw new IOException("Unsupported audio format: " + fileName);
    }

    /**
     * Reads jFLAC one frame at a time. Its Java Sound SPI wrapper can loop
     * forever when readNextFrame() returns null without marking its ring
     * buffer as EOF, which is triggered by some FLAC files with artwork.
     */
    final class FlacDecoder implements PcmAudioDecoder {
        private final ByteArrayInputStream input;
        private final FLACDecoder decoder;
        private final StreamInfo streamInfo;
        private final AudioFormat format;
        private final BooleanSupplier cancelled;
        private final int sourceBits;
        private ByteData frameData;
        private byte[] pending = new byte[0];
        private int pendingOffset;
        private int pendingLength;
        private ByteBuffer output = ByteBuffer.allocateDirect(0);
        private boolean eof;

        private FlacDecoder(byte[] encoded, BooleanSupplier cancelled) throws IOException {
            this.cancelled = cancelled;
            checkCancelled(cancelled);
            input = new ByteArrayInputStream(encoded);
            decoder = new FLACDecoder(input);
            decoder.readMetadata();
            streamInfo = decoder.getStreamInfo();
            if (streamInfo == null) {
                throw new IOException("FLAC stream has no STREAMINFO metadata");
            }
            sourceBits = streamInfo.getBitsPerSample();
            if (sourceBits != 8 && sourceBits != 16 && sourceBits != 24) {
                throw new IOException("Unsupported FLAC bit depth: " + sourceBits);
            }
            int channels = streamInfo.getChannels();
            float sampleRate = streamInfo.getSampleRate();
            format = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED, sampleRate, 16, channels,
                    channels * Short.BYTES, sampleRate, false
            );
        }

        @Override public AudioFormat format() { return format; }
        @Override public long totalFrames() { return streamInfo.getTotalSamples(); }

        @Override
        public ByteBuffer read(int requestedBytes) throws IOException {
            checkCancelled(cancelled);
            int frameSize = Math.max(1, format.getFrameSize());
            int target = Math.max(frameSize, requestedBytes - requestedBytes % frameSize);
            if (output.capacity() < target) {
                output = ByteBuffer.allocateDirect(target);
            }
            output.clear();
            output.limit(target);
            while (output.hasRemaining()) {
                if (pendingOffset >= pendingLength && !decodeNextFrame()) {
                    break;
                }
                int copied = Math.min(output.remaining(), pendingLength - pendingOffset);
                output.put(pending, pendingOffset, copied);
                pendingOffset += copied;
            }
            output.flip();
            return output;
        }

        private boolean decodeNextFrame() throws IOException {
            checkCancelled(cancelled);
            if (eof) {
                return false;
            }
            Frame frame = decoder.readNextFrame();
            if (frame == null) {
                eof = true;
                return false;
            }
            frameData = decoder.decodeFrame(frame, frameData);
            int sourceBytes = (sourceBits + Byte.SIZE - 1) / Byte.SIZE;
            int samples = frameData.getLen() / sourceBytes;
            int required = samples * Short.BYTES;
            if (pending.length < required) {
                pending = new byte[required];
            }
            byte[] source = frameData.getData();
            if (sourceBits == 16) {
                System.arraycopy(source, 0, pending, 0, required);
            } else if (sourceBits == 24) {
                for (int sample = 0; sample < samples; sample++) {
                    pending[sample * 2] = source[sample * 3 + 1];
                    pending[sample * 2 + 1] = source[sample * 3 + 2];
                }
            } else {
                for (int sample = 0; sample < samples; sample++) {
                    pending[sample * 2] = 0;
                    pending[sample * 2 + 1] = (byte) ((source[sample] & 0xFF) - 128);
                }
            }
            pendingOffset = 0;
            pendingLength = required;
            return true;
        }

        @Override
        public void close() throws IOException {
            input.close();
        }
    }

    final class VorbisDecoder implements PcmAudioDecoder {
        private final JOrbisAudioStream stream;
        private final long totalFrames;
        private final BooleanSupplier cancelled;

        private VorbisDecoder(byte[] encoded, BooleanSupplier cancelled) throws IOException {
            this.cancelled = cancelled;
            stream = new JOrbisAudioStream(new ByteArrayInputStream(encoded));
            totalFrames = findLastGranule(encoded);
        }

        @Override public AudioFormat format() { return stream.getFormat(); }
        @Override public long totalFrames() { return totalFrames; }
        @Override public ByteBuffer read(int requestedBytes) throws IOException {
            checkCancelled(cancelled);
            return stream.read(requestedBytes);
        }
        @Override public void close() throws IOException { stream.close(); }
    }

    final class JavaSoundDecoder implements PcmAudioDecoder {
        private final AudioInputStream source;
        private final AudioInputStream pcm;
        private final AudioFormat format;
        private final AudioFormat decodedFormat;
        private final long totalFrames;
        private final BooleanSupplier cancelled;
        private byte[] scratch = new byte[0];
        private ByteBuffer output = ByteBuffer.allocateDirect(0);

        private JavaSoundDecoder(
                byte[] encoded, boolean mp3, long knownTotalFrames, BooleanSupplier cancelled
        ) throws IOException {
            this.cancelled = cancelled;
            try {
                checkCancelled(cancelled);
                AudioFileFormat fileFormat = AudioSystem.getAudioFileFormat(new ByteArrayInputStream(encoded));
                source = AudioSystem.getAudioInputStream(new ByteArrayInputStream(encoded));
                AudioFormat input = source.getFormat();
                float sampleRate = input.getSampleRate();
                int channels = input.getChannels();
                if (sampleRate <= 0.0F || channels <= 0) {
                    source.close();
                    throw new IOException("Decoder returned an invalid audio format: " + input);
                }
                format = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        sampleRate,
                        16,
                        channels,
                        channels * Short.BYTES,
                        sampleRate,
                        false
                );
                if (AudioSystem.isConversionSupported(format, input)) {
                    decodedFormat = format;
                } else {
                    int decodedBits = input.getSampleSizeInBits();
                    int decodedBytes = (decodedBits + Byte.SIZE - 1) / Byte.SIZE;
                    decodedFormat = new AudioFormat(
                            AudioFormat.Encoding.PCM_SIGNED,
                            sampleRate,
                            decodedBits,
                            channels,
                            channels * decodedBytes,
                            sampleRate,
                            false
                    );
                    if (!AudioSystem.isConversionSupported(decodedFormat, input)) {
                        source.close();
                        throw new IOException("Cannot decode " + input + " to signed PCM");
                    }
                }
                pcm = AudioSystem.getAudioInputStream(decodedFormat, source);
                totalFrames = knownTotalFrames > 0L
                        ? knownTotalFrames
                        : mp3 ? mp3Frames(encoded, sampleRate, cancelled)
                        : durationFrames(fileFormat, pcm, sampleRate);
            } catch (UnsupportedAudioFileException exception) {
                throw new IOException("Unsupported MP3 or FLAC stream", exception);
            }
        }

        @Override public AudioFormat format() { return format; }
        @Override public long totalFrames() { return totalFrames; }

        @Override
        public ByteBuffer read(int requestedBytes) throws IOException {
            checkCancelled(cancelled);
            int frameSize = Math.max(1, format.getFrameSize());
            int alignedBytes = Math.max(frameSize, requestedBytes - requestedBytes % frameSize);
            int requestedFrames = alignedBytes / frameSize;
            int decodedFrameSize = Math.max(1, decodedFormat.getFrameSize());
            int decodedBytes = requestedFrames * decodedFrameSize;
            if (scratch.length < decodedBytes) {
                scratch = new byte[decodedBytes];
            }
            int read = pcm.read(scratch, 0, decodedBytes);
            if (read < 0) {
                output.clear();
                output.limit(0);
                return output;
            }
            int decodedFrames = read / decodedFrameSize;
            int outputBytes = decodedFrames * frameSize;
            if (output.capacity() < outputBytes) {
                output = ByteBuffer.allocateDirect(outputBytes);
            }
            output.clear();
            if (decodedFormat.getSampleSizeInBits() == 16 && decodedFrameSize == frameSize) {
                output.put(scratch, 0, decodedFrames * decodedFrameSize);
            } else {
                convertTo16Bit(scratch, decodedFrames, decodedFormat, output);
            }
            output.flip();
            return output;
        }

        @Override
        public void close() throws IOException {
            pcm.close();
        }

        private static long durationFrames(AudioFileFormat fileFormat, AudioInputStream pcm, float sampleRate) {
            Map<String, Object> properties = fileFormat.properties();
            Object duration = properties.get("duration");
            if (duration instanceof Number number && number.longValue() > 0L) {
                return Math.round(number.longValue() * sampleRate / 1_000_000.0D);
            }
            long pcmFrames = pcm.getFrameLength();
            return pcmFrames == AudioSystem.NOT_SPECIFIED ? -1L : pcmFrames;
        }

        private static long mp3Frames(byte[] encoded, float sampleRate, BooleanSupplier cancelled) throws IOException {
            double milliseconds = 0.0D;
            Bitstream bitstream = new Bitstream(new ByteArrayInputStream(encoded));
            try {
                Header header;
                while ((header = bitstream.readFrame()) != null) {
                    checkCancelled(cancelled);
                    milliseconds += header.ms_per_frame();
                    bitstream.closeFrame();
                }
            } catch (BitstreamException exception) {
                throw new IOException("Could not scan MP3 frame headers", exception);
            } finally {
                try {
                    bitstream.close();
                } catch (BitstreamException exception) {
                    throw new IOException("Could not close MP3 frame scanner", exception);
                }
            }
            return Math.round(milliseconds * sampleRate / 1_000.0D);
        }

        private static void convertTo16Bit(
                byte[] input,
                int frames,
                AudioFormat inputFormat,
                ByteBuffer output
        ) throws IOException {
            int bits = inputFormat.getSampleSizeInBits();
            int channels = inputFormat.getChannels();
            int bytesPerSample = (bits + Byte.SIZE - 1) / Byte.SIZE;
            if (bits <= 0 || bits > 32 || inputFormat.isBigEndian()) {
                throw new IOException("Unsupported decoded PCM format: " + inputFormat);
            }
            int offset = 0;
            for (int frame = 0; frame < frames; frame++) {
                for (int channel = 0; channel < channels; channel++) {
                    int sample = 0;
                    for (int index = 0; index < bytesPerSample; index++) {
                        sample |= (input[offset + index] & 0xFF) << (index * Byte.SIZE);
                    }
                    int unusedBits = Integer.SIZE - bits;
                    sample = sample << unusedBits >> unusedBits;
                    int sample16 = bits > 16 ? sample >> (bits - 16) : sample << (16 - bits);
                    output.put((byte) sample16);
                    output.put((byte) (sample16 >> Byte.SIZE));
                    offset += bytesPerSample;
                }
            }
        }
    }

    private static void checkCancelled(BooleanSupplier cancelled) throws InterruptedIOException {
        if (cancelled.getAsBoolean()) {
            throw new InterruptedIOException("Audio decoding cancelled");
        }
    }

    private static long findLastGranule(byte[] ogg) {
        long lastGranule = -1L;
        int offset = 0;
        while (offset + 27 <= ogg.length) {
            if (ogg[offset] != 'O' || ogg[offset + 1] != 'g'
                    || ogg[offset + 2] != 'g' || ogg[offset + 3] != 'S') {
                offset++;
                continue;
            }
            int segmentCount = ogg[offset + 26] & 0xFF;
            if (offset + 27 + segmentCount > ogg.length) {
                break;
            }
            int bodyLength = 0;
            for (int i = 0; i < segmentCount; i++) {
                bodyLength += ogg[offset + 27 + i] & 0xFF;
            }
            long granule = 0L;
            for (int i = 0; i < 8; i++) {
                granule |= (long) (ogg[offset + 6 + i] & 0xFF) << (i * 8);
            }
            if (granule >= 0L) {
                lastGranule = Math.max(lastGranule, granule);
            }
            offset += 27 + segmentCount + bodyLength;
        }
        return lastGranule;
    }
}
