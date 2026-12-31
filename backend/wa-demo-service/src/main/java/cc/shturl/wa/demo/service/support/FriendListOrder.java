package cc.shturl.wa.demo.service.support;

import cc.shturl.wa.demo.dto.resp.FriendResp;

import java.time.LocalDateTime;
import java.util.Comparator;

/** 好友列表：在线的人在上面，同一组里最近上线的在上面。 */
public final class FriendListOrder {
    private FriendListOrder() {
    }

    public static Comparator<FriendResp> comparator() {
        return (left, right) -> compare(
                online(left), left == null ? null : left.lastLoginAt(),
                online(right), right == null ? null : right.lastLoginAt());
    }

    public static int compare(boolean leftOnline, LocalDateTime leftLogin,
                              boolean rightOnline, LocalDateTime rightLogin) {
        if (leftOnline != rightOnline) {
            return leftOnline ? -1 : 1;
        }
        if (leftLogin == null && rightLogin == null) {
            return 0;
        }
        if (leftLogin == null) {
            return 1;
        }
        if (rightLogin == null) {
            return -1;
        }
        return rightLogin.compareTo(leftLogin);
    }

    private static boolean online(FriendResp friend) {
        return friend != null && friend.presenceStatus() != null
                && !"OFFLINE".equalsIgnoreCase(friend.presenceStatus());
    }
}
