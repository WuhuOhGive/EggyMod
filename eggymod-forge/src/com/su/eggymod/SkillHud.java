package com.su.eggymod;

/**
 * Skill indicator shown in place of the vanilla hotbar while the local player is in MOBA mode
 * (魔鬼蛋 / 蛋小黑 / 蛋小蓝 / 爆破师 MOBA): three slots listing the three skills and their
 * cooldowns. State lives in the egg mode classes; this only packs it into {@link Slot}s.
 */
public final class SkillHud {

    /** One skill slot of the HUD. */
    public static final class Slot {
        public final String name;
        /** Remaining cooldown ms, or the remaining channel/invisibility/zone time while active. */
        public final long remainingMs;
        /** Length (ms) the current countdown started from; 0 when the skill has no cooldown. */
        public final long totalMs;
        /** True while the skill is being cast / channelled (or 疾跑 is sprinting). */
        public final boolean active;

        Slot(String name, long remainingMs, long totalMs, boolean active) {
            this.name = name;
            this.remainingMs = Math.max(0L, remainingMs);
            this.totalMs = Math.max(0L, totalMs);
            this.active = active;
        }

        /** True while the skill cannot be used. */
        public boolean cooling() {
            return remainingMs > 0L;
        }

        /** 0..1 fraction of the cooldown still to go (0 when ready / no cooldown). */
        public float fraction() {
            if (remainingMs <= 0L || totalMs <= 0L) {
                return 0.0F;
            }
            return Math.max(0.0F, Math.min(1.0F, (float) remainingMs / (float) totalMs));
        }
    }

    private static final String[] DEVIL_NAMES = {"冲刺", "过肩摔", "炮拳"};
    private static final String[] DXHEI_NAMES = {"咸鱼", "隐身", "惊吓箱"};
    private static final String[] DXLAN_NAMES = {"引力炸弹", "高能激光", "头脑风暴"};
    private static final String[] SUMOBA_NAMES = {"粘性炸弹", "疾跑", "大招炸弹"};

    private SkillHud() {
    }

    /** True while the local player is in MOBA mode (hotbar is replaced by the skill indicator). */
    public static boolean active() {
        return DevilEgg.active() || DxheiEgg.active() || DxlanEgg.active() || SuMobaEgg.active();
    }

    /** Three slots of the active character, or null when not in MOBA mode. */
    public static Slot[] slots() {
        long now = System.currentTimeMillis();
        if (DevilEgg.active()) {
            return build(DEVIL_NAMES, DevilEgg::skillCooldown, now);
        }
        if (DxheiEgg.active()) {
            return build(DXHEI_NAMES, DxheiEgg::skillCooldown, now);
        }
        if (DxlanEgg.active()) {
            return build(DXLAN_NAMES, DxlanEgg::skillCooldown, now);
        }
        if (SuMobaEgg.active()) {
            return build(SUMOBA_NAMES, SuMobaEgg::skillCooldown, now);
        }
        return null;
    }

    private interface CooldownSource {
        long[] skillCooldown(int index, long now);
    }

    private static Slot[] build(String[] names, CooldownSource source, long now) {
        Slot[] out = new Slot[3];
        for (int i = 0; i < 3; i++) {
            long[] cd;
            try {
                cd = source.skillCooldown(i + 1, now);
            } catch (Throwable t) {
                cd = new long[]{0L, 0L, 0L};
            }
            if (cd == null || cd.length < 3) {
                cd = new long[]{0L, 0L, 0L};
            }
            out[i] = new Slot(names[i], cd[0], cd[1], cd[2] != 0L);
        }
        return out;
    }
}
