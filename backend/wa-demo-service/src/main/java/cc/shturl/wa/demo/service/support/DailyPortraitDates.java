package cc.shturl.wa.demo.service.support;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

public final class DailyPortraitDates {
    public static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    private DailyPortraitDates() {
    }

    public static Clock shanghaiClock() {
        return Clock.system(SHANGHAI);
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(SHANGHAI));
    }
}
