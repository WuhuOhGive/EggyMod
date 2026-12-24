package com.su.eggymod;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells the mod whether the current sprint animation is the rolling one or a plain run.
 *
 * <p>The value comes from MmdSkin's own model folder - the same
 * {@code 3d-skin/EntityPlayer/<model>/animations.json} that maps {@code sprint} to a vmd - so the
 * mod always agrees with what the model actually plays. {@code sprint_style} in the config can pin
 * it to roll or run instead.</p>
 *
 * <p>The answer is cached, but the cache is keyed on the config value: changing
 * {@code sprint_style} in the settings screen re-detects on the next tick instead of waiting for a
 * restart. Without that key the screen looked broken - the button moved, nothing else did.</p>
 */
public final class SprintStyle {

    private static final Pattern SPRINT = Pattern.compile("\"sprint\"\\s*:\\s*\"([^\"]+)\"");

    /** Last answer, valid only while {@link #cachedMode} still matches the config. */
    private static Boolean cached;
    private static String cachedMode;
    /** The sprint entry the answer came from; null when the mode was pinned or no model was found. */
    private static String cachedAnim;

    private SprintStyle() {
    }

    public static boolean isRoll() {
        String mode = mode();
        if (cached == null || !mode.equals(cachedMode)) {
            cachedAnim = "auto".equals(mode) ? firstSprintAnimation() : null;
            cached = decide(mode, cachedAnim);
            cachedMode = mode;
        }
        return cached;
    }

    /**
     * One line for the startup log and the settings screen, e.g. {@code roll.vmd -> roll} or
     * {@code run (config) -> roll}. Says where the answer came from, so "auto" never looks inert.
     */
    public static String describe() {
        String mode = mode();
        boolean roll = isRoll();
        String verdict = roll ? "roll" : "run";
        if (!"auto".equals(mode)) {
            return mode + " (config) -> " + verdict;
        }
        return (cachedAnim == null ? "default" : cachedAnim) + " -> " + verdict;
    }

    private static String mode() {
        return Config.sprintStyle == null ? "auto" : Config.sprintStyle.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean decide(String mode, String anim) {
        if ("roll".equals(mode)) {
            return true;
        }
        if ("run".equals(mode)) {
            return false;
        }
        if (anim == null) {
            // No MmdSkin model folder: keep the rolling behaviour, the mod is built for it.
            return true;
        }
        return anim.toLowerCase(Locale.ROOT).contains("roll");
    }

    /** Reads the first model folder (name order) that defines a sprint animation. */
    private static String firstSprintAnimation() {
        File root = new File("3d-skin/EntityPlayer");
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs == null || dirs.length == 0) {
            return null;
        }
        Arrays.sort(dirs, Comparator.comparing(File::getName));
        for (File dir : dirs) {
            String anim = readSprint(new File(dir, "animations.json"));
            if (anim != null) {
                return anim;
            }
        }
        return null;
    }

    private static String readSprint(File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            Matcher m = SPRINT.matcher(text);
            return m.find() ? m.group(1) : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
