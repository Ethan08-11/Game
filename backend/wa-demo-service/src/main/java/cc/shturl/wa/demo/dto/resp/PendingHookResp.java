package cc.shturl.wa.demo.dto.resp;

/** 还挂在对局里、等下回合或下一张牌才结算的效果。给战斗页画待命卡用。 */
public record PendingHookResp(
        Long id,
        Long sourceUserId,
        String effectType,
        Integer effectValue,
        Integer triggerRound,
        String cardName,
        String imageUrl,
        String extraData
) {
}
