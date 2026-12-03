package cc.shturl.wa.demo.service.impl;

import cc.shturl.wa.common.exception.BusinessException;
import cc.shturl.wa.demo.dto.req.EndTurnReq;
import cc.shturl.wa.demo.dto.req.PlayCardReq;
import cc.shturl.wa.demo.entity.CardEffects;
import cc.shturl.wa.demo.entity.Cards;
import cc.shturl.wa.demo.entity.MatchCards;
import cc.shturl.wa.demo.entity.MatchPlayers;
import cc.shturl.wa.demo.entity.MatchRounds;
import cc.shturl.wa.demo.entity.Matches;
import cc.shturl.wa.demo.mapper.CardEffectsMapper;
import cc.shturl.wa.demo.mapper.CardsMapper;
import cc.shturl.wa.demo.mapper.MatchCardsMapper;
import cc.shturl.wa.demo.mapper.MatchPlayersMapper;
import cc.shturl.wa.demo.mapper.MatchRoundsMapper;
import cc.shturl.wa.demo.mapper.MatchesMapper;
import cc.shturl.wa.demo.service.MatchService;
import cc.shturl.wa.demo.service.TutorialPartnerPolicy;
import cc.shturl.wa.demo.service.TutorialPartnerPolicy.Candidate;
import cc.shturl.wa.demo.service.TutorialPartners;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 教学人机在自己的回合按正常规则出牌，然后结束回合。
 */
@Service
public class TutorialPartnerBrain {
    private static final Logger log = LoggerFactory.getLogger(TutorialPartnerBrain.class);
    private static final String SALES = "sales";
    private static final String PURCHASE = "purchase";

    private final TutorialPartners tutorialPartners;
    private final MatchService matchService;
    private final MatchesMapper matchesMapper;
    private final MatchPlayersMapper matchPlayersMapper;
    private final MatchRoundsMapper matchRoundsMapper;
    private final MatchCardsMapper matchCardsMapper;
    private final CardsMapper cardsMapper;
    private final CardEffectsMapper cardEffectsMapper;

    public TutorialPartnerBrain(TutorialPartners tutorialPartners, MatchService matchService,
                                MatchesMapper matchesMapper, MatchPlayersMapper matchPlayersMapper,
                                MatchRoundsMapper matchRoundsMapper, MatchCardsMapper matchCardsMapper,
                                CardsMapper cardsMapper, CardEffectsMapper cardEffectsMapper) {
        this.tutorialPartners = tutorialPartners;
        this.matchService = matchService;
        this.matchesMapper = matchesMapper;
        this.matchPlayersMapper = matchPlayersMapper;
        this.matchRoundsMapper = matchRoundsMapper;
        this.matchCardsMapper = matchCardsMapper;
        this.cardsMapper = cardsMapper;
        this.cardEffectsMapper = cardEffectsMapper;
    }

    @Scheduled(fixedDelay = 1500, initialDelay = 20000)
    public void playPartnerTurns() {
        List<Long> partnerIds = tutorialPartners.ids();
        if (partnerIds.isEmpty()) {
            return;
        }
        List<Matches> live = matchesMapper.selectList(Wrappers.<Matches>lambdaQuery()
                .eq(Matches::getStatus, 1)
                .eq(Matches::getPhase, "PLAYER_ACTION"));
        for (Matches match : live) {
            try {
                playMatch(match.getId(), partnerIds);
            } catch (Exception ex) {
                log.warn("Tutorial partner failed matchId={}: {}", match.getId(), ex.getMessage());
            }
        }
    }

    private void playMatch(Long matchId, List<Long> partnerIds) throws InterruptedException {
        Turn turn = loadTurn(matchId, partnerIds);
        if (turn == null) {
            return;
        }
        int played = 0;
        Set<Long> skipped = new HashSet<>();
        while (played < 8) {
            turn = loadTurn(matchId, partnerIds);
            if (turn == null) {
                return;
            }
            List<Candidate> choices = hand(turn).stream()
                    .filter(card -> !skipped.contains(card.instanceId()))
                    .toList();
            Candidate choice = TutorialPartnerPolicy.best(
                    choices, turn.actionPoints, turn.selfHp, turn.selfMax, turn.allyHp, turn.allyMax, turn.dept);
            if (choice == null) {
                break;
            }
            try {
                matchService.playCard(turn.partnerId, matchId, new PlayCardReq(
                        choice.instanceId(),
                        choice.needsPlayerTarget() ? "PLAYER" : "BOSS",
                        choice.needsPlayerTarget() ? turn.helpTargetId : null,
                        "partner-" + UUID.randomUUID(),
                        turn.version));
                played++;
                Thread.sleep(700);
            } catch (BusinessException ex) {
                skipped.add(choice.instanceId());
                if (skipped.size() > 8) {
                    break;
                }
            }
        }
        turn = loadTurn(matchId, partnerIds);
        if (turn == null) {
            return;
        }
        if (played > 0) {
            Thread.sleep(400);
        }
        try {
            matchService.endTurn(turn.partnerId, matchId, new EndTurnReq(
                    "partner-end-" + UUID.randomUUID(), turn.version));
            log.info("Tutorial partner ended turn matchId={} cards={}", matchId, played);
        } catch (BusinessException ex) {
            log.info("Tutorial partner end turn skipped matchId={}: {}", matchId, ex.getMessage());
        }
    }

    private List<Candidate> hand(Turn turn) {
        List<MatchCards> cards = matchCardsMapper.selectList(Wrappers.<MatchCards>lambdaQuery()
                .eq(MatchCards::getMatchId, turn.matchId)
                .eq(MatchCards::getUserId, turn.partnerId)
                .eq(MatchCards::getZone, "HAND"));
        List<Candidate> choices = new ArrayList<>();
        for (MatchCards instance : cards) {
            Cards card = instance.getCardId() == null ? null : cardsMapper.selectById(instance.getCardId());
            if (card == null || card.getStatus() == null || card.getStatus() != 1) {
                continue;
            }
            if (!canUse(turn.dept, card.getDeptType())) {
                continue;
            }
            List<CardEffects> effects = cardEffectsMapper.selectList(Wrappers.<CardEffects>lambdaQuery()
                    .eq(CardEffects::getCardId, card.getId())
                    .orderByAsc(CardEffects::getEffectOrder, CardEffects::getId));
            if (effects.isEmpty()) {
                continue;
            }
            List<String> types = effects.stream().map(CardEffects::getEffectType).toList();
            List<Integer> values = effects.stream().map(CardEffects::getValue).toList();
            boolean needsTarget = effects.stream().anyMatch(effect -> "ANY_PLAYER".equals(effect.getEffectScope()));
            choices.add(new Candidate(instance.getId(), card.getCost() == null ? 0 : card.getCost(), types, values, needsTarget));
        }
        return choices;
    }

    private Turn loadTurn(Long matchId, List<Long> partnerIds) {
        Matches match = matchesMapper.selectById(matchId);
        if (match == null || match.getStatus() == null || match.getStatus() != 1
                || !"PLAYER_ACTION".equals(match.getPhase())) {
            return null;
        }
        List<MatchPlayers> players = matchPlayersMapper.selectList(Wrappers.<MatchPlayers>lambdaQuery()
                .eq(MatchPlayers::getMatchId, matchId));
        MatchPlayers partner = players.stream()
                .filter(player -> partnerIds.contains(player.getUserId()))
                .findFirst()
                .orElse(null);
        if (partner == null || !living(partner) || ended(partner)) {
            return null;
        }
        MatchRounds round = matchRoundsMapper.selectOne(Wrappers.<MatchRounds>lambdaQuery()
                .eq(MatchRounds::getMatchId, matchId)
                .eq(MatchRounds::getRoundNo, match.getCurrentRound())
                .last("LIMIT 1"));
        if (round == null || round.getFirstPlayerUserId() == null) {
            return null;
        }
        MatchPlayers first = players.stream()
                .filter(player -> round.getFirstPlayerUserId().equals(player.getUserId()))
                .findFirst()
                .orElse(null);
        boolean partnerFirst = partner.getUserId().equals(round.getFirstPlayerUserId());
        boolean firstDone = first == null || !living(first) || ended(first);
        if (!partnerFirst && !firstDone) {
            return null;
        }
        MatchPlayers ally = players.stream()
                .filter(player -> !partner.getUserId().equals(player.getUserId()))
                .findFirst()
                .orElse(partner);
        Long helpTarget = helpTarget(partner, ally);
        return new Turn(matchId, partner.getUserId(), match.getVersion() == null ? 0L : match.getVersion(),
                partner.getDeptType(), value(partner.getActionPoints()),
                value(partner.getCurrentHp()), value(partner.getMaxHp()),
                value(ally.getCurrentHp()), value(ally.getMaxHp()), helpTarget);
    }

    private Long helpTarget(MatchPlayers partner, MatchPlayers ally) {
        if (!living(ally)) {
            return partner.getUserId();
        }
        if (!living(partner)) {
            return ally.getUserId();
        }
        int partnerRatio = value(partner.getMaxHp()) <= 0 ? 100
                : value(partner.getCurrentHp()) * 100 / value(partner.getMaxHp());
        int allyRatio = value(ally.getMaxHp()) <= 0 ? 100
                : value(ally.getCurrentHp()) * 100 / value(ally.getMaxHp());
        if (allyRatio < partnerRatio) {
            return ally.getUserId();
        }
        if (partnerRatio < allyRatio) {
            return partner.getUserId();
        }
        return ally.getUserId();
    }

    private static boolean living(MatchPlayers player) {
        return player != null && "ACTIVE".equals(player.getPlayerStatus()) && value(player.getCurrentHp()) > 0;
    }

    private static boolean ended(MatchPlayers player) {
        return player.getEndedTurn() != null && player.getEndedTurn() == 1;
    }

    private static int value(Integer number) {
        return number == null ? 0 : number;
    }

    private static boolean canUse(String actorDept, String cardDept) {
        String actor = actorDept == null ? "" : actorDept.trim().toLowerCase();
        String card = cardDept == null ? "" : cardDept.trim().toLowerCase();
        if (card.isEmpty()) {
            return false;
        }
        if (!SALES.equals(card) && !PURCHASE.equals(card)) {
            return true;
        }
        return card.equals(actor);
    }

    private record Turn(Long matchId, Long partnerId, Long version, String dept, int actionPoints,
                        int selfHp, int selfMax, int allyHp, int allyMax, Long helpTargetId) {
    }
}
