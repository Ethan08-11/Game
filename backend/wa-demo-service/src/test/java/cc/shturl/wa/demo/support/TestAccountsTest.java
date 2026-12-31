package cc.shturl.wa.demo.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TestAccountsTest {

    @Test
    @DisplayName("Ethan1 / Duane1 / Amy1 视为内部测试账号")
    void shouldRecognizeTesters() {
        assertThat(TestAccounts.isTester("Ethan1")).isTrue();
        assertThat(TestAccounts.isTester("duane1")).isTrue();
        assertThat(TestAccounts.isTester(" AMY1 ")).isTrue();
        assertThat(TestAccounts.isTester("Ethan")).isFalse();
        assertThat(TestAccounts.isTester("Carl")).isFalse();
        assertThat(TestAccounts.isTester(null)).isFalse();
    }
}
