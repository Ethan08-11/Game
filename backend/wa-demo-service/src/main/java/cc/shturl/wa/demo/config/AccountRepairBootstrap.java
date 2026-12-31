package cc.shturl.wa.demo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 补齐注册较早、尚未自动加好友的账号；并按运营要求重置指定测试号密码。
 */
@Component
@Order(2)
public class AccountRepairBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountRepairBootstrap.class);
    private static final String SEAN_USERNAME = "Sean";
    private static final String SEAN_PASSWORD = "123";

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AccountRepairBootstrap(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("users") || !tableExists("friendships")) {
            return;
        }
        removeCrossAudienceFriends();
        repairSeanAccount();
        backfillMissingFriends();
    }

    /** 内部版和对外版不能互为好友。上次启动补好友时把两边连上了，这里拆开。 */
    private void removeCrossAudienceFriends() {
        if (!columnExists("users", "audience")) {
            return;
        }
        int removed = jdbcTemplate.update("""
                DELETE f FROM friendships f
                JOIN users a ON a.id = f.user_id
                JOIN users b ON b.id = f.friend_id
                WHERE UPPER(IFNULL(a.audience, 'INTERNAL')) <> UPPER(IFNULL(b.audience, 'INTERNAL'))
                """);
        if (removed > 0) {
            log.info("Removed {} friend rows that crossed editions.", removed);
        }
    }

    private void repairSeanAccount() {
        List<Long> ids = jdbcTemplate.query(
                """
                        SELECT id FROM users
                        WHERE UPPER(IFNULL(audience, 'INTERNAL')) = 'INTERNAL'
                          AND LOWER(username) IN ('sean', 'sean1')
                        ORDER BY id
                        """,
                (rs, rowNum) -> rs.getLong("id"));
        if (ids.isEmpty()) {
            log.info("No Sean account found; skip password repair.");
            return;
        }
        Long seanId = ids.get(0);
        jdbcTemplate.update(
                "UPDATE users SET password_hash = ? WHERE id = ?",
                passwordEncoder.encode(SEAN_PASSWORD),
                seanId);
        if (tableExists("user_profiles")) {
            jdbcTemplate.update(
                    "UPDATE user_profiles SET display_name = ? WHERE user_id = ? AND (display_name IS NULL OR display_name = '' OR LOWER(display_name) = 'sean')",
                    SEAN_USERNAME,
                    seanId);
        }
        int linked = linkUserToExistingPlayers(seanId);
        log.info("Repaired Sean account id={}, linked {} missing friend rows.", seanId, linked);
    }

    private void backfillMissingFriends() {
        List<Long> isolated = jdbcTemplate.query(
                """
                        SELECT u.id FROM users u
                        WHERE u.status = 1
                          AND NOT EXISTS (
                            SELECT 1 FROM friendships f
                            WHERE f.status = 1 AND (f.user_id = u.id OR f.friend_id = u.id)
                          )
                        """,
                (rs, rowNum) -> rs.getLong("id"));
        int total = 0;
        for (Long userId : isolated) {
            total += linkUserToExistingPlayers(userId);
        }
        if (total > 0) {
            log.info("Backfilled {} friend rows for {} accounts without friends.", total, isolated.size());
        }
    }

    private int linkUserToExistingPlayers(Long userId) {
        boolean splitEditions = columnExists("users", "audience");
        Integer inserted = jdbcTemplate.update(
                splitEditions
                        ? """
                        INSERT INTO friendships (user_id, friend_id, status, created_at, updated_at)
                        SELECT ?, u.id, 1, NOW(), NOW()
                        FROM users u
                        JOIN users me ON me.id = ?
                        WHERE u.id <> me.id
                          AND u.status = 1
                          AND UPPER(IFNULL(u.audience, 'INTERNAL')) = UPPER(IFNULL(me.audience, 'INTERNAL'))
                          AND NOT EXISTS (
                            SELECT 1 FROM friendships f
                            WHERE (f.user_id = me.id AND f.friend_id = u.id)
                               OR (f.user_id = u.id AND f.friend_id = me.id)
                          )
                        """
                        : """
                        INSERT INTO friendships (user_id, friend_id, status, created_at, updated_at)
                        SELECT ?, u.id, 1, NOW(), NOW()
                        FROM users u
                        WHERE u.id <> ?
                          AND u.status = 1
                          AND NOT EXISTS (
                            SELECT 1 FROM friendships f
                            WHERE (f.user_id = ? AND f.friend_id = u.id)
                               OR (f.user_id = u.id AND f.friend_id = ?)
                          )
                        """,
                splitEditions ? new Object[]{userId, userId} : new Object[]{userId, userId, userId, userId});
        return inserted == null ? 0 : inserted;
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
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class,
                tableName,
                columnName);
        return count != null && count > 0;
    }
}
