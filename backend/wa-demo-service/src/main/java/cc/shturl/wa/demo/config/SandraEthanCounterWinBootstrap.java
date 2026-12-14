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
 * Ethan 反击（IT-03）被霸凌者护盾吃掉，血条看起来没扣。
 * 3198：2026-12-11 Sandra 与 Hermione 的第 2 局，失败改胜利。
 * 3210：2026-12-12 Sandra 与 Sean 的第 2 局，失败改胜利。
 * 两局的完成金币已经领过，各补胜利金币 10，胜场 +1、败场 -1、经验补到胜利的 100。
 */
@Component
@Order(61)
public class SandraEthanCounterWinBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SandraEthanCounterWinBootstrap.class);
    static final String PATCH_ID = "sandra_ethan_counter_matches_3198_3210_win";
    private static final int EXP_DELTA = 70;
    private static final int WIN_GOLD = 10;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public SandraEthanCounterWinBootstrap(JdbcTemplate jdbcTemplate,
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
            log.error("Sandra Ethan-counter win restore failed.", e);
        }
    }

    private boolean restore() {
        if (!restoreMatch(3198L, 35L, 20L, "2026-12-11")) {
            return false;
        }
        if (!restoreMatch(3210L, 35L, 46L, "2026-12-12")) {
            return false;
        }
        log.warn("Restored matches 3198 and 3210 as wins.");
        return true;
    }

    private boolean restoreMatch(long matchId, long userA, long userB, String period) {
        Integer mates = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM match_players
                WHERE match_id = ? AND user_id IN (?, ?)
                """, Integer.class, matchId, userA, userB);
        if (mates == null || mates != 2) {
            log.warn("Skip match {}; expected players {} and {}.", matchId, userA, userB);
            return false;
        }
        Integer winner = jdbcTemplate.query("""
                SELECT IFNULL(winner_type, 0)
                FROM matches
                WHERE id = ? AND status = 2
                """, rs -> rs.next() ? rs.getInt(1) : null, matchId);
        if (winner == null) {
            log.warn("Skip match {}; it is not a finished match.", matchId);
            return false;
        }
        if (winner == 1) {
            log.warn("Match {} is already a win.", matchId);
            return true;
        }
        if (winner != 2) {
            log.warn("Skip match {} winner {}.", matchId, winner);
            return false;
        }
        int updated = jdbcTemplate.update("""
                UPDATE matches
                SET winner_type = 1,
                    status = 2,
                    phase = 'FINISHED',
                    boss_current_hp = 0
                WHERE id = ? AND status = 2 AND winner_type = 2
                """, matchId);
        if (updated != 1) {
            log.warn("Skip match {}; it changed before the update.", matchId);
            return false;
        }
        jdbcTemplate.update("""
                UPDATE match_players
                SET result_type = 1,
                    player_status = 'ACTIVE'
                WHERE match_id = ? AND user_id IN (?, ?)
                """, matchId, userA, userB);
        grant(userA, period);
        grant(userB, period);
        log.warn("Restored match {} as a win for {} and {}.", matchId, userA, userB);
        return true;
    }

    private void grant(long userId, String period) {
        int claimed = jdbcTemplate.update("""
                UPDATE user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id
                SET ut.progress_value = 1,
                    ut.status = 3,
                    ut.completed_at = IFNULL(ut.completed_at, UTC_TIMESTAMP()),
                    ut.claimed_at = IFNULL(ut.claimed_at, UTC_TIMESTAMP()),
                    ut.updated_at = UTC_TIMESTAMP()
                WHERE ut.user_id = ?
                  AND ut.period_key = ?
                  AND t.task_code = 'T-DAILY-WIN-2'
                  AND ut.status < 3
                """, userId, period);
        int gold = claimed == 1 ? WIN_GOLD : 0;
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
        log.warn("Win restore user {} period {} gold {}.", userId, period, gold);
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
