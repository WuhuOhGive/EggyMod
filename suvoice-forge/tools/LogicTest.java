import com.su.suvoice.Config;
import com.su.suvoice.Sounds;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

/**
 * Headless checks for the parts that do not need the game: the chance split, the config round
 * trip, and the clamps that keep a hand-edited file from producing nonsense.
 *
 * <p>Run with: {@code python tools/test_logic.py}</p>
 */
public final class LogicTest {

    private static int failures;

    public static void main(String[] args) throws Exception {
        split();
        boundaries();
        squeezed();
        limiter();
        roundTrip();
        clamps();
        migration();
        System.out.println(failures == 0 ? "logic: all checks passed"
                : "logic: " + failures + " check(s) FAILED");
        if (failures > 0) {
            System.exit(1);
        }
    }

    // --------------------------------------------------------------- chances

    /** A 10k-draw sample has to land within a couple of percent of the configured split. */
    private static void split() {
        double normal = 0.35, rare = 0.08;
        int[] counts = new int[3];
        Random random = new Random(20261212L);
        int draws = 100_000;
        for (int i = 0; i < draws; i++) {
            counts[Sounds.roll(random.nextDouble(), normal, rare)]++;
        }
        expect("rare share", counts[Sounds.POOL_RARE] / (double) draws, rare, 0.004);
        expect("normal share", counts[Sounds.POOL_NORMAL] / (double) draws, normal, 0.01);
        expect("silent share", counts[Sounds.POOL_NONE] / (double) draws,
                1 - normal - rare, 0.01);
        System.out.printf("split: rare %.3f normal %.3f none %.3f (of %d)%n",
                counts[Sounds.POOL_RARE] / (double) draws,
                counts[Sounds.POOL_NORMAL] / (double) draws,
                counts[Sounds.POOL_NONE] / (double) draws, draws);
    }

    private static void boundaries() {
        // Rare owns [0, 0.08), common owns [0.08, 0.43), silent is everything after.
        check("0.000 -> rare", Sounds.roll(0.0, 0.35, 0.08), Sounds.POOL_RARE);
        check("0.079 -> rare", Sounds.roll(0.079, 0.35, 0.08), Sounds.POOL_RARE);
        check("0.080 -> normal", Sounds.roll(0.080, 0.35, 0.08), Sounds.POOL_NORMAL);
        check("0.429 -> normal", Sounds.roll(0.429, 0.35, 0.08), Sounds.POOL_NORMAL);
        check("0.430 -> none", Sounds.roll(0.430, 0.35, 0.08), Sounds.POOL_NONE);
        check("0.999 -> none", Sounds.roll(0.999, 0.35, 0.08), Sounds.POOL_NONE);
    }

    /** Both sliders at maximum must cover everything exactly once, rare first. */
    private static void squeezed() {
        float savedNormal = Config.normalChance;
        float savedRare = Config.rareChance;
        float savedRollNormal = Config.rollNormalChance;
        float savedRollRare = Config.rollRareChance;
        try {
            Config.rareChance = 0.5f;
            Config.normalChance = 0.9f;
            expect("effective normal", Config.effectiveNormalChance(), 0.5, 1e-6);
            check("0.49 -> rare", Sounds.roll(0.49, Config.effectiveNormalChance(), 0.5),
                    Sounds.POOL_RARE);
            check("0.51 -> normal", Sounds.roll(0.51, Config.effectiveNormalChance(), 0.5),
                    Sounds.POOL_NORMAL);
            check("0.99 -> normal", Sounds.roll(0.99, Config.effectiveNormalChance(), 0.5),
                    Sounds.POOL_NORMAL);

            Config.rareChance = 1.0f;
            expect("normal fully squeezed", Config.effectiveNormalChance(), 0.0, 1e-6);
            check("rare=100% -> rare", Sounds.roll(0.5, Config.effectiveNormalChance(), 1.0),
                    Sounds.POOL_RARE);

            Config.rareChance = 0f;
            Config.normalChance = 0f;
            check("both zero -> none", Sounds.roll(0.0, 0.0, 0.0), Sounds.POOL_NONE);

            // The roll pair is squeezed by the same rule, through its own helper.
            Config.rollRareChance = 0.4f;
            Config.rollNormalChance = 0.8f;
            expect("roll effective normal", Config.effectiveRollNormalChance(), 0.6, 1e-6);
            Config.rollRareChance = 0f;
            Config.rollNormalChance = 0f;
            expect("roll both zero", Config.effectiveRollNormalChance(), 0.0, 1e-6);

            // The hurt set has no rare pool, so a 100% chance has to cover every draw at all.
            check("hurt 100% -> normal", Sounds.roll(0.999, 1.0, 0.0), Sounds.POOL_NORMAL);
            check("hurt 0.000 with 0% -> none", Sounds.roll(0.0, 0.0, 0.0), Sounds.POOL_NONE);
        } finally {
            Config.normalChance = savedNormal;
            Config.rareChance = savedRare;
            Config.rollNormalChance = savedRollNormal;
            Config.rollRareChance = savedRollRare;
        }
    }

    // ---------------------------------------------------------------- config

    /**
     * The shape of the 200% boost curve, without touching an audio device: linear up to the knee,
     * bent above it, odd (a negative sample must come back negative), and never past full scale.
     */
    private static void limiter() {
        expect("limit passes quiet samples", Sounds.limit(0.4), 0.4, 1e-12);
        expect("limit is symmetric", Sounds.limit(-0.4), -0.4, 1e-12);
        expect("limit touches the knee", Sounds.limit(0.7), 0.7, 1e-12);
        check("limit bends above the knee", Sounds.limit(0.9) < 0.9, true);
        check("limit stays monotone", Sounds.limit(0.9) > Sounds.limit(0.8), true);
        check("limit never clips over full scale", Sounds.limit(2.0) < 1.0, true);
        check("limit still uses the headroom", Sounds.limit(2.0) > 0.9, true);
        expect("limit mirrored", Sounds.limit(-2.0), -Sounds.limit(2.0), 1e-12);
        // The shipped takes peak near 0.34, so even a 3x push must stay in the linear part.
        expect("limit leaves the real takes alone", Sounds.limit(0.34 * 2.0), 0.68, 1e-12);
    }

    /** Saving and loading must reproduce every value the screen can set. */
    private static void roundTrip() throws Exception {
        File file = new File("config", "suvoice.properties");
        File backup = new File("config", "suvoice.properties.testbak");
        boolean had = file.isFile();
        if (had) {
            Files.copy(file.toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            Config.enabled = false;
            Config.volume = 1.55f;
            Config.normalChance = 0.27f;
            Config.rareChance = 0.03f;
            Config.cooldownMs = 340L;
            Config.rollEnabled = false;
            Config.rollVolume = 1.2f;
            Config.rollNormalChance = 0.22f;
            Config.rollRareChance = 0.09f;
            Config.rollCooldownMs = 640L;
            Config.hurtEnabled = false;
            Config.hurtVolume = 0.17f;
            Config.hurtChance = 0.63f;
            Config.hurtCooldownMs = 280L;
            Config.hitEnabled = false;
            Config.hitVolume = 1.35f;
            Config.hitChance = 0.44f;
            Config.hitCooldownMs = 520L;
            Config.jumpKeyOnly = false;
            Config.debugLog = true;
            Config.openKey = 300;
            Config.save();

            Config.reset();
            check("reset volume", Config.volume, 0.9f);
            check("reset roll volume", Config.rollVolume, 0.8f);
            check("reset hurt volume", Config.hurtVolume, 0.85f);
            Config.load();

            check("enabled", Config.enabled, false);
            check("volume above unity", Config.volume, 1.55f);
            check("normal", Config.normalChance, 0.27f);
            check("rare", Config.rareChance, 0.03f);
            check("cooldown", Config.cooldownMs, 340L);
            check("rollEnabled", Config.rollEnabled, false);
            check("rollVolume above unity", Config.rollVolume, 1.2f);
            check("rollNormal", Config.rollNormalChance, 0.22f);
            check("rollRare", Config.rollRareChance, 0.09f);
            check("rollCooldown", Config.rollCooldownMs, 640L);
            check("hurtEnabled", Config.hurtEnabled, false);
            check("hurtVolume", Config.hurtVolume, 0.17f);
            check("hurtChance", Config.hurtChance, 0.63f);
            check("hurtCooldown", Config.hurtCooldownMs, 280L);
            check("hitEnabled", Config.hitEnabled, false);
            check("hitVolume", Config.hitVolume, 1.35f);
            check("hitChance", Config.hitChance, 0.44f);
            check("hitCooldown", Config.hitCooldownMs, 520L);
            check("jumpKeyOnly", Config.jumpKeyOnly, false);
            check("debugLog", Config.debugLog, true);
            check("openKey", Config.openKey, 300);

            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            check("writes rev", text.contains("cfg_rev=5"), true);
            check("writes volume above unity", text.contains("volume=1.55"), true);
            check("writes roll keys", text.contains("roll_volume=1.2"), true);
            check("writes hurt keys", text.contains("hurt_volume=0.17"), true);
            check("writes hit keys", text.contains("hit_volume=1.35"), true);
            check("writes hit chance", text.contains("hit_chance=0.44"), true);
        } finally {
            Config.reset();
            if (had) {
                Files.copy(backup.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                backup.delete();
            } else if (file.isFile()) {
                file.delete();
            }
        }
    }

    /** A hand-edited file with silly numbers must be pulled back into range, not trusted. */
    private static void clamps() throws Exception {
        File file = new File("config", "suvoice.properties");
        File backup = new File("config", "suvoice.properties.testbak");
        boolean had = file.isFile();
        if (had) {
            Files.copy(file.toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                dir.mkdirs();
            }
            Files.write(file.toPath(), ("volume=5.0\nnormal_chance=-2\nrare_chance=7\n"
                    + "cooldown_ms=-40\nroll_volume=9\nroll_normal_chance=-1\n"
                    + "roll_rare_chance=3\nroll_cooldown_ms=-5\nhurt_volume=9\n"
                    + "hurt_chance=-1\nhurt_cooldown_ms=-5\nhit_volume=9\n"
                    + "hit_chance=-2\nhit_cooldown_ms=-7\n").getBytes(StandardCharsets.UTF_8));
            Config.reset();
            Config.load();
            check("volume clamped high", Config.volume, 2.0f);
            check("normal clamped low", Config.normalChance, 0.0f);
            check("rare clamped high", Config.rareChance, 1.0f);
            check("cooldown clamped low", Config.cooldownMs, 0L);
            check("roll volume clamped high", Config.rollVolume, 2.0f);
            check("roll normal clamped low", Config.rollNormalChance, 0.0f);
            check("roll rare clamped high", Config.rollRareChance, 1.0f);
            check("roll cooldown clamped low", Config.rollCooldownMs, 0L);
            check("hurt volume clamped high", Config.hurtVolume, 2.0f);
            check("hurt chance clamped low", Config.hurtChance, 0.0f);
            check("hurt cooldown clamped low", Config.hurtCooldownMs, 0L);
            check("hit volume clamped high", Config.hitVolume, 2.0f);
            check("hit chance clamped low", Config.hitChance, 0.0f);
            check("hit cooldown clamped low", Config.hitCooldownMs, 0L);

            // 200% is a real setting, not a typo: a hand-edited 1.9 has to survive untouched.
            Files.write(file.toPath(), "volume=1.9\nroll_volume=1.05\n"
                    .getBytes(StandardCharsets.UTF_8));
            Config.reset();
            Config.load();
            check("volume kept at 190%", Config.volume, 1.9f);
            check("roll volume kept at 105%", Config.rollVolume, 1.05f);
        } finally {
            Config.reset();
            if (had) {
                Files.copy(backup.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                backup.delete();
            } else if (file.isFile()) {
                file.delete();
            }
        }
    }

    /**
     * A file from the previous release has no {@code hurt_*} keys. Loading it must keep every old
     * value and fill the hurt set with the shipped defaults, not with zeros.
     */
    private static void migration() throws Exception {
        File file = new File("config", "suvoice.properties");
        File backup = new File("config", "suvoice.properties.testbak");
        boolean had = file.isFile();
        if (had) {
            Files.copy(file.toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory()) {
                dir.mkdirs();
            }
            Files.write(file.toPath(), ("cfg_rev=2\nvolume=0.5\nnormal_chance=0.2\n"
                    + "rare_chance=0.05\nroll_enabled=false\nroll_volume=0.4\n")
                    .getBytes(StandardCharsets.UTF_8));
            Config.reset();
            Config.load();
            check("rev2 volume kept", Config.volume, 0.5f);
            check("rev2 normal kept", Config.normalChance, 0.2f);
            check("rev2 roll switch kept", Config.rollEnabled, false);
            check("rev2 roll volume kept", Config.rollVolume, 0.4f);
            check("hurt default switch", Config.hurtEnabled, true);
            check("hurt default volume", Config.hurtVolume, 0.85f);
            check("hurt default chance", Config.hurtChance, 0.5f);
            check("hurt default cooldown", Config.hurtCooldownMs, 300L);
            check("hit default switch", Config.hitEnabled, true);
            check("hit default volume", Config.hitVolume, 0.9f);
            check("hit default chance", Config.hitChance, 0.6f);
            check("hit default cooldown", Config.hitCooldownMs, 600L);
        } finally {
            Config.reset();
            if (had) {
                Files.copy(backup.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                backup.delete();
            } else if (file.isFile()) {
                file.delete();
            }
        }
    }

    // --------------------------------------------------------------- helpers
    private static void check(String name, boolean actual, boolean expected) {
        if (actual != expected) {
            failures++;
            System.out.println("FAIL " + name + ": expected " + expected + ", got " + actual);
        }
    }

    private static void check(String name, int actual, int expected) {
        if (actual != expected) {
            failures++;
            System.out.println("FAIL " + name + ": expected " + expected + ", got " + actual);
        }
    }

    private static void check(String name, long actual, long expected) {
        if (actual != expected) {
            failures++;
            System.out.println("FAIL " + name + ": expected " + expected + ", got " + actual);
        }
    }

    private static void check(String name, float actual, float expected) {
        if (Math.abs(actual - expected) > 1e-6) {
            failures++;
            System.out.println("FAIL " + name + ": expected " + expected + ", got " + actual);
        }
    }

    private static void expect(String name, double actual, double expected, double tolerance) {
        if (Math.abs(actual - expected) > tolerance) {
            failures++;
            System.out.printf("FAIL %s: expected %.4f +/- %.4f, got %.4f%n",
                    name, expected, tolerance, actual);
        }
    }
}
