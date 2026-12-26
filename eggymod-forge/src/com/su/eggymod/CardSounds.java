package com.su.eggymod;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * 选卡界面音效 (card selection UI sounds), played through the JDK's Java Sound stack:
 * <ul>
 *   <li>{@code pop.wav} - the three cards pop up ({@code CardSelectScreen.show});</li>
 *   <li>{@code select.wav} - a card is clicked / chosen.</li>
 * </ul>
 * Files live in {@code assets/eggymod/cardsfx/}.
 */
public final class CardSounds {

    private static final String POP_FILE = "pop.wav";
    private static final String SELECT_FILE = "select.wav";

    private static boolean popTried;
    private static boolean selectTried;
    private static Clip popClip;
    private static Clip selectClip;

    private CardSounds() {
    }

    /** Three cards appeared on screen. */
    public static void playPop() {
        play(true);
    }

    /** A card was clicked and confirmed. */
    public static void playSelect() {
        play(false);
    }

    private static synchronized void play(boolean pop) {
        try {
            Clip clip;
            if (pop) {
                if (!popTried) {
                    popTried = true;
                    popClip = load(POP_FILE);
                }
                clip = popClip;
            } else {
                if (!selectTried) {
                    selectTried = true;
                    selectClip = load(SELECT_FILE);
                }
                clip = selectClip;
            }
            if (clip == null) {
                return;
            }
            try {
                if (clip.isRunning()) {
                    clip.stop();
                }
                clip.setFramePosition(0);
                clip.start();
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            EggyMod.log("card sound failed: " + t);
        }
    }

    private static Clip load(String name) {
        try (InputStream in = CardSounds.class.getResourceAsStream(
                "/assets/eggymod/cardsfx/" + name)) {
            if (in == null) {
                EggyMod.log("card sound missing: " + name);
                return null;
            }
            byte[] raw = readAll(in);
            AudioInputStream source =
                    AudioSystem.getAudioInputStream(new ByteArrayInputStream(raw));
            AudioFormat format = source.getFormat();
            byte[] pcm = readAll(source);
            int frame = format.getFrameSize();
            long frames = frame > 0 ? pcm.length / frame : AudioSystem.NOT_SPECIFIED;
            Clip clip = AudioSystem.getClip();
            clip.open(new AudioInputStream(new ByteArrayInputStream(pcm), format, frames));
            return clip;
        } catch (Throwable t) {
            EggyMod.log("cannot load card sound " + name + ": " + t);
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
