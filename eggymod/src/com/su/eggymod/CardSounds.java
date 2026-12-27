package com.su.eggymod;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * 选卡界面音效 (card selection UI sounds), played through {@link SoundClip} (Java Sound on
 * desktop, Minecraft's OpenAL context on mobile launchers without Java Sound):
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
    private static SoundClip popClip;
    private static SoundClip selectClip;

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
            SoundClip clip;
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
            clip.setGain(1f);
            clip.play(false);
        } catch (Throwable t) {
            EggyMod.log("card sound failed: " + t);
        }
    }

    private static SoundClip load(String name) {
        try (InputStream in = CardSounds.class.getResourceAsStream(
                "/assets/eggymod/cardsfx/" + name)) {
            if (in == null) {
                EggyMod.log("card sound missing: " + name);
                return null;
            }
            byte[] raw = readAll(in);
            return SoundClip.open(SoundData.decode(raw));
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
