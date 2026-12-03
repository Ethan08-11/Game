package cc.shturl.wa.demo.support;

import java.util.Locale;

/** 可以反复走教学的账号。其他老账号保持已完成。 */
public final class TutorialTesters {
    private TutorialTesters() {
    }

    public static boolean isTester(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        return "ethan1".equals(username.trim().toLowerCase(Locale.ROOT));
    }
}
