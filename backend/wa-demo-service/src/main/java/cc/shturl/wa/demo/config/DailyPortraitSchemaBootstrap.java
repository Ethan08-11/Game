package cc.shturl.wa.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 对外版当日顾客形象。已有库在启动时补表和列。
 */
@Component
@Order(80)
public class DailyPortraitSchemaBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DailyPortraitSchemaBootstrap.class);

    private final JdbcTemplate jdbcTemplate;

    public DailyPortraitSchemaBootstrap(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("public_daily_portraits")) {
            jdbcTemplate.execute("""
                    CREATE TABLE `public_daily_portraits` (
                      `id` bigint NOT NULL AUTO_INCREMENT,
                      `customer_type_id` bigint NOT NULL,
                      `image_path` varchar(255) NOT NULL,
                      `created_by` bigint NOT NULL,
                      `biz_date` date NOT NULL COMMENT '上海自然日',
                      `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                      PRIMARY KEY (`id`),
                      KEY `idx_daily_portrait_date` (`biz_date`)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对外版当天顾客形象'
                    """);
            log.info("Created public_daily_portraits.");
        }
        addColumn("game_rooms", "selected_portrait_id", """
                ALTER TABLE `game_rooms`
                ADD COLUMN `selected_portrait_id` bigint NULL DEFAULT NULL
                  COMMENT '对外版本局选用的当日形象' AFTER `selected_customer_id`
                """);
        addColumn("matches", "portrait_image_url", """
                ALTER TABLE `matches`
                ADD COLUMN `portrait_image_url` varchar(255) NULL DEFAULT NULL
                  COMMENT '开局时抄下的当日形象地址' AFTER `customer_type_id`
                """);
    }

    private void addColumn(String table, String column, String sql) {
        if (tableExists(table) && !columnExists(table, column)) {
            jdbcTemplate.execute(sql);
            log.info("Added {}.{}", table, column);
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
