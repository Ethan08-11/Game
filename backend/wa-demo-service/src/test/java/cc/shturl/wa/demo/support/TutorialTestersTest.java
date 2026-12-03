package cc.shturl.wa.demo.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TutorialTestersTest {

    @Test
    void onlyEthan1CanRepeatTheTutorial() {
        assertThat(TutorialTesters.isTester("Ethan1")).isTrue();
        assertThat(TutorialTesters.isTester(" ethan1 ")).isTrue();
        assertThat(TutorialTesters.isTester("Ethan")).isFalse();
        assertThat(TutorialTesters.isTester("Amy1")).isFalse();
        assertThat(TutorialTesters.isTester(null)).isFalse();
    }
}
