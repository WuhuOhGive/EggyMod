package com.su.eggymod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Data-driven registry of the 19 蛋仔 cards. Adding a card later is one {@link #add} call plus a
 * PNG in {@code assets/eggymod/cards/}; the voucher draw, selection GUI and effect engine all read
 * from this table.
 *
 * <p>Quality: {@link #BLUE} 蓝卡 &lt; {@link #PURPLE} 紫卡 &lt; {@link #RAINBOW} 彩卡. Equipment
 * cards ({@link #EQUIP}) have no quality tier and use their own voucher.</p>
 */
public final class CardDefs {

    public static final int BLUE = 0;
    public static final int PURPLE = 1;
    public static final int RAINBOW = 2;
    public static final int EQUIP = 3;

    public static final String VOUCHER_BLUE = "eggymod:card_blue";
    public static final String VOUCHER_PURPLE = "eggymod:card_purple";
    public static final String VOUCHER_RAINBOW = "eggymod:card_rainbow";
    public static final String VOUCHER_EQUIP = "eggymod:card_equipment";

    public static final class Card {
        public final String id;
        public final String name;
        public final String desc;
        public final int quality;
        public final String texture;

        Card(String id, String name, int quality, String desc) {
            this.id = id;
            this.name = name;
            this.quality = quality;
            this.desc = desc;
            this.texture = "eggymod:textures/cards/" + id + ".png";
        }
    }

    private static final List<Card> ALL = new ArrayList<>();
    private static final Map<String, Card> BY_ID = new LinkedHashMap<>();

    private static void add(String id, String name, int quality, String desc) {
        Card card = new Card(id, name, quality, desc);
        ALL.add(card);
        BY_ID.put(id, card);
    }

    static {
        // 蓝卡
        add("ice_ice_ice", "冰冰冰", BLUE, "造成伤害降低目标40%受治疗效果和15%移动速度，持续3秒");
        add("reflect_blue", "反弹", BLUE, "受到伤害的40%会回敬给攻击者");
        add("spiky_shell", "带刺尖壳", BLUE, "获得相当于10%护甲值的物理攻击");
        add("fury_blue", "怒火中烧", BLUE, "受到伤害时有15%几率减少所有技能的冷却时间1秒");
        // 紫卡
        add("hit_and_run", "一击脱离", PURPLE, "每6秒下一次造成的伤害提高50%");
        add("reflect_purple", "反弹", PURPLE, "受到伤害的55%会回敬给攻击者");
        add("calm_purple", "心平气和", PURPLE, "每次受到伤害，物理攻击、法术攻击提高1，最多叠加10层");
        add("fury_purple", "怒火中烧", PURPLE, "受到伤害时有30%几率减少所有技能的冷却时间1秒");
        add("life_energy", "生命能量", PURPLE, "击杀一只敌对生物时永久提高1最大生命，叠满30层额外获得30最大生命");
        add("ult_burst", "绝招爆发", PURPLE, "释放绝招后，攻击速度+100%，持续5秒");
        // 彩卡
        add("reflect_rainbow", "反弹弹", RAINBOW, "你受到伤害的80%将转移给攻击者");
        add("spring_cat", "弹簧猫", RAINBOW, "跳跃的高度增加100%，现在可以很轻松的跳上大部分墙了");
        add("calm_rainbow", "心平气和", RAINBOW, "每次受到伤害，物理攻击、法术攻击提高2，最多叠加10层");
        add("heavy_strike", "蓄力重击", RAINBOW, "你的攻击速度-50%，但是普攻造成的伤害提高140%");
        add("anchor_bond", "铁锚羁绊", RAINBOW, "你的跳跃有2秒冷却时间，你的最大生命提高30%");
        // 装备卡
        add("photon_crossbow", "光子速击弩", EQUIP, "物理攻击+3，攻击速度+30%，每四次普攻造成双倍伤害");
        add("soul_scythe", "夺魂之镰", EQUIP,
                "最大生命+20，物理攻击+2，冷却缩减+5%；普攻额外造成伤害并恢复(50%物理攻击+12%自身已损失生命)的生命，冷却10秒");
        add("mech_turbine", "智械涡轮", EQUIP,
                "物理暴击+20%，物理攻击+2；物理暴击后提升15%攻击速度和6%移动速度，持续7秒，最多叠加3层");
        add("super_slingshot", "超能弹弓", EQUIP, "物理攻击+5");
    }

    private CardDefs() {
    }

    public static Card byId(String id) {
        return BY_ID.get(id);
    }

    public static List<Card> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static String qualityName(int quality) {
        switch (quality) {
            case BLUE:
                return "蓝卡";
            case PURPLE:
                return "紫卡";
            case RAINBOW:
                return "彩卡";
            default:
                return "装备卡";
        }
    }

    /** Maps a held voucher item id to its card pool, or -1 for anything else. */
    public static int poolOfVoucher(String itemId) {
        if (itemId == null) {
            return -1;
        }
        if (VOUCHER_BLUE.equals(itemId) || "item.eggymod.card_blue".equals(itemId)) {
            return BLUE;
        }
        if (VOUCHER_PURPLE.equals(itemId) || "item.eggymod.card_purple".equals(itemId)) {
            return PURPLE;
        }
        if (VOUCHER_RAINBOW.equals(itemId) || "item.eggymod.card_rainbow".equals(itemId)) {
            return RAINBOW;
        }
        if (VOUCHER_EQUIP.equals(itemId) || "item.eggymod.card_equipment".equals(itemId)) {
            return EQUIP;
        }
        return -1;
    }

    /** Draws up to three distinct cards from one quality pool. */
    public static List<Card> drawThree(int quality, Random random) {
        List<Card> pool = new ArrayList<>();
        for (Card card : ALL) {
            if (card.quality == quality) {
                pool.add(card);
            }
        }
        Collections.shuffle(pool, random);
        return new ArrayList<>(pool.subList(0, Math.min(3, pool.size())));
    }
}
