package cc.shturl.wa.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ethan1 用来测教学。只在第一次启动时，把仍停在完成状态的进度打开。
 * 测完后玩家自己点跳过或走完，不会在下次启动时被重新打开。
 */
@Component
@Order(85)
public class TutorialTesterBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TutorialTesterBootstrap.class);
    static final String PATCH_ID = "ethan1_tutorial_tester";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public TutorialTesterBootstrap(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (!tableExists("users") || !columnExists("users", "tutorial_step")) {
                return;
            }
            ensurePatchTable();
            if (patchApplied()) {
                return;
            }
            transactionTemplate.executeWithoutResult(status -> {
                int opened = jdbcTemplate.update("""
                        UPDATE users
                        SET tutorial_step = 'hall-gold'
                        WHERE LOWER(username) = 'ethan'
                          AND UPPER(IFNULL(audience, 'INTERNAL')) = 'PUBLIC'
                          AND tutorial_step = 'done'
                        """);
                markPatchApplied();
                log.info("Opened tutorial for Ethan, rows={}.", opened);
            });
        } catch (Exception e) {
            log.error("Ethan1 tutorial tester setup failed.", e);
        }
    }

    private void ensurePatchTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS schema_patches (
                  patch_id varchar(64) NOT NULL,
                  applied_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (patch_id)
                  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """);
    }

    private void markPatchApplied() {
        jdbcTemplate.update("INSERT INTO schema_patches(patch_id) VALUES (?)", PATCH_ID);
    }

    private boolean patchApplied() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schema_patches WHERE patch_id = ?",
                Integer.class, PATCH_ID);
        return count != null && count > 0;
    }

    private boolean tableExists(String table) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = ?
                """, Integer.class, table);
        return count != null && count > 0;
    }

    private boolean columnExists(String table, String column) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """, Integer.class, table, column);
        return count != null && count > 0;
    }
}
