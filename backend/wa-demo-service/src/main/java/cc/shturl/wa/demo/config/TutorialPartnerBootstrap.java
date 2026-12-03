package cc.shturl.wa.demo.config;

import cc.shturl.wa.demo.entity.User;
import cc.shturl.wa.demo.entity.UserProfile;
import cc.shturl.wa.demo.mapper.UserMapper;
import cc.shturl.wa.demo.mapper.UserProfileMapper;
import cc.shturl.wa.demo.service.GameEdition;
import cc.shturl.wa.demo.service.TutorialPartners;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 教学人机账号。内部版，密码随机，不能登录，也不会被新注册账号加成好友。
 */
@Component
@Order(84)
public class TutorialPartnerBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TutorialPartnerBootstrap.class);

    private final UserMapper userMapper;
    private final UserProfileMapper userProfileMapper;
    private final PasswordEncoder passwordEncoder;
    private final TutorialPartners tutorialPartners;

    public TutorialPartnerBootstrap(UserMapper userMapper, UserProfileMapper userProfileMapper,
                                    PasswordEncoder passwordEncoder, TutorialPartners tutorialPartners) {
        this.userMapper = userMapper;
        this.userProfileMapper = userProfileMapper;
        this.passwordEncoder = passwordEncoder;
        this.tutorialPartners = tutorialPartners;
    }

    @Override
    public void run(ApplicationArguments args) {
        int created = 0;
        for (String username : TutorialPartners.USERNAMES) {
            User existing = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                    .eq(User::getUsername, username)
                    .last("LIMIT 1"));
            if (existing != null) {
                if (!GameEdition.PUBLIC.equals(existing.getAudience())) {
                    existing.setAudience(GameEdition.PUBLIC);
                    userMapper.updateById(existing);
                }
                continue;
            }
            User user = new User();
            user.setUsername(username);
            user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            user.setStatus(1);
            user.setAudience(GameEdition.PUBLIC);
            user.setPortraitCreator(0);
            user.setTutorialStep("done");
            userMapper.insert(user);
            UserProfile profile = new UserProfile();
            profile.setUserId(user.getId());
            profile.setDisplayName(TutorialPartners.DISPLAY_NAME);
            profile.setLevel(1);
            profile.setExp(0);
            profile.setWinCount(0);
            profile.setLoseCount(0);
            profile.setDrawCount(0);
            profile.setMoney(0L);
            profile.setWeeklyMoney(0L);
            userProfileMapper.insert(profile);
            created++;
        }
        tutorialPartners.reload();
        if (created > 0) {
            log.info("Created {} tutorial partner accounts.", created);
        }
    }
}
