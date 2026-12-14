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
 * Riley 2026-12-14 最近一把失败（3272，队友 Eden）改成胜利。
 * Riley 这把是 12 月 10 日第 3 档补打，完成金币 50 已经领过，只补胜利金币 10。
 * Eden 这把是当天第 2 局，完成金币 40 还停在可领，胜利金币 10 还没记上。
 * 两人都胜场 +1、败场 -1，经验从失败的 30 补到胜利的 100。
 */
@Component
@Order(63)
public class RileyEdenMatch3272WinBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RileyEdenMatch3272WinBootstrap.class);
    static final String PATCH_ID = "riley_eden_match_3272_win";
    private static final long MATCH_ID = 3272L;
    private static final long RILEY_ID = 30L;
    private static final long EDEN_ID = 12L;
    private static final String PERIOD = "2026-12-14";
    private static final int EXP_DELTA = 70;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public RileyEdenMatch3272WinBootstrap(JdbcTemplate jdbcTemplate,
                                          PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (!tableExists("matches") || !tableExists("match_players") || !tableExists("user_profiles")) {
                return;
            }
            ensurePatchTable();
            if (patchApplied()) {
                return;
            }
            transactionTemplate.executeWithoutResult(status -> {
                if (!restore()) {
                    status.setRollbackOnly();
                    return;
                }
                markPatchApplied();
            });
        } catch (Exception e) {
            log.error("Riley/Eden match 3272 win restore failed.", e);
        }
    }

    private boolean restore() {
        Integer mates = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM match_players
                WHERE match_id = ? AND user_id IN (?, ?)
                """, Integer.class, MATCH_ID, RILEY_ID, EDEN_ID);
        if (mates == null || mates != 2) {
            log.warn("Skip match {}; expected Riley and Eden.", MATCH_ID);
            return false;
        }
        Integer winner = jdbcTemplate.query("""
                SELECT IFNULL(winner_type, 0)
                FROM matches
                WHERE id = ? AND status = 2
                """, rs -> rs.next() ? rs.getInt(1) : null, MATCH_ID);
        if (winner == null) {
            log.warn("Skip match {}; it is not a finished match.", MATCH_ID);
            return false;
        }
        if (winner == 1) {
            log.warn("Match {} is already a win.", MATCH_ID);
            return true;
        }
        if (winner != 2) {
            log.warn("Skip match {} winner {}.", MATCH_ID, winner);
            return false;
        }
        int updated = jdbcTemplate.update("""
                UPDATE matches
                SET winner_type = 1,
                    status = 2,
                    phase = 'FINISHED',
                    boss_current_hp = 0
                WHERE id = ? AND status = 2 AND winner_type = 2
                """, MATCH_ID);
        if (updated != 1) {
            log.warn("Skip match {}; it changed before the update.", MATCH_ID);
            return false;
        }
        jdbcTemplate.update("""
                UPDATE match_players
                SET result_type = 1,
                    player_status = 'ACTIVE'
                WHERE match_id = ? AND user_id IN (?, ?)
                """, MATCH_ID, RILEY_ID, EDEN_ID);
        grantRiley();
        grantEden();
        log.warn("Restored match {} as a win for Riley and Eden.", MATCH_ID);
        return true;
    }

    private void grantRiley() {
        int changed = jdbcTemplate.update("""
                UPDATE user_makeup_claims
                SET win_gold = 10,
                    gold_paid = IFNULL(gold_paid, 0) + 10,
                    win_claimed = 1
                WHERE user_id = ?
                  AND owed_day = '2026-12-10'
                  AND slot_no = 3
                  AND match_id = ?
                  AND IFNULL(win_gold, 0) = 0
                """, RILEY_ID, MATCH_ID);
        int gold = changed == 1 ? 10 : 0;
        grantProfile(RILEY_ID, gold);
    }

    private void grantEden() {
        int gold = claim("T-DAILY-MATCH-2", 40) + claim("T-DAILY-WIN-2", 10);
        grantProfile(EDEN_ID, gold);
    }

    private int claim(String taskCode, int gold) {
        int changed = jdbcTemplate.update("""
                UPDATE user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id
                SET ut.progress_value = GREATEST(IFNULL(ut.progress_value, 0), 1),
                    ut.status = 3,
                    ut.completed_at = IFNULL(ut.completed_at, UTC_TIMESTAMP()),
                    ut.claimed_at = IFNULL(ut.claimed_at, UTC_TIMESTAMP()),
                    ut.updated_at = UTC_TIMESTAMP()
                WHERE ut.user_id = ?
                  AND ut.period_key = ?
                  AND t.task_code = ?
                  AND ut.status < 3
                """, EDEN_ID, PERIOD, taskCode);
        return changed == 1 ? gold : 0;
    }

    private void grantProfile(long userId, int gold) {
        jdbcTemplate.update("""
                UPDATE user_profiles
                SET win_count = IFNULL(win_count, 0) + 1,
                    lose_count = GREATEST(IFNULL(lose_count, 0) - 1, 0),
                    exp = IFNULL(exp, 0) + ?,
                    money = IFNULL(money, 0) + ?,
                    weekly_money = IFNULL(weekly_money, 0) + ?,
                    money_reached_at = CASE WHEN ? > 0 THEN UTC_TIMESTAMP() ELSE money_reached_at END
                WHERE user_id = ?
                """, EXP_DELTA, gold, gold, gold, userId);
        log.warn("Win restore user {} gold {}.", userId, gold);
    }

    private void ensurePatchTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS schema_patches (
                  patch_id varchar(64) NOT NULL,
                  applied_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (patch_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='一次性数据修复标记'
                """);
    }

    private void markPatchApplied() {
        jdbcTemplate.update("INSERT INTO schema_patches(patch_id) VALUES (?)", PATCH_ID);
    }

    private boolean patchApplied() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schema_patches WHERE patch_id = ?",
                Integer.class,
                PATCH_ID);
        return count != null && count > 0;
    }

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class,
                tableName);
        return count != null && count > 0;
    }
}
