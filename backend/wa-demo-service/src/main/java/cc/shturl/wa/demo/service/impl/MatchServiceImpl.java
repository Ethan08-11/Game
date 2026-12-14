package cc.shturl.wa.demo.service.impl;

import cc.shturl.wa.common.exception.BusinessException;
import cc.shturl.wa.demo.dto.req.EndTurnReq;
import cc.shturl.wa.demo.dto.req.MatchReviveReq;
import cc.shturl.wa.demo.dto.req.PlayCardReq;
import cc.shturl.wa.demo.dto.resp.BossAttackTargetResp;
import cc.shturl.wa.demo.dto.resp.CardEffectResp;
import cc.shturl.wa.demo.dto.resp.CustomerInfoResp;
import cc.shturl.wa.demo.dto.resp.EndTurnResp;
import cc.shturl.wa.demo.dto.resp.MatchActionResp;
import cc.shturl.wa.demo.dto.resp.MatchCardResp;
import cc.shturl.wa.demo.dto.resp.MatchDeckResp;
import cc.shturl.wa.demo.dto.resp.MatchFirstPlayerResp;
import cc.shturl.wa.demo.dto.resp.MatchPlayerStateResp;
import cc.shturl.wa.demo.dto.resp.MatchReviveResp;
import cc.shturl.wa.demo.dto.resp.MatchReviveStatusResp;
import cc.shturl.wa.demo.dto.resp.MatchSettlementResp;
import cc.shturl.wa.demo.dto.resp.MatchStateResp;
import cc.shturl.wa.demo.dto.resp.PendingHookResp;
import cc.shturl.wa.demo.entity.Bullies;
import cc.shturl.wa.demo.entity.CardEffects;
import cc.shturl.wa.demo.entity.Cards;
import cc.shturl.wa.demo.entity.CustomerTypes;
import cc.shturl.wa.demo.entity.DeckCardConfigs;
import cc.shturl.wa.demo.entity.GameRooms;
import cc.shturl.wa.demo.entity.MatchActions;
import cc.shturl.wa.demo.entity.MatchCards;
import cc.shturl.wa.demo.entity.MatchPlayers;
import cc.shturl.wa.demo.entity.MatchReviveLog;
import cc.shturl.wa.demo.entity.MatchPendingEffects;
import cc.shturl.wa.demo.entity.MatchRounds;
import cc.shturl.wa.demo.entity.Matches;
import cc.shturl.wa.demo.entity.RoomMembers;
import cc.shturl.wa.demo.entity.UserCardPools;
import cc.shturl.wa.demo.mapper.BulliesMapper;
import cc.shturl.wa.demo.mapper.CardEffectsMapper;
import cc.shturl.wa.demo.mapper.CardsMapper;
import cc.shturl.wa.demo.mapper.CustomerTypesMapper;
import cc.shturl.wa.demo.mapper.DeckCardConfigsMapper;
import cc.shturl.wa.demo.mapper.GameRoomsMapper;
import cc.shturl.wa.demo.mapper.MatchActionsMapper;
import cc.shturl.wa.demo.mapper.MatchCardsMapper;
import cc.shturl.wa.demo.mapper.MatchPlayersMapper;
import cc.shturl.wa.demo.mapper.MatchReviveLogMapper;
import cc.shturl.wa.demo.mapper.MatchPendingEffectsMapper;
import cc.shturl.wa.demo.mapper.MatchRoundsMapper;
import cc.shturl.wa.demo.mapper.MatchesMapper;
import cc.shturl.wa.demo.mapper.RoomMembersMapper;
import cc.shturl.wa.demo.mapper.UserCardPoolsMapper;
import cc.shturl.wa.demo.mapper.UserMapper;
import cc.shturl.wa.demo.mapper.UserProfileMapper;
import cc.shturl.wa.demo.entity.User;
import cc.shturl.wa.demo.service.AchievementService;
import cc.shturl.wa.demo.service.CardCollectionService;
import cc.shturl.wa.demo.service.ClientNetworkService;
import cc.shturl.wa.demo.service.GameEdition;
import cc.shturl.wa.demo.service.DailyPortraitService;
import cc.shturl.wa.demo.service.TutorialPartners;
import cc.shturl.wa.demo.service.GameEditionService;
import cc.shturl.wa.demo.service.LeaderboardService;
import cc.shturl.wa.demo.service.MakeupService;
import cc.shturl.wa.demo.service.MatchService;
import cc.shturl.wa.demo.service.NextCardMultiplierRules;
import cc.shturl.wa.demo.service.RoomNotificationService;
import cc.shturl.wa.demo.service.UserPresenceService;
import cc.shturl.wa.demo.service.support.BullyCatalog;
import cc.shturl.wa.demo.service.support.CustomerDraw;
import cc.shturl.wa.demo.service.support.CustomerHookRevert;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchServiceImpl implements MatchService {
    private static final Logger logger = LoggerFactory.getLogger(MatchServiceImpl.class);
    private static final int PLAYER_COUNT = 2;
    private static final int DECK_SIZE = 40;
    private static final int DEPT_STARTER_COPIES = 2;
    private static final int SHARED_STARTER_SLOTS = 6;
    private static final int INITIAL_HAND_SIZE = 5;
    /** 双方各自只看上一把。连续两把顾客不同，隔一把可以再遇到同一位。 */
    private static final int CUSTOMER_LOOKBACK = 1;
    private static final String SALES = "sales";
    private static final String PURCHASE = "purchase";
    private static final String PLAYER_ACTION = "PLAYER_ACTION";
    private static final int VICTORY_EXP = 100;
    private static final int DEFEAT_EXP = 30;
    /** 对局不再发放金币，金币只通过任务领取。 */
    private static final long VICTORY_MONEY = 0L;
    private static final long DEFEAT_MONEY = 0L;
    private static final int REVIVE_HP_MIN = 16;
    private static final int REVIVE_HP_MAX = 22;
    private static final long RECONNECT_TIMEOUT_MILLIS = 300_000L;
    private static final long REVIVE_TIMEOUT_MILLIS = 90_000L;
    private static final long REVIVE_MAX_WAIT_MILLIS = 180_000L;
    /** 玩家申请「对局异常」：至少 5 分钟没有任何有效操作。 */
    private static final long STUCK_CANCEL_IDLE_MILLIS = 300_000L;
    /** 看门狗自动作废：卡死满 10 分钟。 */
    private static final long STUCK_AUTO_VOID_IDLE_MILLIS = 600_000L;
    /** 每人每天只能有 1 局异常作废，避免反复作废来保住胜率。 */
    private static final int DAILY_ABNORMAL_MATCH_LIMIT = 1;
    private static final String STUCK_VOID_ACTION = "stuck_void";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final int WINNER_INTERRUPTED = 3;
    private static final String RECONNECT_ATTEMPT_ACTION = "reconnect_attempt";
    private static final Set<String> KEEP_PHASE_ON_DISCONNECT = Set.of(
            "SELECT_FIRST_PLAYER", "BOSS_ACTION", "REVIVE_WAIT", "FINISHED");

    private enum MatchEndKind {
        COMPLETE,
        FORFEIT,
        VOID
    }

    private final GameRoomsMapper gameRoomsMapper;
    private final RoomMembersMapper roomMembersMapper;
    private final MatchesMapper matchesMapper;
    private final MatchPlayersMapper matchPlayersMapper;
    private final MatchRoundsMapper matchRoundsMapper;
    private final MatchCardsMapper matchCardsMapper;
    private final MatchActionsMapper matchActionsMapper;
    private final CardEffectsMapper cardEffectsMapper;
    private final MatchPendingEffectsMapper matchPendingEffectsMapper;
    private final MatchReviveLogMapper matchReviveLogMapper;
    private final DeckCardConfigsMapper deckCardConfigsMapper;
    private final CardsMapper cardsMapper;
    private final CustomerTypesMapper customerTypesMapper;
    private final BulliesMapper bulliesMapper;
    private final UserProfileMapper userProfileMapper;
    private final UserMapper userMapper;
    private final UserCardPoolsMapper userCardPoolsMapper;
    private final RoomNotificationService notificationService;
    private final UserPresenceService userPresenceService;
    private final cc.shturl.wa.demo.service.TaskService taskService;
    private final CardCollectionService cardCollectionService;
    private final PlatformTransactionManager transactionManager;
    private final LeaderboardService leaderboardService;
    private final ClientNetworkService clientNetworkService;
    private final AchievementService achievementService;
    private final MakeupService makeupService;
    private final GameEditionService gameEditionService;
    private final DailyPortraitService dailyPortraitService;
    private final TutorialPartners tutorialPartners;

    @Override
    @Transactional
    public Long initializeMatch(Long roomId) {
        GameRooms room = requireRoom(roomId);
        if (room.getMatchId() != null) {
            Matches bound = matchesMapper.selectById(room.getMatchId());
            if (bound != null && value(bound.getStatus()) == 1) {
                return room.getMatchId();
            }
            // 绑定的是已结束对局，清掉后允许重新开局
            room.setMatchId(null);
            if (value(room.getStatus()) == 2) {
                room.setStatus(1);
            }
            gameRoomsMapper.updateById(room);
        }
        Matches existing = matchesMapper.selectOne(Wrappers.<Matches>lambdaQuery()
                .eq(Matches::getRoomId, roomId)
                .eq(Matches::getStatus, 1)
                .orderByDesc(Matches::getId)
                .last("LIMIT 1"));
        if (existing != null) {
            bindRoomToMatch(room, existing.getId());
            return existing.getId();
        }

        List<RoomMembers> members = roomMembersMapper.selectList(Wrappers.<RoomMembers>lambdaQuery()
                .eq(RoomMembers::getRoomId, roomId)
                .orderByAsc(RoomMembers::getSeatNo));
        validateReadyMembers(members);
        clientNetworkService.requireDistinctNetwork(members.get(0).getUserId(), members.get(1).getUserId());
        Map<Long, MakeupService.Reservation> makeupByUser = new HashMap<>();
        for (RoomMembers member : members) {
            if (member.getMakeupOptIn() == null || member.getMakeupOptIn() != 1) {
                continue;
            }
            try {
                makeupByUser.put(member.getUserId(), makeupService.requireReservationForStart(member.getUserId()));
            } catch (BusinessException ex) {
                member.setMakeupOptIn(0);
                roomMembersMapper.updateById(member);
            }
        }
        CustomerTypes customer = customerForMatch(room, members);
        Bullies bully = requireBullyForCustomer(customer);

        Matches match = buildMatch(roomId, customer, bully, members);
        match.setPortraitImageUrl(dailyPortraitService.imageForNewMatch(room));
        try {
            matchesMapper.insert(match);
        } catch (DuplicateKeyException exception) {
            Matches concurrentMatch = matchesMapper.selectOne(Wrappers.<Matches>lambdaQuery()
                    .eq(Matches::getRoomId, roomId));
            if (concurrentMatch == null) {
                throw exception;
            }
            bindRoomToMatch(room, concurrentMatch.getId());
            return concurrentMatch.getId();
        }

        for (RoomMembers member : members) {
            MatchPlayers player = createPlayer(match.getId(), member);
            MakeupService.Reservation reserved = makeupByUser.get(member.getUserId());
            if (reserved != null) {
                player.setMakeupOwedDay(reserved.owedDay());
                player.setMakeupSlot(reserved.slot());
                matchPlayersMapper.updateById(player);
                member.setMakeupOptIn(0);
                roomMembersMapper.updateById(member);
            }
            createDeck(match.getId(), player);
        }
        createFirstRound(match, customer);
        noteHighPressure(match.getId(), members);
        bindRoomToMatch(room, match.getId());
        notifyMatchStarted(match, members);
        for (RoomMembers member : members) {
            userPresenceService.broadcastPresence(member.getUserId());
        }
        return match.getId();
    }

    @Override
    @Transactional
    public MatchStateResp getMatchState(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        requirePlayer(currentUserId, matchId);
        resumeStuckRoundIfNeeded(match);
        match = requireMatch(matchId);
        List<MatchPlayers> players = listPlayers(matchId);
        MatchRounds round = matchRoundsMapper.selectOne(Wrappers.<MatchRounds>lambdaQuery()
                .eq(MatchRounds::getMatchId, matchId)
                .eq(MatchRounds::getRoundNo, match.getCurrentRound()));
        CustomerTypes customer = customerTypesMapper.selectById(match.getCustomerTypeId());
        List<MatchCards> allCards = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId));
        Map<Long, List<MatchCards>> cardsByUser = allCards.stream()
                .collect(Collectors.groupingBy(MatchCards::getUserId));
        List<MatchPlayerStateResp> playerStates = players.stream()
                .sorted(Comparator.comparing(MatchPlayers::getSeatNo))
                .map(player -> toPlayerState(player, cardsByUser.getOrDefault(player.getUserId(), List.of())))
                .toList();
        List<MatchCardResp> hand = toCardResponses(allCards.stream()
                .filter(card -> Objects.equals(currentUserId, card.getUserId()) && "HAND".equals(card.getZone()))
                .toList());
        MatchPlayers firstPlayer = players.stream().filter(player -> value(player.getEndedTurn()) == 0)
                .sorted(Comparator.comparing(MatchPlayers::getSeatNo)).findFirst().orElse(null);
        MatchPlayers reconnectingPlayer = players.stream().filter(player -> "RECONNECTING".equals(player.getPlayerStatus()))
                .findFirst().orElse(null);
        boolean waitingReconnect = "RECONNECT_WAIT".equals(match.getPhase()) || reconnectingPlayer != null;
        Integer reconnectRemainingSeconds = null;
        if (waitingReconnect && reconnectingPlayer != null && reconnectingPlayer.getUpdatedAt() != null) {
            long elapsedMillis = java.time.Duration.between(reconnectingPlayer.getUpdatedAt(), LocalDateTime.now()).toMillis();
            long remainMillis = Math.max(RECONNECT_TIMEOUT_MILLIS - elapsedMillis, 0L);
            reconnectRemainingSeconds = (int) Math.ceil(remainMillis / 1000.0);
        }
        Bullies bully = match.getBullyId() == null ? null : bulliesMapper.selectById(match.getBullyId());
        BullyHud hud = describeBullyHud(match, bully, players);
        StuckCheck stuck = evaluateStuck(match);
        return new MatchStateResp(match.getId(), match.getMatchCode(), match.getRoomId(), match.getStatus(),
                match.getPhase(), match.getCurrentRound(), match.getVersion(), toCustomerResp(customer, bully).withImage(match.getPortraitImageUrl()),
                match.getBullyId(), match.getBossName(), match.getBossMaxHp(), match.getBossCurrentHp(),
                match.getBossBaseAttack(), match.getBossCurrentAttack(), round == null ? 0 : round.getCustomerTriggered(),
                round == null ? null : round.getCustomerEffectType(), round == null ? 0 : round.getCustomerEffectValue(),
                round == null ? null : round.getFirstPlayerUserId(), round == null ? null : round.getChosenByUserId(),
                waitingReconnect, reconnectRemainingSeconds, playerStates, hand, match.getWinnerType(),
                hud.shield(), hud.skillType(), hud.summary(), hud.triggered(), hud.target(), hud.actionText(),
                stuck.eligible(false),
                stuck.remainSeconds() > 0 ? stuck.remainSeconds() : null,
                customerTargetUserIds(matchId, round),
                listArmedHooks(matchId));
    }

    /** 下回合、下一张、下一次被打中才生效的挂起效果。结算规则不变，只把画面需要的字段带出去。 */
    private List<PendingHookResp> listArmedHooks(Long matchId) {
        List<String> types = List.of(
                "COUNTER_ON_HIT", "DODGE_NEXT_HIT", "SKIP_BULLY_ATTACK",
                "DAMAGE_BOSS", "REDUCE_BOSS_ATTACK", "ADD_SHIELD", "HEAL_PLAYER",
                "DRAW_CARDS", "ADD_ACTION_POINTS",
                "ADD_NEXT_DAMAGE", "ADD_NEXT_SHIELD", "ADD_NEXT_HEAL", "ADD_NEXT_PIERCE",
                "MULTIPLY_NEXT_CARD");
        List<MatchPendingEffects> rows = matchPendingEffectsMapper.selectList(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId)
                .eq(MatchPendingEffects::getStatus, "PENDING")
                .in(MatchPendingEffects::getEffectType, types)
                .orderByAsc(MatchPendingEffects::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> instanceIds = rows.stream()
                .map(MatchPendingEffects::getSourceCardInstanceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MatchCards> instances = instanceIds.isEmpty() ? Map.of()
                : matchCardsMapper.selectBatchIds(instanceIds).stream()
                .collect(Collectors.toMap(MatchCards::getId, Function.identity()));
        List<Long> cardIds = instances.values().stream()
                .map(MatchCards::getCardId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, Cards> templates = cardIds.isEmpty() ? Map.of()
                : cardsMapper.selectBatchIds(cardIds).stream()
                .collect(Collectors.toMap(Cards::getId, Function.identity()));
        List<PendingHookResp> out = new ArrayList<>();
        for (MatchPendingEffects row : rows) {
            MatchCards inst = row.getSourceCardInstanceId() == null ? null : instances.get(row.getSourceCardInstanceId());
            Cards card = inst == null || inst.getCardId() == null ? null : templates.get(inst.getCardId());
            out.add(new PendingHookResp(
                    row.getId(),
                    row.getSourceUserId(),
                    row.getEffectType(),
                    value(row.getEffectValue()),
                    row.getTriggerRound(),
                    card == null ? null : card.getCardName(),
                    card == null ? null : card.getImageUrl(),
                    row.getExtraData()));
        }
        return out;
    }

    /** 本回合顾客打中的护卫。2 表示被「顾客无法行动」压住，没有目标。 */
    private List<Long> customerTargetUserIds(Long matchId, MatchRounds round) {
        if (round == null || round.getId() == null || value(round.getCustomerTriggered()) != 1) {
            return List.of();
        }
        return matchActionsMapper.selectList(Wrappers.<MatchActions>lambdaQuery()
                        .eq(MatchActions::getMatchId, matchId)
                        .eq(MatchActions::getRoundId, round.getId())
                        .in(MatchActions::getActionType, List.of(
                                "customer_grant_ap", "customer_harsh", "customer_draw", "customer_heal",
                                "customer_discard", "customer_mark")))
                .stream()
                .map(MatchActions::getTargetUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Override
    @Transactional
    public MatchReviveStatusResp getReviveStatus(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        MatchPlayers player = requirePlayer(currentUserId, matchId);
        List<MatchPlayers> players = listPlayers(matchId);
        boolean reviveEnabled = true;
        boolean teammateAlreadyRevived = teammateAlreadyRevived(players, currentUserId);
        boolean canRevive = reviveEnabled && value(match.getStatus()) == 1 && value(player.getCurrentHp()) <= 0
                && value(player.getReviveCount()) < value(player.getReviveLimit())
                && !teammateAlreadyRevived;
        String message;
        if (!reviveEnabled) {
            message = "当前对局未开启广告复活";
        } else if (value(match.getStatus()) != 1 || (!PLAYER_ACTION.equals(match.getPhase()) && !"REVIVE_WAIT".equals(match.getPhase()))) {
            message = "当前对局不在可复活阶段";
        } else if (value(player.getCurrentHp()) > 0) {
            message = "当前玩家未死亡";
        } else if (teammateAlreadyRevived) {
            message = "本局已有一名玩家复活，不能再次复活";
        } else if (value(player.getReviveCount()) >= value(player.getReviveLimit())) {
            message = "本局复活次数已用尽";
        } else {
            message = "可以观看广告复活。全队每局限 1 人";
        }
        Integer remainingSeconds = null;
        if (canRevive && "REVIVE_WAIT".equals(match.getPhase())) {
            LocalDateTime heartbeatAt = LocalDateTime.now();
            matchPlayersMapper.update(null, Wrappers.<MatchPlayers>lambdaUpdate()
                    .eq(MatchPlayers::getId, player.getId())
                    .eq(MatchPlayers::getMatchId, matchId)
                    .set(MatchPlayers::getReviveStatus, 1)
                    .set(MatchPlayers::getUpdatedAt, heartbeatAt));
            player.setUpdatedAt(heartbeatAt);
            remainingSeconds = remainingReviveSeconds(match, player, heartbeatAt);
        }
        return new MatchReviveStatusResp(matchId, currentUserId, reviveEnabled, canRevive, value(player.getReviveCount()),
                value(player.getReviveLimit()), value(player.getCurrentHp()), value(player.getMaxHp()), remainingSeconds, player.getLastReviveAt(),
                player.getReviveStatus(), message);
    }

    @Override
    @Scheduled(
            fixedDelayString = "${app.match.reconnect-timeout-check-ms:5000}",
            initialDelayString = "${app.match.reconnect-timeout-initial-delay-ms:15000}")
    public void timeoutReconnectMatches() {
        List<MatchPlayers> reconnecting = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getPlayerStatus, "RECONNECTING"));
        LocalDateTime now = LocalDateTime.now();
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (MatchPlayers player : reconnecting) {
            if (player.getMatchId() == null || player.getUserId() == null) {
                continue;
            }
            if (player.getUpdatedAt() != null
                    && java.time.Duration.between(player.getUpdatedAt(), now).toMillis() < RECONNECT_TIMEOUT_MILLIS) {
                continue;
            }
            try {
                template.executeWithoutResult(status -> settleExpiredReconnect(player.getMatchId(), player.getUserId()));
            } catch (Exception e) {
                logger.warn("Reconnect timeout settlement failed matchId={} userId={}: {}",
                        player.getMatchId(), player.getUserId(), e.getMessage());
            }
        }
    }

    private void settleExpiredReconnect(Long matchId, Long userId) {
        Matches match = matchesMapper.selectById(matchId);
        if (match == null || value(match.getStatus()) != 1 || "FINISHED".equals(match.getPhase()) || "REVIVE_WAIT".equals(match.getPhase())) {
            return;
        }
        MatchPlayers player = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId)
                .eq(MatchPlayers::getUserId, userId)
                .eq(MatchPlayers::getPlayerStatus, "RECONNECTING")
                .last("LIMIT 1"));
        if (player == null) {
            return;
        }
        if (player.getUpdatedAt() != null
                && java.time.Duration.between(player.getUpdatedAt(), LocalDateTime.now()).toMillis() < RECONNECT_TIMEOUT_MILLIS) {
            return;
        }
        player.setPlayerStatus("LEFT");
        player.setResultType(2);
        matchPlayersMapper.updateById(player);
        // 掉线时双方往往都还活着。先按该玩家当天的异常作废次数处理，不要直接判负。
        voidMatch(match, "auto", userId);
        userPresenceService.broadcastPresence(userId);
    }

    @Override
    @Scheduled(
            fixedDelayString = "${app.match.revive-timeout-check-ms:5000}",
            initialDelayString = "${app.match.revive-timeout-initial-delay-ms:15000}")
    public void timeoutReviveMatches() {
        List<Matches> waitingMatches = matchesMapper.selectList(Wrappers.<Matches>lambdaQuery()
                .eq(Matches::getStatus, 1).eq(Matches::getPhase, "REVIVE_WAIT"));
        LocalDateTime now = LocalDateTime.now();
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (Matches waiting : waitingMatches) {
            try {
                template.executeWithoutResult(status -> settleExpiredReviveMatch(waiting.getId(), now));
            } catch (Exception e) {
                logger.warn("Revive timeout settlement failed matchId={}: {}", waiting.getId(), e.getMessage());
            }
        }
    }

    private void settleExpiredReviveMatch(Long matchId, LocalDateTime now) {
        Matches match = matchesMapper.selectById(matchId);
        if (match == null || value(match.getStatus()) != 1 || !"REVIVE_WAIT".equals(match.getPhase())) {
            return;
        }
        List<MatchPlayers> players = listPlayers(match.getId());
        if (players.stream().noneMatch(player -> value(player.getCurrentHp()) <= 0)) {
            return;
        }
        List<MatchPlayers> waiting = players.stream()
                .filter(player -> value(player.getCurrentHp()) <= 0)
                .filter(player -> value(player.getReviveCount()) < value(player.getReviveLimit()))
                .filter(player -> !teammateAlreadyRevived(players, player.getUserId()))
                .toList();
        boolean timedOut = revivePhaseMaxExceeded(match, now)
                || waiting.isEmpty()
                || waiting.stream().noneMatch(player -> !reviveWaitExpired(player, now));
        if (!timedOut) {
            return;
        }
        finishMatch(match, 2);
        notifyPlayers(match.getId(), "match.ended", Map.of(
                "matchId", match.getId(), "winnerType", 2, "reason", "revive_timeout"));
    }

    private boolean reviveWaitExpired(MatchPlayers player, LocalDateTime now) {
        if (player.getUpdatedAt() == null) {
            return false;
        }
        return java.time.Duration.between(player.getUpdatedAt(), now).toMillis() >= REVIVE_TIMEOUT_MILLIS;
    }

    private boolean revivePhaseMaxExceeded(Matches match, LocalDateTime now) {
        if (match.getUpdatedAt() == null) {
            return false;
        }
        return java.time.Duration.between(match.getUpdatedAt(), now).toMillis() >= REVIVE_MAX_WAIT_MILLIS;
    }

    private int remainingReviveSeconds(Matches match, MatchPlayers player, LocalDateTime now) {
        long idleElapsed = player.getUpdatedAt() == null
                ? 0L
                : Math.max(java.time.Duration.between(player.getUpdatedAt(), now).toMillis(), 0L);
        long maxElapsed = match.getUpdatedAt() == null
                ? 0L
                : Math.max(java.time.Duration.between(match.getUpdatedAt(), now).toMillis(), 0L);
        long idleLeft = Math.max(REVIVE_TIMEOUT_MILLIS - idleElapsed, 0L);
        long maxLeft = Math.max(REVIVE_MAX_WAIT_MILLIS - maxElapsed, 0L);
        return (int) (Math.min(idleLeft, maxLeft) / 1000L);
    }

    @Override
    @Transactional
    public void declineRevive(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        if (value(match.getStatus()) != 1) {
            return;
        }
        MatchPlayers player = requirePlayer(currentUserId, matchId);
        if (value(player.getCurrentHp()) > 0) {
            return;
        }
        player.setReviveStatus(0);
        matchPlayersMapper.updateById(player);
        if (listPlayers(matchId).stream().anyMatch(item -> value(item.getCurrentHp()) <= 0)) {
            finishMatch(match, 2);
            notifyPlayers(matchId, "match.ended", Map.of(
                    "matchId", matchId, "winnerType", 2, "reason", "revive_declined"));
        }
    }

    @Override
    @Transactional
    public MatchReviveResp requestRevive(Long currentUserId, Long matchId, MatchReviveReq request) {
        if (!currentUserId.equals(request.userId())) {
            throw new BusinessException("无权为其他玩家申请复活");
        }
        Matches match = requireMatch(matchId);
        if (value(match.getStatus()) != 1 || (!PLAYER_ACTION.equals(match.getPhase()) && !"REVIVE_WAIT".equals(match.getPhase()))) {
            throw new BusinessException("当前对局不在可复活阶段");
        }
        MatchPlayers player = requirePlayer(currentUserId, matchId);
        if (value(player.getCurrentHp()) > 0) {
            throw new BusinessException("当前玩家未死亡，无需复活");
        }
        if (value(player.getReviveCount()) >= value(player.getReviveLimit())) {
            throw new BusinessException("本局复活次数已用尽");
        }
        List<MatchPlayers> playersBefore = listPlayers(matchId);
        if (teammateAlreadyRevived(playersBefore, currentUserId)) {
            player.setReviveCount(value(player.getReviveCount()) + 1);
            player.setLastReviveAt(LocalDateTime.now());
            player.setReviveStatus(2);
            matchPlayersMapper.updateById(player);
            finishMatch(match, 2);
            notifyPlayers(matchId, "match.ended", Map.of(
                    "matchId", matchId, "winnerType", 2, "reason", "double_revive"));
            return new MatchReviveResp(matchId, currentUserId, value(player.getCurrentHp()), value(player.getCurrentHp()),
                    player.getReviveCount(), player.getReviveStatus(), match.getCurrentRound(), match.getVersion(),
                    player.getLastReviveAt(), "两名玩家都已复活，本局失败");
        }
        int beforeHp = value(player.getCurrentHp());
        int reviveHp = ThreadLocalRandom.current().nextInt(REVIVE_HP_MIN, REVIVE_HP_MAX + 1);
        reviveHp = Math.min(reviveHp, value(player.getMaxHp()));
        player.setCurrentHp(reviveHp);
        player.setPlayerStatus("ACTIVE");
        player.setReviveCount(value(player.getReviveCount()) + 1);
        player.setLastReviveAt(LocalDateTime.now());
        player.setReviveStatus(2);
        matchPlayersMapper.updateById(player);

        List<MatchPlayers> players = listPlayers(matchId);
        if (revivedPlayerCount(players) >= 2) {
            finishMatch(match, 2);
            notifyPlayers(matchId, "match.ended", Map.of(
                    "matchId", matchId, "winnerType", 2, "reason", "double_revive"));
            return new MatchReviveResp(matchId, currentUserId, beforeHp, player.getCurrentHp(),
                    player.getReviveCount(), player.getReviveStatus(), match.getCurrentRound(), match.getVersion(),
                    player.getLastReviveAt(), "两名玩家都已复活，本局失败");
        }
        boolean startedNextRound = false;
        if ("REVIVE_WAIT".equals(match.getPhase()) && hasBossAttackThisRound(match)) {
            finishRoundAndStartNext(match, currentRound(match), players);
            startedNextRound = true;
        } else {
            for (MatchPlayers participant : players) {
                int handCount = countCards(matchId, participant.getUserId(), "HAND");
                if (handCount < INITIAL_HAND_SIZE) {
                    drawCards(matchId, participant.getUserId(), match.getCurrentRound(), INITIAL_HAND_SIZE - handCount);
                }
                participant.setEndedTurn(0);
                if (value(participant.getCurrentHp()) > 0) {
                    participant.setPlayerStatus("ACTIVE");
                    participant.setActionPoints(value(participant.getBaseActionPoints()));
                }
                matchPlayersMapper.updateById(participant);
            }
            if ("REVIVE_WAIT".equals(match.getPhase())) {
                match.setPhase(PLAYER_ACTION);
            }
        }

        MatchReviveLog log = new MatchReviveLog();
        log.setMatchId(matchId);
        MatchRounds round = currentRound(match);
        log.setRoundNo(round == null ? match.getCurrentRound() : round.getRoundNo());
        log.setUserId(currentUserId);
        log.setBeforeHp(beforeHp);
        log.setAfterHp(player.getCurrentHp());
        log.setStatus(1);
        log.setAdPlatform(request.adPlatform() == null || request.adPlatform().isBlank() ? "manual" : request.adPlatform());
        log.setAdRequestId(request.adRequestId());
        log.setAdCallbackRaw(request.adCallbackRaw());
        log.setVerifyStatus(1);
        log.setReviveReason(request.reviveReason());
        matchReviveLogMapper.insert(log);

        try {
            taskService.recordAdWatch(currentUserId);
        } catch (Exception e) {
            logger.warn("Skip ad-watch task progress userId={} matchId={}: {}",
                    currentUserId, matchId, e.getMessage());
        }

        match.setVersion(match.getVersion() + 1);
        matchesMapper.updateById(match);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("matchId", matchId);
        data.put("userId", currentUserId);
        data.put("beforeHp", beforeHp);
        data.put("afterHp", player.getCurrentHp());
        data.put("reviveCount", player.getReviveCount());
        data.put("reviveStatus", player.getReviveStatus());
        data.put("currentRound", match.getCurrentRound());
        data.put("version", match.getVersion());
        data.put("phase", match.getPhase());
        notifyPlayers(matchId, "match.revive.success", data);
        if (startedNextRound && PLAYER_ACTION.equals(match.getPhase())) {
            notifyPlayers(matchId, "round.started", Map.of(
                    "matchId", matchId,
                    "currentRound", match.getCurrentRound(),
                    "phase", match.getPhase(),
                    "version", match.getVersion()));
        }
        userPresenceService.broadcastPresence(currentUserId);
        return new MatchReviveResp(matchId, currentUserId, beforeHp, player.getCurrentHp(), player.getReviveCount(),
                player.getReviveStatus(), match.getCurrentRound(), match.getVersion(), player.getLastReviveAt(), "复活成功");
    }

    @Override
    public MatchDeckResp getMatchDeck(Long currentUserId, Long matchId) {
        requirePlayerAndList(currentUserId, matchId);
        List<MatchCards> cards = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId)
                .eq(MatchCards::getUserId, currentUserId)
                .orderByAsc(MatchCards::getId));
        return new MatchDeckResp(matchId, currentUserId, cards.size(), toCardResponses(cards));
    }

    @Override
    public MatchSettlementResp getMatchSettlement(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        List<MatchPlayers> players = requirePlayerAndList(currentUserId, matchId);
        if (value(match.getStatus()) != 2 || value(match.getWinnerType()) == 0) {
            throw new BusinessException("对局尚未结束，暂时无法查看结算");
        }
        List<MatchActions> unlockActions = matchActionsMapper.selectList(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActionType, "unlock_card"));
        Map<Long, Cards> unlockedByUser = new LinkedHashMap<>();
        for (MatchActions action : unlockActions) {
            if (action.getActorUserId() == null || action.getCardId() == null) {
                continue;
            }
            Cards unlocked = cardsMapper.selectById(action.getCardId());
            if (unlocked != null) {
                unlockedByUser.put(action.getActorUserId(), unlocked);
            }
        }
        List<MatchSettlementResp.PlayerSettlement> settlements = players.stream()
                .sorted(Comparator.comparing(MatchPlayers::getSeatNo))
                .map(player -> toPlayerSettlement(player, resolveMatchUnlock(player.getUserId(), unlockedByUser, match), match.getWinnerType()))
                .toList();
        return new MatchSettlementResp(match.getId(), match.getMatchCode(), match.getWinnerType(),
                value(match.getWinnerType()) == 1, match.getCurrentRound(), match.getDurationSeconds(),
                match.getBossMaxHp(), match.getBossCurrentHp(), settlements);
    }

    private Cards resolveMatchUnlock(Long userId, Map<Long, Cards> unlockedByUser, Matches match) {
        Cards unlocked = userId == null ? null : unlockedByUser.get(userId);
        if (unlocked != null) {
            return unlocked;
        }
        if (userId == null || value(match.getWinnerType()) != 1 || match.getEndedAt() == null) {
            return null;
        }
        List<UserCardPools> rows = userCardPoolsMapper.selectList(Wrappers.<UserCardPools>lambdaQuery()
                .eq(UserCardPools::getUserId, userId)
                .eq(UserCardPools::getUnlockedStatus, 1)
                .ge(UserCardPools::getCreatedAt, match.getEndedAt().minusSeconds(15))
                .le(UserCardPools::getCreatedAt, match.getEndedAt().plusSeconds(90))
                .orderByDesc(UserCardPools::getId)
                .last("LIMIT 1"));
        if (rows == null || rows.isEmpty() || rows.get(0).getCardId() == null) {
            return null;
        }
        return cardsMapper.selectById(rows.get(0).getCardId());
    }

    private MatchSettlementResp.PlayerSettlement toPlayerSettlement(MatchPlayers player, Cards unlocked, Integer winnerType) {
        int winner = value(winnerType);
        return new MatchSettlementResp.PlayerSettlement(
                player.getUserId(), player.getSeatNo(), player.getDeptType(), player.getResultType(),
                player.getMaxHp(), player.getCurrentHp(), player.getDamageDealt(), player.getDamageTaken(),
                player.getHealingDone(), player.getShieldGranted(), player.getCardsPlayedCount(),
                player.getTotalFundsUsed(), rewardExp(winner), rewardMoney(winner),
                unlocked == null ? null : unlocked.getId(),
                unlocked == null ? null : unlocked.getCardName(),
                unlocked == null ? null : unlocked.getImageUrl(),
                unlocked == null ? null : unlocked.getDeptType(),
                unlocked == null ? null : unlocked.getCost(),
                unlocked == null ? null : unlocked.getCardType(),
                unlocked == null ? null : unlocked.getDescription());
    }

    @Override
    @Transactional
    public MatchActionResp playCard(Long currentUserId, Long matchId, PlayCardReq request) {
        Matches match = requireMatch(matchId);
        if (match.getStatus() == null || match.getStatus() != 1 || !PLAYER_ACTION.equals(match.getPhase())) {
            throw new BusinessException("当前对局阶段不允许出牌");
        }
        MatchActions duplicateAction = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActorUserId, currentUserId)
                .like(MatchActions::getExtraData, "\"clientActionId\":\"" + request.clientActionId() + "\"")
                .last("LIMIT 1"));
        if (duplicateAction != null) {
            throw new BusinessException("该出牌请求已处理，请刷新对局状态");
        }
        if (!request.expectedVersion().equals(match.getVersion())) {
            throw new BusinessException("对局状态已更新，请刷新后重试");
        }
        MatchPlayers actor = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId)
                .eq(MatchPlayers::getUserId, currentUserId));
        if (actor == null) {
            throw new BusinessException("无权操作该对局");
        }
        if (actor.getCurrentHp() == null || actor.getCurrentHp() <= 0 || !"ACTIVE".equals(actor.getPlayerStatus())) {
            throw new BusinessException("当前玩家无法出牌");
        }
        if (actor.getEndedTurn() != null && actor.getEndedTurn() == 1) {
            throw new BusinessException("本回合已经结束，不能继续出牌");
        }
        MatchCards instance = matchCardsMapper.selectById(request.cardInstanceId());
        if (instance == null || !matchId.equals(instance.getMatchId()) || !currentUserId.equals(instance.getUserId())
                || !"HAND".equals(instance.getZone())) {
            throw new BusinessException("卡牌不在当前玩家手牌中");
        }
        Cards card = cardsMapper.selectById(instance.getCardId());
        if (card == null || card.getStatus() == null || card.getStatus() != 1) {
            throw new BusinessException("卡牌不存在或已停用");
        }
        if (!canUseCardInCurrentDept(actor.getDeptType(), card.getDeptType())) {
            throw new BusinessException("当前部门不能使用该卡牌");
        }
        int cost = value(card.getCost());
        if (value(actor.getActionPoints()) < cost) {
            throw new BusinessException("员工调用机会不足");
        }

        List<CardEffects> configuredEffects = cardEffectsMapper.selectList(Wrappers.<CardEffects>lambdaQuery()
                .eq(CardEffects::getCardId, card.getId()).orderByAsc(CardEffects::getEffectOrder, CardEffects::getId));
        if (configuredEffects.isEmpty()) {
            throw new BusinessException("该卡牌没有配置结构化效果");
        }
        boolean requiresPlayerTarget = configuredEffects.stream()
                .anyMatch(effect -> "ANY_PLAYER".equals(effect.getEffectScope()));
        MatchPlayers target = null;
        if (requiresPlayerTarget) {
            if (request.targetUserId() == null) {
                throw new BusinessException("该卡牌必须选择玩家目标");
            }
            target = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                    .eq(MatchPlayers::getMatchId, matchId).eq(MatchPlayers::getUserId, request.targetUserId()));
            if (target == null || value(target.getCurrentHp()) <= 0) {
                throw new BusinessException("目标玩家不合法");
            }
        }
        Bullies bully = requireBully(match.getBullyId());
        List<MatchPendingEffects> nextCardMultipliers = listNextCardMultipliers(matchId, currentUserId);
        requireSelfShieldCost(actor, configuredEffects, nextCardFactor(nextCardMultipliers, "ADD_SHIELD"));
        List<CardEffectResp> effectResults = new ArrayList<>();
        int actionBeforeEffect = value(actor.getActionPoints());
        // 先扣费用，再结算立即效果，确保 ADD_ACTION_POINTS（如 Dylan）能真正增加剩余调用机会
        actor.setActionPoints(actionBeforeEffect - cost);
        actor.setTotalFundsUsed(value(actor.getTotalFundsUsed()) + cost);
        actor.setCardsPlayedCount(value(actor.getCardsPlayedCount()) + 1);
        MatchPendingEffects nullify = findHookPending(matchId, currentUserId, "NULLIFY_NEXT_CARD");
        int multiplier = 1;
        if (nullify != null) {
            nullify.setRemainingTriggers(0);
            nullify.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(nullify);
            effectResults.add(new CardEffectResp("NULLIFY_NEXT_CARD", "IMMEDIATE", "PLAYER", currentUserId,
                    1, 0, null, null, false, match.getCurrentRound(), nullify.getId(), null));
        } else {
            applyPendingNextDamage(matchId, currentUserId, configuredEffects);
            applyNextTypedBonus(matchId, currentUserId, "ADD_NEXT_SHIELD", configuredEffects,
                    effect -> "ADD_SHIELD".equals(effect.getEffectType()));
            applyNextTypedBonus(matchId, currentUserId, "ADD_NEXT_HEAL", configuredEffects,
                    effect -> "HEAL_PLAYER".equals(effect.getEffectType()));
            applyNextTypedBonus(matchId, currentUserId, "ADD_NEXT_PIERCE", configuredEffects,
                    effect -> "DAMAGE_BOSS".equals(effect.getEffectType()) && parseIgnoreShield(effect.getExtraData()));
            for (CardEffects effect : configuredEffects) {
                if ("IMMEDIATE".equals(effect.getTriggerTiming())) {
                    applyImmediateEffect(match, bully, actor, target, effect, nextCardMultipliers, effectResults, instance);
                }
            }
            schedulePendingEffects(match, actor, instance, target, configuredEffects, nextCardMultipliers, effectResults);
            multiplier = displayedNextCardMultiplier(nextCardMultipliers, configuredEffects);
            consumeMatchedNextCardMultipliers(nextCardMultipliers, configuredEffects);
            if (configuredEffects.stream().anyMatch(effect -> "ADD_SHIELD".equals(effect.getEffectType()))) {
                MatchPendingEffects zeroShield = findHookPending(matchId, currentUserId, "ZERO_DEFENSE_SHIELD");
                if (zeroShield != null) {
                    zeroShield.setRemainingTriggers(0);
                    zeroShield.setStatus("RESOLVED");
                    matchPendingEffectsMapper.updateById(zeroShield);
                }
            }
        }
        matchPlayersMapper.updateById(actor);
        int damageDealt = 0;
        for (CardEffectResp effect : effectResults) {
            if ("DAMAGE_BOSS".equals(effect.effectType()) && !effect.scheduled() && effect.actualValue() != null) {
                damageDealt += Math.max(effect.actualValue(), 0);
            }
        }
        try {
            taskService.recordBattleAction(currentUserId, card.getDeptType(), 1, damageDealt);
        } catch (Exception e) {
            logger.warn("Skip battle task progress userId={} matchId={}: {}", currentUserId, matchId, e.getMessage());
        }
        instance.setZone("DISCARD");
        instance.setDeckOrder(null);
        instance.setDiscardedRound(match.getCurrentRound());
        instance.setVersion(value(instance.getVersion()) + 1);
        matchCardsMapper.updateById(instance);

        boolean bossDefeated = value(match.getBossCurrentHp()) <= 0;
        boolean playersDown = !bossDefeated && allPlayersDown(match.getId());
        if (bossDefeated) {
            finishMatch(match, 1);
        } else if (playersDown) {
            finishMatch(match, 2);
        }
        final boolean matchEnded = bossDefeated || playersDown;
        match.setVersion(match.getVersion() + 1);
        matchesMapper.updateById(match);

        MatchRounds round = matchRoundsMapper.selectOne(Wrappers.<MatchRounds>lambdaQuery()
                .eq(MatchRounds::getMatchId, matchId)
                .eq(MatchRounds::getRoundNo, match.getCurrentRound()));
        MatchActions action = new MatchActions();
        action.setMatchId(matchId);
        action.setRoundId(round == null ? null : round.getId());
        action.setActorType("player");
        action.setActorUserId(currentUserId);
        action.setActionType("play_card");
        action.setCardId(card.getId());
        action.setTargetUserId(target == null ? null : target.getUserId());
        action.setBeforeValue(actionBeforeEffect);
        action.setAfterValue(actor.getActionPoints());
        action.setDeltaValue(actor.getActionPoints() - actionBeforeEffect);
        action.setExtraData("{\"clientActionId\":\"" + request.clientActionId() + "\",\"cardInstanceId\":"
                + instance.getId() + ",\"effectCount\":" + effectResults.size()
                + ",\"appliedMultiplier\":" + multiplier + "}");
        matchActionsMapper.insert(action);

        MatchActionResp response = new MatchActionResp(matchId, action.getId(), request.clientActionId(), "PLAY_CARD",
                currentUserId, instance.getId(), card.getId(), card.getCardName(), card.getDeptType(),
                resolveResponseTargetType(configuredEffects, requiresPlayerTarget),
                target == null ? null : target.getUserId(),
                actor.getActionPoints(), multiplier, effectResults,
                match.getVersion(), matchEnded, match.getWinnerType());
        notifyAfterCommit(() -> {
            notifyCardPlayed(matchId, response);
            if (matchEnded) {
                notifyMatchEnded(match, response);
            }
        });
        return response;
    }

    private Matches buildMatch(Long roomId, CustomerTypes customer, Bullies bully, List<RoomMembers> members) {
        Matches match = new Matches();
        match.setMatchCode(UUID.randomUUID().toString().replace("-", ""));
        match.setRoomId(roomId);
        match.setCustomerTypeId(customer.getId());
        match.setBullyId(bully.getId());
        match.setBossName(bully.getBullyName());
        match.setBossSatisfactionTarget(0);
        match.setBossInitialSatisfaction(0);
        match.setBossFinalSatisfaction(0);
        match.setStatus(1);
        match.setPhase(PLAYER_ACTION);
        match.setCurrentRound(1);
        BullyCatalog.Pressure pressure = BullyCatalog.pressureForSalesCount(countSalesMembers(members));
        int bossHp = pressure.rollHp();
        match.setBossMaxHp(bossHp);
        match.setBossCurrentHp(bossHp);
        match.setBossBaseAttack(pressure.baseAttack());
        match.setBossCurrentAttack(pressure.baseAttack());
        match.setBossCurrentShield(0);
        match.setBullyRoundData(BullyCatalog.writeRoundState(BullyCatalog.RoundState.empty()));
        match.setWinnerType(0);
        match.setVersion(1L);
        match.setDurationSeconds(0);
        match.setStartedAt(LocalDateTime.now());
        return match;
    }

    private MatchPlayers createPlayer(Long matchId, RoomMembers member) {
        int maxHp = SALES.equals(member.getDeptType()) ? 50 : 75;
        MatchPlayers player = new MatchPlayers();
        player.setMatchId(matchId);
        player.setUserId(member.getUserId());
        player.setSeatNo(member.getSeatNo());
        player.setDeptType(member.getDeptType());
        player.setMaxHp(maxHp);
        player.setCurrentHp(maxHp);
        player.setMinHp(maxHp);
        player.setShield(0);
        player.setBaseActionPoints(3);
        player.setActionPoints(3);
        player.setEndedTurn(0);
        player.setPlayerStatus("ACTIVE");
        player.setInitialConfidence(0);
        player.setFinalConfidence(0);
        player.setInitialFunds(3);
        player.setTotalFundsUsed(0);
        player.setCardsPlayedCount(0);
        player.setDamageDealt(0);
        player.setDamageTaken(0);
        player.setHealingDone(0);
        player.setShieldGranted(0);
        player.setResultType(0);
        player.setReviveCount(0);
        player.setReviveLimit(1);
        player.setReviveStatus(0);
        matchPlayersMapper.insert(player);
        return player;
    }

    private void createDeck(Long matchId, MatchPlayers player) {
        List<Long> cardIds = buildUnlockedDeckCardIds(player.getUserId(), player.getDeptType());
        if (cardIds.isEmpty() || cardIds.size() > DECK_SIZE) {
            throw new BusinessException("牌组数量异常");
        }
        Collections.shuffle(cardIds);
        int handSize = Math.min(INITIAL_HAND_SIZE, cardIds.size());
        List<Long> handCardIds = new ArrayList<>(cardIds.subList(0, handSize));
        List<Long> deckCardIds = new ArrayList<>(cardIds.subList(handSize, cardIds.size()));
        Collections.shuffle(handCardIds);
        Collections.shuffle(deckCardIds);
        int insertIndex = 0;
        for (Long cardId : handCardIds) {
            MatchCards card = new MatchCards();
            card.setMatchId(matchId);
            card.setMatchPlayerId(player.getId());
            card.setUserId(player.getUserId());
            card.setCardId(cardId);
            card.setZone("HAND");
            card.setDeckOrder(null);
            card.setDrawnRound(1);
            card.setVersion(0);
            matchCardsMapper.insert(card);
            insertIndex++;
        }
        for (int index = 0; index < deckCardIds.size(); index++) {
            MatchCards card = new MatchCards();
            card.setMatchId(matchId);
            card.setMatchPlayerId(player.getId());
            card.setUserId(player.getUserId());
            card.setCardId(deckCardIds.get(index));
            card.setZone("DECK");
            card.setDeckOrder(index + 1);
            card.setDrawnRound(null);
            card.setVersion(0);
            matchCardsMapper.insert(card);
            insertIndex++;
        }
        if (insertIndex != cardIds.size()) {
            throw new BusinessException("牌组初始化数量异常");
        }
    }

    /**
     * 牌组 40 张。本部门基础全部各 2 张，已解锁的本部门收藏各 1 张，
     * 公共基础 6 张各 1 张，其余空位给公共收藏各 1 张。都优先最近没上场的。
     * 对面部门不进组。解锁不够 40 张时有多少带多少，不用同一张牌硬凑。
     * 够填满时必须正好 40 张。
     */
    private List<Long> buildUnlockedDeckCardIds(Long userId, String deptType) {
        Set<Long> playable = cardCollectionService.listPlayableCardIds(userId);
        if (playable.isEmpty()) {
            throw new BusinessException("没有已解锁的可用卡牌");
        }
        String ownDept = deptType == null ? "" : deptType.trim().toLowerCase();
        String opponent = SALES.equals(ownDept) ? PURCHASE : PURCHASE.equals(ownDept) ? SALES : null;
        List<Cards> enabled = cardsMapper.selectList(Wrappers.<Cards>lambdaQuery()
                .eq(Cards::getStatus, 1)
                .orderByAsc(Cards::getId));
        List<Cards> coreStarters = new ArrayList<>();
        List<Cards> coreCollectibles = new ArrayList<>();
        List<Cards> sharedStarters = new ArrayList<>();
        List<Cards> sharedCollectibles = new ArrayList<>();
        for (Cards card : enabled) {
            if (!playable.contains(card.getId())) {
                continue;
            }
            String cardDept = card.getDeptType() == null ? "" : card.getDeptType().trim().toLowerCase();
            if (!ownDept.isEmpty() && ownDept.equals(cardDept)) {
                if (isStarterCard(card)) {
                    coreStarters.add(card);
                } else {
                    coreCollectibles.add(card);
                }
            } else if (isSharedDept(cardDept) && (opponent == null || !opponent.equals(cardDept))) {
                if (isStarterCard(card)) {
                    sharedStarters.add(card);
                } else {
                    sharedCollectibles.add(card);
                }
            }
        }
        if (coreStarters.isEmpty() && coreCollectibles.isEmpty() && sharedStarters.isEmpty() && sharedCollectibles.isEmpty()) {
            throw new BusinessException("没有可用于组牌的已解锁卡牌");
        }
        Map<Long, Long> lastSeen = lastSeenCardSeq(userId);
        List<Long> cardIds = new ArrayList<>(DECK_SIZE);
        Set<Long> used = new HashSet<>();
        int starterUnique = coreStarters.size();
        if (starterUnique * DEPT_STARTER_COPIES > DECK_SIZE) {
            starterUnique = DECK_SIZE / DEPT_STARTER_COPIES;
        }
        if (starterUnique > 0) {
            List<Long> starters = pickUniqueWithCopies(coreStarters, starterUnique, DEPT_STARTER_COPIES);
            cardIds.addAll(starters);
            used.addAll(starters);
        }
        cardIds.addAll(takeDistinct(preferUnseen(coreCollectibles, lastSeen), DECK_SIZE - cardIds.size(), used, false));
        int sharedStarterBudget = Math.min(SHARED_STARTER_SLOTS, Math.max(DECK_SIZE - cardIds.size(), 0));
        cardIds.addAll(takeDistinct(preferUnseen(sharedStarters, lastSeen), sharedStarterBudget, used, false));
        cardIds.addAll(takeDistinct(preferUnseen(sharedCollectibles, lastSeen), DECK_SIZE - cardIds.size(), used, false));
        if (cardIds.size() < DECK_SIZE) {
            cardIds.addAll(takeDistinct(preferUnseen(sharedStarters, lastSeen), DECK_SIZE - cardIds.size(), used, false));
        }
        if (cardIds.isEmpty() || cardIds.size() > DECK_SIZE) {
            throw new BusinessException("牌组生成数量异常");
        }
        int available = starterUnique * DEPT_STARTER_COPIES
                + coreCollectibles.size() + sharedCollectibles.size() + sharedStarters.size();
        if (available >= DECK_SIZE && cardIds.size() != DECK_SIZE) {
            throw new BusinessException("已解锁卡牌足够时牌组必须凑满 " + DECK_SIZE + " 张");
        }
        return cardIds;
    }

    private boolean isStarterCard(Cards card) {
        return card.getRequireUnlock() == null || card.getRequireUnlock() == 0;
    }

    private Map<Long, Long> lastSeenCardSeq(Long userId) {
        Map<Long, Long> lastSeen = new HashMap<>();
        if (userId == null) {
            return lastSeen;
        }
        List<MatchCards> recent = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getUserId, userId)
                .orderByDesc(MatchCards::getId)
                .last("LIMIT 400"));
        if (recent == null) {
            return lastSeen;
        }
        for (MatchCards row : recent) {
            if (row.getCardId() == null) {
                continue;
            }
            lastSeen.putIfAbsent(row.getCardId(), row.getId());
        }
        return lastSeen;
    }

    private List<Cards> preferUnseen(List<Cards> pool, Map<Long, Long> lastSeen) {
        List<Cards> copy = new ArrayList<>(pool);
        Collections.shuffle(copy);
        copy.sort(Comparator.comparingLong(card -> {
            Long cardId = card.getId();
            return cardId == null ? 0L : lastSeen.getOrDefault(cardId, 0L);
        }));
        return copy;
    }

    private List<Long> takeDistinct(List<Cards> pool, int count, Set<Long> used, boolean shuffle) {
        if (count <= 0 || pool == null || pool.isEmpty()) {
            return List.of();
        }
        List<Cards> ordered = new ArrayList<>(pool);
        if (shuffle) {
            Collections.shuffle(ordered);
        }
        List<Long> ids = new ArrayList<>(count);
        for (Cards card : ordered) {
            if (ids.size() >= count) {
                break;
            }
            Long cardId = card.getId();
            if (cardId == null || used.contains(cardId)) {
                continue;
            }
            used.add(cardId);
            ids.add(cardId);
        }
        return ids;
    }

    private List<Long> pickUniqueWithCopies(List<Cards> pool, int uniqueCount, int copies) {
        Collections.shuffle(pool);
        List<Long> ids = new ArrayList<>(uniqueCount * copies);
        for (int i = 0; i < uniqueCount; i++) {
            Long cardId = pool.get(i).getId();
            for (int copy = 0; copy < copies; copy++) {
                ids.add(cardId);
            }
        }
        return ids;
    }

    private List<Long> pickUpToCount(List<Cards> pool, int count) {
        Collections.shuffle(pool);
        List<Long> ids = new ArrayList<>(count);
        for (Cards card : pool) {
            if (ids.size() >= count) {
                break;
            }
            ids.add(card.getId());
        }
        int index = 0;
        while (ids.size() < count) {
            ids.add(pool.get(index % pool.size()).getId());
            index++;
        }
        return ids;
    }

    /** 兜底：按 deck_card_configs 固定 20 张 */
    private List<Long> buildConfiguredDeckCardIds(String deptType) {
        List<DeckCardConfigs> configs = deckCardConfigsMapper.selectList(Wrappers.<DeckCardConfigs>lambdaQuery()
                .eq(DeckCardConfigs::getDeptType, deptType)
                .eq(DeckCardConfigs::getStatus, 1)
                .orderByAsc(DeckCardConfigs::getSortNo, DeckCardConfigs::getId));
        int configuredCount = configs.stream().mapToInt(config -> config.getCardCount() == null ? 0 : config.getCardCount()).sum();
        if (configuredCount != DECK_SIZE) {
            throw new BusinessException(deptType + " 部门启用牌组必须正好配置20张牌");
        }
        List<Long> cardIds = new ArrayList<>(DECK_SIZE);
        for (DeckCardConfigs config : configs) {
            for (int i = 0; i < config.getCardCount(); i++) {
                cardIds.add(config.getCardId());
            }
        }
        return cardIds;
    }

    /**
     * 主部门全部启用卡各 2 张，再用其他部门卡牌随机补齐至 20 张。
     * 补齐池排除：本部门、对立部门（销售↔采购）。
     */
    private List<Long> buildCoreDeptDeckCardIds(String coreDept, String excludedOpponentDept, String deptLabel) {
        List<Cards> coreCards = cardsMapper.selectList(Wrappers.<Cards>lambdaQuery()
                .eq(Cards::getDeptType, coreDept)
                .eq(Cards::getStatus, 1)
                .orderByAsc(Cards::getId));
        if (coreCards.isEmpty()) {
            throw new BusinessException(deptLabel + "没有可用卡牌");
        }
        List<Long> cardIds = new ArrayList<>(DECK_SIZE);
        for (Cards card : coreCards) {
            cardIds.add(card.getId());
            cardIds.add(card.getId());
        }
        int remaining = DECK_SIZE - cardIds.size();
        if (remaining < 0) {
            throw new BusinessException(deptLabel + "卡牌数量超过牌组上限20张");
        }
        if (remaining > 0) {
            List<Cards> fillers = cardsMapper.selectList(Wrappers.<Cards>lambdaQuery()
                    .ne(Cards::getDeptType, coreDept)
                    .ne(Cards::getDeptType, excludedOpponentDept)
                    .eq(Cards::getStatus, 1)
                    .orderByAsc(Cards::getId));
            if (fillers.isEmpty()) {
                throw new BusinessException("没有可用于补齐" + deptLabel + "牌组的其他部门卡牌");
            }
            List<Long> fillerPool = fillers.stream().map(Cards::getId).collect(Collectors.toCollection(ArrayList::new));
            Collections.shuffle(fillerPool);
            int index = 0;
            while (remaining > 0) {
                if (index >= fillerPool.size()) {
                    Collections.shuffle(fillerPool);
                    index = 0;
                }
                cardIds.add(fillerPool.get(index++));
                remaining--;
            }
        }
        if (cardIds.size() != DECK_SIZE) {
            throw new BusinessException(deptLabel + "牌组生成数量异常");
        }
        return cardIds;
    }

    private void createFirstRound(Matches match, CustomerTypes customer) {
        MatchRounds round = new MatchRounds();
        round.setMatchId(match.getId());
        round.setRoundNo(1);
        applyBullyRoundSkills(match, listPlayers(match.getId()));
        round.setRoundStatus(0);
        round.setPhase("SELECT_FIRST_PLAYER");
        round.setBossAttack(match.getBossCurrentAttack());
        round.setCustomerTriggered(0);
        round.setCustomerEffectType(customer.getEffectType());
        round.setCustomerEffectValue(customer.getEffectValue());
        round.setBossRageValue(0);
        round.setSatisfactionDelta(0);
        round.setFundsPerPlayer(3);
        round.setStartedAt(LocalDateTime.now());
        matchRoundsMapper.insert(round);
        match.setStatus(1);
        match.setPhase("SELECT_FIRST_PLAYER");
        matchesMapper.updateById(match);
    }

    private void validateReadyMembers(List<RoomMembers> members) {
        if (members.size() != PLAYER_COUNT) {
            throw new BusinessException("房间必须正好有两名玩家");
        }
        if (members.stream().anyMatch(member -> member.getReadyStatus() == null || member.getReadyStatus() != 1)) {
            throw new BusinessException("双方尚未全部准备");
        }
        boolean allHaveDept = members.stream()
                .allMatch(member -> SALES.equals(member.getDeptType()) || PURCHASE.equals(member.getDeptType()));
        if (!allHaveDept) {
            throw new BusinessException("请先选择部门");
        }
    }

    private CustomerTypes customerForMatch(GameRooms room, List<RoomMembers> members) {
        Long first = members.get(0).getUserId();
        Long second = members.size() > 1 ? members.get(1).getUserId() : null;
        if (!tutorialPartners.isPartner(first) && !tutorialPartners.isPartner(second)) {
            gameEditionService.requireSameAudience(first, second);
        }
        if (gameEditionService.isPublic(first)) {
            return gameEditionService.requirePublicCustomer(room.getSelectedCustomerId());
        }
        return pickCustomer(members);
    }

    private boolean internalEditionCustomer(CustomerTypes customer) {
        String edition = customer == null ? null : customer.getEdition();
        return edition == null || edition.isBlank() || GameEdition.INTERNAL.equalsIgnoreCase(edition);
    }

    private CustomerTypes pickCustomer(List<RoomMembers> members) {
        List<CustomerTypes> customers = customerTypesMapper.selectList(Wrappers.<CustomerTypes>lambdaQuery()
                .eq(CustomerTypes::getStatus, 1)
                .orderByAsc(CustomerTypes::getSortNo))
                .stream()
                .filter(this::internalEditionCustomer)
                .toList();
        if (customers.isEmpty()) {
            throw new BusinessException("没有可用的顾客配置");
        }
        boolean highPressure = leaderboardService.teamTouchesDailyTop(
                members.stream().map(RoomMembers::getUserId).toList());
        List<CustomerTypes> pool = highPressure
                ? customers.stream().filter(this::isHighPressureNegativeCustomer).toList()
                : customers;
        if (pool.isEmpty()) {
            if (highPressure) {
                logger.warn("High-pressure negative customer pool empty for users {}",
                        members.stream().map(RoomMembers::getUserId).toList());
                throw new BusinessException("高压顾客池不可用");
            }
            pool = customers;
        }
        pool = CustomerDraw.preferFresh(pool, recentCustomerIds(members));
        int totalWeight = pool.stream()
                .mapToInt(customer -> customerWeight(customer, highPressure))
                .sum();
        if (totalWeight <= 0) {
            return pool.get(0);
        }
        int random = ThreadLocalRandom.current().nextInt(totalWeight);
        for (CustomerTypes customer : pool) {
            random -= customerWeight(customer, highPressure);
            if (random < 0) {
                if (highPressure) {
                    logger.info("High-pressure customer pool picked {} for users {}",
                            customer.getCustomerCode(),
                            members.stream().map(RoomMembers::getUserId).toList());
                }
                return customer;
            }
        }
        return pool.get(0);
    }

    private List<Long> recentCustomerIds(List<RoomMembers> members) {
        try {
            Map<Long, Long> customerByMatch = new HashMap<>();
            for (RoomMembers member : members) {
                Long userId = member.getUserId();
                if (userId == null) {
                    continue;
                }
                List<Matches> rows = matchesMapper.selectList(Wrappers.<Matches>lambdaQuery()
                        .select(Matches::getId, Matches::getCustomerTypeId)
                        .inSql(Matches::getId, "SELECT match_id FROM match_players WHERE user_id = " + userId)
                        .isNotNull(Matches::getCustomerTypeId)
                        .orderByDesc(Matches::getId)
                        .last("LIMIT " + CUSTOMER_LOOKBACK));
                for (Matches row : rows) {
                    if (row.getId() != null && row.getCustomerTypeId() != null) {
                        customerByMatch.putIfAbsent(row.getId(), row.getCustomerTypeId());
                    }
                }
            }
            return customerByMatch.entrySet().stream()
                    .sorted(Map.Entry.<Long, Long>comparingByKey().reversed())
                    .map(Map.Entry::getValue)
                    .toList();
        } catch (RuntimeException ex) {
            logger.warn("Skip recent customer exclusion: {}", ex.getMessage());
            return List.of();
        }
    }

    private boolean isHighPressureNegativeCustomer(CustomerTypes customer) {
        return BullyCatalog.isNegativeCustomer(customer);
    }

    private int customerWeight(CustomerTypes customer, boolean highPressure) {
        if (!highPressure) {
            return Math.max(value(customer.getSelectionWeight()), 0);
        }
        String code = customer.getCustomerCode() == null ? "" : customer.getCustomerCode().trim();
        if (BullyCatalog.CUSTOMER_ANXIOUS.equals(code)
                || BullyCatalog.CUSTOMER_TIMID.equals(code)
                || BullyCatalog.CUSTOMER_HARSH.equals(code)
                || BullyCatalog.CUSTOMER_HOTPOT.equals(code)
                || BullyCatalog.CUSTOMER_JUJUBE.equals(code)
                || BullyCatalog.CUSTOMER_PHONE.equals(code)) {
            return 1;
        }
        return 0;
    }

    private Bullies requireBullyForCustomer(CustomerTypes customer) {
        String bullyCode = BullyCatalog.bullyCodeForCustomer(customer == null ? null : customer.getCustomerCode());
        if (bullyCode != null) {
            Bullies bound = bulliesMapper.selectOne(Wrappers.<Bullies>lambdaQuery()
                    .eq(Bullies::getBullyCode, bullyCode)
                    .eq(Bullies::getStatus, 1)
                    .last("LIMIT 1"));
            if (bound != null) {
                return bound;
            }
        }
        return requireEnabledBully();
    }

    private Bullies requireEnabledBully() {
        Bullies bully = bulliesMapper.selectOne(Wrappers.<Bullies>lambdaQuery()
                .eq(Bullies::getStatus, 1)
                .orderByAsc(Bullies::getId)
                .last("LIMIT 1"));
        if (bully == null) {
            throw new BusinessException("没有可用的霸凌者配置");
        }
        return bully;
    }

    private void bindRoomToMatch(GameRooms room, Long matchId) {
        room.setMatchId(matchId);
        room.setStatus(2);
        gameRoomsMapper.updateById(room);
    }

    private void notifyMatchStarted(Matches match, List<RoomMembers> members) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("matchId", match.getId());
        data.put("matchCode", match.getMatchCode());
        data.put("roomId", match.getRoomId());
        data.put("roundNo", match.getCurrentRound());
        data.put("phase", match.getPhase());
        Map<String, Object> payload = Map.of("type", "match.started", "data", data);
        for (RoomMembers member : members) {
            notificationService.notifyUser(member.getUserId(), payload);
        }
    }

    private void updateFirstPlayerPhase(Matches match, Long firstPlayerUserId, Long chosenByUserId) {
        MatchRounds round = currentRound(match);
        if (round == null) {
            throw new BusinessException("当前回合不存在");
        }
        List<MatchPlayers> players = listPlayers(match.getId());
        Long secondPlayerUserId = players.stream().map(MatchPlayers::getUserId)
                .filter(userId -> !userId.equals(firstPlayerUserId)).findFirst().orElse(null);
        round.setFirstPlayerUserId(firstPlayerUserId);
        round.setChosenByUserId(chosenByUserId);
        round.setPhase("PLAYER_ACTION");
        round.setCustomerTriggered(0);
        round.setCustomerEffectType(null);
        round.setCustomerEffectValue(0);
        round.setStartedAt(LocalDateTime.now());
        matchRoundsMapper.updateById(round);
        match.setPhase("PLAYER_ACTION");
        match.setVersion((match.getVersion() == null ? 0L : match.getVersion()) + 1L);
        matchesMapper.updateById(match);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("matchId", match.getId());
        data.put("roundNo", round.getRoundNo());
        data.put("chosenByUserId", chosenByUserId);
        data.put("firstPlayerUserId", firstPlayerUserId);
        data.put("secondPlayerUserId", secondPlayerUserId);
        data.put("version", match.getVersion());
        data.put("phase", match.getPhase());
        notifyPlayers(match.getId(), "match.first_player.chosen", data);
    }

    private MatchPlayers requirePlayer(Long userId, Long matchId) {
        MatchPlayers player = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId)
                .eq(MatchPlayers::getUserId, userId));
        if (player == null) {
            throw new BusinessException("无权操作该对局");
        }
        return player;
    }

    private void markReconnecting(Matches match, Long userId) {
        MatchPlayers player = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, match.getId())
                .eq(MatchPlayers::getUserId, userId));
        if (player == null || "DEAD".equals(player.getPlayerStatus()) || "LEFT".equals(player.getPlayerStatus())) {
            return;
        }
        if ("RECONNECTING".equals(player.getPlayerStatus())) {
            return;
        }
        LocalDateTime disconnectedAt = LocalDateTime.now();
        matchPlayersMapper.update(null, Wrappers.<MatchPlayers>lambdaUpdate()
                .eq(MatchPlayers::getId, player.getId())
                .set(MatchPlayers::getPlayerStatus, "RECONNECTING")
                .set(MatchPlayers::getUpdatedAt, disconnectedAt));
        if (!KEEP_PHASE_ON_DISCONNECT.contains(match.getPhase())) {
            match.setPhase("RECONNECT_WAIT");
            matchesMapper.updateById(match);
        }
        notifyPlayers(match.getId(), "match.reconnecting", Map.of(
                "matchId", match.getId(),
                "userId", userId,
                "timeoutSeconds", RECONNECT_TIMEOUT_MILLIS / 1000
        ));
    }

    @Override
    @Transactional
    public MatchStateResp reconnect(Long currentUserId, Long matchId) {
        noteReconnectAttempt(currentUserId, matchId);
        applyReconnect(currentUserId, matchId);
        return getMatchState(currentUserId, matchId);
    }

    @Override
    @Transactional
    public void recoverOnlinePlayer(Long userId) {
        if (userId == null) {
            return;
        }
        List<MatchPlayers> rows = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getUserId, userId)
                .eq(MatchPlayers::getPlayerStatus, "RECONNECTING"));
        for (MatchPlayers player : rows) {
            if (player.getMatchId() == null) {
                continue;
            }
            try {
                noteReconnectAttempt(userId, player.getMatchId());
                applyReconnect(userId, player.getMatchId());
            } catch (Exception e) {
                logger.warn("Auto-recover reconnect failed userId={} matchId={}: {}",
                        userId, player.getMatchId(), e.getMessage());
            }
        }
    }

    @Override
    public Long findActiveMatchId(Long userId) {
        if (userId == null) {
            return null;
        }
        List<MatchPlayers> rows = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getUserId, userId)
                .in(MatchPlayers::getPlayerStatus, List.of("ACTIVE", "RECONNECTING", "DEAD"))
                .orderByDesc(MatchPlayers::getUpdatedAt)
                .orderByDesc(MatchPlayers::getId));
        for (MatchPlayers player : rows) {
            if (player.getMatchId() == null) {
                continue;
            }
            Matches match = matchesMapper.selectById(player.getMatchId());
            if (match != null && value(match.getStatus()) == 1
                    && match.getEndedAt() == null && !"FINISHED".equals(match.getPhase())) {
                return match.getId();
            }
        }
        return null;
    }

    private void applyReconnect(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        if (value(match.getStatus()) == 2 || "FINISHED".equals(match.getPhase())) {
            return;
        }
        MatchPlayers player = requirePlayer(currentUserId, matchId);
        if ("LEFT".equals(player.getPlayerStatus())) {
            return;
        }
        if (!"RECONNECTING".equals(player.getPlayerStatus())) {
            return;
        }
        if ("DEAD".equals(player.getPlayerStatus()) || value(player.getCurrentHp()) <= 0) {
            player.setPlayerStatus("DEAD");
        } else {
            player.setPlayerStatus("ACTIVE");
        }
        matchPlayersMapper.updateById(player);
        restoreActionPhaseIfReconnectCleared(match);
        notifyPlayers(matchId, "match.recovered", Map.of(
                "matchId", matchId,
                "userId", currentUserId,
                "phase", match.getPhase()));
        userPresenceService.broadcastPresence(currentUserId);
    }

    private void restoreActionPhaseIfReconnectCleared(Matches match) {
        if (!"RECONNECT_WAIT".equals(match.getPhase())) {
            return;
        }
        boolean stillWaiting = listPlayers(match.getId()).stream().anyMatch(item ->
                "RECONNECTING".equals(item.getPlayerStatus()) && value(item.getCurrentHp()) > 0);
        if (!stillWaiting) {
            match.setPhase(PLAYER_ACTION);
            matchesMapper.updateById(match);
        }
    }

    @Override
    @Transactional
    public MatchFirstPlayerResp chooseFirstPlayer(Long currentUserId, Long matchId, cc.shturl.wa.demo.dto.req.ChooseFirstPlayerReq request) {
        Matches match = requireMatch(matchId);
        if (!Integer.valueOf(1).equals(match.getStatus()) || match.getPhase() == null || !"SELECT_FIRST_PLAYER".equals(match.getPhase())) {
            throw new BusinessException("当前不是选择先手阶段");
        }
        List<MatchPlayers> players = requirePlayerAndList(currentUserId, matchId);
        MatchPlayers host = players.stream().filter(player -> player.getSeatNo() != null && player.getSeatNo() == 1).findFirst()
                .orElseThrow(() -> new BusinessException("房主信息不存在"));
        if (!currentUserId.equals(host.getUserId())) {
            throw new BusinessException("只有房主可以选择先手");
        }
        MatchPlayers firstPlayer = players.stream().filter(player -> request.firstPlayerUserId().equals(player.getUserId()))
                .findFirst().orElseThrow(() -> new BusinessException("先手玩家必须是房间成员"));
        updateFirstPlayerPhase(match, firstPlayer.getUserId(), currentUserId);
        MatchRounds round = currentRound(match);
        Long secondPlayerUserId = players.stream().map(MatchPlayers::getUserId)
                .filter(userId -> !userId.equals(firstPlayer.getUserId())).findFirst().orElse(null);
        return new MatchFirstPlayerResp(matchId, round.getRoundNo(), currentUserId, firstPlayer.getUserId(),
                secondPlayerUserId, match.getVersion(), match.getPhase());
    }

    @Override
    @Transactional
    public void abandon(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        if (value(match.getStatus()) == 2) {
            return;
        }
        MatchPlayers player = requirePlayer(currentUserId, matchId);
        player.setPlayerStatus("LEFT");
        player.setResultType(2);
        matchPlayersMapper.updateById(player);
        // 放弃：记失败并占用当日任务局数，但不发完成/获胜任务奖励
        finishMatch(match, 2, MatchEndKind.FORFEIT);
        notifyPlayers(matchId, "match.ended", Map.of("matchId", matchId, "winnerType", 2, "reason", "abandon"));
        userPresenceService.broadcastPresence(currentUserId);
    }

    @Override
    @Transactional
    public void cancelStuckMatch(Long currentUserId, Long matchId) {
        Matches match = requireMatch(matchId);
        requirePlayer(currentUserId, matchId);
        if (value(match.getStatus()) == 2) {
            return;
        }
        StuckCheck check = evaluateStuck(match);
        if (!check.eligible(false)) {
            throw new BusinessException(check.rejectMessage());
        }
        voidMatch(match, "player_cancel", currentUserId);
        userPresenceService.broadcastPresence(currentUserId);
    }

    @Override
    @Scheduled(
            fixedDelayString = "${app.match.stuck-timeout-check-ms:15000}",
            initialDelayString = "${app.match.stuck-timeout-initial-delay-ms:20000}")
    public void timeoutStuckMatches() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(STUCK_CANCEL_IDLE_MILLIS / 1000);
        List<Matches> live = matchesMapper.selectList(Wrappers.<Matches>lambdaQuery()
                .eq(Matches::getStatus, 1)
                .le(Matches::getUpdatedAt, cutoff));
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (Matches waiting : live) {
            try {
                template.executeWithoutResult(status -> autoVoidIfStuck(waiting.getId()));
            } catch (Exception e) {
                logger.warn("Stuck match void failed matchId={}: {}", waiting.getId(), e.getMessage());
            }
        }
    }

    @Override
    @Transactional
    public void markPlayerDisconnected(Long userId) {
        if (tutorialPartners.isPartner(userId)) {
            return;
        }
        List<MatchPlayers> activePlayers = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getUserId, userId)
                .eq(MatchPlayers::getPlayerStatus, "ACTIVE"));
        for (MatchPlayers player : activePlayers) {
            Matches match = requireMatch(player.getMatchId());
            if (value(match.getStatus()) != 1 || "FINISHED".equals(match.getPhase())) {
                continue;
            }
            markReconnecting(match, userId);
        }
    }

    private List<MatchPlayers> requirePlayerAndList(Long userId, Long matchId) {
        requireMatch(matchId);
        List<MatchPlayers> players = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId));
        if (players.stream().noneMatch(player -> userId.equals(player.getUserId()))) {
            throw new BusinessException("无权查看该对局");
        }
        return players;
    }

    private GameRooms requireRoom(Long roomId) {
        GameRooms room = gameRoomsMapper.selectById(roomId);
        if (room == null) {
            throw new BusinessException("房间不存在");
        }
        return room;
    }

    private Matches requireMatch(Long matchId) {
        Matches match = matchesMapper.selectById(matchId);
        if (match == null) {
            throw new BusinessException("对局不存在");
        }
        return match;
    }

    private MatchPlayerStateResp toPlayerState(MatchPlayers player, List<MatchCards> cards) {
        List<MatchCards> handCards = cards.stream()
                .filter(card -> "HAND".equals(card.getZone()))
                .toList();
        return new MatchPlayerStateResp(player.getUserId(), player.getSeatNo(), player.getDeptType(), player.getMaxHp(),
                player.getCurrentHp(), player.getShield(), player.getActionPoints(), player.getEndedTurn(),
                player.getPlayerStatus(), handCards.size(), countZone(cards, "DECK"), countZone(cards, "DISCARD"),
                toCardResponses(handCards), peekHandOf(player.getMatchId(), player.getUserId()));
    }

    private List<MatchCardResp> peekHandOf(Long matchId, Long userId) {
        if (matchId == null || userId == null) {
            return List.of();
        }
        MatchPendingEffects peek = findHookPending(matchId, userId, "PEEK_NEXT_DRAW");
        if (peek == null) {
            return List.of();
        }
        List<Long> ids = parsePeekInstanceIds(peek.getExtraData());
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, MatchCards> byId = matchCardsMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(MatchCards::getId, Function.identity(), (left, right) -> left));
        List<MatchCards> ordered = new ArrayList<>();
        for (Long id : ids) {
            MatchCards card = byId.get(id);
            if (card != null) {
                ordered.add(card);
            }
        }
        return toCardResponses(ordered);
    }

    private int countZone(List<MatchCards> cards, String zone) {
        return (int) cards.stream().filter(card -> zone.equals(card.getZone())).count();
    }

    private List<MatchCardResp> toCardResponses(List<MatchCards> instances) {
        return toCardResponses(instances, false);
    }

    private List<MatchCardResp> toCardResponses(List<MatchCards> instances, boolean hideDeckContents) {
        if (instances.isEmpty()) {
            return List.of();
        }
        List<MatchCards> visible = hideDeckContents
                ? instances.stream().filter(card -> !"DECK".equals(card.getZone())).toList()
                : instances;
        List<MatchCards> hiddenDeck = hideDeckContents
                ? instances.stream().filter(card -> "DECK".equals(card.getZone())).toList()
                : List.of();
        Map<Long, Cards> templates = visible.isEmpty() ? Map.of()
                : cardsMapper.selectBatchIds(visible.stream().map(MatchCards::getCardId).distinct().toList())
                .stream().collect(Collectors.toMap(Cards::getId, Function.identity()));
        Map<Long, Boolean> requiresTargetByCard = Map.of();
        if (!templates.isEmpty()) {
            List<CardEffects> effectRows = cardEffectsMapper.selectList(Wrappers.<CardEffects>lambdaQuery()
                    .in(CardEffects::getCardId, templates.keySet()));
            requiresTargetByCard = effectRows.stream().collect(Collectors.groupingBy(CardEffects::getCardId,
                    Collectors.collectingAndThen(Collectors.toList(),
                            list -> list.stream().anyMatch(effect -> "ANY_PLAYER".equals(effect.getEffectScope())))));
        }
        Map<Long, Boolean> targetFlags = requiresTargetByCard;
        List<MatchCardResp> result = new ArrayList<>(instances.size());
        for (MatchCards instance : visible) {
            Cards card = templates.get(instance.getCardId());
            result.add(new MatchCardResp(instance.getId(), instance.getCardId(), card == null ? null : card.getCardCode(),
                    card == null ? null : card.getCardName(), card == null ? null : card.getDeptType(),
                    card == null ? null : card.getCost(), card == null ? null : card.getCardType(),
                    card == null ? null : card.getDescription(), card == null ? null : card.getImageUrl(),
                    instance.getZone(), null, instance.getDrawnRound(),
                    card == null ? Boolean.FALSE : targetFlags.getOrDefault(card.getId(), Boolean.FALSE)));
        }
        for (MatchCards instance : hiddenDeck) {
            result.add(new MatchCardResp(instance.getId(), null, null, null, null, null, null, null, null,
                    "DECK", null, instance.getDrawnRound(), Boolean.FALSE));
        }
        return result;
    }

    private CustomerInfoResp toCustomerResp(CustomerTypes customer) {
        Bullies bully = null;
        if (customer != null) {
            String bullyCode = BullyCatalog.bullyCodeForCustomer(customer.getCustomerCode());
            if (bullyCode != null) {
                bully = bulliesMapper.selectOne(Wrappers.<Bullies>lambdaQuery()
                        .eq(Bullies::getBullyCode, bullyCode)
                        .last("LIMIT 1"));
            }
        }
        return toCustomerResp(customer, bully);
    }

    private CustomerInfoResp toCustomerResp(CustomerTypes customer, Bullies bully) {
        if (customer == null) {
            return null;
        }
        return BullyCatalog.toCustomerResp(customer, bully);
    }

    private boolean canUseCardInCurrentDept(String actorDept, String cardDept) {
        String actor = actorDept == null ? "" : actorDept.trim().toLowerCase();
        String card = cardDept == null ? "" : cardDept.trim().toLowerCase();
        if (card.isEmpty()) {
            return false;
        }
        if (isSharedDept(card)) {
            return true;
        }
        return card.equals(actor);
    }

    private boolean isSharedDept(String cardDept) {
        String card = cardDept == null ? "" : cardDept.trim().toLowerCase();
        return !card.isEmpty() && !SALES.equals(card) && !PURCHASE.equals(card);
    }

    private void applyNextTypedBonus(Long matchId, Long userId, String pendingType, List<CardEffects> effects,
                                     java.util.function.Predicate<CardEffects> match) {
        MatchPendingEffects bonus = matchPendingEffectsMapper.selectOne(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId).eq(MatchPendingEffects::getSourceUserId, userId)
                .eq(MatchPendingEffects::getEffectType, pendingType)
                .eq(MatchPendingEffects::getStatus, "PENDING").orderByAsc(MatchPendingEffects::getId).last("LIMIT 1"));
        if (bonus == null) {
            return;
        }
        int extra = Math.max(value(bonus.getEffectValue()), 0);
        boolean hit = false;
        for (CardEffects effect : effects) {
            if (match.test(effect)) {
                effect.setValue(value(effect.getValue()) + extra);
                hit = true;
                break;
            }
        }
        if (!hit) {
            return;
        }
        bonus.setRemainingTriggers(0);
        bonus.setStatus("RESOLVED");
        matchPendingEffectsMapper.updateById(bonus);
    }

    private List<MatchPendingEffects> listNextCardMultipliers(Long matchId, Long userId) {
        return matchPendingEffectsMapper.selectList(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId).eq(MatchPendingEffects::getSourceUserId, userId)
                .eq(MatchPendingEffects::getEffectType, "MULTIPLY_NEXT_CARD")
                .eq(MatchPendingEffects::getStatus, "PENDING").orderByAsc(MatchPendingEffects::getId));
    }

    private void replacePendingNextCardMultipliers(Long matchId, Long userId, Set<String> incomingTypes) {
        List<MatchPendingEffects> existing = listNextCardMultipliers(matchId, userId);
        for (MatchPendingEffects pending : existing) {
            if (!NextCardMultiplierRules.replaces(incomingTypes, NextCardMultiplierRules.effectTypes(pending.getExtraData()))) {
                continue;
            }
            pending.setRemainingTriggers(0);
            pending.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(pending);
        }
    }

    private int nextCardFactor(List<MatchPendingEffects> pendings, String effectType) {
        int factor = 1;
        if (pendings == null || effectType == null) {
            return factor;
        }
        for (MatchPendingEffects pending : pendings) {
            if (NextCardMultiplierRules.covers(NextCardMultiplierRules.effectTypes(pending.getExtraData()), effectType)) {
                factor *= Math.max(value(pending.getEffectValue()), 1);
            }
        }
        return Math.max(factor, 1);
    }

    private int displayedNextCardMultiplier(List<MatchPendingEffects> pendings, List<CardEffects> effects) {
        int shown = 1;
        for (CardEffects effect : effects) {
            if ("MULTIPLY_NEXT_CARD".equals(effect.getEffectType())) {
                continue;
            }
            shown = Math.max(shown, nextCardFactor(pendings, effect.getEffectType()));
        }
        return shown;
    }

    private void applyPendingNextDamage(Long matchId, Long userId, List<CardEffects> effects) {
        MatchPendingEffects bonus = matchPendingEffectsMapper.selectOne(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId)
                .eq(MatchPendingEffects::getSourceUserId, userId)
                .eq(MatchPendingEffects::getEffectType, "ADD_NEXT_DAMAGE")
                .eq(MatchPendingEffects::getStatus, "PENDING")
                .orderByAsc(MatchPendingEffects::getId)
                .last("LIMIT 1"));
        if (bonus == null) {
            return;
        }
        Set<String> types = NextCardMultiplierRules.bonusTypes(bonus.getExtraData());
        if (!types.isEmpty() && !types.contains("DAMAGE_BOSS")) {
            return;
        }
        int extra = Math.max(value(bonus.getEffectValue()), 0);
        boolean hit = false;
        for (CardEffects effect : effects) {
            if (!"DAMAGE_BOSS".equals(effect.getEffectType())) {
                continue;
            }
            effect.setValue(value(effect.getValue()) + extra);
            hit = true;
            break;
        }
        if (!hit) {
            return;
        }
        bonus.setRemainingTriggers(0);
        bonus.setStatus("RESOLVED");
        matchPendingEffectsMapper.updateById(bonus);
    }

    private void consumeMatchedNextCardMultipliers(List<MatchPendingEffects> pendings, List<CardEffects> effects) {
        for (MatchPendingEffects pending : pendings) {
            Set<String> types = NextCardMultiplierRules.effectTypes(pending.getExtraData());
            boolean matched = effects.stream().anyMatch(effect ->
                    !"MULTIPLY_NEXT_CARD".equals(effect.getEffectType())
                            && NextCardMultiplierRules.covers(types, effect.getEffectType()));
            if (!matched) {
                continue;
            }
            pending.setRemainingTriggers(0);
            pending.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(pending);
        }
    }

    private void applyImmediateEffect(Matches match, @SuppressWarnings("unused") Bullies bully, MatchPlayers actor, MatchPlayers target, CardEffects effect,
                                      List<MatchPendingEffects> nextCardMultipliers, List<CardEffectResp> results, MatchCards instance) {
        int rawValue = value(effect.getValue());
        int baseValue = "ADD_SHIELD".equals(effect.getEffectType()) ? rawValue : Math.max(rawValue, 0);
        int typeMult = nextCardFactor(nextCardMultipliers, effect.getEffectType());
        int actualValue = applyTriggerChance(effect.getExtraData(), baseValue * typeMult);
        switch (effect.getEffectType()) {
            case "DAMAGE_BOSS" -> {
                actualValue = applyTurnDamageModifiers(match.getId(), actualValue);
                int at = results.size();
                BossHit hit = dealBossHp(match, actor, actualValue, parseIgnoreShield(effect.getExtraData()),
                        BossDmgKind.CARD, results);
                results.add(at, bossHitResult(effect, "BOSS", null, baseValue, actualValue, hit, match.getCurrentRound()));
            }
            case "REDUCE_BOSS_ATTACK" -> {
                int beforeValue = value(match.getBossCurrentAttack());
                int afterValue = Math.max(0, beforeValue - actualValue);
                match.setBossCurrentAttack(afterValue);
                results.add(effectResult(effect, "BOSS", null, baseValue, beforeValue - afterValue,
                        beforeValue, afterValue, match.getCurrentRound()));
            }
            case "DRAW_CARDS" -> {
                for (MatchPlayers recipient : resolveEffectTargets(match.getId(), actor, target, effect)) {
                    int beforeValue = countCards(match.getId(), recipient.getUserId(), "HAND");
                    int drawn = drawCards(match.getId(), recipient.getUserId(), match.getCurrentRound(), actualValue);
                    int afterValue = beforeValue + drawn;
                    results.add(effectResult(effect, resultTargetType(effect), recipient.getUserId(), baseValue, drawn,
                            beforeValue, afterValue, match.getCurrentRound()));
                }
            }
            case "HEAL_PLAYER" -> {
                for (MatchPlayers recipient : resolveEffectTargets(match.getId(), actor, target, effect)) {
                    int beforeValue = value(recipient.getCurrentHp());
                    int afterValue = Math.min(value(recipient.getMaxHp()), beforeValue + actualValue);
                    recipient.setCurrentHp(afterValue);
                    actor.setHealingDone(value(actor.getHealingDone()) + afterValue - beforeValue);
                    persistPlayerIfNotActor(actor, recipient);
                    results.add(effectResult(effect, resultTargetType(effect), recipient.getUserId(), baseValue,
                            afterValue - beforeValue, beforeValue, afterValue, match.getCurrentRound()));
                }
            }
            case "ADD_SHIELD" -> {
                int shieldGrant = findHookPending(match.getId(), actor.getUserId(), "ZERO_DEFENSE_SHIELD") != null
                        ? 0 : actualValue;
                for (MatchPlayers recipient : resolveEffectTargets(match.getId(), actor, target, effect)) {
                    int gained = applyTurnShieldModifiers(match.getId(), recipient.getUserId(), shieldGrant);
                    int beforeValue = value(recipient.getShield());
                    int afterValue = Math.max(0, beforeValue + gained);
                    int applied = afterValue - beforeValue;
                    recipient.setShield(afterValue);
                    if (applied > 0) {
                        actor.setShieldGranted(value(actor.getShieldGranted()) + applied);
                    }
                    persistPlayerIfNotActor(actor, recipient);
                    results.add(effectResult(effect, resultTargetType(effect), recipient.getUserId(), baseValue,
                            applied, beforeValue, afterValue, match.getCurrentRound()));
                }
            }
            case "ADD_ACTION_POINTS" -> {
                for (MatchPlayers recipient : resolveEffectTargets(match.getId(), actor, target, effect)) {
                    int beforeValue = value(recipient.getActionPoints());
                    int afterValue = beforeValue + actualValue;
                    recipient.setActionPoints(afterValue);
                    persistPlayerIfNotActor(actor, recipient);
                    results.add(effectResult(effect, resultTargetType(effect), recipient.getUserId(), baseValue,
                            actualValue, beforeValue, afterValue, match.getCurrentRound()));
                }
            }
            case "DAMAGE_PLAYER" -> {
                for (MatchPlayers recipient : resolveEffectTargets(match.getId(), actor, target, effect)) {
                    int beforeValue = value(recipient.getCurrentHp());
                    int afterValue = applyPlayerHpLoss(recipient, actualValue);
                    persistPlayerIfNotActor(actor, recipient);
                    results.add(effectResult(effect, resultTargetType(effect), recipient.getUserId(), baseValue,
                            beforeValue - afterValue, beforeValue, afterValue, match.getCurrentRound()));
                }
            }
            case "INCREASE_BOSS_ATTACK" -> {
                int beforeValue = value(match.getBossCurrentAttack());
                int afterValue = beforeValue + actualValue;
                match.setBossCurrentAttack(afterValue);
                results.add(effectResult(effect, "BOSS", null, baseValue, actualValue,
                        beforeValue, afterValue, match.getCurrentRound()));
            }
            case "HEAL_BOSS" -> {
                int beforeValue = value(match.getBossCurrentHp());
                int afterValue = Math.min(value(match.getBossMaxHp()), beforeValue + actualValue);
                match.setBossCurrentHp(afterValue);
                results.add(effectResult(effect, "BOSS", null, baseValue, afterValue - beforeValue,
                        beforeValue, afterValue, match.getCurrentRound()));
            }
            case "GUARD_ALLY" -> {
                MatchPlayers ward = findOtherLivingPlayer(match.getId(), actor);
                if (ward == null) {
                    results.add(effectResult(effect, "PLAYER", actor.getUserId(), 1, 0, 0, 0, match.getCurrentRound()));
                    break;
                }
                MatchPendingEffects pending = new MatchPendingEffects();
                pending.setMatchId(match.getId());
                pending.setMatchPlayerId(actor.getId());
                pending.setSourceUserId(actor.getUserId());
                pending.setSourceCardInstanceId(instance == null ? null : instance.getId());
                pending.setEffectType("GUARD_ALLY");
                pending.setTargetType("PLAYER");
                pending.setTargetUserId(ward.getUserId());
                pending.setEffectValue(1);
                pending.setTriggerRound(match.getCurrentRound());
                pending.setRemainingTriggers(Math.max(value(effect.getRemainingTriggers()), 1));
                pending.setStatus("PENDING");
                pending.setExtraData(effect.getExtraData());
                matchPendingEffectsMapper.insert(pending);
                results.add(new CardEffectResp("GUARD_ALLY", "IMMEDIATE", "PLAYER", ward.getUserId(),
                        1, 1, null, null, true, match.getCurrentRound(), pending.getId(), effect.getExtraData()));
            }
            case "CHASE_ALLY_ATTACK", "ON_BOSS_HP_LOSS", "COUNTER_ON_HIT", "DODGE_NEXT_HIT",
                 "ADD_TURN_DAMAGE", "MULTIPLY_TURN_DAMAGE", "MULTIPLY_TURN_SHIELD" -> {
                int hookFactor = nextCardFactor(nextCardMultipliers, effect.getEffectType());
                MatchPendingEffects pending = insertHookPending(match, actor, instance, effect, hookFactor);
                results.add(new CardEffectResp(effect.getEffectType(), "IMMEDIATE",
                        "SELF".equals(effect.getEffectScope()) ? "PLAYER" : "BOSS",
                        actor.getUserId(), value(effect.getValue()), value(effect.getValue()) * hookFactor,
                        null, null, true, match.getCurrentRound(), pending.getId(), effect.getExtraData()));
            }
            case "MULTIPLY_CURRENT_SHIELD" -> {
                int beforeValue = value(actor.getShield());
                int afterValue = beforeValue <= 0 ? 0 : beforeValue * Math.max(actualValue, 1);
                actor.setShield(afterValue);
                results.add(effectResult(effect, "PLAYER", actor.getUserId(), beforeValue, afterValue - beforeValue,
                        beforeValue, afterValue, match.getCurrentRound()));
            }
            case "PEEK_NEXT_DRAW" -> {
                int count = Math.max(actualValue, 1);
                String peekJson = pinNextDrawCards(match.getId(), actor.getUserId(), instance, effect, count);
                results.add(new CardEffectResp("PEEK_NEXT_DRAW", "IMMEDIATE", "PLAYER", actor.getUserId(),
                        count, count, null, null, true, match.getCurrentRound(), null, peekJson));
            }
            case "CLEAR_BOSS_SHIELD" -> {
                int beforeValue = value(match.getBossCurrentShield());
                match.setBossCurrentShield(0);
                results.add(effectResult(effect, "BOSS", null, beforeValue, beforeValue,
                        beforeValue, 0, match.getCurrentRound()));
            }
            case "SKIP_CUSTOMER_EFFECT" -> {
                int remaining = Math.max(value(effect.getRemainingTriggers()), Math.max(actualValue, 1));
                MatchRounds round = currentRound(match);
                int beforeTriggered = round == null ? 0 : value(round.getCustomerTriggered());
                if (round != null && beforeTriggered == 1) {
                    revertCustomerEffectThisRound(match, round, listPlayers(match.getId()), actor);
                    round.setCustomerTriggered(0);
                    matchRoundsMapper.updateById(round);
                    remaining = Math.max(remaining - 1, 0);
                }
                MatchPendingEffects pending = remaining > 0
                        ? insertSkipHook(match, actor, instance, "SKIP_CUSTOMER_EFFECT", remaining, effect.getExtraData())
                        : null;
                results.add(new CardEffectResp("SKIP_CUSTOMER_EFFECT", "IMMEDIATE", "BOSS", null,
                        value(effect.getValue()), remaining, beforeTriggered, 0, pending != null,
                        match.getCurrentRound(), pending == null ? null : pending.getId(), effect.getExtraData()));
            }
            case "SKIP_BULLY_ATTACK" -> {
                int remaining = Math.max(value(effect.getRemainingTriggers()), Math.max(actualValue, 1));
                MatchPendingEffects pending = insertSkipHook(match, actor, instance, "SKIP_BULLY_ATTACK", remaining,
                        effect.getExtraData());
                results.add(new CardEffectResp("SKIP_BULLY_ATTACK", "IMMEDIATE", "BOSS", null,
                        remaining, remaining, 0, remaining, true, match.getCurrentRound(),
                        pending.getId(), effect.getExtraData()));
            }
            case "CONVERT_SHIELD_TO_DAMAGE" -> {
                int shieldBefore = value(actor.getShield());
                actor.setShield(0);
                if (shieldBefore > 0) {
                    results.add(new CardEffectResp("ADD_SHIELD", "IMMEDIATE", "PLAYER", actor.getUserId(),
                            shieldBefore, -shieldBefore, shieldBefore, 0, false, match.getCurrentRound(),
                            null, effect.getExtraData()));
                }
                int at = results.size();
                BossHit hit = dealBossHp(match, actor, shieldBefore, true, BossDmgKind.CONVERT, results);
                results.add(at, bossHitResult(effect, "BOSS", null, shieldBefore, hit.hpLoss(), hit,
                        match.getCurrentRound()));
            }
            default -> throw new BusinessException("不支持的立即效果类型：" + effect.getEffectType());
        }
    }

    private int applyTriggerChance(String extraData, int actualValue) {
        int chance = parseExtraChance(extraData);
        if (chance >= 100) {
            return actualValue;
        }
        if (chance <= 0 || ThreadLocalRandom.current().nextInt(100) >= chance) {
            return 0;
        }
        return actualValue;
    }

    private int parseExtraChance(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            return 100;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"chance\"\\s*:\\s*(\\d+)").matcher(extraData);
        if (!matcher.find()) {
            return 100;
        }
        try {
            return Math.min(100, Math.max(0, Integer.parseInt(matcher.group(1))));
        } catch (NumberFormatException ignored) {
            return 100;
        }
    }

    private boolean parseIgnoreShield(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            return false;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"ignoreShield\"\\s*:\\s*(true|false)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(extraData);
        return matcher.find() && "true".equalsIgnoreCase(matcher.group(1));
    }

    private int applyTurnDamageModifiers(Long matchId, int amount) {
        int damage = Math.max(amount, 0);
        if (damage <= 0) {
            return 0;
        }
        // 「本回合所有攻击」算上双方本回合打出的每一段，不限出牌者自己。未命中不加。
        for (MatchPendingEffects add : listHookPendings(matchId, "ADD_TURN_DAMAGE")) {
            damage += Math.max(value(add.getEffectValue()), 0);
        }
        for (MatchPendingEffects mul : listHookPendings(matchId, "MULTIPLY_TURN_DAMAGE")) {
            damage *= Math.max(value(mul.getEffectValue()), 1);
        }
        return damage;
    }

    private int applyTurnShieldModifiers(Long matchId, Long userId, int amount) {
        if (amount <= 0) {
            return amount;
        }
        MatchPendingEffects mul = findHookPending(matchId, userId, "MULTIPLY_TURN_SHIELD");
        if (mul != null) {
            return amount * Math.max(value(mul.getEffectValue()), 1);
        }
        return amount;
    }

    private String pinNextDrawCards(Long matchId, Long userId, MatchCards source, CardEffects effect, int count) {
        List<MatchPendingEffects> old = matchPendingEffectsMapper.selectList(
                Wrappers.<MatchPendingEffects>lambdaQuery()
                        .eq(MatchPendingEffects::getMatchId, matchId)
                        .eq(MatchPendingEffects::getSourceUserId, userId)
                        .eq(MatchPendingEffects::getEffectType, "PEEK_NEXT_DRAW")
                        .eq(MatchPendingEffects::getStatus, "PENDING"));
        for (MatchPendingEffects pending : old) {
            pending.setRemainingTriggers(0);
            pending.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(pending);
        }
        List<MatchCards> deck = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId)
                .eq(MatchCards::getUserId, userId)
                .eq(MatchCards::getZone, "DECK"));
        Collections.shuffle(deck);
        List<MatchCards> picked = new ArrayList<>();
        int fromDeck = Math.min(count, deck.size());
        picked.addAll(deck.subList(0, fromDeck));
        if (picked.size() < count) {
            List<MatchCards> discard = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                    .eq(MatchCards::getMatchId, matchId)
                    .eq(MatchCards::getUserId, userId)
                    .eq(MatchCards::getZone, "DISCARD"));
            Collections.shuffle(discard);
            int need = count - picked.size();
            picked.addAll(discard.subList(0, Math.min(need, discard.size())));
        }
        StringBuilder json = new StringBuilder("{\"peekCards\":[");
        boolean wrote = false;
        for (int i = 0; i < picked.size(); i++) {
            MatchCards card = picked.get(i);
            if ("DECK".equals(card.getZone())) {
                card.setDeckOrder(i + 1);
                card.setVersion(value(card.getVersion()) + 1);
                matchCardsMapper.updateById(card);
            }
            if (wrote) {
                json.append(',');
            }
            wrote = true;
            Cards def = cardsMapper.selectById(card.getCardId());
            json.append("{\"instanceId\":").append(card.getId())
                    .append(",\"cardId\":").append(card.getCardId())
                    .append(",\"cardCode\":\"").append(jsonEscape(def == null ? null : def.getCardCode())).append('"')
                    .append(",\"cardName\":\"").append(jsonEscape(def == null ? null : def.getCardName())).append('"')
                    .append(",\"deptType\":\"").append(jsonEscape(def == null ? null : def.getDeptType())).append('"')
                    .append(",\"cost\":").append(def == null || def.getCost() == null ? 0 : def.getCost())
                    .append(",\"cardType\":\"").append(jsonEscape(def == null ? null : def.getCardType())).append('"')
                    .append(",\"description\":\"").append(jsonEscape(def == null ? null : def.getDescription())).append('"')
                    .append(",\"imageUrl\":\"").append(jsonEscape(def == null ? null : def.getImageUrl())).append("\"}");
        }
        json.append("]}");
        MatchPendingEffects pending = new MatchPendingEffects();
        pending.setMatchId(matchId);
        pending.setMatchPlayerId(source == null ? null : source.getMatchPlayerId());
        pending.setSourceUserId(userId);
        pending.setSourceCardInstanceId(source == null ? null : source.getId());
        pending.setEffectType("PEEK_NEXT_DRAW");
        pending.setTargetType("PLAYER");
        pending.setTargetUserId(userId);
        pending.setEffectValue(picked.size());
        pending.setTriggerRound(0);
        pending.setRemainingTriggers(1);
        pending.setStatus("PENDING");
        pending.setExtraData(json.toString());
        matchPendingEffectsMapper.insert(pending);
        return json.toString();
    }

    private String jsonEscape(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "\\n");
    }

    private List<Long> parsePeekInstanceIds(String extraData) {
        List<Long> ids = new ArrayList<>();
        if (extraData == null || extraData.isBlank()) {
            return ids;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"instanceId\"\\s*:\\s*(\\d+)").matcher(extraData);
        while (matcher.find()) {
            ids.add(Long.parseLong(matcher.group(1)));
        }
        return ids;
    }

    private int drawReservedPeekCards(Long matchId, Long userId, int roundNo, int count) {
        MatchPendingEffects peek = findHookPending(matchId, userId, "PEEK_NEXT_DRAW");
        if (peek == null || count <= 0) {
            return 0;
        }
        List<Long> ids = parsePeekInstanceIds(peek.getExtraData());
        int drawn = 0;
        for (Long id : ids) {
            if (drawn >= count) {
                break;
            }
            MatchCards card = matchCardsMapper.selectById(id);
            if (card == null || !matchId.equals(card.getMatchId()) || !userId.equals(card.getUserId())) {
                continue;
            }
            if (!"DECK".equals(card.getZone()) && !"DISCARD".equals(card.getZone())) {
                continue;
            }
            card.setZone("HAND");
            card.setDeckOrder(null);
            card.setDrawnRound(roundNo);
            card.setVersion(value(card.getVersion()) + 1);
            matchCardsMapper.updateById(card);
            drawn++;
        }
        peek.setRemainingTriggers(0);
        peek.setStatus("RESOLVED");
        matchPendingEffectsMapper.updateById(peek);
        return drawn;
    }

    private void requireSelfShieldCost(MatchPlayers actor, List<CardEffects> effects, int multiplier) {
        int needed = 0;
        int factor = Math.max(multiplier, 1);
        for (CardEffects effect : effects) {
            if (!"IMMEDIATE".equals(effect.getTriggerTiming()) || !"ADD_SHIELD".equals(effect.getEffectType())) {
                continue;
            }
            String scope = effect.getEffectScope();
            if (!"SELF".equals(scope) && !"ALL_PLAYERS".equals(scope)) {
                continue;
            }
            int delta = value(effect.getValue()) * factor;
            if (delta < 0) {
                needed = Math.max(needed, -delta);
            }
        }
        if (needed > 0 && value(actor.getShield()) < needed) {
            throw new BusinessException("自身没有足够防御，无法使用该卡牌");
        }
    }

    private void requireEffectTarget(MatchPlayers target) {
        if (target == null) {
            throw new BusinessException("卡牌效果缺少合法玩家目标");
        }
    }

    private String resolveResponseTargetType(List<CardEffects> effects, boolean requiresPlayerTarget) {
        if (requiresPlayerTarget) {
            return "PLAYER";
        }
        if (effects.stream().anyMatch(effect -> "ALL_PLAYERS".equals(effect.getEffectScope()))) {
            return "ALL_PLAYERS";
        }
        boolean hasSelf = effects.stream().anyMatch(effect -> "SELF".equals(effect.getEffectScope()));
        boolean hasBoss = effects.stream().anyMatch(effect -> "BOSS".equals(effect.getEffectScope())
                || "DAMAGE_BOSS".equals(effect.getEffectType())
                || "REDUCE_BOSS_ATTACK".equals(effect.getEffectType())
                || "INCREASE_BOSS_ATTACK".equals(effect.getEffectType())
                || "HEAL_BOSS".equals(effect.getEffectType()));
        if (hasSelf && !hasBoss) {
            return "SELF";
        }
        return "BOSS";
    }

    private String resultTargetType(CardEffects effect) {
        return "ALL_PLAYERS".equals(effect.getEffectScope()) ? "ALL_PLAYERS" : "PLAYER";
    }

    private CardEffectResp effectResult(CardEffects effect, String targetType, Long targetUserId, int baseValue,
                                        int actualValue, int beforeValue, int afterValue, Integer triggerRound) {
        return new CardEffectResp(effect.getEffectType(), effect.getTriggerTiming(), targetType, targetUserId,
                baseValue, actualValue, beforeValue, afterValue, false, triggerRound, null, effect.getExtraData());
    }

    private CardEffectResp bossHitResult(CardEffects effect, String targetType, Long targetUserId, int baseValue,
                                         int actualValue, BossHit hit, Integer triggerRound) {
        return new CardEffectResp(effect.getEffectType(), effect.getTriggerTiming(), targetType, targetUserId,
                baseValue, actualValue, hit.hpBefore(), hit.hpAfter(), false, triggerRound, null,
                withBossHitExtra(effect.getExtraData(), hit));
    }

    private String withBossHitExtra(String extra, BossHit hit) {
        String fields = "\"shieldAbsorbed\":" + hit.shieldAbsorbed() + ",\"hpLoss\":" + hit.hpLoss();
        if (extra == null || extra.isBlank()) {
            return "{" + fields + "}";
        }
        String trimmed = extra.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            if (trimmed.length() <= 2) {
                return "{" + fields + "}";
            }
            return trimmed.substring(0, trimmed.length() - 1) + "," + fields + "}";
        }
        return "{" + fields + "}";
    }

    private List<MatchPlayers> resolveEffectTargets(Long matchId, MatchPlayers actor, MatchPlayers selected, CardEffects effect) {
        String scope = effect.getEffectScope();
        if ("ALL_PLAYERS".equals(scope)) {
            List<MatchPlayers> targets = new ArrayList<>();
            for (MatchPlayers player : listPlayers(matchId)) {
                if (value(player.getCurrentHp()) <= 0) {
                    continue;
                }
                targets.add(player.getId().equals(actor.getId()) ? actor : player);
            }
            return targets;
        }
        if ("OTHER_PLAYER".equals(scope) || "TEAMMATE".equals(scope)) {
            MatchPlayers other = findOtherLivingPlayer(matchId, actor);
            return other == null ? List.of() : List.of(other);
        }
        if ("SELF".equals(scope) || selected == null) {
            if ("ANY_PLAYER".equals(scope)) {
                requireEffectTarget(null);
            }
            return List.of(actor);
        }
        requireEffectTarget(selected);
        return List.of(selected.getId().equals(actor.getId()) ? actor : selected);
    }

    private void persistPlayerIfNotActor(MatchPlayers actor, MatchPlayers player) {
        if (player != null && !actor.getId().equals(player.getId())) {
            matchPlayersMapper.updateById(player);
        }
    }

    private int applyPlayerHpLoss(MatchPlayers player, int amount) {
        int before = value(player.getCurrentHp());
        int after = Math.max(0, before - Math.max(amount, 0));
        player.setCurrentHp(after);
        player.setDamageTaken(value(player.getDamageTaken()) + before - after);
        noteMinHp(player);
        if (after <= 0) {
            player.setPlayerStatus("DEAD");
            player.setReviveStatus(1);
        }
        return after;
    }

    private void noteMinHp(MatchPlayers player) {
        int hp = value(player.getCurrentHp());
        Integer recorded = player.getMinHp();
        if (recorded == null || hp < recorded) {
            player.setMinHp(hp);
        }
    }

    private void noteHighPressure(Long matchId, List<RoomMembers> members) {
        if (matchId == null || members == null || members.isEmpty()) {
            return;
        }
        if (!leaderboardService.teamTouchesDailyTop(members.stream().map(RoomMembers::getUserId).toList())) {
            return;
        }
        Long existing = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActionType, "high_pressure"));
        if (existing != null && existing > 0) {
            return;
        }
        MatchActions action = new MatchActions();
        action.setMatchId(matchId);
        action.setActorType("system");
        action.setActionType("high_pressure");
        matchActionsMapper.insert(action);
    }

    private boolean bothPlayersHitDangerHp(List<MatchPlayers> players) {
        if (players == null || players.size() < 2) {
            return false;
        }
        for (MatchPlayers player : players) {
            int lowest = player.getMinHp() != null ? player.getMinHp() : value(player.getCurrentHp());
            if (lowest > 5) {
                return false;
            }
        }
        return true;
    }

    private boolean allPlayersDown(Long matchId) {
        List<MatchPlayers> players = listPlayers(matchId);
        if (players.isEmpty()) {
            return false;
        }
        for (MatchPlayers player : players) {
            if (value(player.getCurrentHp()) > 0) {
                return false;
            }
        }
        return true;
    }

    private void schedulePendingEffects(Matches match, MatchPlayers actor, MatchCards instance, MatchPlayers target,
                                        List<CardEffects> effects, List<MatchPendingEffects> nextCardMultipliers,
                                        List<CardEffectResp> results) {
        for (CardEffects effect : effects) {
            if ("IMMEDIATE".equals(effect.getTriggerTiming()) || isPersistentHook(effect.getEffectType())) {
                continue;
            }
            int triggerRound;
            if ("NEXT_CARD".equals(effect.getTriggerTiming())) {
                // 下一张牌翻倍应跨回合保留，不能按“下回合开始”结算掉
                triggerRound = match.getCurrentRound();
            } else {
                triggerRound = match.getCurrentRound() + Math.max(value(effect.getTriggerDelay()), 1);
            }
            if ("MULTIPLY_NEXT_CARD".equals(effect.getEffectType())) {
                replacePendingNextCardMultipliers(match.getId(), actor.getUserId(),
                        NextCardMultiplierRules.effectTypes(effect.getExtraData()));
            }
            List<Long> targetUserIds = pendingTargetUserIds(match.getId(), actor, target, effect);
            String pendingTargetType = pendingTargetType(effect);
            for (Long targetUserId : targetUserIds) {
                MatchPendingEffects pending = new MatchPendingEffects();
                pending.setMatchId(match.getId());
                pending.setMatchPlayerId(actor.getId());
                pending.setSourceUserId(actor.getUserId());
                pending.setSourceCardInstanceId(instance.getId());
                pending.setEffectType(effect.getEffectType());
                pending.setTargetType(pendingTargetType);
                pending.setTargetUserId(targetUserId);
                int pendingValue = value(effect.getValue()) * nextCardFactor(nextCardMultipliers, effect.getEffectType());
                if ("ADD_SHIELD".equals(effect.getEffectType())
                        && findHookPending(match.getId(), actor.getUserId(), "ZERO_DEFENSE_SHIELD") != null) {
                    pendingValue = 0;
                }
                pending.setEffectValue(pendingValue);
                pending.setTriggerRound(triggerRound);
                pending.setRemainingTriggers(Math.max(value(effect.getRemainingTriggers()),
                        Math.max(value(effect.getDurationRounds()), 1)));
                pending.setStatus("PENDING");
                pending.setExtraData(effect.getExtraData());
                matchPendingEffectsMapper.insert(pending);
                results.add(new CardEffectResp(effect.getEffectType(), effect.getTriggerTiming(),
                        "ALL_PLAYERS".equals(effect.getEffectScope()) ? "ALL_PLAYERS" : pending.getTargetType(),
                        pending.getTargetUserId(), value(effect.getValue()), pending.getEffectValue(), null, null, true,
                        triggerRound, pending.getId(), effect.getExtraData()));
            }
        }
    }

    private String pendingTargetType(CardEffects effect) {
        if ("DAMAGE_BOSS".equals(effect.getEffectType()) || "REDUCE_BOSS_ATTACK".equals(effect.getEffectType())
                || "INCREASE_BOSS_ATTACK".equals(effect.getEffectType()) || "HEAL_BOSS".equals(effect.getEffectType())) {
            return "BOSS";
        }
        return "PLAYER";
    }

    private List<Long> pendingTargetUserIds(Long matchId, MatchPlayers actor, MatchPlayers selected, CardEffects effect) {
        if ("DAMAGE_BOSS".equals(effect.getEffectType()) || "REDUCE_BOSS_ATTACK".equals(effect.getEffectType())
                || "INCREASE_BOSS_ATTACK".equals(effect.getEffectType()) || "HEAL_BOSS".equals(effect.getEffectType())
                || "MULTIPLY_NEXT_CARD".equals(effect.getEffectType())) {
            if ("MULTIPLY_NEXT_CARD".equals(effect.getEffectType())) {
                return List.of(actor.getUserId());
            }
            return Collections.singletonList(null);
        }
        return resolveEffectTargets(matchId, actor, selected, effect).stream().map(MatchPlayers::getUserId).toList();
    }

    @Override
    @Transactional
    public EndTurnResp endTurn(Long currentUserId, Long matchId, EndTurnReq request) {
        Matches match = requireMatch(matchId);
        if (match.getStatus() == null || match.getStatus() != 1 || !PLAYER_ACTION.equals(match.getPhase())) {
            throw new BusinessException("当前对局阶段不允许结束回合");
        }
        if (!request.expectedVersion().equals(match.getVersion())) {
            throw new BusinessException("对局状态已更新，请刷新后重试");
        }
        MatchActions duplicate = findClientAction(matchId, currentUserId, request.clientActionId());
        if (duplicate != null) {
            throw new BusinessException("该结束回合请求已处理，请刷新对局状态");
        }
        MatchPlayers actor = requirePlayer(currentUserId, matchId);
        if (value(actor.getCurrentHp()) <= 0 || !"ACTIVE".equals(actor.getPlayerStatus())) {
            throw new BusinessException("当前玩家无法结束回合");
        }
        if (value(actor.getEndedTurn()) == 1) {
            throw new BusinessException("本回合已经结束");
        }
        int resolvedRound = match.getCurrentRound();
        int discarded = discardHand(matchId, currentUserId, resolvedRound);
        actor.setEndedTurn(1);
        matchPlayersMapper.updateById(actor);
        MatchRounds round = currentRound(match);
        insertEndTurnAction(matchId, round, actor, request.clientActionId(), discarded);
        List<MatchPlayers> players = listPlayers(matchId);
        boolean allEnded = allLivingPlayersEnded(players);
        List<BossAttackTargetResp> targets = List.of();
        boolean attackResolved = false;
        boolean matchEnded = false;
        if (allEnded) {
            RoundSettleResult settled = settleEndedRound(match, round, players);
            targets = settled.targets();
            attackResolved = settled.attackResolved();
            matchEnded = settled.matchEnded();
        }
        match.setVersion(match.getVersion() + 1);
        matchesMapper.updateById(match);
        MatchPlayers refreshedActor = matchPlayersMapper.selectById(actor.getId());
        List<MatchCards> actorCards = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId).eq(MatchCards::getUserId, currentUserId));
        EndTurnResp response = new EndTurnResp(matchId, currentUserId, refreshedActor.getEndedTurn(), discarded,
                allEnded, attackResolved, resolvedRound, targets, matchEnded, match.getWinnerType(),
                match.getCurrentRound(), match.getPhase(), match.getVersion(), countZone(actorCards, "HAND"),
                countZone(actorCards, "DECK"), countZone(actorCards, "DISCARD"));
        notifyAfterCommit(() -> {
            notifyPlayers(matchId, "player.turn.ended", response);
            if (response.bossAttackResolved()) {
                Map<String, Object> attackPayload = new LinkedHashMap<>();
                attackPayload.put("matchId", matchId);
                attackPayload.put("userId", currentUserId);
                attackPayload.put("resolvedRound", response.resolvedRound());
                attackPayload.put("currentRound", response.currentRound());
                attackPayload.put("bossAttackResolved", true);
                attackPayload.put("bossAttackTargets", response.bossAttackTargets());
                notifyPlayers(matchId, "boss.attack.resolved", attackPayload);
            }
            if (response.matchEnded()) {
                notifyPlayers(matchId, "match.ended", response);
                for (MatchPlayers player : players) {
                    userPresenceService.broadcastPresence(player.getUserId());
                }
            } else if (response.allPlayersEnded() && PLAYER_ACTION.equals(match.getPhase())) {
                notifyPlayers(matchId, "round.started", response);
            }
        });
        return response;
    }

    private int discardHand(Long matchId, Long userId, int roundNo) {
        List<MatchCards> hand = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId).eq(MatchCards::getUserId, userId)
                .eq(MatchCards::getZone, "HAND"));
        for (MatchCards card : hand) {
            card.setZone("DISCARD");
            card.setDiscardedRound(roundNo);
            card.setDeckOrder(null);
            card.setVersion(value(card.getVersion()) + 1);
            matchCardsMapper.updateById(card);
        }
        return hand.size();
    }

    private List<BossAttackTargetResp> resolveBossAttack(Matches match, MatchRounds round, List<MatchPlayers> players) {
        int attack = Math.max(value(match.getBossCurrentAttack()), 0);
        Bullies bully = match.getBullyId() == null ? null : bulliesMapper.selectById(match.getBullyId());
        BullyCatalog.BullySkill skill = BullyCatalog.parse(bully);
        BullyCatalog.RoundState roundState = BullyCatalog.readRoundState(match.getBullyRoundData());
        Map<Long, MatchPlayers> byUserId = new LinkedHashMap<>();
        for (MatchPlayers player : players) {
            byUserId.put(player.getUserId(), player);
        }
        Set<Long> livingIds = new HashSet<>();
        for (MatchPlayers player : players) {
            if (value(player.getCurrentHp()) > 0) {
                livingIds.add(player.getUserId());
            }
        }
        Set<Long> intended = new HashSet<>();
        if (skill.is(BullyCatalog.PATTERN_FOCUS_LOW_HP)) {
            MatchPlayers focused = pickLowestHpTarget(players);
            if (focused != null) {
                intended.add(focused.getUserId());
            }
        } else {
            intended.addAll(livingIds);
        }
        Long revengeUserId = null;
        int revengeBonus = 0;
        if (skill.is(BullyCatalog.PATTERN_FOCUS_TOP_DAMAGE) && roundState.focusRolled()) {
            revengeUserId = pickHighestRoundDamageTarget(players, roundState.snapshots());
            revengeBonus = Math.max(skill.bonusAttack(), 0);
        }
        int fullAttack = roundState.fullAttack() > 0 ? roundState.fullAttack() : attack;
        int halfAttack = skill.is(BullyCatalog.PATTERN_BOTH_HALF_SWING) && roundState.halfSwingThisRound()
                ? fullAttack / 2 : 0;
        int pierce = BullyCatalog.pierceFor(skill, roundState.defenseStance());

        Map<Long, MatchPendingEffects> guardByWard = loadAllyGuards(match.getId());
        Map<Long, Integer> extraAttack = new HashMap<>();
        Map<Long, GuardAbsorb> wardAbsorbs = new LinkedHashMap<>();
        Map<Long, Integer> dodgedHit = new LinkedHashMap<>();
        Set<Long> redirectedWards = new HashSet<>();
        for (Long targetId : intended) {
            MatchPlayers player = byUserId.get(targetId);
            if (player == null) {
                continue;
            }
            int hit = attack + (Objects.equals(targetId, revengeUserId) ? revengeBonus : 0);
            // 躲避先于守护。否则伤害被转给守护者，躲避留到下一次攻击才消耗。
            MatchPendingEffects dodge = findHookPending(match.getId(), player.getUserId(), "DODGE_NEXT_HIT");
            if (dodge != null) {
                consumePendingGuard(dodge);
                dodgedHit.put(player.getUserId(), hit);
                continue;
            }
            MatchPendingEffects guard = guardByWard.get(player.getUserId());
            MatchPlayers guardian = guard == null ? null : byUserId.get(guard.getSourceUserId());
            if (guard != null && guardian != null && value(guardian.getCurrentHp()) > 0
                    && !guardian.getUserId().equals(player.getUserId())) {
                GuardAbsorb absorb = absorbWardShield(player, hit);
                wardAbsorbs.put(player.getUserId(), absorb);
                redirectedWards.add(player.getUserId());
                if (absorb.overflow() > 0) {
                    extraAttack.merge(guardian.getUserId(), absorb.overflow(), Integer::sum);
                }
                consumePendingGuard(guard);
            } else {
                extraAttack.merge(player.getUserId(), hit, Integer::sum);
            }
        }

        List<BossAttackTargetResp> results = new ArrayList<>();
        Map<Long, Integer> hpLoss = new HashMap<>();
        for (MatchPlayers player : players) {
            if (dodgedHit.containsKey(player.getUserId())) {
                int hp = value(player.getCurrentHp());
                int dodgedAttack = dodgedHit.get(player.getUserId());
                insertBossAttackAction(match, round, player, hp, hp,
                        "{\"attack\":" + dodgedAttack + ",\"dodged\":true,\"absorbedDamage\":0}");
                results.add(new BossAttackTargetResp(player.getUserId(), dodgedAttack, value(player.getShield()),
                        0, hp, 0, hp, false, true));
                hpLoss.merge(player.getUserId(), 0, Integer::sum);
                int overflow = extraAttack.getOrDefault(player.getUserId(), 0);
                if (overflow > 0) {
                    BossAttackTargetResp spill = applyBossHit(match, round, player, overflow, pierce);
                    results.add(spill);
                    hpLoss.merge(player.getUserId(), value(spill.hpDamage()), Integer::sum);
                }
                continue;
            }
            if (redirectedWards.contains(player.getUserId())) {
                int hp = value(player.getCurrentHp());
                GuardAbsorb absorb = wardAbsorbs.getOrDefault(player.getUserId(),
                        new GuardAbsorb(0, value(player.getShield()), 0, 0));
                insertBossAttackAction(match, round, player, hp, hp,
                        "{\"attack\":" + absorb.attack()
                                + ",\"redirected\":true"
                                + ",\"shieldBefore\":" + absorb.shieldBefore()
                                + ",\"absorbedDamage\":" + absorb.absorbed()
                                + ",\"overflow\":" + absorb.overflow() + "}");
                results.add(new BossAttackTargetResp(player.getUserId(), absorb.attack(), absorb.shieldBefore(),
                        absorb.absorbed(), hp, 0, hp, false, false));
                hpLoss.merge(player.getUserId(), 0, Integer::sum);
                // 护盾挡住了这一下，也算被打中。伤害转给守护者时不能把反击一起转走。
                if (absorb.absorbed() > 0) {
                    resolveCounterOnHit(match, player);
                }
                continue;
            }
            int totalAttack = extraAttack.getOrDefault(player.getUserId(), 0);
            if (totalAttack <= 0) {
                if (value(player.getCurrentHp()) > 0) {
                    int hp = value(player.getCurrentHp());
                    insertBossAttackAction(match, round, player, hp, hp,
                            "{\"attack\":0,\"skipped\":true,\"absorbedDamage\":0}");
                    results.add(new BossAttackTargetResp(player.getUserId(), 0, value(player.getShield()), 0, hp, 0, hp, false, false));
                }
                continue;
            }
            BossAttackTargetResp hit = applyBossHit(match, round, player, totalAttack, pierce);
            results.add(hit);
            hpLoss.merge(player.getUserId(), value(hit.hpDamage()), Integer::sum);
        }

        if (halfAttack > 0) {
            for (Long targetId : intended) {
                MatchPlayers player = byUserId.get(targetId);
                if (player == null || value(player.getCurrentHp()) <= 0) {
                    continue;
                }
                BossAttackTargetResp hit = applyBossHit(match, round, player, halfAttack, 0);
                results.add(hit);
                hpLoss.merge(player.getUserId(), value(hit.hpDamage()), Integer::sum);
            }
        }
        maybeSchedulePairHalfSwing(match, skill, livingIds, hpLoss);
        return results;
    }

    private Map<Long, MatchPendingEffects> loadAllyGuards(Long matchId) {
        List<MatchPendingEffects> guards = matchPendingEffectsMapper.selectList(
                Wrappers.<MatchPendingEffects>lambdaQuery()
                        .eq(MatchPendingEffects::getMatchId, matchId)
                        .eq(MatchPendingEffects::getEffectType, "GUARD_ALLY")
                        .eq(MatchPendingEffects::getStatus, "PENDING"));
        Map<Long, MatchPendingEffects> byWard = new LinkedHashMap<>();
        for (MatchPendingEffects guard : guards) {
            if (value(guard.getRemainingTriggers()) <= 0 || guard.getTargetUserId() == null) {
                continue;
            }
            byWard.putIfAbsent(guard.getTargetUserId(), guard);
        }
        return byWard;
    }

    private GuardAbsorb absorbWardShield(MatchPlayers ward, int hit) {
        int incoming = Math.max(hit, 0);
        int shieldBefore = value(ward.getShield());
        int absorbed = Math.min(shieldBefore, incoming);
        ward.setShield(shieldBefore - absorbed);
        matchPlayersMapper.updateById(ward);
        return new GuardAbsorb(incoming, shieldBefore, absorbed, incoming - absorbed);
    }

    private void consumePendingGuard(MatchPendingEffects guard) {
        guard.setRemainingTriggers(0);
        guard.setStatus("RESOLVED");
        matchPendingEffectsMapper.updateById(guard);
    }

    private record GuardAbsorb(int attack, int shieldBefore, int absorbed, int overflow) {
    }

    private MatchPlayers findOtherLivingPlayer(Long matchId, MatchPlayers actor) {
        for (MatchPlayers player : listPlayers(matchId)) {
            if (!Objects.equals(player.getId(), actor.getId()) && value(player.getCurrentHp()) > 0) {
                return player;
            }
        }
        return null;
    }

    private BossAttackTargetResp applyBossHit(Matches match, MatchRounds round, MatchPlayers player,
                                              int attack, int pierce) {
        MatchPendingEffects dodge = findHookPending(match.getId(), player.getUserId(), "DODGE_NEXT_HIT");
        if (dodge != null) {
            consumePendingGuard(dodge);
            int hp = value(player.getCurrentHp());
            insertBossAttackAction(match, round, player, hp, hp,
                    "{\"attack\":" + attack + ",\"dodged\":true,\"absorbedDamage\":0}");
            return new BossAttackTargetResp(player.getUserId(), attack, value(player.getShield()),
                    0, hp, 0, hp, false, true);
        }
        int shieldBefore = value(player.getShield());
        int absorbed = Math.min(shieldBefore, attack);
        int overflow = Math.max(attack - shieldBefore, 0);
        int pierceDamage = Math.min(Math.max(pierce, 0), Math.max(attack, 0));
        int hpDamage = Math.max(overflow, pierceDamage);
        int hpBefore = value(player.getCurrentHp());
        int hpAfter = Math.max(hpBefore - hpDamage, 0);
        player.setShield(shieldBefore - absorbed);
        player.setCurrentHp(hpAfter);
        player.setDamageTaken(value(player.getDamageTaken()) + hpBefore - hpAfter);
        noteMinHp(player);
        if (hpAfter <= 0) {
            player.setPlayerStatus("DEAD");
            player.setReviveStatus(1);
        }
        matchPlayersMapper.updateById(player);
        insertBossAttackAction(match, round, player, hpBefore, hpAfter,
                "{\"attack\":" + attack + ",\"shieldBefore\":" + shieldBefore
                        + ",\"absorbedDamage\":" + absorbed + "}");
        if (absorbed > 0 || hpDamage > 0) {
            resolveCounterOnHit(match, player);
        }
        return new BossAttackTargetResp(player.getUserId(), attack, shieldBefore, absorbed, hpBefore,
                hpBefore - hpAfter, hpAfter, hpAfter <= 0, false);
    }

    private void insertBossAttackAction(Matches match, MatchRounds round, MatchPlayers player,
                                        int hpBefore, int hpAfter, String extraData) {
        MatchActions action = new MatchActions();
        action.setMatchId(match.getId());
        action.setRoundId(round == null ? null : round.getId());
        action.setActorType("boss");
        action.setActionType("boss_attack");
        action.setTargetUserId(player.getUserId());
        action.setBeforeValue(hpBefore);
        action.setAfterValue(hpAfter);
        action.setDeltaValue(hpAfter - hpBefore);
        action.setExtraData(extraData);
        matchActionsMapper.insert(action);
    }

    private void finishRoundAndStartNext(Matches match, MatchRounds currentRound, List<MatchPlayers> players) {
        if (currentRound != null) {
            currentRound.setRoundStatus(1);
            currentRound.setPhase("FINISHED");
            currentRound.setEndedAt(LocalDateTime.now());
            matchRoundsMapper.updateById(currentRound);
        }
        expireRoundBoundHooks(match.getId());
        int nextRoundNo = match.getCurrentRound() + 1;
        CustomerTypes customer = customerTypesMapper.selectById(match.getCustomerTypeId());
        boolean skipCustomer = consumeMatchHookCharge(match.getId(), "SKIP_CUSTOMER_EFFECT");
        CustomerFace face = rollCustomerFace(match, customer, players, skipCustomer);
        boolean triggered = face.triggered();
        String faceType = face.effectType();
        int attack = value(match.getBossBaseAttack());
        int rolledEffect = face.value();
        List<Long> healedUserIds = new ArrayList<>();
        if (triggered && customer != null) {
            if ("bully_attack_down".equals(customer.getEffectType()) || "bully_attack_up".equals(customer.getEffectType())) {
                attack = Math.max(0, attack + rolledEffect);
            } else if ("bully_hp_up".equals(customer.getEffectType())) {
                int hpGain = Math.max(rolledEffect, 0);
                match.setBossMaxHp(value(match.getBossMaxHp()) + hpGain);
                match.setBossCurrentHp(value(match.getBossCurrentHp()) + hpGain);
            } else if ("player_hp_up".equals(customer.getEffectType())) {
                int heal = Math.max(rolledEffect, 0);
                for (MatchPlayers player : players) {
                    if (value(player.getCurrentHp()) <= 0 || player.getUserId() == null) {
                        continue;
                    }
                    healedUserIds.add(player.getUserId());
                    int before = value(player.getCurrentHp());
                    player.setCurrentHp(Math.min(value(player.getMaxHp()), before + heal));
                }
            }
        }
        MatchPlayers actionTarget = null;
        int actionDelta = 0;
        int playerHpLoss = 0;
        int harshHpBefore = 0;
        if (triggered && customer != null && "player_action_up".equals(customer.getEffectType())) {
            actionDelta = Math.max(rolledEffect, 0);
            actionTarget = pickLivingPlayer(players);
        } else if (triggered && customer != null && "player_action_hp_down".equals(customer.getEffectType())) {
            actionDelta = -1;
            playerHpLoss = Math.max(rolledEffect, 0);
            actionTarget = pickLivingPlayer(players);
            if (actionTarget != null) {
                harshHpBefore = value(actionTarget.getCurrentHp());
            }
        }
        match.setCurrentRound(nextRoundNo);
        match.setPhase(PLAYER_ACTION);
        match.setBossCurrentAttack(attack);
        for (MatchPlayers player : players) {
            int actionPoints = value(player.getBaseActionPoints());
            if (actionTarget != null && actionDelta != 0
                    && actionTarget.getUserId() != null
                    && actionTarget.getUserId().equals(player.getUserId())) {
                actionPoints = Math.max(0, actionPoints + actionDelta);
            }
            player.setActionPoints(actionPoints);
            player.setEndedTurn(0);
            player.setShield(0);
            if (playerHpLoss > 0 && actionTarget != null
                    && actionTarget.getUserId() != null
                    && actionTarget.getUserId().equals(player.getUserId())
                    && value(player.getCurrentHp()) > 0) {
                applyPlayerHpLoss(player, playerHpLoss);
            }
            if (value(player.getCurrentHp()) > 0) {
                player.setReviveStatus(0);
            }
            matchPlayersMapper.updateById(player);
        }
        resolvePendingEffects(match, nextRoundNo);
        applyBullyRoundSkills(match, listPlayers(match.getId()));
        if (value(match.getBossCurrentHp()) <= 0) {
            finishMatch(match, 1);
            return;
        }
        if (players.stream().allMatch(player -> value(player.getCurrentHp()) <= 0)) {
            finishMatch(match, 2);
            return;
        }
        for (MatchPlayers player : players) {
            int reserved = drawReservedPeekCards(match.getId(), player.getUserId(), nextRoundNo, INITIAL_HAND_SIZE);
            int need = INITIAL_HAND_SIZE - reserved;
            if (need > 0) {
                drawCards(match.getId(), player.getUserId(), nextRoundNo, need);
            }
        }
        CustomerMark mark = applyCustomerFace(match, players, nextRoundNo, triggered, faceType, rolledEffect);
        List<MatchActions> customerDraws = new ArrayList<>();
        if (triggered && "player_draw".equals(faceType)) {
            for (MatchPlayers player : players) {
                if (player == null || player.getUserId() == null || value(player.getCurrentHp()) <= 0) {
                    continue;
                }
                List<Long> drawn = drawCardInstanceIds(match.getId(), player.getUserId(), nextRoundNo, 1);
                if (drawn.isEmpty()) {
                    continue;
                }
                MatchActions draw = new MatchActions();
                draw.setMatchId(match.getId());
                draw.setActorType("customer");
                draw.setActionType("customer_draw");
                draw.setTargetUserId(player.getUserId());
                draw.setDeltaValue(1);
                draw.setExtraData("{\"instanceId\":" + drawn.get(0) + "}");
                customerDraws.add(draw);
            }
        }
        MatchRounds nextRound = new MatchRounds();
        nextRound.setMatchId(match.getId());
        nextRound.setRoundNo(nextRoundNo);
        nextRound.setRoundStatus(0);
        nextRound.setPhase(PLAYER_ACTION);
        nextRound.setBossAttack(match.getBossCurrentAttack());
        nextRound.setCustomerTriggered(skipCustomer ? 2 : (triggered ? 1 : 0));
        nextRound.setCustomerEffectType(faceType == null || faceType.isBlank() ? null : faceType);
        nextRound.setCustomerEffectValue(triggered ? rolledEffect : 0);
        nextRound.setBossRageValue(0);
        nextRound.setSatisfactionDelta(0);
        nextRound.setFundsPerPlayer(3);
        nextRound.setStartedAt(LocalDateTime.now());
        if (currentRound != null) {
            nextRound.setFirstPlayerUserId(currentRound.getFirstPlayerUserId());
            nextRound.setChosenByUserId(currentRound.getChosenByUserId());
        }
        matchRoundsMapper.insert(nextRound);
        if (actionTarget != null && actionDelta > 0) {
            MatchActions grant = new MatchActions();
            grant.setMatchId(match.getId());
            grant.setRoundId(nextRound.getId());
            grant.setActorType("customer");
            grant.setActionType("customer_grant_ap");
            grant.setTargetUserId(actionTarget.getUserId());
            grant.setBeforeValue(value(actionTarget.getBaseActionPoints()));
            grant.setAfterValue(value(actionTarget.getActionPoints()));
            grant.setDeltaValue(actionDelta);
            matchActionsMapper.insert(grant);
        }
        if (actionTarget != null && (actionDelta < 0 || playerHpLoss > 0)) {
            MatchActions harsh = new MatchActions();
            harsh.setMatchId(match.getId());
            harsh.setRoundId(nextRound.getId());
            harsh.setActorType("customer");
            harsh.setActionType("customer_harsh");
            harsh.setTargetUserId(actionTarget.getUserId());
            harsh.setBeforeValue(harshHpBefore);
            harsh.setAfterValue(value(actionTarget.getCurrentHp()));
            harsh.setDeltaValue(-playerHpLoss);
            harsh.setExtraData("{\"apDelta\":" + actionDelta + ",\"hpLoss\":" + playerHpLoss + "}");
            matchActionsMapper.insert(harsh);
        }
        for (MatchActions draw : customerDraws) {
            draw.setRoundId(nextRound.getId());
            matchActionsMapper.insert(draw);
        }
        insertCustomerMark(match, nextRound, mark);
        for (Long healedUserId : healedUserIds) {
            MatchActions heal = new MatchActions();
            heal.setMatchId(match.getId());
            heal.setRoundId(nextRound.getId());
            heal.setActorType("customer");
            heal.setActionType("customer_heal");
            heal.setTargetUserId(healedUserId);
            heal.setDeltaValue(Math.max(rolledEffect, 0));
            matchActionsMapper.insert(heal);
        }
    }

    /** Timid rolls +3 to +6 HP. Anxious rolls +2 to +4 attack. */
    private int rollCustomerEffect(CustomerTypes customer) {
        String code = customer.getCustomerCode() == null ? "" : customer.getCustomerCode().trim();
        if (BullyCatalog.CUSTOMER_TIMID.equals(code)) {
            return ThreadLocalRandom.current().nextInt(3, 7);
        }
        if (BullyCatalog.CUSTOMER_ANXIOUS.equals(code)) {
            return ThreadLocalRandom.current().nextInt(2, 5);
        }
        return value(customer.getEffectValue());
    }

    private record CustomerFace(boolean triggered, String effectType, int value) {
    }

    private record CustomerMark(Long discardUserId, Long discardCardId, Integer clearedShield, List<Long> targetUserIds) {
        private static CustomerMark empty() {
            return new CustomerMark(null, null, null, List.of());
        }
    }

    /** 双面顾客正常局每回合必走一面；针对局只留坏面，并按坏顾客 60% 触发。 */
    private CustomerFace rollCustomerFace(Matches match, CustomerTypes customer,
                                          List<MatchPlayers> players, boolean skip) {
        String catalogType = customer == null || customer.getEffectType() == null ? "" : customer.getEffectType();
        if (skip || customer == null) {
            return new CustomerFace(false, catalogType, 0);
        }
        if (BullyCatalog.isDualCustomer(customer)) {
            String code = customer.getCustomerCode() == null ? "" : customer.getCustomerCode().trim();
            if (teamIsHighPressure(players)) {
                boolean hit = BullyCatalog.roll(BullyCatalog.NEGATIVE_COMBAT_TRIGGER_CHANCE);
                return new CustomerFace(hit, badFaceType(code), hit ? 1 : 0);
            }
            boolean bad = BullyCatalog.roll(50);
            String type = bad ? badFaceType(code) : goodFaceType(code);
            return new CustomerFace(true, type, faceValue(type));
        }
        boolean triggered = BullyCatalog.roll(BullyCatalog.combatTriggerChance(customer));
        int value = triggered ? rollCustomerEffect(customer) : 0;
        return new CustomerFace(triggered, catalogType, value);
    }

    private boolean teamIsHighPressure(List<MatchPlayers> players) {
        List<Long> ids = new ArrayList<>();
        if (players != null) {
            for (MatchPlayers player : players) {
                if (player != null && player.getUserId() != null) {
                    ids.add(player.getUserId());
                }
            }
        }
        return leaderboardService.teamTouchesDailyTop(ids);
    }

    private String goodFaceType(String code) {
        if (BullyCatalog.CUSTOMER_JUJUBE.equals(code)) {
            return "clear_boss_shield";
        }
        if (BullyCatalog.CUSTOMER_PHONE.equals(code)) {
            return "multiply_next_shield";
        }
        return "";
    }

    private String badFaceType(String code) {
        if (BullyCatalog.CUSTOMER_JUJUBE.equals(code)) {
            return "nullify_next_card";
        }
        if (BullyCatalog.CUSTOMER_PHONE.equals(code)) {
            return "zero_defense_shield";
        }
        return "";
    }

    private int faceValue(String type) {
        if ("multiply_next_shield".equals(type) || "player_shield_next".equals(type)) {
            return "player_shield_next".equals(type) ? 4 : 2;
        }
        if ("clear_boss_shield".equals(type) || "zero_defense_shield".equals(type)) {
            return 0;
        }
        return 1;
    }

    private CustomerMark applyCustomerFace(Matches match, List<MatchPlayers> players, int roundNo,
                                           boolean triggered, String faceType, int value) {
        if (!triggered || faceType == null || faceType.isBlank()) {
            return CustomerMark.empty();
        }
        return switch (faceType) {
            case "player_discard" -> discardOneHandCard(match, players, roundNo);
            case "player_shield_next" -> {
                List<MatchPlayers> living = livingPlayers(players);
                grantNextRoundShield(match, living, roundNo, Math.max(value, 4));
                yield targetsOf(living);
            }
            case "clear_boss_shield" -> clearBossShield(match);
            case "nullify_next_card" -> {
                List<MatchPlayers> sales = livingByDept(players, SALES);
                grantRoundHook(match, sales, roundNo, "NULLIFY_NEXT_CARD", 1);
                yield targetsOf(sales);
            }
            case "zero_defense_shield" -> {
                List<MatchPlayers> purchase = livingByDept(players, PURCHASE);
                grantRoundHook(match, purchase, roundNo, "ZERO_DEFENSE_SHIELD", 0);
                yield targetsOf(purchase);
            }
            case "multiply_next_shield" -> {
                List<MatchPlayers> living = livingPlayers(players);
                grantNextDefenseMultiplier(match, living, roundNo);
                yield targetsOf(living);
            }
            default -> CustomerMark.empty();
        };
    }

    private CustomerMark discardOneHandCard(Matches match, List<MatchPlayers> players, int roundNo) {
        MatchPlayers target = pickLivingPlayer(players);
        if (target == null || target.getUserId() == null) {
            return CustomerMark.empty();
        }
        List<MatchCards> hand = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, match.getId())
                .eq(MatchCards::getUserId, target.getUserId())
                .eq(MatchCards::getZone, "HAND"));
        if (hand.isEmpty()) {
            return CustomerMark.empty();
        }
        Collections.shuffle(hand);
        MatchCards card = hand.get(0);
        card.setZone("DISCARD");
        card.setDeckOrder(null);
        card.setDiscardedRound(roundNo);
        card.setVersion(value(card.getVersion()) + 1);
        matchCardsMapper.updateById(card);
        return new CustomerMark(target.getUserId(), card.getId(), null, List.of());
    }

    private void grantNextRoundShield(Matches match, List<MatchPlayers> players, int roundNo, int amount) {
        for (MatchPlayers player : livingPlayers(players)) {
            insertCustomerPending(match, player, roundNo + 1, "ADD_SHIELD", amount, roundNo);
        }
    }

    private CustomerMark clearBossShield(Matches match) {
        int before = value(match.getBossCurrentShield());
        match.setBossCurrentShield(0);
        return new CustomerMark(null, null, before, List.of());
    }

    private void grantRoundHook(Matches match, List<MatchPlayers> targets, int roundNo, String effectType, int amount) {
        for (MatchPlayers player : targets) {
            insertCustomerPending(match, player, roundNo, effectType, amount, roundNo);
        }
    }

    private void grantNextDefenseMultiplier(Matches match, List<MatchPlayers> targets, int roundNo) {
        for (MatchPlayers player : targets) {
            replacePendingNextCardMultipliers(match.getId(), player.getUserId(), Set.of("ADD_SHIELD"));
            MatchPendingEffects pending = insertCustomerPending(match, player, roundNo, "MULTIPLY_NEXT_CARD", 2, roundNo);
            pending.setExtraData("{\"fromCustomer\":true,\"grantedRound\":" + roundNo
                    + ",\"multiplyEffectTypes\":[\"ADD_SHIELD\"]}");
            matchPendingEffectsMapper.updateById(pending);
        }
    }

    private MatchPendingEffects insertCustomerPending(Matches match, MatchPlayers player, int triggerRound,
                                                      String effectType, int amount, int grantedRound) {
        MatchPendingEffects pending = new MatchPendingEffects();
        pending.setMatchId(match.getId());
        pending.setMatchPlayerId(player.getId());
        pending.setSourceUserId(player.getUserId());
        pending.setSourceCardInstanceId(0L);
        pending.setEffectType(effectType);
        pending.setTargetType("PLAYER");
        pending.setTargetUserId(player.getUserId());
        pending.setEffectValue(amount);
        pending.setTriggerRound(triggerRound);
        pending.setRemainingTriggers(1);
        pending.setStatus("PENDING");
        pending.setExtraData("{\"fromCustomer\":true,\"grantedRound\":" + grantedRound + "}");
        matchPendingEffectsMapper.insert(pending);
        return pending;
    }

    private void insertCustomerMark(Matches match, MatchRounds round, CustomerMark mark) {
        if (mark == null || round == null || round.getId() == null) {
            return;
        }
        if (mark.discardCardId() != null) {
            MatchActions action = new MatchActions();
            action.setMatchId(match.getId());
            action.setRoundId(round.getId());
            action.setActorType("customer");
            action.setActionType("customer_discard");
            action.setTargetUserId(mark.discardUserId());
            action.setDeltaValue(1);
            action.setExtraData("{\"instanceId\":" + mark.discardCardId() + "}");
            matchActionsMapper.insert(action);
        }
        if (mark.clearedShield() != null) {
            MatchActions action = new MatchActions();
            action.setMatchId(match.getId());
            action.setRoundId(round.getId());
            action.setActorType("customer");
            action.setActionType("customer_clear_shield");
            action.setDeltaValue(mark.clearedShield());
            action.setExtraData("{\"shield\":" + mark.clearedShield() + "}");
            matchActionsMapper.insert(action);
        }
        if (mark.targetUserIds() == null) {
            return;
        }
        for (Long userId : mark.targetUserIds()) {
            if (userId == null) {
                continue;
            }
            MatchActions action = new MatchActions();
            action.setMatchId(match.getId());
            action.setRoundId(round.getId());
            action.setActorType("customer");
            action.setActionType("customer_mark");
            action.setTargetUserId(userId);
            action.setDeltaValue(1);
            matchActionsMapper.insert(action);
        }
    }

    private CustomerMark targetsOf(List<MatchPlayers> targets) {
        List<Long> ids = new ArrayList<>();
        for (MatchPlayers player : targets) {
            if (player != null && player.getUserId() != null) {
                ids.add(player.getUserId());
            }
        }
        return new CustomerMark(null, null, null, ids);
    }

    private List<MatchPlayers> livingPlayers(List<MatchPlayers> players) {
        List<MatchPlayers> living = new ArrayList<>();
        if (players == null) {
            return living;
        }
        for (MatchPlayers player : players) {
            if (player != null && player.getUserId() != null && value(player.getCurrentHp()) > 0) {
                living.add(player);
            }
        }
        return living;
    }

    private List<MatchPlayers> livingByDept(List<MatchPlayers> players, String dept) {
        List<MatchPlayers> found = new ArrayList<>();
        for (MatchPlayers player : livingPlayers(players)) {
            String own = player.getDeptType() == null ? "" : player.getDeptType().trim();
            if (dept.equalsIgnoreCase(own)) {
                found.add(player);
            }
        }
        return found;
    }

    private void revertCustomerFace(Matches match, MatchRounds round, String type) {
        int grantedRound = round.getRoundNo() == null ? 0 : round.getRoundNo();
        List<MatchPendingEffects> pendings = matchPendingEffectsMapper.selectList(
                Wrappers.<MatchPendingEffects>lambdaQuery()
                        .eq(MatchPendingEffects::getMatchId, match.getId())
                        .eq(MatchPendingEffects::getStatus, "PENDING"));
        for (MatchPendingEffects pending : pendings) {
            String extra = pending.getExtraData() == null ? "" : pending.getExtraData();
            if (!CustomerHookRevert.fromRound(extra, grantedRound)) {
                continue;
            }
            pending.setRemainingTriggers(0);
            pending.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(pending);
        }
        if ("player_discard".equals(type)) {
            restoreDiscardedCustomerCard(match, round);
        }
        if ("clear_boss_shield".equals(type) && value(match.getBossCurrentShield()) == 0) {
            MatchActions cleared = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                    .eq(MatchActions::getMatchId, match.getId())
                    .eq(MatchActions::getRoundId, round.getId())
                    .eq(MatchActions::getActionType, "customer_clear_shield")
                    .last("LIMIT 1"));
            if (cleared != null) {
                match.setBossCurrentShield(Math.max(value(cleared.getDeltaValue()), 0));
            }
        }
    }

    private void restoreDiscardedCustomerCard(Matches match, MatchRounds round) {
        MatchActions discard = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, match.getId())
                .eq(MatchActions::getRoundId, round.getId())
                .eq(MatchActions::getActionType, "customer_discard")
                .last("LIMIT 1"));
        if (discard == null) {
            return;
        }
        Long instanceId = parseInstanceId(discard.getExtraData());
        if (instanceId == null) {
            return;
        }
        MatchCards card = matchCardsMapper.selectById(instanceId);
        if (card == null || !"DISCARD".equals(card.getZone()) || !match.getId().equals(card.getMatchId())) {
            return;
        }
        card.setZone("HAND");
        card.setDiscardedRound(null);
        card.setVersion(value(card.getVersion()) + 1);
        matchCardsMapper.updateById(card);
    }

    private void resolvePendingEffects(Matches match, int roundNo) {
        List<MatchPendingEffects> pendingEffects = matchPendingEffectsMapper.selectList(
                Wrappers.<MatchPendingEffects>lambdaQuery().eq(MatchPendingEffects::getMatchId, match.getId())
                        .eq(MatchPendingEffects::getTriggerRound, roundNo).eq(MatchPendingEffects::getStatus, "PENDING"));
        for (MatchPendingEffects pending : pendingEffects) {
            if (isPersistentHook(pending.getEffectType()) || "ADD_NEXT_DAMAGE".equals(pending.getEffectType())) {
                continue;
            }
            if ("DAMAGE_BOSS".equals(pending.getEffectType())) {
                int rolled = applyTriggerChance(pending.getExtraData(), value(pending.getEffectValue()));
                MatchPlayers source = pending.getSourceUserId() == null ? null : matchPlayersMapper.selectOne(
                        Wrappers.<MatchPlayers>lambdaQuery()
                                .eq(MatchPlayers::getMatchId, match.getId())
                                .eq(MatchPlayers::getUserId, pending.getSourceUserId())
                                .last("LIMIT 1"));
                int hpLoss = dealBossHp(match, source, rolled, parseIgnoreShield(pending.getExtraData()),
                        BossDmgKind.CARD, null).hpLoss();
                if (hpLoss > 0 && pending.getSourceUserId() != null) {
                    try {
                        taskService.recordBattleAction(pending.getSourceUserId(), null, 0, hpLoss);
                    } catch (Exception e) {
                        logger.warn("Skip delayed damage task progress userId={} matchId={}: {}",
                                pending.getSourceUserId(), match.getId(), e.getMessage());
                    }
                }
            } else if ("REDUCE_BOSS_ATTACK".equals(pending.getEffectType())) {
                match.setBossCurrentAttack(Math.max(0, value(match.getBossCurrentAttack()) - value(pending.getEffectValue())));
            } else if ("INCREASE_BOSS_ATTACK".equals(pending.getEffectType())) {
                match.setBossCurrentAttack(value(match.getBossCurrentAttack()) + Math.max(value(pending.getEffectValue()), 0));
            } else if ("HEAL_BOSS".equals(pending.getEffectType())) {
                int hpGain = Math.max(value(pending.getEffectValue()), 0);
                int maxHp = value(match.getBossMaxHp());
                match.setBossCurrentHp(Math.min(maxHp, value(match.getBossCurrentHp()) + hpGain));
            } else if ("DRAW_CARDS".equals(pending.getEffectType()) && pending.getTargetUserId() != null) {
                drawCards(match.getId(), pending.getTargetUserId(), roundNo, value(pending.getEffectValue()));
            } else {
                MatchPlayers target = pending.getTargetUserId() == null ? null : matchPlayersMapper.selectOne(
                        Wrappers.<MatchPlayers>lambdaQuery().eq(MatchPlayers::getMatchId, match.getId())
                                .eq(MatchPlayers::getUserId, pending.getTargetUserId()));
                if (target != null && "ADD_SHIELD".equals(pending.getEffectType())) {
                    int gained = applyTurnShieldModifiers(match.getId(), target.getUserId(),
                            value(pending.getEffectValue()));
                    target.setShield(Math.max(0, value(target.getShield()) + gained));
                    matchPlayersMapper.updateById(target);
                } else if (target != null && "HEAL_PLAYER".equals(pending.getEffectType())) {
                    target.setCurrentHp(Math.min(target.getMaxHp(), value(target.getCurrentHp()) + value(pending.getEffectValue())));
                    matchPlayersMapper.updateById(target);
                } else if (target != null && "ADD_ACTION_POINTS".equals(pending.getEffectType())) {
                    // 下回合加调用机会：加在本回合已刷新的 actionPoints 上，不要永久改 base
                    target.setActionPoints(value(target.getActionPoints()) + value(pending.getEffectValue()));
                    matchPlayersMapper.updateById(target);
                } else if (target != null && "DAMAGE_PLAYER".equals(pending.getEffectType())) {
                    applyPlayerHpLoss(target, Math.max(value(pending.getEffectValue()), 0));
                    matchPlayersMapper.updateById(target);
                }
            }
            int remaining = value(pending.getRemainingTriggers()) - 1;
            pending.setRemainingTriggers(Math.max(remaining, 0));
            if (remaining <= 0) {
                pending.setStatus("RESOLVED");
            } else {
                pending.setTriggerRound(roundNo + 1);
            }
            matchPendingEffectsMapper.updateById(pending);
        }
    }

    private int countCards(Long matchId, Long userId, String zone) {
        return Math.toIntExact(matchCardsMapper.selectCount(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId)
                .eq(MatchCards::getUserId, userId)
                .eq(MatchCards::getZone, zone)));
    }

    /**
     * 从牌库随机抽牌。
     * 规则：只有当 DECK 抽空（本轮牌库中的牌全部抽完）后，才允许把 DISCARD 洗回 DECK；
     * 牌库仍有牌时绝不触碰弃牌堆。
     */
    private int drawCards(Long matchId, Long userId, int roundNo, int count) {
        return drawCardInstanceIds(matchId, userId, roundNo, count).size();
    }

    private List<Long> drawCardInstanceIds(Long matchId, Long userId, int roundNo, int count) {
        List<Long> drawnIds = new ArrayList<>();
        MatchPendingEffects peek = findHookPending(matchId, userId, "PEEK_NEXT_DRAW");
        Set<Long> reserved = new HashSet<>(parsePeekInstanceIds(peek == null ? null : peek.getExtraData()));
        while (drawnIds.size() < count) {
            int deckCount = countCards(matchId, userId, "DECK");
            if (deckCount <= 0) {
                // 牌库已空 = 当前牌库中的牌都抽完了，才洗弃牌堆
                if (!reshuffleDiscardIntoDeck(matchId, userId)) {
                    break;
                }
                continue;
            }

            List<MatchCards> deck = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                    .eq(MatchCards::getMatchId, matchId)
                    .eq(MatchCards::getUserId, userId)
                    .eq(MatchCards::getZone, "DECK"));
            deck.removeIf(card -> reserved.contains(card.getId()));
            if (deck.isEmpty()) {
                break;
            }
            Collections.shuffle(deck);
            // 本轮最多抽完当前牌库，不够的等牌库空了再洗弃牌
            int need = Math.min(count - drawnIds.size(), deck.size());
            for (int i = 0; i < need; i++) {
                MatchCards card = deck.get(i);
                card.setZone("HAND");
                card.setDeckOrder(null);
                card.setDrawnRound(roundNo);
                card.setVersion(value(card.getVersion()) + 1);
                matchCardsMapper.updateById(card);
                drawnIds.add(card.getId());
            }
            reindexDeckOrder(matchId, userId);
        }
        return drawnIds;
    }

    /** @return true 若成功将弃牌洗入牌库；false 若弃牌也为空 */
    private boolean reshuffleDiscardIntoDeck(Long matchId, Long userId) {
        if (countCards(matchId, userId, "DECK") > 0) {
            // 牌库未抽完，禁止洗弃牌
            return false;
        }
        List<MatchCards> discard = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId)
                .eq(MatchCards::getUserId, userId)
                .eq(MatchCards::getZone, "DISCARD"));
        if (discard.isEmpty()) {
            return false;
        }
        Collections.shuffle(discard);
        for (int index = 0; index < discard.size(); index++) {
            MatchCards card = discard.get(index);
            card.setZone("DECK");
            card.setDeckOrder(index + 1);
            card.setVersion(value(card.getVersion()) + 1);
            matchCardsMapper.updateById(card);
        }
        return true;
    }

    private void reindexDeckOrder(Long matchId, Long userId) {
        List<MatchCards> remaining = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, matchId)
                .eq(MatchCards::getUserId, userId)
                .eq(MatchCards::getZone, "DECK"));
        Collections.shuffle(remaining);
        for (int index = 0; index < remaining.size(); index++) {
            MatchCards card = remaining.get(index);
            card.setDeckOrder(index + 1);
            card.setVersion(value(card.getVersion()) + 1);
            matchCardsMapper.updateById(card);
        }
    }

    private int resolveBossDefense(Long bullyId) {
        if (bullyId == null) {
            return 0;
        }
        Bullies bully = bulliesMapper.selectById(bullyId);
        return bully == null ? 0 : value(bully.getDefenseValue());
    }

    private void autoVoidIfStuck(Long matchId) {
        Matches match = matchesMapper.selectById(matchId);
        if (match == null || value(match.getStatus()) != 1) {
            return;
        }
        if (!evaluateStuck(match).eligible(true)) {
            return;
        }
        voidMatch(match, "auto", null);
    }

    /**
     * 作废卡死或掉线的对局。本局任一玩家今天已经作废过，其他人也不能再作废。
     * 自动处理时，次数用完才改判失败。
     */
    private void voidMatch(Matches match, String reason, Long chargeUserId) {
        List<String> blockedNames = playersWhoUsedVoidToday(match.getId());
        if (!blockedNames.isEmpty()) {
            if (!"auto".equals(reason)) {
                String message = String.join("、", blockedNames) + "今日已作废过，本局不能再作废。";
                notifyPlayers(match.getId(), "match.void.blocked", Map.of(
                        "matchId", match.getId(),
                        "message", message));
                throw new BusinessException(message);
            }
            finishMatch(match, 2, MatchEndKind.FORFEIT);
            notifyPlayers(match.getId(), "match.ended", Map.of(
                    "matchId", match.getId(),
                    "winnerType", 2,
                    "reason", "stuck_quota_forfeit"));
            logger.info("Stuck match counted as loss because daily abnormal quota is used matchId={}", match.getId());
            return;
        }
        Long charged = chargeUserId;
        if (charged == null) {
            List<MatchPlayers> players = listPlayers(match.getId());
            charged = players.isEmpty() ? null : players.get(0).getUserId();
        }
        finishMatch(match, WINNER_INTERRUPTED, MatchEndKind.VOID);
        noteStuckVoid(match.getId(), reason, charged);
        notifyPlayers(match.getId(), "match.ended", Map.of(
                "matchId", match.getId(),
                "winnerType", WINNER_INTERRUPTED,
                "reason", "void",
                "voidReason", reason == null ? "stuck" : reason));
        logger.info("Voided stuck match matchId={} reason={} chargedUserId={}", match.getId(), reason, charged);
    }

    /** 记一条卡死作废。运营重置没有这条记录，不占用每天 1 次。本局所有玩家都会算作用过。 */
    private void noteStuckVoid(Long matchId, String reason, Long chargeUserId) {
        if (matchId == null || chargeUserId == null) {
            return;
        }
        Long existing = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActionType, STUCK_VOID_ACTION));
        if (existing != null && existing > 0) {
            return;
        }
        MatchActions action = new MatchActions();
        action.setMatchId(matchId);
        action.setActorType("player");
        action.setActorUserId(chargeUserId);
        action.setActionType(STUCK_VOID_ACTION);
        String voidReason = reason == null || reason.isBlank() ? "stuck" : reason;
        action.setExtraData("{\"reason\":\"" + voidReason.replace("\"", "") + "\"}");
        matchActionsMapper.insert(action);
    }

    private boolean hasStuckVoidMark(Long matchId) {
        if (matchId == null) {
            return false;
        }
        Long marked = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActionType, STUCK_VOID_ACTION));
        return marked != null && marked > 0;
    }

    /** 本局里今天已经作废过的玩家。空列表表示这局还可以作废。 */
    private List<String> playersWhoUsedVoidToday(Long matchId) {
        LocalDateTime start = LocalDate.now(SHANGHAI).atStartOfDay(SHANGHAI)
                .withZoneSameInstant(ZoneId.systemDefault())
                .toLocalDateTime();
        LocalDateTime end = start.plusDays(1);
        List<Long> voidMatchIds = matchesMapper.selectList(Wrappers.<Matches>lambdaQuery()
                        .select(Matches::getId)
                        .eq(Matches::getWinnerType, WINNER_INTERRUPTED)
                        .ge(Matches::getEndedAt, start)
                        .lt(Matches::getEndedAt, end))
                .stream()
                .map(Matches::getId)
                .filter(this::hasStuckVoidMark)
                .toList();
        if (voidMatchIds.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (MatchPlayers player : listPlayers(matchId)) {
            Long used = matchPlayersMapper.selectCount(Wrappers.<MatchPlayers>lambdaQuery()
                    .eq(MatchPlayers::getUserId, player.getUserId())
                    .in(MatchPlayers::getMatchId, voidMatchIds));
            if (used != null && used >= DAILY_ABNORMAL_MATCH_LIMIT) {
                names.add(titleName(player.getUserId()));
            }
        }
        return names;
    }

    private String titleName(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        String username = user == null ? null : user.getUsername();
        if (username == null || username.isBlank()) {
            return "玩家";
        }
        String lower = username.toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private void noteReconnectAttempt(Long userId, Long matchId) {
        if (userId == null || matchId == null) {
            return;
        }
        Long existing = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActorUserId, userId)
                .eq(MatchActions::getActionType, RECONNECT_ATTEMPT_ACTION));
        if (existing != null && existing > 0) {
            return;
        }
        MatchActions action = new MatchActions();
        action.setMatchId(matchId);
        action.setActorType("player");
        action.setActorUserId(userId);
        action.setActionType(RECONNECT_ATTEMPT_ACTION);
        action.setExtraData("{\"reason\":\"reconnect\"}");
        matchActionsMapper.insert(action);
    }

    private StuckCheck evaluateStuck(Matches match) {
        if (match == null || value(match.getStatus()) != 1) {
            return StuckCheck.notEligible("对局已经结束。");
        }
        String phase = match.getPhase();
        if (phase == null || "FINISHED".equals(phase)) {
            return StuckCheck.notEligible("对局已经结束。");
        }
        if ("REVIVE_WAIT".equals(phase)) {
            return StuckCheck.notEligible("正在等待复活，不能按卡死取消。若放弃复活将记为失败并占用今日任务局数。");
        }
        long idle = idleMillis(match);
        long remainMillis = Math.max(STUCK_CANCEL_IDLE_MILLIS - idle, 0L);
        remainMillis = Math.max(remainMillis, reconnectWindowRemainMillis(match));
        if (remainMillis > 0) {
            int seconds = (int) Math.ceil(remainMillis / 1000.0);
            return StuckCheck.notEligible(
                    "还不能作废，请再等 " + formatWait(seconds) + "。若确定退出请放弃（占用今日任务局数）。",
                    seconds);
        }
        boolean reconnectTried = hasReconnectAttempt(match.getId());
        boolean stuckPhase = "SELECT_FIRST_PLAYER".equals(phase)
                || "BOSS_ACTION".equals(phase)
                || "RECONNECT_WAIT".equals(phase);
        return new StuckCheck(true, idle, stuckPhase || reconnectTried, "", 0);
    }

    private static String formatWait(int seconds) {
        int safe = Math.max(seconds, 0);
        int minutes = safe / 60;
        int rest = safe % 60;
        if (minutes <= 0) {
            return rest + " 秒";
        }
        if (rest == 0) {
            return minutes + " 分钟";
        }
        return minutes + " 分 " + rest + " 秒";
    }

    private long reconnectWindowRemainMillis(Matches match) {
        long remain = 0L;
        LocalDateTime now = LocalDateTime.now();
        for (MatchPlayers player : listPlayers(match.getId())) {
            if (!"RECONNECTING".equals(player.getPlayerStatus()) || player.getUpdatedAt() == null) {
                continue;
            }
            long elapsed = java.time.Duration.between(player.getUpdatedAt(), now).toMillis();
            remain = Math.max(remain, Math.max(RECONNECT_TIMEOUT_MILLIS - elapsed, 0L));
        }
        return remain;
    }

    private boolean hasReconnectAttempt(Long matchId) {
        Long count = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId)
                .eq(MatchActions::getActionType, RECONNECT_ATTEMPT_ACTION));
        return count != null && count > 0;
    }

    private long idleMillis(Matches match) {
        LocalDateTime latest = lastActivityAt(match);
        if (latest == null) {
            return STUCK_AUTO_VOID_IDLE_MILLIS;
        }
        return Math.max(java.time.Duration.between(latest, LocalDateTime.now()).toMillis(), 0L);
    }

    private LocalDateTime lastActivityAt(Matches match) {
        LocalDateTime latest = match.getUpdatedAt();
        Matches stored = matchesMapper.selectById(match.getId());
        if (stored != null && stored.getUpdatedAt() != null
                && (latest == null || stored.getUpdatedAt().isAfter(latest))) {
            latest = stored.getUpdatedAt();
        }
        if (match.getStartedAt() != null && (latest == null || match.getStartedAt().isAfter(latest))) {
            latest = match.getStartedAt();
        }
        MatchActions lastAction = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, match.getId())
                .ne(MatchActions::getActionType, RECONNECT_ATTEMPT_ACTION)
                .orderByDesc(MatchActions::getId)
                .last("LIMIT 1"));
        if (lastAction != null) {
            if (lastAction.getCreatedAt() != null && (latest == null || lastAction.getCreatedAt().isAfter(latest))) {
                latest = lastAction.getCreatedAt();
            }
            if (lastAction.getUpdatedAt() != null && (latest == null || lastAction.getUpdatedAt().isAfter(latest))) {
                latest = lastAction.getUpdatedAt();
            }
        }
        for (MatchPlayers player : listPlayers(match.getId())) {
            if (player.getUpdatedAt() != null && (latest == null || player.getUpdatedAt().isAfter(latest))) {
                latest = player.getUpdatedAt();
            }
        }
        return latest;
    }

    private record StuckCheck(boolean ready, long idleMillis, boolean autoOk, String rejectMessage, int remainSeconds) {
        static StuckCheck notEligible(String message) {
            return new StuckCheck(false, 0L, false, message, 0);
        }

        static StuckCheck notEligible(String message, int remainSeconds) {
            return new StuckCheck(false, 0L, false, message, Math.max(remainSeconds, 0));
        }

        boolean eligible(boolean auto) {
            if (!ready) {
                return false;
            }
            if (!auto) {
                return true;
            }
            return autoOk && idleMillis >= STUCK_AUTO_VOID_IDLE_MILLIS;
        }
    }

    private void finishMatch(Matches match, int winnerType) {
        finishMatch(match, winnerType, MatchEndKind.COMPLETE);
    }

    /**
     * COMPLETE：正常打完，记战绩并结算完成/获胜任务。
     * FORFEIT：放弃或掉线超时，记失败并占用当日局数，不算完成、不给获胜任务。
     * VOID：卡死作废，不占槽、不记胜负、不发任务。每人每天只能有 1 局。
     */
    private void finishMatch(Matches match, int winnerType, MatchEndKind kind) {
        if (kind == MatchEndKind.VOID) {
            winnerType = WINNER_INTERRUPTED;
        }
        if (value(match.getStatus()) == 2 && value(match.getWinnerType()) != 0) {
            return;
        }
        boolean grantRewards = kind == MatchEndKind.COMPLETE;
        boolean consumeSlotOnly = kind == MatchEndKind.FORFEIT;
        LocalDateTime endedAt = LocalDateTime.now();
        Integer duration = match.getStartedAt() == null
                ? null
                : (int) Math.max(java.time.Duration.between(match.getStartedAt(), endedAt).getSeconds(), 0);
        int claimed = matchesMapper.update(null, Wrappers.<Matches>lambdaUpdate()
                .eq(Matches::getId, match.getId())
                .eq(Matches::getStatus, 1)
                .set(Matches::getStatus, 2)
                .set(Matches::getPhase, "FINISHED")
                .set(Matches::getWinnerType, winnerType)
                .set(Matches::getEndedAt, endedAt)
                .set(duration != null, Matches::getDurationSeconds, duration)
                .set(Matches::getVersion, nextVersion(match.getVersion())));
        if (claimed == 0) {
            Matches latest = matchesMapper.selectById(match.getId());
            if (latest != null) {
                match.setStatus(latest.getStatus());
                match.setPhase(latest.getPhase());
                match.setWinnerType(latest.getWinnerType());
                match.setEndedAt(latest.getEndedAt());
                match.setDurationSeconds(latest.getDurationSeconds());
                match.setVersion(latest.getVersion());
            }
            return;
        }
        match.setStatus(2);
        match.setPhase("FINISHED");
        match.setWinnerType(winnerType);
        match.setEndedAt(endedAt);
        match.setDurationSeconds(duration);
        match.setVersion(nextVersion(match.getVersion()));
        MatchRounds round = currentRound(match);
        if (round != null && value(round.getRoundStatus()) == 0) {
            round.setRoundStatus(1);
            round.setPhase("FINISHED");
            round.setEndedAt(endedAt);
            matchRoundsMapper.updateById(round);
        }
        GameRooms room = gameRoomsMapper.selectById(match.getRoomId());
        if (room != null) {
            room.setStatus(3);
            room.setClosedAt(endedAt);
            room.setPlayerCount(0);
            gameRoomsMapper.updateById(room);
        }
        List<RoomMembers> roomMembers = roomMembersMapper.selectList(Wrappers.<RoomMembers>lambdaQuery()
                .eq(RoomMembers::getRoomId, match.getRoomId()).isNull(RoomMembers::getLeftAt));
        for (RoomMembers member : roomMembers) {
            member.setLeftAt(endedAt);
            member.setOnlineStatus(0);
            member.setReadyStatus(0);
            roomMembersMapper.updateById(member);
        }
        List<MatchPlayers> settledPlayers = listPlayers(match.getId());
        for (MatchPlayers player : settledPlayers) {
            player.setResultType(winnerType == 1 ? 1 : winnerType == 2 ? 2 : 3);
            player.setFinalConfidence(value(player.getCurrentHp()));
            player.setPlayerStatus(winnerType == 1 ? "ACTIVE" : "LEFT");
            matchPlayersMapper.updateById(player);
            if (kind != MatchEndKind.VOID && !tutorialPartners.isPartner(player.getUserId())) {
                applyProfileSettlement(player.getUserId(), winnerType, grantRewards);
            }
        }
        if (room != null) {
            Map<String, Object> closed = Map.of(
                    "type", "room.closed",
                    "data", Map.of("roomId", room.getId(), "reason",
                            kind == MatchEndKind.VOID ? "match_voided" : "match_finished"));
            for (RoomMembers member : roomMembers) {
                notificationService.notifyUser(member.getUserId(), closed);
                userPresenceService.broadcastPresence(member.getUserId());
            }
        }
        if (grantRewards && (winnerType == 1 || winnerType == 2)) {
            for (MatchPlayers player : settledPlayers) {
                if (tutorialPartners.isPartner(player.getUserId())) {
                    continue;
                }
                if (isMakeup(player)) {
                    makeupService.settle(player.getUserId(), match.getId(), player.getMakeupOwedDay(),
                            player.getMakeupSlot(), false, winnerType == 1);
                    continue;
                }
                try {
                    String resultType = winnerType == 1 ? "WIN" : "LOSE";
                    Long teammateId = settledPlayers.stream()
                            .filter(p -> !p.getUserId().equals(player.getUserId()))
                            .map(MatchPlayers::getUserId)
                            .findFirst().orElse(null);
                    if (tutorialPartners.isPartner(teammateId)) {
                        teammateId = null;
                    }
                    taskService.recordMatchResult(player.getUserId(), resultType, teammateId);
                } catch (Exception e) {
                    logger.warn("Skip match task progress userId={} matchId={}: {}",
                            player.getUserId(), match.getId(), e.getMessage());
                }
            }
            if (winnerType == 1) {
                for (MatchPlayers player : settledPlayers) {
                    if (tutorialPartners.isPartner(player.getUserId())) {
                        continue;
                    }
                    try {
                        Cards unlocked = cardCollectionService.unlockRandomCollectible(player.getUserId());
                        if (unlocked == null) {
                            continue;
                        }
                        MatchActions unlockAction = new MatchActions();
                        unlockAction.setMatchId(match.getId());
                        unlockAction.setRoundId(round == null ? null : round.getId());
                        unlockAction.setActorType("system");
                        unlockAction.setActorUserId(player.getUserId());
                        unlockAction.setActionType("unlock_card");
                        unlockAction.setCardId(unlocked.getId());
                        matchActionsMapper.insert(unlockAction);
                    } catch (Exception e) {
                        logger.warn("Skip card unlock userId={} matchId={}: {}",
                                player.getUserId(), match.getId(), e.getMessage());
                    }
                }
            }
        } else if (consumeSlotOnly) {
            for (MatchPlayers player : listPlayers(match.getId())) {
                if (tutorialPartners.isPartner(player.getUserId())) {
                    continue;
                }
                if (isMakeup(player)) {
                    makeupService.settle(player.getUserId(), match.getId(), player.getMakeupOwedDay(),
                            player.getMakeupSlot(), true, false);
                    continue;
                }
                try {
                    taskService.consumeDailyMatchSlot(player.getUserId());
                } catch (Exception e) {
                    logger.warn("Skip match slot consume userId={} matchId={}: {}",
                            player.getUserId(), match.getId(), e.getMessage());
                }
            }
        }
        for (MatchPlayers player : settledPlayers) {
            if (tutorialPartners.isPartner(player.getUserId())) {
                continue;
            }
            try {
                taskService.rebuildWeeklyTeammates(player.getUserId());
            } catch (Exception e) {
                logger.warn("Skip weekly teammate rebuild userId={} matchId={}: {}",
                        player.getUserId(), match.getId(), e.getMessage());
            }
        }
        if (kind != MatchEndKind.VOID) {
            boolean bothLowHp = grantRewards && winnerType == 1 && bothPlayersHitDangerHp(settledPlayers);
            for (MatchPlayers player : settledPlayers) {
                if (tutorialPartners.isPartner(player.getUserId())) {
                    continue;
                }
                try {
                    if (bothLowHp) {
                        achievementService.bump(player.getUserId(), "both_low_hp_win", 1);
                    }
                    achievementService.refreshProgress(player.getUserId());
                } catch (Exception e) {
                    logger.warn("Skip achievement progress userId={} matchId={}: {}",
                            player.getUserId(), match.getId(), e.getMessage());
                }
            }
        }
    }

    private boolean isMakeup(MatchPlayers player) {
        return player.getMakeupSlot() != null && player.getMakeupSlot() >= 1 && player.getMakeupSlot() <= 3
                && player.getMakeupOwedDay() != null;
    }

    private void applyProfileSettlement(Long userId, int winnerType, boolean grantRewards) {
        if (winnerType != 1 && winnerType != 2) {
            return;
        }
        leaderboardService.ensureCurrentMonth();
        int winDelta = winnerType == 1 ? 1 : 0;
        int loseDelta = winnerType == 2 ? 1 : 0;
        int drawDelta = 0;
        int expDelta = grantRewards ? rewardExp(winnerType) : 0;
        long moneyDelta = grantRewards ? rewardMoney(winnerType) : 0L;
        userProfileMapper.applyMatchSettlement(userId, winDelta, loseDelta, drawDelta, expDelta, moneyDelta);
    }

    private int rewardExp(int winnerType) {
        return winnerType == 1 ? VICTORY_EXP : winnerType == 2 ? DEFEAT_EXP : 0;
    }

    private long rewardMoney(int winnerType) {
        return winnerType == 1 ? VICTORY_MONEY : winnerType == 2 ? DEFEAT_MONEY : 0L;
    }

    private void insertEndTurnAction(Long matchId, MatchRounds round, MatchPlayers actor, String clientActionId,
                                     int discardedCount) {
        MatchActions action = new MatchActions();
        action.setMatchId(matchId);
        action.setRoundId(round == null ? null : round.getId());
        action.setActorType("player");
        action.setActorUserId(actor.getUserId());
        action.setActionType("end_turn");
        action.setBeforeValue(0);
        action.setAfterValue(1);
        action.setDeltaValue(1);
        action.setExtraData("{\"clientActionId\":\"" + clientActionId + "\",\"discardedCount\":"
                + discardedCount + "}");
        matchActionsMapper.insert(action);
    }

    private MatchActions findClientAction(Long matchId, Long userId, String clientActionId) {
        return matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, matchId).eq(MatchActions::getActorUserId, userId)
                .like(MatchActions::getExtraData, "\"clientActionId\":\"" + clientActionId + "\"")
                .last("LIMIT 1"));
    }

    private Bullies requireBully(Long bullyId) {
        Bullies bully = bulliesMapper.selectById(bullyId);
        if (bully == null) {
            throw new BusinessException("霸凌者不存在");
        }
        return bully;
    }

    private record RoundSettleResult(boolean attackResolved, boolean matchEnded, List<BossAttackTargetResp> targets) {
    }

    private void enterReviveWait(Matches match, List<MatchPlayers> players) {
        LocalDateTime now = LocalDateTime.now();
        match.setPhase("REVIVE_WAIT");
        match.setVersion(nextVersion(match.getVersion()));
        match.setUpdatedAt(now);
        matchesMapper.updateById(match);
        for (MatchPlayers player : players) {
            if (value(player.getCurrentHp()) <= 0
                    && value(player.getReviveCount()) < value(player.getReviveLimit())
                    && !teammateAlreadyRevived(players, player.getUserId())) {
                player.setReviveStatus(1);
                player.setUpdatedAt(now);
                matchPlayersMapper.updateById(player);
            }
        }
    }

    private boolean isLivingPlayer(MatchPlayers player) {
        return value(player.getCurrentHp()) > 0
                && !"DEAD".equals(player.getPlayerStatus())
                && !"LEFT".equals(player.getPlayerStatus());
    }

    private boolean allLivingPlayersEnded(List<MatchPlayers> players) {
        List<MatchPlayers> living = players.stream().filter(this::isLivingPlayer).toList();
        return !living.isEmpty() && living.stream().allMatch(player -> value(player.getEndedTurn()) == 1);
    }

    private boolean hasBossAttackThisRound(Matches match) {
        MatchRounds round = currentRound(match);
        if (round == null) {
            return false;
        }
        Long count = matchActionsMapper.selectCount(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, match.getId())
                .eq(MatchActions::getRoundId, round.getId())
                .eq(MatchActions::getActionType, "boss_attack"));
        return count != null && count > 0;
    }

    private void resumeStuckRoundIfNeeded(Matches match) {
        if (value(match.getStatus()) != 1) {
            return;
        }
        if ("SELECT_FIRST_PLAYER".equals(match.getPhase()) || "FINISHED".equals(match.getPhase()) || "REVIVE_WAIT".equals(match.getPhase())) {
            return;
        }
        List<MatchPlayers> players = listPlayers(match.getId());
        if (!allLivingPlayersEnded(players)) {
            return;
        }
        String phase = match.getPhase();
        if (!PLAYER_ACTION.equals(phase) && !"RECONNECT_WAIT".equals(phase) && !"BOSS_ACTION".equals(phase)) {
            return;
        }
        MatchRounds round = currentRound(match);
        if (hasBossAttackThisRound(match)) {
            completeRoundAfterBossAttack(match, round, players);
            return;
        }
        int claimed = matchesMapper.update(null, Wrappers.<Matches>lambdaUpdate()
                .eq(Matches::getId, match.getId())
                .eq(Matches::getVersion, match.getVersion())
                .in(Matches::getPhase, List.of(PLAYER_ACTION, "RECONNECT_WAIT", "BOSS_ACTION"))
                .set(Matches::getPhase, "BOSS_ACTION")
                .set(Matches::getVersion, nextVersion(match.getVersion())));
        if (claimed == 0) {
            return;
        }
        match.setPhase("BOSS_ACTION");
        match.setVersion(nextVersion(match.getVersion()));
        RoundSettleResult settled = settleEndedRound(match, round, players);
        if (settled.matchEnded()) {
            notifyPlayers(match.getId(), "match.ended", Map.of(
                    "matchId", match.getId(),
                    "winnerType", match.getWinnerType(),
                    "reason", "round_settled"));
        } else if (PLAYER_ACTION.equals(match.getPhase())) {
            notifyPlayers(match.getId(), "round.started", Map.of(
                    "matchId", match.getId(),
                    "currentRound", match.getCurrentRound(),
                    "phase", match.getPhase(),
                    "version", match.getVersion()));
        }
    }

    private void completeRoundAfterBossAttack(Matches match, MatchRounds round, List<MatchPlayers> players) {
        boolean allDead = players.stream().allMatch(player -> value(player.getCurrentHp()) <= 0);
        boolean anyDead = players.stream().anyMatch(player -> value(player.getCurrentHp()) <= 0);
        if (allDead) {
            finishMatch(match, 2);
            notifyPlayers(match.getId(), "match.ended", Map.of(
                    "matchId", match.getId(), "winnerType", 2, "reason", "round_settled"));
            return;
        }
        if (anyDead && teamReviveUsed(players)) {
            finishMatch(match, 2);
            notifyPlayers(match.getId(), "match.ended", Map.of(
                    "matchId", match.getId(), "winnerType", 2, "reason", "second_down_after_revive"));
            return;
        }
        if (anyDead) {
            enterReviveWait(match, players);
            notifyPlayers(match.getId(), "match.revive.required", Map.of(
                    "matchId", match.getId(), "phase", "REVIVE_WAIT", "timeoutSeconds", REVIVE_TIMEOUT_MILLIS / 1000));
            return;
        }
        finishRoundAndStartNext(match, round, players);
        match.setVersion(nextVersion(match.getVersion()));
        matchesMapper.updateById(match);
        notifyPlayers(match.getId(), "round.started", Map.of(
                "matchId", match.getId(),
                "currentRound", match.getCurrentRound(),
                "phase", match.getPhase(),
                "version", match.getVersion()));
    }

    private RoundSettleResult settleEndedRound(Matches match, MatchRounds round, List<MatchPlayers> players) {
        if (hasBossAttackThisRound(match)) {
            completeRoundAfterBossAttack(match, round, players);
            boolean matchEnded = value(match.getStatus()) == 2;
            return new RoundSettleResult(false, matchEnded, List.of());
        }
        if (value(match.getBossCurrentHp()) <= 0) {
            finishMatch(match, 1);
            return new RoundSettleResult(false, true, List.of());
        }
        if (consumeMatchHookCharge(match.getId(), "SKIP_BULLY_ATTACK")) {
            finishRoundAndStartNext(match, round, players);
            boolean skippedMatchEnded = value(match.getStatus()) == 2 && value(match.getWinnerType()) != 0;
            return new RoundSettleResult(false, skippedMatchEnded, List.of());
        }
        match.setPhase("BOSS_ACTION");
        if (round != null) {
            round.setPhase("BOSS_ACTION");
            matchRoundsMapper.updateById(round);
        }
        List<BossAttackTargetResp> targets = resolveBossAttack(match, round, players);
        // 出牌已经把自己打倒的人不会再出现在这次攻击目标里，也要进复活，不能直接开下一回合。
        boolean anyDown = players.stream().anyMatch(player -> value(player.getCurrentHp()) <= 0);
        boolean allDead = players.stream().allMatch(player -> value(player.getCurrentHp()) <= 0);
        if (allDead) {
            finishMatch(match, 2);
            return new RoundSettleResult(true, true, targets);
        }
        if (anyDown && teamReviveUsed(players)) {
            finishMatch(match, 2);
            notifyPlayers(match.getId(), "match.ended", Map.of(
                    "matchId", match.getId(), "winnerType", 2, "reason", "second_down_after_revive"));
            return new RoundSettleResult(true, true, targets);
        }
        if (anyDown) {
            enterReviveWait(match, players);
            notifyPlayers(match.getId(), "match.revive.required", Map.of(
                    "matchId", match.getId(), "phase", "REVIVE_WAIT", "timeoutSeconds", REVIVE_TIMEOUT_MILLIS / 1000));
            return new RoundSettleResult(true, false, targets);
        }
        finishRoundAndStartNext(match, round, players);
        boolean matchEnded = value(match.getStatus()) == 2 && value(match.getWinnerType()) != 0;
        return new RoundSettleResult(true, matchEnded, targets);
    }

    private MatchRounds currentRound(Matches match) {
        return matchRoundsMapper.selectOne(Wrappers.<MatchRounds>lambdaQuery()
                .eq(MatchRounds::getMatchId, match.getId()).eq(MatchRounds::getRoundNo, match.getCurrentRound()));
    }

    private List<MatchPlayers> listPlayers(Long matchId) {
        return matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId).orderByAsc(MatchPlayers::getSeatNo));
    }

    private int revivedPlayerCount(List<MatchPlayers> players) {
        if (players == null) {
            return 0;
        }
        return (int) players.stream().filter(player -> value(player.getReviveCount()) > 0).count();
    }

    private boolean teamReviveUsed(List<MatchPlayers> players) {
        return revivedPlayerCount(players) > 0;
    }

    private boolean teammateAlreadyRevived(List<MatchPlayers> players, Long userId) {
        if (players == null || userId == null) {
            return false;
        }
        return players.stream().anyMatch(player ->
                !userId.equals(player.getUserId()) && value(player.getReviveCount()) > 0);
    }

    private void notifyAfterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    private void notifyPlayers(Long matchId, String type, Object data) {
        Map<String, Object> payload = Map.of("type", type, "data", data);
        for (MatchPlayers player : listPlayers(matchId)) {
            notificationService.notifyUser(player.getUserId(), payload);
        }
    }

    private void notifyCardPlayed(Long matchId, MatchActionResp response) {
        Map<String, Object> payload = Map.of("type", "card.played", "data", response);
        for (MatchPlayers player : matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId))) {
            notificationService.notifyUser(player.getUserId(), payload);
        }
    }

    private void notifyMatchEnded(Matches match, MatchActionResp response) {
        Map<String, Object> payload = Map.of("type", "match.ended", "data", response);
        for (MatchPlayers player : matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, match.getId()))) {
            notificationService.notifyUser(player.getUserId(), payload);
            userPresenceService.broadcastPresence(player.getUserId());
        }
    }

    private enum BossDmgKind {
        CARD, CHASE, HP_LOSS_EXTRA, COUNTER, CONVERT
    }

    private boolean isPersistentHook(String effectType) {
        return "GUARD_ALLY".equals(effectType)
                || "CHASE_ALLY_ATTACK".equals(effectType)
                || "ON_BOSS_HP_LOSS".equals(effectType)
                || "COUNTER_ON_HIT".equals(effectType)
                || "DODGE_NEXT_HIT".equals(effectType)
                || "ADD_TURN_DAMAGE".equals(effectType)
                || "MULTIPLY_TURN_DAMAGE".equals(effectType)
                || "MULTIPLY_TURN_SHIELD".equals(effectType)
                || "PEEK_NEXT_DRAW".equals(effectType)
                || "SKIP_CUSTOMER_EFFECT".equals(effectType)
                || "SKIP_BULLY_ATTACK".equals(effectType)
                || "NULLIFY_NEXT_CARD".equals(effectType)
                || "ZERO_DEFENSE_SHIELD".equals(effectType);
    }

    private MatchPendingEffects insertHookPending(Matches match, MatchPlayers actor, MatchCards instance,
                                                  CardEffects effect, int multiplier) {
        MatchPendingEffects pending = new MatchPendingEffects();
        pending.setMatchId(match.getId());
        pending.setMatchPlayerId(actor.getId());
        pending.setSourceUserId(actor.getUserId());
        pending.setSourceCardInstanceId(instance == null ? null : instance.getId());
        pending.setEffectType(effect.getEffectType());
        pending.setTargetType("SELF".equals(effect.getEffectScope()) ? "PLAYER" : "BOSS");
        pending.setTargetUserId(actor.getUserId());
        pending.setEffectValue(value(effect.getValue()) * Math.max(multiplier, 1));
        pending.setTriggerRound(match.getCurrentRound());
        pending.setRemainingTriggers(Math.max(value(effect.getRemainingTriggers()), 1));
        pending.setStatus("PENDING");
        pending.setExtraData(effect.getExtraData());
        matchPendingEffectsMapper.insert(pending);
        return pending;
    }

    private MatchPendingEffects findHookPending(Long matchId, Long userId, String effectType) {
        return matchPendingEffectsMapper.selectOne(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId)
                .eq(MatchPendingEffects::getEffectType, effectType)
                .eq(MatchPendingEffects::getStatus, "PENDING")
                .eq(MatchPendingEffects::getTargetUserId, userId)
                .orderByAsc(MatchPendingEffects::getId)
                .last("LIMIT 1"));
    }

    private List<MatchPendingEffects> listHookPendings(Long matchId, String effectType) {
        return matchPendingEffectsMapper.selectList(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId)
                .eq(MatchPendingEffects::getEffectType, effectType)
                .eq(MatchPendingEffects::getStatus, "PENDING")
                .orderByAsc(MatchPendingEffects::getId));
    }

    private MatchPendingEffects insertSkipHook(Matches match, MatchPlayers actor, MatchCards instance,
                                               String effectType, int remaining, String extraData) {
        MatchPendingEffects pending = new MatchPendingEffects();
        pending.setMatchId(match.getId());
        pending.setMatchPlayerId(actor.getId());
        pending.setSourceUserId(actor.getUserId());
        pending.setSourceCardInstanceId(instance == null ? null : instance.getId());
        pending.setEffectType(effectType);
        pending.setTargetType("BOSS");
        pending.setTargetUserId(null);
        pending.setEffectValue(Math.max(remaining, 1));
        pending.setTriggerRound(match.getCurrentRound());
        pending.setRemainingTriggers(Math.max(remaining, 1));
        pending.setStatus("PENDING");
        pending.setExtraData(extraData);
        matchPendingEffectsMapper.insert(pending);
        return pending;
    }

    private MatchPendingEffects findMatchHookPending(Long matchId, String effectType) {
        return matchPendingEffectsMapper.selectOne(Wrappers.<MatchPendingEffects>lambdaQuery()
                .eq(MatchPendingEffects::getMatchId, matchId)
                .eq(MatchPendingEffects::getEffectType, effectType)
                .eq(MatchPendingEffects::getStatus, "PENDING")
                .orderByAsc(MatchPendingEffects::getId)
                .last("LIMIT 1"));
    }

    private boolean consumeMatchHookCharge(Long matchId, String effectType) {
        MatchPendingEffects skip = findMatchHookPending(matchId, effectType);
        if (skip == null) {
            return false;
        }
        int remaining = value(skip.getRemainingTriggers());
        if (remaining <= 1) {
            skip.setRemainingTriggers(0);
            skip.setStatus("RESOLVED");
        } else {
            skip.setRemainingTriggers(remaining - 1);
        }
        matchPendingEffectsMapper.updateById(skip);
        return true;
    }

    private void revertCustomerEffectThisRound(Matches match, MatchRounds round, List<MatchPlayers> players,
                                                MatchPlayers liveActor) {
        String type = round.getCustomerEffectType();
        int val = value(round.getCustomerEffectValue());
        if ("bully_attack_down".equals(type) || "bully_attack_up".equals(type)) {
            match.setBossCurrentAttack(Math.max(0, value(match.getBossCurrentAttack()) - val));
            return;
        }
        if ("bully_hp_up".equals(type)) {
            int hpGain = Math.max(val, 0);
            int hpAfter = Math.max(1, value(match.getBossCurrentHp()) - hpGain);
            match.setBossCurrentHp(hpAfter);
            match.setBossMaxHp(Math.max(hpAfter, value(match.getBossMaxHp()) - hpGain));
            return;
        }
        if ("player_hp_up".equals(type)) {
            int heal = Math.max(val, 0);
            for (MatchPlayers player : players) {
                if (value(player.getCurrentHp()) <= 0) {
                    continue;
                }
                MatchPlayers mutable = liveRow(liveActor, player);
                mutable.setCurrentHp(Math.max(1, value(mutable.getCurrentHp()) - heal));
                if (mutable != liveActor) {
                    matchPlayersMapper.updateById(mutable);
                }
            }
            return;
        }
        if ("player_action_up".equals(type)) {
            revertCustomerActionBonus(match, round, players, Math.max(val, 0), liveActor);
            return;
        }
        if ("player_action_hp_down".equals(type)) {
            revertCustomerHarsh(match, round, players, Math.max(val, 0), liveActor);
            return;
        }
        if ("player_draw".equals(type)) {
            revertCustomerDraw(match, round);
            return;
        }
        if ("player_discard".equals(type) || "player_shield_next".equals(type)
                || "clear_boss_shield".equals(type) || "nullify_next_card".equals(type)
                || "zero_defense_shield".equals(type) || "multiply_next_shield".equals(type)) {
            revertCustomerFace(match, round, type);
        }
    }

    /**
     * 出牌流程里的 actor 已经扣过费用，并且会在效果结算后整行写回。
     * 顾客效果打在出牌者自己身上时，必须改这份内存对象，不能另写一份查询结果再被覆盖。
     */
    private MatchPlayers liveRow(MatchPlayers liveActor, MatchPlayers loaded) {
        if (liveActor != null && loaded != null && loaded.getUserId() != null
                && loaded.getUserId().equals(liveActor.getUserId())) {
            return liveActor;
        }
        return loaded;
    }

    private void revertCustomerHarsh(Matches match, MatchRounds round, List<MatchPlayers> players, int hpRestore,
                                     MatchPlayers liveActor) {
        if (players == null || players.isEmpty()) {
            return;
        }
        int apRestore = 1;
        if (hpRestore <= 0 && apRestore <= 0) {
            return;
        }
        Long targetId = null;
        if (round != null && round.getId() != null) {
            MatchActions harsh = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                    .eq(MatchActions::getMatchId, match.getId())
                    .eq(MatchActions::getRoundId, round.getId())
                    .eq(MatchActions::getActionType, "customer_harsh")
                    .last("LIMIT 1"));
            if (harsh != null) {
                targetId = harsh.getTargetUserId();
            }
        }
        MatchPlayers target = null;
        if (targetId != null) {
            for (MatchPlayers player : players) {
                if (targetId.equals(player.getUserId())) {
                    target = player;
                    break;
                }
            }
        }
        if (target == null) {
            return;
        }
        MatchPlayers mutable = liveRow(liveActor, target);
        mutable.setActionPoints(value(mutable.getActionPoints()) + apRestore);
        int hp = Math.min(value(mutable.getMaxHp()), value(mutable.getCurrentHp()) + hpRestore);
        mutable.setCurrentHp(hp);
        if (hp > 0) {
            mutable.setPlayerStatus("ACTIVE");
            mutable.setReviveStatus(0);
        }
        if (mutable != liveActor) {
            matchPlayersMapper.updateById(mutable);
        }
    }

    private void revertCustomerActionBonus(Matches match, MatchRounds round, List<MatchPlayers> players, int bonus,
                                           MatchPlayers liveActor) {
        if (bonus <= 0 || players == null || players.isEmpty()) {
            return;
        }
        Long targetId = null;
        if (round != null && round.getId() != null) {
            MatchActions grant = matchActionsMapper.selectOne(Wrappers.<MatchActions>lambdaQuery()
                    .eq(MatchActions::getMatchId, match.getId())
                    .eq(MatchActions::getRoundId, round.getId())
                    .eq(MatchActions::getActionType, "customer_grant_ap")
                    .last("LIMIT 1"));
            if (grant != null) {
                targetId = grant.getTargetUserId();
            }
        }
        MatchPlayers target = null;
        if (targetId != null) {
            for (MatchPlayers player : players) {
                if (targetId.equals(player.getUserId())) {
                    target = player;
                    break;
                }
            }
        }
        if (target == null) {
            for (MatchPlayers player : players) {
                if (value(player.getCurrentHp()) <= 0) {
                    continue;
                }
                if (target == null || value(player.getActionPoints()) > value(target.getActionPoints())) {
                    target = player;
                }
            }
        }
        if (target == null) {
            return;
        }
        MatchPlayers mutable = liveRow(liveActor, target);
        int next = Math.max(value(mutable.getBaseActionPoints()), value(mutable.getActionPoints()) - bonus);
        mutable.setActionPoints(next);
        if (mutable != liveActor) {
            matchPlayersMapper.updateById(mutable);
        }
    }

    /** 抽到的牌还在手里才收回牌库。已经打出的不追回。 */
    private void revertCustomerDraw(Matches match, MatchRounds round) {
        if (round == null || round.getId() == null) {
            return;
        }
        List<MatchActions> draws = matchActionsMapper.selectList(Wrappers.<MatchActions>lambdaQuery()
                .eq(MatchActions::getMatchId, match.getId())
                .eq(MatchActions::getRoundId, round.getId())
                .eq(MatchActions::getActionType, "customer_draw"));
        Set<Long> reindexedUsers = new HashSet<>();
        for (MatchActions draw : draws) {
            Long instanceId = parseInstanceId(draw.getExtraData());
            if (instanceId == null) {
                continue;
            }
            MatchCards card = matchCardsMapper.selectById(instanceId);
            if (card == null || !"HAND".equals(card.getZone()) || card.getUserId() == null
                    || !match.getId().equals(card.getMatchId())) {
                continue;
            }
            card.setZone("DECK");
            card.setDrawnRound(null);
            card.setVersion(value(card.getVersion()) + 1);
            matchCardsMapper.updateById(card);
            reindexedUsers.add(card.getUserId());
        }
        for (Long userId : reindexedUsers) {
            reindexDeckOrder(match.getId(), userId);
        }
    }

    private Long parseInstanceId(String extraData) {
        if (extraData == null || extraData.isBlank()) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"instanceId\"\\s*:\\s*(\\d+)")
                .matcher(extraData);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private MatchPlayers pickLivingPlayer(List<MatchPlayers> players) {
        if (players == null || players.isEmpty()) {
            return null;
        }
        List<MatchPlayers> living = players.stream()
                .filter(player -> player != null && value(player.getCurrentHp()) > 0)
                .toList();
        if (living.isEmpty()) {
            return null;
        }
        return living.get(ThreadLocalRandom.current().nextInt(living.size()));
    }

    private void expireRoundBoundHooks(Long matchId) {
        List<MatchPendingEffects> hooks = matchPendingEffectsMapper.selectList(
                Wrappers.<MatchPendingEffects>lambdaQuery()
                        .eq(MatchPendingEffects::getMatchId, matchId)
                        .eq(MatchPendingEffects::getStatus, "PENDING")
                        .in(MatchPendingEffects::getEffectType, List.of(
                                "CHASE_ALLY_ATTACK", "ON_BOSS_HP_LOSS",
                                "ADD_TURN_DAMAGE", "MULTIPLY_TURN_DAMAGE", "MULTIPLY_TURN_SHIELD",
                                "SKIP_BULLY_ATTACK", "NULLIFY_NEXT_CARD", "ZERO_DEFENSE_SHIELD")));
        for (MatchPendingEffects hook : hooks) {
            hook.setRemainingTriggers(0);
            hook.setStatus("RESOLVED");
            matchPendingEffectsMapper.updateById(hook);
        }
    }

    private BossHit dealBossHp(Matches match, MatchPlayers credited, int amount, boolean ignoreShield,
                               BossDmgKind kind, List<CardEffectResp> results) {
        int damage = Math.max(amount, 0);
        int hpNow = value(match.getBossCurrentHp());
        if (damage <= 0) {
            return new BossHit(0, 0, hpNow, hpNow);
        }
        if (kind != BossDmgKind.CARD) {
            damage = applyTurnDamageModifiers(match.getId(), damage);
        }
        BossHit hit = applyBossHpDamage(match, damage, ignoreShield);
        if (hit.hpLoss() > 0 && credited != null) {
            credited.setDamageDealt(value(credited.getDamageDealt()) + hit.hpLoss());
            persistHookPlayer(credited);
        }
        if (kind != BossDmgKind.CHASE && kind != BossDmgKind.HP_LOSS_EXTRA && credited != null) {
            resolveChaseAllyAttack(match, results);
        }
        if (kind != BossDmgKind.HP_LOSS_EXTRA && hit.hpLoss() > 0) {
            resolveBossHpLossExtras(match, results);
        }
        return hit;
    }

    private void persistHookPlayer(MatchPlayers player) {
        if (player != null && player.getId() != null) {
            matchPlayersMapper.updateById(player);
        }
    }

    private void resolveChaseAllyAttack(Matches match, List<CardEffectResp> results) {
        for (MatchPendingEffects hook : listHookPendings(match.getId(), "CHASE_ALLY_ATTACK")) {
            MatchPlayers owner = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                    .eq(MatchPlayers::getMatchId, match.getId())
                    .eq(MatchPlayers::getUserId, hook.getSourceUserId())
                    .last("LIMIT 1"));
            if (owner == null || value(owner.getCurrentHp()) <= 0) {
                continue;
            }
            int extra = Math.max(value(hook.getEffectValue()), 0);
            int at = results == null ? 0 : results.size();
            BossHit hit = dealBossHp(match, owner, extra, false, BossDmgKind.CHASE, results);
            if (results != null && extra > 0) {
                results.add(at, new CardEffectResp("CHASE_ALLY_ATTACK", "IMMEDIATE", "BOSS", null,
                        extra, extra, hit.hpBefore(), hit.hpAfter(), false,
                        match.getCurrentRound(), hook.getId(), withBossHitExtra(hook.getExtraData(), hit)));
            }
        }
    }

    private void resolveBossHpLossExtras(Matches match, List<CardEffectResp> results) {
        for (MatchPendingEffects hook : listHookPendings(match.getId(), "ON_BOSS_HP_LOSS")) {
            MatchPlayers owner = matchPlayersMapper.selectOne(Wrappers.<MatchPlayers>lambdaQuery()
                    .eq(MatchPlayers::getMatchId, match.getId())
                    .eq(MatchPlayers::getUserId, hook.getSourceUserId())
                    .last("LIMIT 1"));
            if (owner == null || value(owner.getCurrentHp()) <= 0) {
                continue;
            }
            int extra = Math.max(value(hook.getEffectValue()), 1);
            int at = results == null ? 0 : results.size();
            BossHit hit = dealBossHp(match, owner, extra, true, BossDmgKind.HP_LOSS_EXTRA, results);
            if (results != null && extra > 0) {
                results.add(at, new CardEffectResp("ON_BOSS_HP_LOSS", "IMMEDIATE", "BOSS", null,
                        extra, extra, hit.hpBefore(), hit.hpAfter(), false,
                        match.getCurrentRound(), hook.getId(), withBossHitExtra(hook.getExtraData(), hit)));
            }
        }
    }

    private void resolveCounterOnHit(Matches match, MatchPlayers player) {
        MatchPendingEffects counter = findHookPending(match.getId(), player.getUserId(), "COUNTER_ON_HIT");
        if (counter == null) {
            return;
        }
        consumePendingGuard(counter);
        int extra = Math.max(value(counter.getEffectValue()), 0);
        // 反击和霸凌者出手在同一刻结算，防御姿态的 14 点盾还在。按卡面扣血，不先垫护盾。
        dealBossHp(match, player, extra, true, BossDmgKind.COUNTER, null);
    }

    private BossHit applyBossHpDamage(Matches match, int rawDamage, boolean ignoreShield) {
        int damage = Math.max(rawDamage, 0);
        int shieldAbsorbed = 0;
        if (!ignoreShield) {
            int shield = value(match.getBossCurrentShield());
            shieldAbsorbed = Math.min(shield, damage);
            match.setBossCurrentShield(shield - shieldAbsorbed);
            damage = damage - shieldAbsorbed;
        }
        int before = value(match.getBossCurrentHp());
        int after = Math.max(0, before - damage);
        match.setBossCurrentHp(after);
        return new BossHit(before - after, shieldAbsorbed, before, after);
    }

    private record BossHit(int hpLoss, int shieldAbsorbed, int hpBefore, int hpAfter) {
    }

    private void applyBullyRoundSkills(Matches match, List<MatchPlayers> players) {
        Bullies bully = match.getBullyId() == null ? null : bulliesMapper.selectById(match.getBullyId());
        BullyCatalog.BullySkill skill = BullyCatalog.parse(bully);
        BullyCatalog.RoundState previous = BullyCatalog.readRoundState(match.getBullyRoundData());
        int customerDelta = value(match.getBossCurrentAttack()) - value(match.getBossBaseAttack());
        int fullAttack = Math.max(0, BullyCatalog.rollAttack(countSalesPlayers(players)) + customerDelta);
        boolean defense = BullyCatalog.rollDefenseStance();
        int currentAttack = defense ? fullAttack / 2 : fullAttack;
        boolean focusRolled = !defense && skill.is(BullyCatalog.PATTERN_FOCUS_TOP_DAMAGE);
        Map<Long, Integer> snapshots = new LinkedHashMap<>();
        for (MatchPlayers player : players) {
            snapshots.put(player.getUserId(), value(player.getDamageDealt()));
        }
        BullyCatalog.RoundState next = new BullyCatalog.RoundState(
                defense,
                focusRolled,
                previous.halfSwingNextRound(),
                false,
                snapshots,
                fullAttack);
        match.setBossCurrentAttack(currentAttack);
        match.setBossCurrentShield(defense ? BullyCatalog.DEFENSE_SHIELD : 0);
        match.setBullyRoundData(BullyCatalog.writeRoundState(next));
    }

    private void maybeSchedulePairHalfSwing(Matches match, BullyCatalog.BullySkill skill,
                                            Set<Long> livingAtStart, Map<Long, Integer> hpLoss) {
        if (!skill.is(BullyCatalog.PATTERN_BOTH_HALF_SWING) || livingAtStart.size() != 2) {
            return;
        }
        for (Long userId : livingAtStart) {
            if (hpLoss.getOrDefault(userId, 0) > BullyCatalog.PAIR_CHIP_THRESHOLD) {
                return;
            }
        }
        BullyCatalog.RoundState state = BullyCatalog.readRoundState(match.getBullyRoundData());
        match.setBullyRoundData(BullyCatalog.writeRoundState(state.withHalfSwingNextRound(true)));
    }

    private MatchPlayers pickLowestHpTarget(List<MatchPlayers> players) {
        List<MatchPlayers> lowest = new ArrayList<>();
        for (MatchPlayers player : players) {
            if (player == null || value(player.getCurrentHp()) <= 0) {
                continue;
            }
            if (lowest.isEmpty()) {
                lowest.add(player);
                continue;
            }
            int cmp = compareHpRatio(player, lowest.get(0));
            if (cmp < 0) {
                lowest.clear();
                lowest.add(player);
            } else if (cmp == 0) {
                lowest.add(player);
            }
        }
        if (lowest.isEmpty()) {
            return null;
        }
        return lowest.get(ThreadLocalRandom.current().nextInt(lowest.size()));
    }

    /** 按剩余血量比例比较，避免销售 50 血开局永远比采购 75 血更低。 */
    private int compareHpRatio(MatchPlayers left, MatchPlayers right) {
        int leftMax = Math.max(value(left.getMaxHp()), 1);
        int rightMax = Math.max(value(right.getMaxHp()), 1);
        return Long.compare((long) value(left.getCurrentHp()) * rightMax,
                (long) value(right.getCurrentHp()) * leftMax);
    }

    private Long pickHighestRoundDamageTarget(List<MatchPlayers> players, Map<Long, Integer> snapshots) {
        MatchPlayers chosen = null;
        int bestDelta = Integer.MIN_VALUE;
        for (MatchPlayers player : players) {
            if (value(player.getCurrentHp()) <= 0) {
                continue;
            }
            int delta = value(player.getDamageDealt()) - snapshots.getOrDefault(player.getUserId(), 0);
            if (chosen == null || delta > bestDelta || (delta == bestDelta && isSales(player) && !isSales(chosen))) {
                chosen = player;
                bestDelta = delta;
            }
        }
        return chosen == null ? null : chosen.getUserId();
    }

    private boolean isSales(MatchPlayers player) {
        return player != null && SALES.equals(player.getDeptType());
    }

    private int countSalesPlayers(List<MatchPlayers> players) {
        if (players == null) {
            return 1;
        }
        int count = 0;
        for (MatchPlayers player : players) {
            if (isSales(player)) {
                count++;
            }
        }
        return count;
    }

    private int countSalesMembers(List<RoomMembers> members) {
        if (members == null) {
            return 1;
        }
        int count = 0;
        for (RoomMembers member : members) {
            if (member != null && SALES.equals(member.getDeptType())) {
                count++;
            }
        }
        return count;
    }

    private String deptLabel(MatchPlayers player) {
        if (player == null) {
            return "护卫";
        }
        if (SALES.equals(player.getDeptType())) {
            return "销售部";
        }
        if (PURCHASE.equals(player.getDeptType())) {
            return "采购部";
        }
        return "护卫";
    }

    private String livingDeptTarget(List<MatchPlayers> players) {
        LinkedHashSet<String> labels = new LinkedHashSet<>();
        if (players != null) {
            for (MatchPlayers player : players) {
                if (player != null && value(player.getCurrentHp()) > 0) {
                    labels.add(deptLabel(player));
                }
            }
        }
        if (labels.isEmpty()) {
            return "all";
        }
        return String.join("、", labels);
    }

    private String uiTarget(MatchPlayers player) {
        return deptLabel(player);
    }

    private BullyHud describeBullyHud(Matches match, Bullies bully, List<MatchPlayers> players) {
        BullyCatalog.BullySkill skill = BullyCatalog.parse(bully);
        BullyCatalog.RoundState state = BullyCatalog.readRoundState(match.getBullyRoundData());
        int shield = value(match.getBossCurrentShield());
        if (skill.pattern().isBlank()) {
            return new BullyHud(shield, null, null, 0, "", "");
        }
        int triggered = 0;
        String target = livingDeptTarget(players);
        String actionText = skill.summary();
        if (skill.is(BullyCatalog.PATTERN_FOCUS_LOW_HP)) {
            MatchPlayers focused = pickLowestHpTarget(players);
            target = uiTarget(focused);
            triggered = 1;
            actionText = "本回合点名" + deptLabel(focused);
        } else if (skill.is(BullyCatalog.PATTERN_ROUND_SHIELD)) {
            triggered = state.defenseStance() ? 1 : 0;
            actionText = state.defenseStance() ? "本回合半伤" : "本回合全力出手";
        } else if (skill.is(BullyCatalog.PATTERN_FOCUS_TOP_DAMAGE)) {
            triggered = state.focusRolled() ? 1 : 0;
            if (state.focusRolled()) {
                Long userId = pickHighestRoundDamageTarget(players, state.snapshots());
                MatchPlayers focused = players.stream()
                        .filter(player -> Objects.equals(player.getUserId(), userId))
                        .findFirst().orElse(null);
                target = uiTarget(focused);
                actionText = "本回合盯" + deptLabel(focused) + "输出";
            } else {
                actionText = "本回合半伤";
            }
        } else if (skill.is(BullyCatalog.PATTERN_BOTH_HALF_SWING)) {
            triggered = state.halfSwingThisRound() ? 1 : 0;
            actionText = state.halfSwingThisRound() ? "本回合追加半伤" : "挡住双人会再抽刀";
        }
        String summary = skill.summary().isBlank() ? null : skill.summary();
        String skillType = skill.pattern().isBlank() ? null : skill.pattern();
        return new BullyHud(shield, skillType, summary, triggered, target, actionText);
    }

    private record BullyHud(Integer shield, String skillType, String summary, Integer triggered,
                            String target, String actionText) {
    }

    private int value(Integer number) {
        return number == null ? 0 : number;
    }

    private long nextVersion(Long version) {
        return version == null ? 1L : version + 1L;
    }
}
