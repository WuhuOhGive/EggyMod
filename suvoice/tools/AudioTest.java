import com.su.suvoice.Config;
import com.su.suvoice.Sounds;

/**
 * Proves the two things a headless logic test cannot: that all fourteen wav files decode, and that
 * the overlap guard is one voice at a time <em>across all four sets</em> - a hurt or hit voice must
 * never talk over a jump or roll voice, or the other way round.
 *
 * <p>Run with: {@code python tools/test_audio.py}</p>
 */
public final class AudioTest {

    private static int failures;

    public static void main(String[] args) throws Exception {
        Sounds.load();
        check("jump normal samples", Sounds.normalCount() == 3);
        check("jump rare samples", Sounds.rareCount() == 2);
        check("roll normal samples", Sounds.rollNormalCount() == 2);
        check("roll rare samples", Sounds.rollRareCount() == 1);
        check("hurt samples", Sounds.hurtCount() == 3);
        check("hit samples", Sounds.hitCount() == 3);
        System.out.println("boost renders: " + Sounds.boostCount() + "/" + Sounds.sampleCount()
                + " (200% reachable)");
        if (Sounds.sampleCount() > 0) {
            check("every sample can reach 200%", Sounds.boostCount() == Sounds.sampleCount());
            check("fourteen samples in total", Sounds.sampleCount() == 14);
        }
        if (Sounds.normalCount() == 0 || Sounds.rareCount() == 0
                || Sounds.rollNormalCount() == 0 || Sounds.rollRareCount() == 0
                || Sounds.hurtCount() == 0 || Sounds.hitCount() == 0) {
            System.out.println("audio: no mixer available, decode-only run");
            report();
            return;
        }

        Config.enabled = true;
        Config.cooldownMs = 0L;
        Config.volume = 0.5f;
        Config.rareChance = 1.0f;   // every roll takes the rare pool, so the trigger is certain
        Config.normalChance = 0.0f;

        Config.rollEnabled = true;
        Config.rollCooldownMs = 0L;
        Config.rollVolume = 0.5f;
        Config.rollRareChance = 1.0f;
        Config.rollNormalChance = 0.0f;

        Config.hurtEnabled = true;
        Config.hurtCooldownMs = 0L;
        Config.hurtVolume = 0.5f;
        Config.hurtChance = 1.0f;   // the pool has no rare half, so 100% covers every draw

        Config.hitEnabled = true;
        Config.hitCooldownMs = 0L;
        Config.hitVolume = 0.5f;
        Config.hitChance = 1.0f;

        check("first jump plays", Sounds.onJump());

        // Twenty triggers in the same tick: only the first may speak.
        int spoken = 0;
        for (int i = 0; i < 20; i++) {
            if (Sounds.onJump()) {
                spoken++;
            }
        }
        check("no overlap while a sample is playing", spoken == 0);
        System.out.println("during playback: " + spoken + " extra voices (expected 0)");

        // The longest jump rare take is 1.42 s; wait past it and the guard has to open again.
        Thread.sleep(1_800L);
        check("guard releases after the sample ends", Sounds.onJump());

        // Cross-set: a roll voice must not cut into the jump voice already playing.
        check("roll blocked while a jump speaks", !Sounds.onRoll());

        Thread.sleep(1_800L);
        check("roll plays once the jump is over", Sounds.onRoll());
        check("jump blocked while a roll speaks", !Sounds.onJump());
        check("hurt blocked while a roll speaks", !Sounds.onHurt());
        check("hit blocked while a roll speaks", !Sounds.onHit());
        System.out.println("cross-set guard holds, last played: " + Sounds.lastPlayed);

        // The longest roll take is 1.83 s, the longest hurt take 0.49 s.
        Thread.sleep(2_400L);
        Config.rollRareChance = 0f;
        Config.rollNormalChance = 1.0f;
        check("roll normal pool reachable", Sounds.onRoll());
        check("hurt blocked while a roll speaks", !Sounds.onHurt());

        Thread.sleep(1_800L);
        check("hurt plays", Sounds.onHurt());
        check("jump blocked while a hurt speaks", !Sounds.onJump());
        check("roll blocked while a hurt speaks", !Sounds.onRoll());
        check("hit blocked while a hurt speaks", !Sounds.onHit());

        Thread.sleep(900L);
        Config.hurtChance = 0f;
        check("hurt 0% chance stays silent", !Sounds.onHurt());
        Config.hurtChance = 1.0f;
        Config.hurtEnabled = false;
        check("hurt switch silences the set", !Sounds.onHurt());
        Config.hurtEnabled = true;

        // The hit set: same single-pool shape, and the longest take is 2.14 s, so the guard keeps
        // it quiet well into the next checks - halt() below clears that.
        Thread.sleep(1_200L);
        check("hit plays", Sounds.onHit());
        check("jump blocked while a hit speaks", !Sounds.onJump());
        check("roll blocked while a hit speaks", !Sounds.onRoll());
        check("hurt blocked while a hit speaks", !Sounds.onHurt());
        System.out.println("hit set speaks: " + Sounds.lastPlayed);
        Sounds.halt();
        Config.hitChance = 0f;
        check("hit 0% chance stays silent", !Sounds.onHit());
        Config.hitChance = 1.0f;
        Config.hitEnabled = false;
        check("hit switch silences the set", !Sounds.onHit());
        Config.hitEnabled = true;

        Sounds.halt();
        Config.rollEnabled = false;
        check("roll switch silences the set", !Sounds.onRoll());
        Config.rollEnabled = true;
        Config.enabled = false;
        check("jump switch silences the set", !Sounds.onJump());

        Sounds.halt();
        // Past unity the loud render is what has to play; the plain clip would sit at 0 dB.
        Config.enabled = true;
        Config.volume = 1.8f;
        check("180% still plays", Sounds.onJump());
        System.out.println("boosted trigger: " + Sounds.lastPlayed
                + " at " + Math.round(Config.volume * 100) + "%");
        Sounds.halt();
        Config.volume = 0.9f;
        report();
    }

    private static void check(String name, boolean ok) {
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void report() {
        System.out.println(failures == 0 ? "audio: all checks passed"
                : "audio: " + failures + " check(s) FAILED");
        if (failures > 0) {
            System.exit(1);
        }
    }
}
