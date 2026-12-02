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
 * 12 月 2 日服务器重启把 Riley/Amy 的 3004、Harry/Ethan 的 3003 作废了。
 * Iris/Sean 的 3005 是当天第三局，记成了失败。这三局改成打完并且胜利。
 * 3004 只给 Riley 记成补 12 月 1 日第 1 档，Amy 仍按当天正常第 2 局。
 */
@Component
@Order(81)
public class Dec2QuestWinBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(Dec2QuestWinBootstrap.class);
    static final String PATCH_ID = "dec2_riley_harry_iris_matches_win";
    private static final String DAY = "2026-12-02";
    private static final long RILEY = 30L;
    private static final long AMY = 24L;
    private static final long HARRY = 34L;
    private static final long ETHAN = 33L;
    private static final long IRIS = 15L;
    private static final long SEAN = 46L;
    private static final long RILEY_MATCH = 3004L;
    private static final long HARRY_MATCH = 3003L;
    private static final long IRIS_MATCH = 3005L;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public Dec2QuestWinBootstrap(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (!tableExists("matches") || !tableExists("match_players") || !tableExists("user_tasks")) {
                return;
            }
            ensurePatchTable();
            if (patchApplied()) {
                return;
            }
            transactionTemplate.executeWithoutResult(status -> {
                if (restore()) {
                    markPatchApplied();
                }
            });
        } catch (Exception e) {
            log.error("Dec 2 quest win restore failed.", e);
        }
    }

    private boolean restore() {
        boolean riley = markWin(RILEY_MATCH, 3, RILEY, AMY);
        boolean harry = markWin(HARRY_MATCH, 3, HARRY, ETHAN);
        boolean iris = markWin(IRIS_MATCH, 2, IRIS, SEAN);
        if (!riley || !harry || !iris) {
            log.warn("Skip Dec 2 quest win; a match was not the expected void or loss.");
            return false;
        }
        tagRileyMakeup();
        grantWin(RILEY, 0, 100);
        grantWin(AMY, 0, 100);
        grantWin(HARRY, 0, 100);
        grantWin(ETHAN, 0, 100);
        grantWin(IRIS, 1, 70);
        grantWin(SEAN, 1, 70);
        ready(AMY, "T-DAILY-MATCH-2", 2);
        ready(AMY, "T-DAILY-WIN-2", 1);
        bumpSlot(AMY, 2);
        ready(HARRY, "T-DAILY-MATCH-3", 3);
        ready(HARRY, "T-DAILY-WIN-3", 1);
        bumpSlot(HARRY, 3);
        ready(ETHAN, "T-DAILY-MATCH-2", 2);
        ready(ETHAN, "T-DAILY-WIN-2", 1);
        bumpSlot(ETHAN, 2);
        ready(IRIS, "T-DAILY-WIN-3", 1);
        ready(SEAN, "T-DAILY-WIN-2", 1);
        log.warn("Restored Dec 2 matches 3004, 3003 and 3005 as wins.");
        return true;
    }

    private boolean markWin(long matchId, int expectedWinner, long leftUser, long rightUser) {
        int updated = jdbcTemplate.update("""
                UPDATE matches
                SET winner_type = 1,
                    status = 2,
                    phase = 'FINISHED',
                    boss_current_hp = 0
                WHERE id = ?
                  AND status = 2
                  AND IFNULL(winner_type, 0) = ?
                  AND EXISTS (SELECT 1 FROM match_players mp WHERE mp.match_id = matches.id AND mp.user_id = ?)
                  AND EXISTS (SELECT 1 FROM match_players mp WHERE mp.match_id = matches.id AND mp.user_id = ?)
                """, matchId, expectedWinner, leftUser, rightUser);
        if (updated != 1) {
            return false;
        }
        jdbcTemplate.update("""
                UPDATE match_players
                SET result_type = 1,
                    player_status = 'ACTIVE'
                WHERE match_id = ?
                """, matchId);
        return true;
    }

    private void tagRileyMakeup() {
        jdbcTemplate.update("""
                UPDATE match_players
                SET makeup_owed_day = '2026-12-01',
                    makeup_slot = 1
                WHERE match_id = ?
                  AND user_id = ?
                  AND makeup_slot IS NULL
                """, RILEY_MATCH, RILEY);
        Integer existing = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM user_makeup_claims
                WHERE user_id = ? AND owed_day = '2026-12-01' AND slot_no = 1
                """, Integer.class, RILEY);
        if (existing != null && existing > 0) {
            return;
        }
        jdbcTemplate.update("""
                INSERT INTO user_makeup_claims(
                    user_id, owed_day, slot_no, match_id, gold_paid,
                    finish_gold, win_gold, finish_claimed, win_claimed, created_at)
                VALUES (?, '2026-12-01', 1, ?, 0, 30, 10, 0, 0, UTC_TIMESTAMP())
                """, RILEY, RILEY_MATCH);
    }

    private void grantWin(long userId, int lossRollback, int exp) {
        jdbcTemplate.update("""
                UPDATE user_profiles
                SET win_count = IFNULL(win_count, 0) + 1,
                    lose_count = GREATEST(IFNULL(lose_count, 0) - ?, 0),
                    exp = IFNULL(exp, 0) + ?
                WHERE user_id = ?
                """, lossRollback, exp, userId);
    }

    private void ready(long userId, String taskCode, int progress) {
        int updated = jdbcTemplate.update("""
                UPDATE user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id
                SET ut.progress_value = GREATEST(IFNULL(ut.progress_value, 0), ?),
                    ut.status = 2,
                    ut.completed_at = IFNULL(ut.completed_at, UTC_TIMESTAMP()),
                    ut.updated_at = UTC_TIMESTAMP()
                WHERE ut.user_id = ?
                  AND ut.period_key = ?
                  AND t.task_code = ?
                  AND IFNULL(ut.status, 0) < 2
                """, progress, userId, DAY, taskCode);
        if (updated == 1) {
            return;
        }
        Integer status = jdbcTemplate.query("""
                SELECT ut.status
                FROM user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id
                WHERE ut.user_id = ? AND ut.period_key = ? AND t.task_code = ?
                LIMIT 1
                """, rs -> rs.next() ? rs.getInt(1) : null, userId, DAY, taskCode);
        if (status != null) {
            return;
        }
        jdbcTemplate.update("""
                INSERT INTO user_tasks (
                  user_id, task_id, period_key, progress_value, target_value,
                  status, completed_at, claimed_at, created_at, updated_at
                )
                SELECT ?, t.id, ?, ?, IFNULL(t.target_count, 1), 2, UTC_TIMESTAMP(), NULL, UTC_TIMESTAMP(), UTC_TIMESTAMP()
                FROM tasks t
                WHERE t.task_code = ?
                """, userId, DAY, progress, taskCode);
    }

    private void bumpSlot(long userId, int slot) {
        jdbcTemplate.update("""
                UPDATE user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id AND t.task_code = 'T-DAILY-SLOT'
                SET ut.progress_value = GREATEST(IFNULL(ut.progress_value, 0), ?),
                    ut.updated_at = UTC_TIMESTAMP()
                WHERE ut.user_id = ? AND ut.period_key = ?
                """, slot, userId, DAY);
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

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, tableName);
        return count != null && count > 0;
    }
}
