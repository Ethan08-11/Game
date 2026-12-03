package cc.shturl.wa.demo.service;

import java.util.List;
import java.util.Set;

/**
 * 人机只出对队友有帮助的牌：打霸凌者、加护盾、治疗、抽牌。
 * 会伤到队友或给霸凌者加血的牌不出。
 */
public final class TutorialPartnerPolicy {
    private static final Set<String> HELPFUL = Set.of(
            "DAMAGE_BOSS", "REDUCE_BOSS_ATTACK", "DRAW_CARDS", "HEAL_PLAYER", "ADD_SHIELD",
            "ADD_ACTION_POINTS", "GUARD_ALLY", "CHASE_ALLY_ATTACK", "ON_BOSS_HP_LOSS",
            "COUNTER_ON_HIT", "DODGE_NEXT_HIT", "MULTIPLY_CURRENT_SHIELD", "MULTIPLY_NEXT_CARD",
            "PEEK_NEXT_DRAW", "CLEAR_BOSS_SHIELD", "SKIP_CUSTOMER_EFFECT", "SKIP_BULLY_ATTACK",
            "CONVERT_SHIELD_TO_DAMAGE");
    private static final Set<String> HARMFUL = Set.of(
            "DAMAGE_PLAYER", "HEAL_BOSS", "INCREASE_BOSS_ATTACK");

    private TutorialPartnerPolicy() {
    }

    public record Candidate(long instanceId, int cost, List<String> effectTypes, List<Integer> values,
                            boolean needsPlayerTarget) {
        public Candidate(long instanceId, int cost, List<String> effectTypes, boolean needsPlayerTarget) {
            this(instanceId, cost, effectTypes, List.of(), needsPlayerTarget);
        }
    }

    public static Candidate best(List<Candidate> cards, int actionPoints,
                                 int selfHp, int selfMax, int allyHp, int allyMax) {
        Candidate setup = null;
        for (Candidate card : cards) {
            if (card == null || card.cost() > actionPoints || !contains(card.effectTypes(), "MULTIPLY_NEXT_CARD")
                    || !helpful(card.effectTypes())) {
                continue;
            }
            int remain = actionPoints - card.cost();
            boolean followUp = false;
            for (Candidate other : cards) {
                if (other == null || other == card || other.cost() > remain || !helpful(other.effectTypes())) {
                    continue;
                }
                if (contains(other.effectTypes(), "DAMAGE_BOSS")
                        || contains(other.effectTypes(), "CLEAR_BOSS_SHIELD")) {
                    followUp = true;
                }
            }
            if (followUp) {
                setup = card;
                break;
            }
        }
        if (setup != null) {
            return setup;
        }
        Candidate chosen = null;
        int bestScore = 0;
        for (Candidate card : cards) {
            if (card == null || card.cost() > actionPoints || !helpful(card.effectTypes())) {
                continue;
            }
            int score = score(card, selfHp, selfMax, allyHp, allyMax);
            if (score > bestScore) {
                bestScore = score;
                chosen = card;
            }
        }
        return chosen;
    }

    public static boolean helpful(List<String> effectTypes) {
        if (effectTypes == null || effectTypes.isEmpty()) {
            return false;
        }
        boolean anyHelp = false;
        for (String type : effectTypes) {
            if (HARMFUL.contains(type)) {
                return false;
            }
            if (HELPFUL.contains(type)) {
                anyHelp = true;
            }
        }
        return anyHelp;
    }

    static int score(Candidate card, int selfHp, int selfMax, int allyHp, int allyMax) {
        boolean low = lowHp(selfHp, selfMax) || lowHp(allyHp, allyMax);
        List<String> effectTypes = card.effectTypes();
        int total = 0;
        for (int i = 0; i < effectTypes.size(); i++) {
            int amount = amountAt(card.values(), i);
            total += switch (effectTypes.get(i)) {
                case "DAMAGE_BOSS", "CLEAR_BOSS_SHIELD", "CONVERT_SHIELD_TO_DAMAGE" -> 80 + amount * 20;
                case "HEAL_PLAYER" -> (low ? 50 : 8) + amount * (low ? 12 : 2);
                case "ADD_SHIELD", "GUARD_ALLY", "MULTIPLY_CURRENT_SHIELD" -> (low ? 36 : 4) + amount * (low ? 8 : 2);
                case "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK", "REDUCE_BOSS_ATTACK" -> 30 + amount * 6;
                case "DRAW_CARDS" -> 16 + amount * 6;
                case "ADD_ACTION_POINTS" -> 24 + amount * 14;
                case "MULTIPLY_NEXT_CARD" -> 20;
                default -> 0;
            };
        }
        return total;
    }

    private static int amountAt(List<Integer> values, int index) {
        if (values == null || index >= values.size() || values.get(index) == null || values.get(index) <= 0) {
            return 1;
        }
        return values.get(index);
    }

    private static boolean contains(List<String> effectTypes, String type) {
        return effectTypes != null && effectTypes.contains(type);
    }

    private static boolean lowHp(int hp, int max) {
        if (max <= 0) {
            return hp > 0 && hp <= 20;
        }
        return hp * 2 <= max;
    }
}
