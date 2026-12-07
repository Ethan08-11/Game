package cc.shturl.wa.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * 线上库不会自动执行 mysql/004、005。启动时补齐图鉴所需列/表，并幂等写入收藏卡。
 */
@Component
@Order(0)
public class CardCollectionSchemaBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CardCollectionSchemaBootstrap.class);

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public CardCollectionSchemaBootstrap(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("cards")) {
            log.info("cards table missing; skip card collection schema bootstrap.");
            return;
        }
        ensureRequireUnlockColumn();
        ensureUserCardPoolsTable();
        realignLegacyCardDepartments();
        refreshEthanCardArt();
        runScript("db/004_collectible_cards.sql");
        // 005：停用与机械工匠重复立绘的「系统术士」
        runScript("db/005_it_sample_card.sql");
        runScript("db/006_hr_collectible_cards.sql");
        runScript("db/007_boss_collectible_cards.sql");
        runScript("db/008_character_collectible_cards.sql");
        // 下次打开「你的0来了」时：取消下一行注释，并注释掉 hideZeroDeptCards()
        // runScript("db/009_zero_dept_cards.sql");
        hideZeroDeptCards();
        runScript("db/010_medieval_character_cards.sql");
        runScript("db/011_it_medieval_character_cards.sql");
        runScript("db/012_it_medieval_character_cards.sql");
        runScript("db/013_boss_medieval_character_cards.sql");
        runScript("db/014_sales_purchase_medieval_character_cards.sql");
        runScript("db/016_sales_member_attack_cards.sql");
        runScript("db/017_purchase_member_defend_cards.sql");
        runScript("db/018_keep_today_and_public_cards.sql");
        runScript("db/028_public_mercenary_cards.sql");
        runScript("db/031_public_logistics_knight_cards.sql");
        runScript("db/032_public_marketing_strongman_cards.sql");
        runScript("db/035_public_design_archer_cards.sql");
        runScript("db/036_public_tech_sapper_cards.sql");
        runScript("db/037_public_finance_pastor_cards.sql");
        runScript("db/038_public_hr_oracle_cards.sql");
        runScript("db/039_public_admin_clerk_cards.sql");
        runScript("db/049_ethan_collectible_cards.sql");
        runScript("db/050_sandra_collectible_cards.sql");
        runScript("db/051_iris_collectible_cards.sql");
        runScript("db/052_charlene_collectible_cards.sql");
        runScript("db/053_felicity_collectible_cards.sql");
        runScript("db/054_riley_collectible_cards.sql");
        runScript("db/055_nico_collectible_cards.sql");
        runScript("db/056_ancy_collectible_cards.sql");
        log.info("Card collection schema bootstrap finished.");
    }

    private void ensureRequireUnlockColumn() {
        if (columnExists("cards", "require_unlock")) {
            return;
        }
        jdbcTemplate.execute("""
                ALTER TABLE `cards`
                ADD COLUMN `require_unlock` tinyint NOT NULL DEFAULT 0
                COMMENT '1需胜利解锁才可进入对局' AFTER `is_unique`
                """);
        log.info("Added cards.require_unlock column.");
    }

    private void ensureUserCardPoolsTable() {
        if (tableExists("user_card_pools")) {
            return;
        }
        jdbcTemplate.execute("""
                CREATE TABLE `user_card_pools` (
                  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '卡池记录主键',
                  `user_id` bigint NOT NULL COMMENT '拥有者用户ID',
                  `card_id` bigint NOT NULL COMMENT '拥有的卡牌ID',
                  `owned_count` int NOT NULL DEFAULT 0 COMMENT '拥有数量',
                  `unlocked_status` tinyint NOT NULL DEFAULT 1 COMMENT '解锁状态：1已解锁',
                  `level` int NOT NULL DEFAULT 1 COMMENT '个人卡牌养成等级(备用)',
                  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '获取时间',
                  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  PRIMARY KEY (`id`),
                  UNIQUE KEY `uk_user_card` (`user_id`, `card_id`),
                  KEY `card_id` (`card_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户已获取/解锁的卡牌表'
                """);
        log.info("Created user_card_pools table.");
    }

    private void realignLegacyCardDepartments() {
        int riley = jdbcTemplate.update("""
                UPDATE `cards`
                SET `dept_id` = 1, `dept_type` = 'sales'
                WHERE `card_code` = 'O-15'
                  AND (`dept_id` IS NULL OR `dept_id` <> 1 OR `dept_type` IS NULL OR `dept_type` <> 'sales')
                """);
        int charlene = jdbcTemplate.update("""
                UPDATE `cards`
                SET `dept_id` = 2, `dept_type` = 'purchase'
                WHERE `card_code` = 'O-01'
                  AND (`dept_id` IS NULL OR `dept_id` <> 2 OR `dept_type` IS NULL OR `dept_type` <> 'purchase')
                """);
        if (riley > 0 || charlene > 0) {
            log.info("Realigned card departments: Riley/O-15 -> sales ({}), Charlene/O-01 -> purchase ({}).", riley, charlene);
        }
    }

    private void refreshEthanCardArt() {
        int n = jdbcTemplate.update("""
                UPDATE `cards`
                SET `image_url` = '/images/cards/技术_Ethan.webp'
                WHERE `card_code` = 'O-13'
                  AND (`image_url` IS NULL OR `image_url` <> '/images/cards/技术_Ethan.webp')
                """);
        if (n > 0) {
            log.info("Updated Ethan/O-13 card art to 技术_Ethan.webp ({} rows).", n);
        }
    }

    /**
     * 停用「你的0来了」：卡面和 SQL 都保留，只把已入库卡的 status 设为 0，图鉴和对局都抽不到。
     * 下次打开时改跑 db/009_zero_dept_cards.sql（脚本末尾会把 status 设回 1）。
     */
    private void hideZeroDeptCards() {
        try {
            int cards = 0;
            int depts = 0;
            if (columnExists("cards", "dept_type")) {
                cards = jdbcTemplate.update("""
                        UPDATE `cards`
                        SET `status` = 0
                        WHERE `dept_type` = 'zero'
                        """);
            }
            if (tableExists("card_depts") && columnExists("card_depts", "status")) {
                depts = jdbcTemplate.update("""
                        UPDATE `card_depts`
                        SET `status` = 0
                        WHERE `dept_code` = 'DEPT_ZERO'
                        """);
            }
            if (cards > 0 || depts > 0) {
                log.info("Paused zero-dept cards: cards={}, depts={}.", cards, depts);
            }
        } catch (Exception e) {
            log.warn("Skip pausing zero-dept cards: {}", e.getMessage());
        }
    }

    private void runScript(String classpathLocation) {
        ClassPathResource resource = new ClassPathResource(classpathLocation);
        if (!resource.exists()) {
            log.warn("SQL script missing on classpath: {}", classpathLocation);
            return;
        }
        try {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(resource);
            populator.setSqlScriptEncoding("UTF-8");
            populator.setContinueOnError(true);
            populator.setIgnoreFailedDrops(true);
            populator.setSeparator(";");
            populator.execute(dataSource);
        } catch (Exception e) {
            log.error("Failed to run {}", classpathLocation, e);
        }
    }

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class,
                tableName);
        return count != null && count > 0;
    }

    private boolean columnExists(String tableName, String columnName) {
        Integer count = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM information_schema.columns
                        WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                        """,
                Integer.class,
                tableName,
                columnName);
        return count != null && count > 0;
    }
}
