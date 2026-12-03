package cc.shturl.wa.demo.service;

import cc.shturl.wa.demo.entity.User;
import cc.shturl.wa.demo.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 教学用的人机队友。不是真实玩家，不进好友列表，也不计战绩。
 */
@Service
public class TutorialPartners {
    public static final String DISPLAY_NAME = "搭档";
    public static final List<String> USERNAMES = List.of(
            "tutorial-partner-1",
            "tutorial-partner-2",
            "tutorial-partner-3",
            "tutorial-partner-4");

    private final UserMapper userMapper;
    private volatile List<Long> ids = List.of();

    public TutorialPartners(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public static boolean isPartnerUsername(String username) {
        return username != null && username.startsWith("tutorial-partner-");
    }

    public List<Long> ids() {
        List<Long> current = ids;
        if (!current.isEmpty()) {
            return current;
        }
        reload();
        return ids;
    }

    public boolean isPartner(Long userId) {
        return userId != null && ids().contains(userId);
    }

    public void reload() {
        List<User> users = userMapper.selectList(Wrappers.<User>lambdaQuery()
                .in(User::getUsername, USERNAMES));
        List<Long> found = new ArrayList<>();
        for (User user : users) {
            if (user.getId() != null) {
                found.add(user.getId());
            }
        }
        ids = List.copyOf(found);
    }
}
