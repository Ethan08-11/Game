package cc.shturl.wa.demo.config;

import cc.shturl.wa.demo.service.PublicAccountNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 每个内部版账号对应一个对外版账号。对外版用原来的名字，对内版用名字加 1。
 * 已经建成的对外账号会去掉末尾的 1，不另建一套。
 */
@Component
@Order(71)
public class PublicMirrorAccountBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PublicMirrorAccountBootstrap.class);

    private final JdbcTemplate jdbcTemplate;

    public PublicMirrorAccountBootstrap(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("users") || !tableExists("user_profiles") || !columnExists("users", "audience")) {
            return;
        }
        int swapped = swapEditionNames();
        List<InternalUser> internals = jdbcTemplate.query("""
                SELECT u.id, u.username, u.password_hash, u.avatar_url, p.display_name
                FROM users u
                LEFT JOIN user_profiles p ON p.user_id = u.id
                WHERE u.status = 1
                  AND UPPER(IFNULL(u.audience, 'INTERNAL')) = 'INTERNAL'
                ORDER BY u.id
                """, (rs, rowNum) -> new InternalUser(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getString("avatar_url"),
                rs.getString("display_name")));
        int created = 0;
        for (InternalUser user : internals) {
            if (user.passwordHash == null || user.passwordHash.isBlank()) {
                continue;
            }
            if (PublicAccountNames.isTutorialPartner(user.username)) {
                continue;
            }
            String mirror = PublicAccountNames.publicName(user.username, user.displayName);
            if (mirror.length() < 3 || mirror.length() > 50) {
                log.warn("Skip public mirror for user id {} because the name does not fit.", user.id);
                continue;
            }
            Long newId = findPublicId(mirror);
            if (newId == null) {
                jdbcTemplate.update("""
                        INSERT INTO users (username, password_hash, avatar_url, status, audience, created_at, updated_at)
                        VALUES (?, ?, ?, 1, 'PUBLIC', NOW(), NOW())
                        """, mirror, user.passwordHash, user.avatarUrl);
                newId = findPublicId(mirror);
                created++;
                log.info("Created public account {}.", mirror);
            }
            if (newId == null) {
                continue;
            }
            jdbcTemplate.update("""
                    INSERT INTO user_profiles (user_id, display_name, level, exp, win_count, lose_count, draw_count, money, weekly_money, created_at, updated_at)
                    SELECT ?, ?, 1, 0, 0, 0, 0, 0, 0, NOW(), NOW()
                    FROM DUAL
                    WHERE NOT EXISTS (SELECT 1 FROM user_profiles WHERE user_id = ?)
                    """, newId, mirror, newId);
        }
        int linked = linkPublicFriends();
        if (created > 0 || linked > 0 || swapped > 0) {
            log.info("Public accounts renamed {}, created {}, friend rows added {}.", swapped, created, linked);
        }
    }

    /**
     * 先把对外版带 1 的名字挪开，再给对内版加上 1，最后让对外版用回不带 1 的名字。
     * 用户名不区分大小写，Ethan 和 ETHAN 不能同时存在。
     */
    private int swapEditionNames() {
        List<NamedUser> users = jdbcTemplate.query("""
                SELECT u.id, u.username, u.audience, p.display_name
                FROM users u
                LEFT JOIN user_profiles p ON p.user_id = u.id
                WHERE u.status = 1
                ORDER BY u.id
                """, (rs, rowNum) -> new NamedUser(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("audience"),
                rs.getString("display_name")));
        List<PendingPublic> pending = new ArrayList<>();
        for (NamedUser user : users) {
            if (!isPublic(user.audience) || PublicAccountNames.isTutorialPartner(user.username)) {
                continue;
            }
            String current = user.username == null ? "" : user.username.trim();
            if (!current.endsWith("1") || current.length() < 2) {
                continue;
            }
            String target = PublicAccountNames.publicName(current, user.displayName);
            if (target.length() < 3 || target.length() > 50 || target.equalsIgnoreCase(current)) {
                continue;
            }
            String temp = "swap" + user.id;
            jdbcTemplate.update("UPDATE users SET username = ? WHERE id = ?", temp, user.id);
            pending.add(new PendingPublic(user.id, current, target, user.displayName));
        }
        int renamed = 0;
        for (NamedUser user : users) {
            if (isPublic(user.audience) || PublicAccountNames.isTutorialPartner(user.username)) {
                continue;
            }
            String next = PublicAccountNames.internalName(user.username, user.displayName);
            if (next.length() < 3 || next.length() > 50 || next.equals(user.username)) {
                if (next.equalsIgnoreCase(user.username) && shouldRewriteDisplay(user.displayName, user.username)) {
                    jdbcTemplate.update("UPDATE user_profiles SET display_name = ? WHERE user_id = ?", next, user.id);
                }
                continue;
            }
            if (usernameTaken(next, user.id)) {
                log.warn("Skip internal rename {} to {} because that name is taken.", user.username, next);
                continue;
            }
            rename(user.id, next, user.username, user.displayName);
            renamed++;
            log.info("Renamed internal account {} to {}.", user.username, next);
        }
        for (PendingPublic user : pending) {
            if (usernameTaken(user.target, user.id)) {
                jdbcTemplate.update("UPDATE users SET username = ? WHERE id = ?", user.previous, user.id);
                log.warn("Skip public rename {} to {} because that name is taken.", user.previous, user.target);
                continue;
            }
            rename(user.id, user.target, user.previous, user.displayName);
            renamed++;
            log.info("Renamed public account {} to {}.", user.previous, user.target);
        }
        return renamed;
    }

    private void rename(long id, String next, String previous, String displayName) {
        jdbcTemplate.update("UPDATE users SET username = ? WHERE id = ?", next, id);
        if (shouldRewriteDisplay(displayName, previous)) {
            jdbcTemplate.update("UPDATE user_profiles SET display_name = ? WHERE user_id = ?", next, id);
        }
    }

    private boolean shouldRewriteDisplay(String displayName, String previous) {
        if (displayName == null || displayName.isBlank()) {
            return true;
        }
        String shown = displayName.trim();
        return shown.equalsIgnoreCase(previous)
                || shown.equalsIgnoreCase(PublicAccountNames.titleCase(previous));
    }

    private boolean usernameTaken(String username, long selfId) {
        Long taken = jdbcTemplate.query(
                "SELECT id FROM users WHERE username = ?",
                (rs, rowNum) -> rs.getLong("id"), username).stream().findFirst().orElse(null);
        return taken != null && taken != selfId;
    }

    private Long findPublicId(String username) {
        return jdbcTemplate.query("""
                SELECT id FROM users
                WHERE username = ?
                  AND UPPER(IFNULL(audience, 'INTERNAL')) = 'PUBLIC'
                """, (rs, rowNum) -> rs.getLong("id"), username).stream().findFirst().orElse(null);
    }

    private static boolean isPublic(String audience) {
        return audience != null && "PUBLIC".equalsIgnoreCase(audience.trim());
    }

    private int linkPublicFriends() {
        if (!tableExists("friendships")) {
            return 0;
        }
        List<Long> publicIds = jdbcTemplate.query("""
                SELECT id FROM users
                WHERE status = 1 AND UPPER(IFNULL(audience, 'INTERNAL')) = 'PUBLIC'
                """, (rs, rowNum) -> rs.getLong("id"));
        int linked = 0;
        for (Long userId : publicIds) {
            Integer inserted = jdbcTemplate.update("""
                    INSERT INTO friendships (user_id, friend_id, status, created_at, updated_at)
                    SELECT ?, u.id, 1, NOW(), NOW()
                    FROM users u
                    WHERE u.id <> ?
                      AND u.status = 1
                      AND UPPER(IFNULL(u.audience, 'INTERNAL')) = 'PUBLIC'
                      AND NOT EXISTS (
                        SELECT 1 FROM friendships f
                        WHERE (f.user_id = ? AND f.friend_id = u.id)
                           OR (f.user_id = u.id AND f.friend_id = ?)
                      )
                    """, userId, userId, userId, userId);
            linked += inserted == null ? 0 : inserted;
        }
        return linked;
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

    private record InternalUser(long id, String username, String passwordHash, String avatarUrl, String displayName) {
    }

    private record NamedUser(long id, String username, String audience, String displayName) {
    }

    private record PendingPublic(long id, String previous, String target, String displayName) {
    }
}
