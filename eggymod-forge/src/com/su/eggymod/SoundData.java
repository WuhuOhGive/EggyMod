package com.su.eggymod;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Decoded PCM audio for one sample: signed 16-bit little-endian, interleaved, with the WAV's
 * original sample rate and channel count.
 *
 * <p>Decoding and the loudness boost happen in pure Java rather than through
 * {@code javax.sound.sampled}: mobile launchers such as Fold Craft Launcher (FCL) ship a cut-down
 * JRE with no Java Sound mixer at all, so every {@code AudioSystem} call fails there. OpenAL
 * (through LWJGL, which Minecraft already uses for its own sounds) only needs plain PCM in this
 * exact layout.</p>
 */
public final class SoundData {

    /** Soft-limiter knee shared with the boost render in the settings sliders. */
    public static final double LIMIT_KNEE = 0.7;

    /** Signed 16-bit little-endian interleaved PCM. */
    public final byte[] pcm;
    public final int sampleRate;
    public final int channels;

    private SoundData(byte[] pcm, int sampleRate, int channels) {
        this.pcm = pcm;
        this.sampleRate = sampleRate;
        this.channels = channels;
    }

    public int bytesPerFrame() {
        return channels * 2;
    }

    public long frames() {
        return pcm.length / Math.max(1, bytesPerFrame());
    }

    public long durationMicros() {
        long frames = frames();
        long rate = Math.max(1, sampleRate);
        return frames * 1_000_000L / rate;
    }

    /** Decodes a RIFF/WAVE buffer (PCM 8/16/24/32-bit or 32-bit float) to 16-bit signed PCM. */
    public static SoundData decode(byte[] wav) throws IOException {
        if (wav == null || wav.length < 12) {
            throw new IOException("not a wav (too short)");
        }
        if (!"RIFF".equals(ascii(wav, 0, 4)) || !"WAVE".equals(ascii(wav, 8, 4))) {
            throw new IOException("not a RIFF/WAVE file");
        }
        int formatTag = -1;
        int channels = 0;
        int sampleRate = 0;
        int blockAlign = 0;
        int bits = 0;
        int dataOffset = -1;
        int dataLength = 0;

        ByteBuffer buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 12;
        while (pos + 8 <= wav.length) {
            String id = ascii(wav, pos, 4);
            long chunkSize = buf.getInt(pos + 4) & 0xFFFFFFFFL;
            int body = pos + 8;
            int available = (int) Math.min(chunkSize, (long) Math.max(0, wav.length - body));
            if ("fmt ".equals(id) && available >= 16) {
                formatTag = buf.getShort(body) & 0xFFFF;
                channels = buf.getShort(body + 2) & 0xFFFF;
                sampleRate = buf.getInt(body + 4);
                blockAlign = buf.getShort(body + 12) & 0xFFFF;
                bits = buf.getShort(body + 14) & 0xFFFF;
                if (formatTag == 0xFFFE && available >= 40) {
                    // WAVE_FORMAT_EXTENSIBLE: the real format tag is the first 2 bytes of the GUID.
                    formatTag = buf.getShort(body + 24) & 0xFFFF;
                }
            } else if ("data".equals(id) && dataOffset < 0) {
                dataOffset = body;
                dataLength = available;
            }
            long next = (long) body + chunkSize + (chunkSize & 1L);
            if (next <= pos || next > wav.length) {
                break;
            }
            pos = (int) next;
        }
        if (formatTag < 0 || dataOffset < 0) {
            throw new IOException("wav missing fmt/data chunk");
        }
        if (channels < 1 || channels > 2) {
            throw new IOException("unsupported wav channels: " + channels);
        }
        if (sampleRate <= 0) {
            throw new IOException("bad wav sample rate: " + sampleRate);
        }
        if (bits <= 0 || dataLength <= 0) {
            throw new IOException("empty wav data");
        }
        int bytesPerSample = (bits + 7) / 8;
        if (blockAlign <= 0) {
            blockAlign = bytesPerSample * channels;
        }
        if (blockAlign < bytesPerSample * channels || bytesPerSample <= 0) {
            throw new IOException("bad wav block align: " + blockAlign);
        }
        int frames = dataLength / blockAlign;
        if (frames <= 0) {
            throw new IOException("empty wav data");
        }
        boolean isPcm = formatTag == 1;
        boolean isFloat = formatTag == 3 && bits == 32;
        if (!isPcm && !isFloat) {
            throw new IOException("unsupported wav format tag " + formatTag + " (" + bits + " bit)");
        }
        byte[] out = new byte[frames * channels * 2];
        ByteBuffer dst = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        int p = dataOffset;
        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                int sample;
                if (isFloat) {
                    float value = Float.intBitsToFloat(buf.getInt(p));
                    if (Float.isNaN(value)) {
                        value = 0f;
                    }
                    value = Math.max(-1f, Math.min(1f, value));
                    sample = (int) Math.round(value * 32767.0);
                } else if (bits == 8) {
                    sample = ((wav[p] & 0xFF) - 128) << 8;
                } else if (bits == 16) {
                    sample = buf.getShort(p);
                } else if (bits == 24) {
                    int raw = (wav[p] & 0xFF) | ((wav[p + 1] & 0xFF) << 8) | (wav[p + 2] << 16);
                    sample = raw >> 8;
                } else if (bits == 32) {
                    sample = buf.getInt(p) >> 16;
                } else {
                    throw new IOException("unsupported wav bit depth: " + bits);
                }
                p += bytesPerSample;
                dst.putShort((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample)));
            }
            // Skip any block padding beyond the channel samples.
            p += blockAlign - bytesPerSample * channels;
        }
        return new SoundData(out, sampleRate, channels);
    }

    /**
     * Returns a copy scaled by {@code factor} through the soft limiter, used for the loud render
     * that lets the volume sliders reach 200% (plain 16-bit PCM tops out at 100%).
     */
    public SoundData amplified(float factor) {
        byte[] out = new byte[pcm.length];
        ByteBuffer src = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer dst = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        while (src.remaining() >= 2) {
            int raw = src.getShort();
            int scaled = (int) Math.round(limit(raw / 32768.0 * factor) * 32767.0);
            dst.putShort((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, scaled)));
        }
        return new SoundData(out, sampleRate, channels);
    }

    /** Linear below the knee, a tanh bend above it, never past full scale. */
    public static double limit(double value) {
        double magnitude = Math.abs(value);
        if (magnitude <= LIMIT_KNEE) {
            return value;
        }
        double over = (magnitude - LIMIT_KNEE) / (1.0 - LIMIT_KNEE);
        double shaped = LIMIT_KNEE + (1.0 - LIMIT_KNEE) * Math.tanh(over);
        return value < 0.0 ? -shaped : shaped;
    }

    private static String ascii(byte[] data, int offset, int length) {
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = (char) (data[offset + i] & 0xFF);
        }
        return new String(chars);
    }
}
