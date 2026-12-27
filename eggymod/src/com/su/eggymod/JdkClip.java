package com.su.eggymod;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.ByteArrayInputStream;

/**
 * Java Sound playback for desktops where {@code javax.sound.sampled} has a real mixer.
 *
 * <p>Isolated in its own class so runtimes without Java Sound (FCL / Pojav on Android) never
 * resolve {@code javax.sound.*} unless this backend is actually selected.</p>
 */
final class JdkClip implements SoundClip.Backend {

    private final Clip clip;
    private final FloatControl gain;

    /** Throws when the runtime has no usable Clip mixer (no Java Sound, or no audio device). */
    static void probe() throws Exception {
        Clip probe = AudioSystem.getClip();
        if (probe == null) {
            throw new IllegalStateException("no Clip line");
        }
        probe.close();
    }

    JdkClip(SoundData data) throws Exception {
        AudioFormat format = new AudioFormat(data.sampleRate, 16, data.channels, true, false);
        AudioInputStream stream = new AudioInputStream(
                new ByteArrayInputStream(data.pcm), format, data.frames());
        Clip created = AudioSystem.getClip();
        created.open(stream);
        clip = created;
        gain = gainOf(created);
    }

    @Override
    public boolean isRunning() {
        try {
            return clip.isRunning();
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void play(boolean loop) {
        try {
            clip.stop();
            clip.setFramePosition(0);
            if (loop) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            } else {
                clip.start();
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void stop() {
        try {
            clip.stop();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void setGain(float linear) {
        if (gain == null) {
            return;
        }
        try {
            float db;
            if (linear <= 0.0001f) {
                db = -80f;
            } else {
                db = (float) (20.0 * Math.log10(linear));
            }
            float value = Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db));
            gain.setValue(value);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public long positionMicros() {
        try {
            return clip.getMicrosecondPosition();
        } catch (Throwable t) {
            return 0L;
        }
    }

    @Override
    public long lengthMicros() {
        try {
            return clip.getMicrosecondLength();
        } catch (Throwable t) {
            return 0L;
        }
    }

    @Override
    public float sampleRate() {
        try {
            return clip.getFormat().getSampleRate();
        } catch (Throwable t) {
            return 0f;
        }
    }

    @Override
    public int channels() {
        try {
            return clip.getFormat().getChannels();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static FloatControl gainOf(Clip clip) {
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                return (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
