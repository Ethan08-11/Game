package cc.shturl.wa.demo.service.impl;

import cc.shturl.wa.common.exception.BusinessException;
import cc.shturl.wa.common.result.ResultCode;
import cc.shturl.wa.demo.dto.req.ChangePasswordReq;
import cc.shturl.wa.demo.dto.req.LoginReq;
import cc.shturl.wa.demo.dto.req.PublicChangePasswordReq;
import cc.shturl.wa.demo.dto.req.RegisterReq;
import cc.shturl.wa.demo.dto.resp.AuthResp;
import cc.shturl.wa.demo.dto.resp.UserMeResp;
import cc.shturl.wa.demo.entity.Friendships;
import cc.shturl.wa.demo.entity.User;
import cc.shturl.wa.demo.entity.UserProfile;
import cc.shturl.wa.demo.enums.FriendshipStatus;
import cc.shturl.wa.demo.mapper.FriendshipsMapper;
import cc.shturl.wa.demo.mapper.UserMapper;
import cc.shturl.wa.demo.mapper.UserProfileMapper;
import cc.shturl.wa.demo.service.AuthService;
import cc.shturl.wa.demo.service.GameEdition;
import cc.shturl.wa.demo.service.PublicAccountNames;
import cc.shturl.wa.demo.service.GameEditionService;
import cc.shturl.wa.demo.service.TaskService;
import cc.shturl.wa.demo.service.TokenService;
import cc.shturl.wa.demo.service.ClientNetworkService;
import cc.shturl.wa.demo.service.RoomWebSocketSessionService;
import cc.shturl.wa.demo.support.ClientDevices;
import cc.shturl.wa.demo.support.ClientIps;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserMapper userMapper;
    private final UserProfileMapper profileMapper;
    private final FriendshipsMapper friendshipsMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final TaskService taskService;
    private final RoomWebSocketSessionService roomWebSocketSessionService;
    private final ClientNetworkService clientNetworkService;
    private final JdbcTemplate jdbcTemplate;
    private final GameEditionService gameEditionService;

    @Override
    @Transactional
    public AuthResp register(RegisterReq request) {
        String username = normalizeUsername(request.username());
        if (username.endsWith("1")) {
            throw new BusinessException("对外版名字不用加1");
        }
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setStatus(1);
        user.setAudience(GameEdition.PUBLIC);
        user.setPortraitCreator(0);
        user.setTutorialStep("hall-gold");
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("用户名已存在");
        }
        UserProfile profile = new UserProfile();
        profile.setUserId(user.getId());
        profile.setDisplayName(username);
        profile.setLevel(1);
        profile.setExp(0);
        profile.setWinCount(0);
        profile.setLoseCount(0);
        profile.setDrawCount(0);
        profile.setMoney(0L);
        profile.setWeeklyMoney(0L);
        profileMapper.insert(profile);
        linkExistingFriends(user.getId());
        return response(user, profile);
    }

    @Override
    public AuthResp login(LoginReq request) {
        String username = normalizeUsername(request.username());
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
        if (user == null && !username.equals(request.username().trim())) {
            user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, request.username().trim()));
        }
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException("账号已被禁用");
        }
        user.setLastLoginAt(LocalDateTime.now());
        userMapper.updateById(user);
        try {
            taskService.recordLogin(user.getId());
        } catch (Exception ignored) {
            // 登录任务失败不影响进游戏
        }
        UserProfile profile = profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery().eq(UserProfile::getUserId, user.getId()));
        return response(user, profile);
    }

    @Override
    public AuthResp refresh(String refreshToken) {
        Long userId = tokenService.resolveUserIdByRefreshToken(refreshToken);
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "刷新令牌无效或已过期");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        UserProfile profile = profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery().eq(UserProfile::getUserId, userId));
        TokenService.TokenPair rotated = tokenService.rotateRefreshToken(refreshToken, userId);
        rememberLoginIp(userId);
        String displayName = profile == null ? user.getUsername() : profile.getDisplayName();
        return new AuthResp(rotated.accessToken(), rotated.refreshToken(),
                new AuthResp.UserSummary(user.getId(), user.getUsername(), displayName, user.getAvatarUrl(),
                        gameEditionService.audienceOf(user.getId())));
    }

    @Override
    @Transactional
    public void logout(String accessToken, String refreshToken) {
        Long userId = tokenService.resolveUserId(accessToken);
        tokenService.revokeAccessToken(accessToken);
        tokenService.revokeRefreshToken(refreshToken);
        if (userId != null) {
            tokenService.markOffline(userId);
        }
    }

    @Override
    public UserMeResp me(String accessToken) {
        Long userId = tokenService.resolveUserId(accessToken);
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "登录态已失效");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        UserProfile profile = profileMapper.selectOne(Wrappers.<UserProfile>lambdaQuery().eq(UserProfile::getUserId, userId));
        return new UserMeResp(
                user.getId(),
                user.getUsername(),
                profile == null ? user.getUsername() : profile.getDisplayName(),
                user.getAvatarUrl(),
                user.getEmail(),
                user.getPhone(),
                profile == null ? 1 : profile.getLevel(),
                profile == null ? 0 : profile.getExp(),
                profile == null ? 0 : profile.getWinCount(),
                profile == null ? 0 : profile.getLoseCount(),
                profile == null ? 0 : profile.getDrawCount(),
                profile == null || profile.getMoney() == null ? 0L : profile.getMoney(),
                gameEditionService.audienceOf(user.getId()),
                Integer.valueOf(1).equals(user.getPortraitCreator()),
                tutorialStepOf(user));
    }

    @Override
    @Transactional
    public void changePassword(Long userId, ChangePasswordReq request) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            writePasswordChangeLog(null, "", false, "user_missing");
            throw new BusinessException("用户不存在");
        }
        applyPasswordChange(user, request.oldPassword(), request.newPassword(), request.newPassword(), false);
    }

    @Override
    @Transactional
    public void changePasswordByCredentials(PublicChangePasswordReq request) {
        String username = normalizeUsername(request.username());
        if (username.isBlank()) {
            writePasswordChangeLog(null, request.username(), false, "blank_username");
            throw new BusinessException("请输入用户名");
        }
        User user = findUserByUsername(username, request.username());
        if (user == null) {
            writePasswordChangeLog(null, username, false, "user_or_password");
            throw new BusinessException("用户名或原密码错误");
        }
        applyPasswordChange(user, request.oldPassword(), request.newPassword(), request.confirmPassword(), true);
    }

    private void applyPasswordChange(User user, String oldPassword, String newPassword, String confirmPassword,
                                     boolean hideIdentity) {
        String username = user.getUsername() == null ? "" : user.getUsername();
        if (confirmPassword == null || !confirmPassword.equals(newPassword)) {
            writePasswordChangeLog(user.getId(), username, false, "confirm_mismatch");
            throw new BusinessException("两次新密码不一致");
        }
        if (user.getPasswordHash() == null || !passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            writePasswordChangeLog(user.getId(), username, false, "old_password");
            throw new BusinessException(hideIdentity ? "用户名或原密码错误" : "原密码错误");
        }
        if (user.getStatus() != null && !Integer.valueOf(1).equals(user.getStatus())) {
            writePasswordChangeLog(user.getId(), username, false, "disabled");
            throw new BusinessException("账号已被禁用");
        }
        if (oldPassword.equals(newPassword)) {
            writePasswordChangeLog(user.getId(), username, false, "same_password");
            throw new BusinessException("新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
        stampPasswordChangedAt(user.getId());
        writePasswordChangeLog(user.getId(), username, true, "ok");
    }

    private User findUserByUsername(String normalized, String raw) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, normalized));
        if (user == null && raw != null && !normalized.equals(raw.trim())) {
            user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, raw.trim()));
        }
        return user;
    }

    private void stampPasswordChangedAt(Long userId) {
        if (jdbcTemplate == null || userId == null) {
            return;
        }
        try {
            jdbcTemplate.update(
                    "UPDATE users SET password_changed_at = NOW() WHERE id = ?",
                    userId);
        } catch (Exception ignored) {
            // 列尚未建好时不影响改密成功
        }
    }

    private void writePasswordChangeLog(Long userId, String username, boolean success, String reason) {
        if (jdbcTemplate == null) {
            return;
        }
        try {
            jdbcTemplate.update("""
                    INSERT INTO password_change_logs (user_id, username, success, reason, client_ip, created_at)
                    VALUES (?, ?, ?, ?, ?, NOW())
                    """,
                    userId,
                    username == null ? "" : username,
                    success ? 1 : 0,
                    reason,
                    currentClientIp());
        } catch (Exception ignored) {
            // 审计表未就绪时不影响改密
        }
    }

    private String currentClientIp() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        return ClientIps.fromRequest(attributes.getRequest());
    }

    private AuthResp response(User user, UserProfile profile) {
        TokenService.TokenPair tokens = tokenService.issue(user.getId());
        tokenService.markOnline(user.getId());
        roomWebSocketSessionService.kickAllSessions(user.getId());
        rememberLoginIp(user.getId());
        String displayName = profile == null ? user.getUsername() : profile.getDisplayName();
        return new AuthResp(tokens.accessToken(), tokens.refreshToken(),
                new AuthResp.UserSummary(user.getId(), user.getUsername(), displayName, user.getAvatarUrl(),
                        gameEditionService.audienceOf(user.getId())));
    }

    private void rememberLoginIp(Long userId) {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return;
        }
        clientNetworkService.rememberClient(userId, ClientIps.fromRequest(attributes.getRequest()),
                ClientDevices.normalize(attributes.getRequest().getHeader("X-Client-Device")));
    }

    private void linkExistingFriends(Long newUserId) {
        String audience = gameEditionService.audienceOf(newUserId);
        List<User> others = userMapper.selectList(Wrappers.<User>lambdaQuery()
                .ne(User::getId, newUserId)
                .eq(User::getStatus, 1));
        for (User other : others) {
            if (other.getId() == null || !audience.equals(gameEditionService.audienceOf(other.getId()))) {
                continue;
            }
            if (cc.shturl.wa.demo.service.TutorialPartners.isPartnerUsername(other.getUsername())) {
                continue;
            }
            Friendships friendships = new Friendships();
            friendships.setUserId(newUserId);
            friendships.setFriendId(other.getId());
            friendships.setStatus(FriendshipStatus.ACCEPTED.getCode());
            friendshipsMapper.insert(friendships);
        }
    }

    private static String normalizeUsername(String username) {
        if (username == null) {
            return "";
        }
        String trimmed = username.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return PublicAccountNames.titleCase(trimmed);
    }

    private static final Set<String> TUTORIAL_STEPS = Set.of(
            "hall-gold", "hall-start", "pick-portrait", "pick-confirm",
            "room-invite", "room-dept", "room-ready",
            "battle-goal", "battle-play", "battle-end", "battle-bully",
            "hall-quest", "quest-claim", "done");

    @Override
    public void saveTutorialStep(Long userId, String step) {
        if (step == null || !TUTORIAL_STEPS.contains(step)) {
            throw new BusinessException("教学进度不正确");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if (!GameEdition.isPublic(user.getAudience())) {
            step = "done";
        }
        userMapper.update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getTutorialStep, step));
    }

    private static String tutorialStepOf(User user) {
        if (!GameEdition.isPublic(user.getAudience())) {
            return "done";
        }
        String step = user.getTutorialStep();
        return step == null || step.isBlank() ? "done" : step;
    }
}
