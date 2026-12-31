package cc.shturl.wa.demo.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PublicAccountNamesTest {

    @Test
    void publicNameDropsTheTrailingOne() {
        assertThat(PublicAccountNames.publicName("ETHAN", "ETHAN")).isEqualTo("Ethan");
        assertThat(PublicAccountNames.publicName("Ethan1", "Ethan1")).isEqualTo("Ethan");
        assertThat(PublicAccountNames.publicName("HIH Ethan", "HIH Ethan")).isEqualTo("Ethan");
        assertThat(PublicAccountNames.publicName("Valor1", "Valor1")).isEqualTo("Valor");
        assertThat(PublicAccountNames.publicName("Amy1", "Amy1")).isEqualTo("Amy");
        assertThat(PublicAccountNames.mirrorName("HARRISON", "HARRSION")).isEqualTo("Harrison");
    }

    @Test
    void internalNameKeepsTheTrailingOne() {
        assertThat(PublicAccountNames.internalName("ETHAN", "ETHAN")).isEqualTo("Ethan1");
        assertThat(PublicAccountNames.internalName("Ethan1", "Ethan1")).isEqualTo("Ethan1");
        assertThat(PublicAccountNames.internalName("Sean", "Sean")).isEqualTo("Sean1");
        assertThat(PublicAccountNames.isTutorialPartner("Tutorial-partner-21")).isTrue();
        assertThat(PublicAccountNames.isTutorialPartner("Ethan1")).isFalse();
    }
}
