package cc.shturl.wa.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 教学进度。已有账号默认 done，不自动弹出。新注册在注册时写成第一步。
 */
@Component
@Order(83)
public class TutorialProgressBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TutorialProgressBootstrap.class);

    private final JdbcTemplate jdbcTemplate;

    public TutorialProgressBootstrap(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (!tableExists("users") || columnExists("users", "tutorial_step")) {
                return;
            }
            jdbcTemplate.execute("""
                    ALTER TABLE users
                    ADD COLUMN tutorial_step varchar(32) NOT NULL DEFAULT 'done'
                      COMMENT '教学进度，done为已结束或老账号'
                    """);
            log.info("Added users.tutorial_step.");
        } catch (Exception e) {
            log.error("Tutorial step column failed.", e);
        }
    }

    private boolean tableExists(String table) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, table);
        return count != null && count > 0;
    }

    private boolean columnExists(String table, String column) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return count != null && count > 0;
    }
}
