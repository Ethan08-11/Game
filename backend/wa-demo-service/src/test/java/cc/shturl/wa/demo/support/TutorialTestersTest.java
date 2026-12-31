package cc.shturl.wa.demo.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TutorialTestersTest {

    @Test
    void onlyPublicEthanCanRepeatTheTutorial() {
        assertThat(TutorialTesters.isTester("Ethan")).isTrue();
        assertThat(TutorialTesters.isTester(" ethan ")).isTrue();
        assertThat(TutorialTesters.isTester("Ethan1")).isFalse();
        assertThat(TutorialTesters.isTester("Amy1")).isFalse();
        assertThat(TutorialTesters.isTester(null)).isFalse();
    }
}
