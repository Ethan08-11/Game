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
        return best(cards, actionPoints, selfHp, selfMax, allyHp, allyMax, "sales");
    }

    public static Candidate best(List<Candidate> cards, int actionPoints,
                                 int selfHp, int selfMax, int allyHp, int allyMax, String dept) {
        boolean sales = salesDept(dept);
        boolean low = lowHp(selfHp, selfMax) || lowHp(allyHp, allyMax);
        List<Candidate> usable = new java.util.ArrayList<>();
        if (cards != null) {
            for (Candidate card : cards) {
                if (card != null && card.cost() <= actionPoints && helpful(card.effectTypes())) {
                    usable.add(card);
                }
            }
        }
        if (usable.isEmpty()) {
            return null;
        }
        usable.sort((left, right) -> Integer.compare(score(right, sales, low), score(left, sales, low)));
        if (usable.size() > 10) {
            usable = new java.util.ArrayList<>(usable.subList(0, 10));
        }
        int count = usable.size();
        int bestValue = 0;
        int bestMask = 0;
        for (int mask = 1; mask < (1 << count); mask++) {
            int cost = 0;
            int value = 0;
            boolean overflow = false;
            for (int index = 0; index < count; index++) {
                if ((mask & (1 << index)) == 0) {
                    continue;
                }
                Candidate card = usable.get(index);
                cost += Math.max(0, card.cost());
                if (cost > actionPoints) {
                    overflow = true;
                    break;
                }
                value += score(card, sales, low);
            }
            if (overflow || value <= 0) {
                continue;
            }
            value += synergy(mask, usable, sales);
            if (value > bestValue) {
                bestValue = value;
                bestMask = mask;
            }
        }
        if (bestMask == 0) {
            return null;
        }
        return firstToPlay(bestMask, usable, sales, low);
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

    static int score(Candidate card, boolean sales, boolean low) {
        List<String> effectTypes = card.effectTypes();
        int total = 0;
        for (int i = 0; i < effectTypes.size(); i++) {
            int amount = amountAt(card.values(), i);
            String type = effectTypes.get(i);
            if (sales) {
                total += switch (type) {
                    case "DAMAGE_BOSS", "CLEAR_BOSS_SHIELD", "CONVERT_SHIELD_TO_DAMAGE" -> 100 + amount * 25;
                    case "HEAL_PLAYER" -> low ? 40 + amount * 8 : 4;
                    case "ADD_SHIELD", "GUARD_ALLY", "MULTIPLY_CURRENT_SHIELD" -> 6 + amount;
                    case "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK", "REDUCE_BOSS_ATTACK" -> 18 + amount * 4;
                    case "DRAW_CARDS" -> 14 + amount * 4;
                    case "ADD_ACTION_POINTS" -> 20 + amount * 10;
                    case "MULTIPLY_NEXT_CARD" -> 16;
                    default -> 0;
                };
            } else {
                total += switch (type) {
                    case "ADD_SHIELD", "GUARD_ALLY", "MULTIPLY_CURRENT_SHIELD" -> 100 + amount * 22;
                    case "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK" -> 70 + amount * 10;
                    case "HEAL_PLAYER" -> low ? 48 + amount * 8 : 8;
                    case "DAMAGE_BOSS", "CLEAR_BOSS_SHIELD", "CONVERT_SHIELD_TO_DAMAGE" -> 16 + amount * 4;
                    case "REDUCE_BOSS_ATTACK" -> 28 + amount * 6;
                    case "DRAW_CARDS" -> 12 + amount * 3;
                    case "ADD_ACTION_POINTS" -> 20 + amount * 10;
                    case "MULTIPLY_NEXT_CARD" -> 16;
                    default -> 0;
                };
            }
        }
        return total;
    }

    private static int synergy(int mask, List<Candidate> usable, boolean sales) {
        boolean setup = false;
        int payoff = 0;
        for (int index = 0; index < usable.size(); index++) {
            if ((mask & (1 << index)) == 0) {
                continue;
            }
            Candidate card = usable.get(index);
            if (contains(card.effectTypes(), "MULTIPLY_NEXT_CARD")) {
                setup = true;
            }
            int primary = sales ? typedAmount(card, "DAMAGE_BOSS") : typedAmount(card, "ADD_SHIELD", "GUARD_ALLY", "MULTIPLY_CURRENT_SHIELD");
            if (primary > payoff) {
                payoff = primary;
            }
        }
        return setup && payoff > 0 ? payoff * 20 : 0;
    }

    private static Candidate firstToPlay(int mask, List<Candidate> usable, boolean sales, boolean low) {
        Candidate setup = null;
        Candidate primary = null;
        int primaryScore = -1;
        boolean payoff = false;
        for (int index = 0; index < usable.size(); index++) {
            if ((mask & (1 << index)) == 0) {
                continue;
            }
            Candidate card = usable.get(index);
            if (contains(card.effectTypes(), "MULTIPLY_NEXT_CARD") || contains(card.effectTypes(), "ADD_ACTION_POINTS")) {
                setup = card;
            }
            int focus = sales
                    ? typedAmount(card, "DAMAGE_BOSS", "CLEAR_BOSS_SHIELD", "CONVERT_SHIELD_TO_DAMAGE")
                    : typedAmount(card, "ADD_SHIELD", "GUARD_ALLY", "MULTIPLY_CURRENT_SHIELD", "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK");
            if (focus > 0) {
                payoff = true;
            }
            int value = score(card, sales, low);
            if (value > primaryScore) {
                primaryScore = value;
                primary = card;
            }
        }
        if (setup != null && payoff) {
            return setup;
        }
        return primary;
    }

    private static int typedAmount(Candidate card, String... types) {
        int total = 0;
        List<String> effectTypes = card.effectTypes();
        for (int index = 0; index < effectTypes.size(); index++) {
            for (String type : types) {
                if (type.equals(effectTypes.get(index))) {
                    total += amountAt(card.values(), index);
                }
            }
        }
        return total;
    }

    private static boolean salesDept(String dept) {
        String value = dept == null ? "" : dept.trim().toLowerCase();
        return !value.contains("purchase");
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
