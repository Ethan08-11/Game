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
            "COUNTER_ON_HIT", "DODGE_NEXT_HIT", "MULTIPLY_CURRENT_SHIELD", "PEEK_NEXT_DRAW",
            "CLEAR_BOSS_SHIELD", "SKIP_CUSTOMER_EFFECT", "SKIP_BULLY_ATTACK", "CONVERT_SHIELD_TO_DAMAGE");

    private TutorialPartnerPolicy() {
    }

    public record Candidate(long instanceId, int cost, List<String> effectTypes, boolean needsPlayerTarget) {
    }

    public static Candidate best(List<Candidate> cards, int actionPoints,
                                 int selfHp, int selfMax, int allyHp, int allyMax) {
        Candidate chosen = null;
        int bestScore = 0;
        for (Candidate card : cards) {
            if (card == null || card.cost() > actionPoints || !helpful(card.effectTypes())) {
                continue;
            }
            int score = score(card.effectTypes(), selfHp, selfMax, allyHp, allyMax);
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
        for (String type : effectTypes) {
            if (!HELPFUL.contains(type)) {
                return false;
            }
        }
        return true;
    }

    static int score(List<String> effectTypes, int selfHp, int selfMax, int allyHp, int allyMax) {
        boolean low = lowHp(selfHp, selfMax) || lowHp(allyHp, allyMax);
        int total = 0;
        for (String type : effectTypes) {
            total += switch (type) {
                case "DAMAGE_BOSS", "CLEAR_BOSS_SHIELD", "CONVERT_SHIELD_TO_DAMAGE" -> 100;
                case "HEAL_PLAYER" -> low ? 80 : 12;
                case "ADD_SHIELD", "GUARD_ALLY", "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK" -> low ? 60 : 18;
                case "REDUCE_BOSS_ATTACK" -> 40;
                default -> 10;
            };
        }
        return total;
    }

    private static boolean lowHp(int hp, int max) {
        if (max <= 0) {
            return hp > 0 && hp <= 20;
        }
        return hp * 2 <= max;
    }
}
