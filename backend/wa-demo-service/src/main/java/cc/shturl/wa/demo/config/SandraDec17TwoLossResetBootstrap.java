package cc.shturl.wa.demo.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 作废 Sandra 2026-12-17 的两把失败对局（3333 对 Sean，3335 对 Yuna）。
 * 回退失败次数、经验和已领走的当日任务金币。当天只剩胜场后，缺的两档按漏打进入补打队列。
 * 本周没有其他一起打过的对局，周任务队友名单去掉对方。
 */
@Component
@Order(92)
public class SandraDec17TwoLossResetBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SandraDec17TwoLossResetBootstrap.class);
    static final String PATCH_ID = "reset_sandra_dec17_losses_3333_3335";
    private static final long MATCH_SEAN = 3333L;
    private static final long MATCH_YUNA = 3335L;
    private static final long SANDRA_ID = 35L;
    private static final long SEAN_ID = 46L;
    private static final long YUNA_ID = 19L;
    private static final int DEFEAT_EXP = 30;
    private static final String PERIOD = "2026-12-17";
    private static final String WEEK = "2026-12-14";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public SandraDec17TwoLossResetBootstrap(JdbcTemplate jdbcTemplate,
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
                if (reset()) {
                    markPatchApplied();
                }
            });
        } catch (Exception e) {
            log.error("Sandra Dec 17 loss reset failed.", e);
        }
    }

    private boolean reset() {
        boolean voidedSean = voidLoss(MATCH_SEAN);
        boolean voidedYuna = voidLoss(MATCH_YUNA);
        if (!voidedSean && !voidedYuna) {
            return bothVoid();
        }
        String start = IrisAncyAllMatchResetBootstrap.utcWallStart(LocalDate.parse(PERIOD));
        String end = IrisAncyAllMatchResetBootstrap.utcWallStart(LocalDate.parse(PERIOD).plusDays(1));
        Set<Long> players = new LinkedHashSet<>();
        players.addAll(playerIds(MATCH_SEAN));
        players.addAll(playerIds(MATCH_YUNA));
        for (Long playerId : players) {
            rebuildDailyBoard(playerId, start, end);
        }
        dropPair(SANDRA_ID, SEAN_ID, MATCH_SEAN);
        dropPair(SANDRA_ID, YUNA_ID, MATCH_YUNA);
        log.warn("Voided Sandra losses {} and {} for players {}.", MATCH_SEAN, MATCH_YUNA, players);
        return true;
    }

    private boolean voidLoss(long matchId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT status, winner_type FROM matches WHERE id = ?", matchId);
        if (rows.isEmpty()) {
            log.warn("Skip Sandra reset; match {} is missing.", matchId);
            return false;
        }
        int status = ((Number) rows.get(0).get("status")).intValue();
        int winner = rows.get(0).get("winner_type") == null ? 0 : ((Number) rows.get(0).get("winner_type")).intValue();
        if (status == 2 && winner == 3) {
            return false;
        }
        if (winner != 2 || status != 2) {
            log.warn("Skip Sandra reset; match {} status {} winner {}.", matchId, status, winner);
            return false;
        }
        int updated = jdbcTemplate.update("""
                UPDATE matches
                SET winner_type = 3,
                    phase = 'FINISHED',
                    status = 2
                WHERE id = ? AND status = 2 AND winner_type = 2
                """, matchId);
        if (updated != 1) {
            log.warn("Skip Sandra reset; match {} changed before settle.", matchId);
            return false;
        }
        jdbcTemplate.update("""
                UPDATE match_players
                SET result_type = 3,
                    player_status = 'LEFT'
                WHERE match_id = ? AND result_type = 2
                """, matchId);
        jdbcTemplate.update("""
                UPDATE user_profiles p
                INNER JOIN match_players mp ON mp.user_id = p.user_id
                SET p.lose_count = GREATEST(0, IFNULL(p.lose_count, 0) - 1),
                    p.exp = GREATEST(0, IFNULL(p.exp, 0) - ?)
                WHERE mp.match_id = ?
                """, DEFEAT_EXP, matchId);
        return true;
    }

    private boolean bothVoid() {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM matches
                WHERE id IN (?, ?) AND status = 2 AND winner_type = 3
                """, Integer.class, MATCH_SEAN, MATCH_YUNA);
        return count != null && count == 2;
    }

    private List<Long> playerIds(long matchId) {
        return jdbcTemplate.query(
                "SELECT user_id FROM match_players WHERE match_id = ?",
                (rs, rowNum) -> rs.getLong("user_id"),
                matchId);
    }

    private void dropPair(long leftId, long rightId, long excludeMatchId) {
        if (pairedAgain(leftId, rightId, excludeMatchId)) {
            return;
        }
        dropWeeklyTeammate(leftId, rightId);
        dropWeeklyTeammate(rightId, leftId);
    }

    private boolean pairedAgain(long leftId, long rightId, long excludeMatchId) {
        String start = IrisAncyAllMatchResetBootstrap.utcWallStart(LocalDate.parse(WEEK));
        String end = IrisAncyAllMatchResetBootstrap.utcWallStart(LocalDate.parse(WEEK).plusDays(7));
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM matches m
                INNER JOIN match_players a ON a.match_id = m.id AND a.user_id = ?
                INNER JOIN match_players b ON b.match_id = m.id AND b.user_id = ?
                WHERE m.id <> ?
                  AND m.status = 2
                  AND IFNULL(m.winner_type, 0) IN (1, 2)
                  AND COALESCE(m.ended_at, m.started_at, m.created_at) >= ?
                  AND COALESCE(m.ended_at, m.started_at, m.created_at) < ?
                """, Integer.class, leftId, rightId, excludeMatchId, start, end);
        return count != null && count > 0;
    }

    private void rebuildDailyBoard(long userId, String start, String end) {
        List<Integer> remainingWinners = jdbcTemplate.query("""
                SELECT m.winner_type
                FROM matches m
                INNER JOIN match_players mp ON mp.match_id = m.id
                WHERE mp.user_id = ?
                  AND m.status = 2
                  AND IFNULL(m.winner_type, 0) IN (1, 2)
                  AND mp.makeup_slot IS NULL
                  AND (SELECT COUNT(*) FROM match_players seat WHERE seat.match_id = m.id) >= 2
                  AND COALESCE(m.ended_at, m.started_at, m.created_at) >= ?
                  AND COALESCE(m.ended_at, m.started_at, m.created_at) < ?
                ORDER BY COALESCE(m.started_at, m.created_at, m.id), m.id
                """, (rs, rowNum) -> rs.getInt(1),
                userId, start, end);
        int remaining = remainingWinners.size();
        long clawed = 0L;
        clawed += syncTask(userId, "T-DAILY-SLOT", remaining, Math.max(remaining, 1), false);
        for (int slot = 1; slot <= 3; slot++) {
            clawed += syncTask(userId, "T-DAILY-MATCH-" + slot, remaining, slot, remaining >= slot);
            boolean wonSlot = slot <= remaining && remainingWinners.get(slot - 1) == 1;
            clawed += syncTask(userId, "T-DAILY-WIN-" + slot, wonSlot ? 1 : 0, 1, wonSlot);
        }
        log.warn("Rebuilt daily board userId={} remaining={} clawedGold={}", userId, remaining, clawed);
    }

    private void dropWeeklyTeammate(long userId, long teammateId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT ut.id, ut.status, ut.extra_data
                FROM user_tasks ut
                INNER JOIN tasks t ON t.id = ut.task_id
                WHERE ut.user_id = ?
                  AND t.task_code = 'T-WEEKLY-TEAM-10'
                  AND ut.period_key = ?
                LIMIT 1
                """, userId, WEEK);
        if (rows.isEmpty()) {
            return;
        }
        int status = ((Number) rows.get(0).get("status")).intValue();
        if (status >= 3) {
            return;
        }
        List<Long> ids = new ArrayList<>();
        boolean removed = false;
        Object raw = rows.get(0).get("extra_data");
        try {
            JsonNode node = raw instanceof JsonNode json ? json : JSON.readTree(raw == null ? "[]" : String.valueOf(raw));
            if (node.isArray()) {
                for (JsonNode item : node) {
                    if (!item.isNumber()) {
                        continue;
                    }
                    if (item.longValue() == teammateId) {
                        removed = true;
                        continue;
                    }
                    ids.add(item.longValue());
                }
            }
        } catch (Exception e) {
            log.warn("Skip weekly teammate rollback for user {}.", userId);
            return;
        }
        if (!removed) {
            return;
        }
        long taskRowId = ((Number) rows.get(0).get("id")).longValue();
        int progress = ids.size();
        int nextStatus = progress >= 10 ? 2 : (progress > 0 ? 1 : 0);
        jdbcTemplate.update("""
                UPDATE user_tasks
                SET extra_data = CAST(? AS JSON),
                    progress_value = ?,
                    status = ?,
                    completed_at = CASE WHEN ? >= 10 THEN completed_at ELSE NULL END,
                    updated_at = NOW()
                WHERE id = ? AND status < 3
                """, JSON.valueToTree(ids).toString(), progress, nextStatus, progress, taskRowId);
    }

    private long syncTask(long userId, String taskCode, int progress, int target, boolean complete) {
        List<Map<String, Object>> tasks = jdbcTemplate.queryForList("""
                SELECT id, reward_value FROM tasks WHERE task_code = ? LIMIT 1
                """, taskCode);
        if (tasks.isEmpty()) {
            return 0L;
        }
        long taskId = ((Number) tasks.get(0).get("id")).longValue();
        long reward = "T-DAILY-SLOT".equals(taskCode) ? 0L : rewardAmount(tasks.get(0).get("reward_value"));
        Integer status = jdbcTemplate.query("""
                SELECT status FROM user_tasks
                WHERE user_id = ? AND task_id = ? AND period_key = ?
                LIMIT 1
                """, rs -> rs.next() ? rs.getInt(1) : null, userId, taskId, PERIOD);
        if (status == null) {
            return 0L;
        }
        long clawed = 0L;
        int nextStatus;
        if (complete && status >= 3) {
            nextStatus = 3;
        } else if (complete) {
            nextStatus = 2;
        } else {
            nextStatus = progress > 0 ? 1 : 0;
            if (status >= 3 && reward > 0) {
                jdbcTemplate.update("""
                        UPDATE user_profiles
                        SET money = GREATEST(0, IFNULL(money, 0) - ?),
                            weekly_money = GREATEST(0, IFNULL(weekly_money, 0) - ?)
                        WHERE user_id = ?
                        """, reward, reward, userId);
                clawed = reward;
            }
        }
        jdbcTemplate.update("""
                UPDATE user_tasks
                SET progress_value = ?,
                    target_value = GREATEST(IFNULL(target_value, 0), ?),
                    status = ?,
                    completed_at = CASE WHEN ? THEN IFNULL(completed_at, NOW()) ELSE NULL END,
                    claimed_at = CASE WHEN ? THEN claimed_at ELSE NULL END,
                    updated_at = NOW()
                WHERE user_id = ? AND task_id = ? AND period_key = ?
                """, progress, target, nextStatus, complete, nextStatus >= 3, userId, taskId, PERIOD);
        return clawed;
    }

    private long rewardAmount(Object raw) {
        if (raw == null) {
            return 0L;
        }
        try {
            JsonNode node = raw instanceof JsonNode json ? json : JSON.readTree(String.valueOf(raw));
            if (node.has("amount")) {
                return node.get("amount").asLong(0L);
            }
        } catch (Exception ignored) {
            return 0L;
        }
        return 0L;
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
