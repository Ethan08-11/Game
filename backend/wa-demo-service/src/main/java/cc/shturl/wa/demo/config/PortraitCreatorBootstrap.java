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
 * 今日顾客的生成资格只发给这次改动时已经存在的对外版账号。新注册保持 0。
 */
@Component
@Order(82)
public class PortraitCreatorBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PortraitCreatorBootstrap.class);
    static final String PATCH_ID = "public_portrait_creator_existing";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public PortraitCreatorBootstrap(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (!tableExists("users")) {
                return;
            }
            if (!columnExists("users", "portrait_creator")) {
                jdbcTemplate.execute("""
                        ALTER TABLE users
                        ADD COLUMN portrait_creator tinyint NOT NULL DEFAULT 0
                          COMMENT '1可生成今日顾客，仅已有对外版'
                        """);
                log.info("Added users.portrait_creator.");
            }
            ensurePatchTable();
            if (patchApplied()) {
                return;
            }
            transactionTemplate.executeWithoutResult(status -> {
                int granted = jdbcTemplate.update("""
                        UPDATE users
                        SET portrait_creator = 1
                        WHERE UPPER(IFNULL(audience, 'INTERNAL')) = 'PUBLIC'
                        """);
                markPatchApplied();
                log.info("Granted daily portrait creation to {} existing public accounts.", granted);
            });
        } catch (Exception e) {
            log.error("Portrait creator grant failed.", e);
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
