package cc.shturl.wa.demo.task;

import cc.shturl.wa.demo.service.DailyPortraitService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DailyPortraitCleanupTask {
    private final DailyPortraitService dailyPortraitService;

    public DailyPortraitCleanupTask(DailyPortraitService dailyPortraitService) {
        this.dailyPortraitService = dailyPortraitService;
    }

    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Shanghai")
    public void purgeAtShanghaiMidnight() {
        dailyPortraitService.purgeExpired();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void purgeOnStartup() {
        dailyPortraitService.purgeExpired();
    }
}
