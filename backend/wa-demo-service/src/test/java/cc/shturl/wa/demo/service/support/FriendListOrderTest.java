package cc.shturl.wa.demo.service.support;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FriendListOrderTest {

    @Test
    void onlineFriendsComeBeforeOfflineFriends() {
        LocalDateTime earlier = LocalDateTime.of(2026, 12, 30, 8, 0);
        LocalDateTime later = LocalDateTime.of(2026, 12, 31, 8, 0);
        assertThat(FriendListOrder.compare(true, earlier, false, later)).isNegative();
        assertThat(FriendListOrder.compare(false, later, true, earlier)).isPositive();
    }

    @Test
    void moreRecentlyOnlineFriendsComeFirst() {
        LocalDateTime earlier = LocalDateTime.of(2026, 12, 30, 8, 0);
        LocalDateTime later = LocalDateTime.of(2026, 12, 31, 8, 0);
        assertThat(FriendListOrder.compare(false, later, false, earlier)).isNegative();
        assertThat(FriendListOrder.compare(true, later, true, earlier)).isNegative();
        assertThat(FriendListOrder.compare(false, null, false, earlier)).isPositive();
    }
}
