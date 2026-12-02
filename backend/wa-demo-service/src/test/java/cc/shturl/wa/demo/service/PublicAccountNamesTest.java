package cc.shturl.wa.demo.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PublicAccountNamesTest {

    @Test
    void addsOneToTheStaffName() {
        assertThat(PublicAccountNames.mirrorName("ETHAN", "ETHAN")).isEqualTo("Ethan1");
        assertThat(PublicAccountNames.mirrorName("Sean", "Sean")).isEqualTo("Sean1");
        assertThat(PublicAccountNames.mirrorName("HARRISON", "HARRSION")).isEqualTo("Harrison1");
        assertThat(PublicAccountNames.mirrorName("Valor", "Valor")).isEqualTo("Valor1");
    }

    @Test
    void replacesTheOldPrefixWithoutDoubling() {
        assertThat(PublicAccountNames.mirrorName("HIH Ethan", "HIH Ethan")).isEqualTo("Ethan1");
        assertThat(PublicAccountNames.mirrorName("Ethan1", "Ethan1")).isEqualTo("Ethan1");
    }
}
