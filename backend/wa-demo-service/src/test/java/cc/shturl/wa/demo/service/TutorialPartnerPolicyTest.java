package cc.shturl.wa.demo.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TutorialPartnerPolicyTest {

    @Test
    void prefersBossDamageOverASmallDraw() {
        TutorialPartnerPolicy.Candidate damage = card(1, 1, "DAMAGE_BOSS");
        TutorialPartnerPolicy.Candidate draw = card(2, 1, "DRAW_CARDS");
        TutorialPartnerPolicy.Candidate chosen = TutorialPartnerPolicy.best(
                List.of(draw, damage), 3, 40, 50, 60, 75);
        assertThat(chosen).isEqualTo(damage);
    }

    @Test
    void spendsACheapHealWhenTheAttackDoesNotFit() {
        TutorialPartnerPolicy.Candidate damage = card(1, 3, "DAMAGE_BOSS");
        TutorialPartnerPolicy.Candidate heal = card(2, 1, "HEAL_PLAYER");
        TutorialPartnerPolicy.Candidate chosen = TutorialPartnerPolicy.best(
                List.of(damage, heal), 1, 10, 50, 20, 75);
        assertThat(chosen).isEqualTo(heal);
    }

    @Test
    void prefersTheBiggerHit() {
        TutorialPartnerPolicy.Candidate small = new TutorialPartnerPolicy.Candidate(1, 1, List.of("DAMAGE_BOSS"), List.of(2), false);
        TutorialPartnerPolicy.Candidate big = new TutorialPartnerPolicy.Candidate(2, 2, List.of("DAMAGE_BOSS"), List.of(8), false);
        TutorialPartnerPolicy.Candidate chosen = TutorialPartnerPolicy.best(
                List.of(small, big), 3, 40, 50, 60, 75);
        assertThat(chosen).isEqualTo(big);
    }

    @Test
    void playsAMultiplierBeforeTheHit() {
        TutorialPartnerPolicy.Candidate multiply = card(1, 1, "MULTIPLY_NEXT_CARD");
        TutorialPartnerPolicy.Candidate damage = card(2, 1, "DAMAGE_BOSS");
        TutorialPartnerPolicy.Candidate chosen = TutorialPartnerPolicy.best(
                List.of(damage, multiply), 3, 40, 50, 60, 75);
        assertThat(chosen).isEqualTo(multiply);
    }

    @Test
    void neverPlaysACardThatHurtsTheTeam() {
        TutorialPartnerPolicy.Candidate hurt = card(1, 1, "DAMAGE_PLAYER");
        TutorialPartnerPolicy.Candidate bossHeal = card(2, 1, "HEAL_BOSS");
        assertThat(TutorialPartnerPolicy.best(List.of(hurt, bossHeal), 3, 40, 50, 40, 75)).isNull();
    }

    private static TutorialPartnerPolicy.Candidate card(long id, int cost, String effect) {
        return new TutorialPartnerPolicy.Candidate(id, cost, List.of(effect), false);
    }
}
