<template>
  <div class="battle-page" :class="{ 'is-en': lang === 'en' }" :style="{ '--battle-bg': bgImage ? `url(${bgImage})` : '' }">
    <BackButton to="" :text="t('放弃对战')" @click="handleLeave" />
    <LangSwitch class="battle-lang" />

    <template v-if="battleReady">
    <div class="battle-main">
      <section class="battle-stage">
        <div class="stage-bg">
          <div class="turn-info">{{ t('回合') }} {{ turnNumber }}</div>
          <div class="battle-status-row">
            <div class="status-col">
              <span class="status-pill" :class="{ 'is-customer-live': !!customerPortraitClass }">{{ customerStatusText }}</span>
              <span class="status-pill">{{ actionOrderText }}</span>
            </div>
            <span v-if="activePhase === 'REVIVE_WAIT'" class="status-pill revive-wait-tag">{{ t('等待复活中…') }}</span>
            <span v-if="stuckCancelAvailable" class="status-pill revive-wait-tag">{{ t('可申请卡死取消') }}</span>
            <span v-if="statusBullyActionText" class="status-pill">{{ statusBullyActionText }}</span>
            <span v-if="isSelectingFirstPlayer" class="status-pill">先手状态：{{ firstPlayerStatusText }}</span>
          </div>
          <div
            ref="bullyHudRef"
            class="bully-status-hud"
            :class="{ 'is-flash': bullyHpFlash, 'is-atk-down': bullyAtkMode === 'down', 'is-atk-up': bullyAtkMode === 'up' }"
            :data-tutorial="tutorial.step === 'battle-bully' ? 'battle-bully' : (tutorial.step === 'battle-goal' ? 'battle-goal' : undefined)"
          >
            <BullyCard />
          </div>
          <div class="action-log-panel">
            <div class="action-log-title">{{ t('战斗记录') }}</div>
            <div ref="actionLogListRef" class="action-log-list">
              <div v-if="actionLog.length === 0" class="action-log-empty">{{ t('等待行动…') }}</div>
              <div v-for="entry in actionLog" :key="entry.key" class="action-log-item">{{ lang === 'en' ? entry.en : entry.zh }}</div>
            </div>
          </div>

        </div>
      </section>
    </div>

    <div v-if="isSelectingFirstPlayer" class="first-player-overlay">
      <div class="first-player-card">
        <h2>{{ room.isHost ? t('选择本局先手') : t('等待房主选择先手') }}</h2>
        <p>{{ t('双方查看手牌后，由房主决定谁先出牌。队友当前手牌显示在其吉祥物下方。') }}</p>
        <div class="first-player-actions">
          <el-button
            v-for="player in players"
            :key="player.userId"
            :disabled="!canChooseFirstPlayer"
            type="primary"
            @click="chooseFirst(player.userId)"
          >
            {{ t(player.dept || '玩家') }} {{ t('先手') }}
          </el-button>
        </div>
      </div>
    </div>

    <footer class="battle-footer">
      <div class="footer-row">
        <div ref="drawPileRef" class="draw-pile card-area-highlight" :class="{ 'is-pulse': pilePulse }" @click="showDeckModal = true">
          <div class="pile-back" :style="cardBackStyle" aria-hidden="true" />
          <span class="pile-count">{{ activeDeckCount }}</span>
          <span class="pile-label">{{ t('牌库') }}</span>
        </div>

        <div class="center-stack">
          <div ref="fundsWrapRef" class="funds-indicator-wrap funds-indicator-highlight" :class="{ 'is-pulse': fundsPulse }" :style="fundsIndicatorStyle">
            <div class="funds-indicator"><img class="funds-icon" :src="fundsIcon" alt="" />{{ t('调用机会') }} {{ currentFunds }}/{{ fundsCap }}</div>
          </div>
          <div class="hand-actions-row">
            <button class="finish-btn" type="button" :data-tutorial="tutorial.step === 'battle-end' ? 'battle-end' : undefined" :style="finishBtnStyle" :disabled="!canActWithActivePlayer || bullyFxPlaying || heroFxPlaying" @click="endTurn" :aria-label="t('结束回合')" />
          </div>

          <div
            ref="handCardsRef"
            class="hand-cards"
            :data-tutorial="tutorial.step === 'battle-play' ? 'battle-play' : undefined"
            :class="{ 'is-waiting': !canRevealHand, 'is-mult': handMultPulse }"
            :style="{ '--card-width': cardWidth + 'px', '--hand-slot-width': handSlotWidth + 'px', '--hand-overlap': handOverlap + 'px', '--cost-top': cardCostTop + 'px', '--cost-left': cardCostLeft + 'px', '--cost-size': cardCostSize + 'px', '--dept-top': cardDeptTop + 'px', '--dept-left': cardDeptLeft + 'px', '--name-top': cardNameTop + 'px', '--name-left': cardNameLeft + 'px', '--desc-top': cardDescTop + 'px', '--desc-left': cardDescLeft + 'px', '--tag-top': cardTagTop + 'px', '--tag-left': cardTagLeft + 'px', '--effect-top': cardEffectTop + 'px', '--effect-left': cardEffectLeft + 'px', '--effect-size': cardEffectSize + 'px' }"
          >
            <div v-if="handStamps.length" class="hand-stamps">
              <span v-for="stamp in handStamps" :key="stamp.text" class="hand-stamp" :class="stamp.kind">{{ stamp.text }}</span>
            </div>
            <template v-if="canRevealHand">
              <div
                v-for="(card, index) in activeHand"
                :key="card.id"
                class="hand-flip"
                :class="{ 'is-flipped': handFlipped, 'is-boosted': !!boostedBadge(card) }"
                :style="{ '--flip-delay': `${Math.min(index, 6) * 55}ms`, '--hand-z': index + 1 }"
              >
                <div class="hand-flip-inner">
                  <div class="hand-flip-face hand-flip-back" :style="cardBackStyle" />
                  <div class="hand-flip-face hand-flip-front">
                    <CardItem
                      :name="card.name"
                      :dept="card.dept"
                      :cost="card.cost"
                      :type="card.type"
                      :description="boostedDescription(card)"
                      :damage="card.damage || 0"
                      :shield="card.shield || 0"
                      :image-url="card.imageUrl"
                      :badge="boostedBadge(card)"
                      :disabled="!canActWithActivePlayer || !canAffordCard(card) || heroFxPlaying"
                      @play="playCard(card)"
                    />
                  </div>
                </div>
              </div>
              <div v-if="activeHandCount === 0" class="hand-empty">{{ t('当前回合手牌已用完') }}</div>
            </template>
            <template v-else>
              <div
                v-for="n in hiddenHandCount"
                :key="`hand-back-${n}`"
                class="hand-card-back"
                :style="cardBackStyle"
                aria-hidden="true"
              />
              <div class="hand-wait-hint">{{ t('等待自己的回合') }}</div>
            </template>
          </div>
        </div>

        <div class="discard-pile">
          <el-icon :size="20"><Delete /></el-icon>
          <span class="pile-count">{{ activeDiscardCount }}</span>
          <span class="pile-label">{{ t('弃牌') }}</span>
        </div>
      </div>
    </footer>

    <el-dialog
      v-model="showDeckModal"
      :title="lang === 'en' ? `P${currentUserSeat + 1} deck` : `P${currentUserSeat + 1} 本局卡牌`"
      width="960px"
      class="deck-dialog"
      append-to-body
      :z-index="200000"
    >
      <div v-if="matchDeckCards.length === 0" class="deck-empty">{{ t('暂无牌组数据') }}</div>
      <template v-else>
        <p class="deck-privacy-hint">本局牌组已抽取完成，可查看全部 {{ matchDeckCards.length }} 张卡牌信息。</p>
        <div class="deck-grid" style="--card-width: 168px">
          <CardItem
            v-for="card in matchDeckCards"
            :key="card.id"
            class="deck-card-item"
            :name="card.name"
            :dept="card.dept"
            :cost="card.cost"
            :type="card.type"
            :description="card.description"
            :damage="card.damage || 0"
            :shield="card.shield || 0"
            :image-url="card.imageUrl"
            disabled
          />
        </div>
      </template>
    </el-dialog>

    <Teleport to="body">
      <div v-if="showTargetDialog" class="target-overlay" @click.self="cancelTargetDialog">
        <div class="target-dialog target-dialog-highlight" :style="{ '--choose-player-bg': `url(${choosePlayerBg})`, '--p1-btn-bg': `url(${p1BtnBg})`, '--p2-btn-bg': `url(${p2BtnBg})`, '--frame-w': frameW + 'px', '--frame-h': frameH + 'px', '--bg-w': bgW + 'px', '--bg-h': bgH + 'px' }">
          <div class="target-dialog-title">
            <span class="target-title-box target-title-main" :style="{ position: 'relative', top: titleTop + 'px', left: titleLeft + 'px' }">{{ pendingTargetCard?.type === 'defend' ? '选择防御目标' : pendingTargetCard?.type === 'support' ? '选择辅助目标' : '选择加血目标' }}</span>
          </div>
          <div class="target-dialog-desc">
            <span class="target-title-box target-title-sub" :style="{ position: 'relative', top: descTop + 'px', left: descLeft + 'px' }">请选择本次{{ pendingTargetCard?.type === 'defend' ? '防御' : pendingTargetCard?.type === 'support' ? '辅助' : '加血' }}对象</span>
          </div>
          <div class="target-dialog-list">
            <div v-for="player in targetablePlayers" :key="player.userId" class="target-player-wrapper">
              <div class="target-player-label" :style="{ position: 'relative', top: (player.seatNo === 0 ? p1LabelTop : p2LabelTop) + 'px', left: (player.seatNo === 0 ? p1LabelLeft : p2LabelLeft) + 'px' }">
                {{ player.dept || '玩家' }}<span class="target-player-role">（{{ player.userId === user.userId ? '自己' : '队友' }}）</span>
              </div>
              <button
                class="target-player-btn"
                type="button"
                :class="player.seatNo === 0 ? 'target-player-btn-p1' : 'target-player-btn-p2'"
                :disabled="pendingTargetUserId === player.userId"
                :style="{ position: 'relative', top: (player.seatNo === 0 ? p1BtnTop : p2BtnTop) + 'px', left: (player.seatNo === 0 ? p1BtnLeft : p2BtnLeft) + 'px' }"
                @click="confirmTarget(player.userId)"
              />
            </div>
          </div>
          <button class="target-dialog-close" type="button" @click="cancelTargetDialog" aria-label="取消">×</button>
        </div>
      </div>
    </Teleport>


    <!-- 游戏结束结算弹窗 -->
    <Teleport to="body">
      <div v-if="game.isGameOver" class="result-overlay">
        <div class="result-panel" :class="game.isVictory ? 'is-win' : 'is-lose'">
          <img class="result-bg-img" :src="game.isVictory ? resultWinBg : resultLoseBg" alt="" />
          <div class="result-content" :class="{ 'has-unlock': game.isVictory && !!resultUnlockedCard }">
            <div class="result-header">
              <h1 :class="game.isVictory ? 'win' : 'lose'">{{ resultTitle }}</h1>
            </div>
            <div class="result-mid">
              <div class="stats-panel">
                <p>对局回合：{{ resultRounds }}</p>
                <p>对局结果：{{ resultTitle }}</p>
                <p v-if="resultVoid" class="void-hint">本局作废，不占用今日任务局数和每周前三局，也不发任务金币。</p>
                <p>霸凌者剩余 HP：{{ game.bullyHP }}/{{ game.maxBullyHP }}</p>
                <p>P1 最终血量：{{ resultPlayer1Hp }}/{{ resultPlayer1MaxHp }} <span v-if="resultPlayer1Dead" class="dead-tag">（阵亡）</span></p>
                <p>P2 最终血量：{{ resultPlayer2Hp }}/{{ resultPlayer2MaxHp }} <span v-if="resultPlayer2Dead" class="dead-tag">（阵亡）</span></p>
                <p v-if="resultRewardMoney > 0" class="points-reward">获得酬劳：+{{ resultRewardMoney }} 金币</p>
              </div>
              <div v-if="game.isVictory && resultUnlockedCard" class="unlock-panel">
                <p class="unlock-title">本局解锁</p>
                <div class="unlock-card-wrap">
                  <CardItem
                    :name="resultUnlockedCard.name"
                    :dept="resultUnlockedCard.deptType || ''"
                    :cost="resultUnlockedCard.cost ?? 0"
                    :type="resultUnlockedCard.cardType || 'support'"
                    :description="resultUnlockedCard.description || ''"
                    :damage="0"
                    :shield="0"
                    :image-url="resultUnlockedCard.imageUrl"
                  />
                </div>
                <p class="unlock-hint">已加入卡牌图鉴</p>
              </div>
              <div v-else-if="game.isVictory && settlementFetched && !resultUnlockedCard" class="unlock-panel unlock-complete">
                <p class="unlock-title">图鉴已集齐</p>
                <p class="unlock-hint">本局没有新的收藏卡</p>
              </div>
            </div>
            <div class="btn-group">
              <el-button class="btn-hall" type="primary" @click="$router.push('/game-hall')">返回大厅</el-button>
              <p v-if="!game.isVictory && !resultVoid" class="revive-unavailable">复活仅在队友存活时可用，对局已结束无法复活</p>
            </div>
          </div>
        </div>
      </div>
    </Teleport>

    <!-- 好友掉线弹窗 -->
    <Teleport to="body">
      <div v-if="showDisconnectDialog" class="disconnect-overlay">
        <div class="disconnect-modal">
          <h2 class="disconnect-title">好友已掉线</h2>
          <p class="disconnect-desc">是否等待好友重新连接？刷新页面不会立刻判负。若结束对局，将记失败并占用今日任务局数。</p>
          <p class="disconnect-countdown">最多等待 {{ disconnectCountdown }} 秒</p>
          <div class="disconnect-actions">
            <el-button size="large" @click="endMatchDueToDisconnect">结束对局</el-button>
            <el-button type="primary" size="large" @click="dismissDisconnectDialog">
              继续等待
            </el-button>
          </div>
        </div>
      </div>
    </Teleport>

    <!-- 离开对战：放弃占槽 / 卡死作废 -->
    <Teleport to="body">
      <div v-if="showLeaveDialog" class="disconnect-overlay">
        <div class="disconnect-modal leave-modal">
          <h2 class="disconnect-title">离开对战</h2>
          <p class="disconnect-desc">
            放弃将记为失败，并占用今日任务局数，无法再刷该局奖励。
            若对局卡死、刷新后仍重连不上，请选「对局异常」（每人每天只能作废 1 局，不记胜负、不占今日和每周前三局）。只要局里有人当天已经作废过，其他人也不能再作废。
          </p>
          <p v-if="stuckCancelRemainSeconds > 0" class="disconnect-countdown">
            还不能作废，请再等 {{ formatStuckWait(stuckCancelRemainSeconds) }}。
          </p>
          <p v-else-if="voidWaitHint" class="disconnect-countdown">{{ voidWaitHint }}</p>
          <div class="leave-actions">
            <el-button type="danger" size="large" :loading="leavingMatch" @click="confirmAbandon">放弃对局</el-button>
            <el-button size="large" :loading="leavingMatch" @click="confirmVoidStuck">对局异常，取消本局</el-button>
            <el-button type="primary" size="large" :disabled="leavingMatch" @click="showLeaveDialog = false">继续对战</el-button>
          </div>
        </div>
      </div>
    </Teleport>

    <Teleport to="body">
      <div v-if="showVoidBlockedDialog" class="disconnect-overlay void-blocked-overlay">
        <div class="disconnect-modal leave-modal">
          <h2 class="disconnect-title">无法作废本局</h2>
          <p class="disconnect-desc">{{ voidBlockedMessage }}</p>
          <div class="leave-actions">
            <el-button type="primary" size="large" @click="showVoidBlockedDialog = false">知道了</el-button>
          </div>
        </div>
      </div>
    </Teleport>

    <Teleport to="body">
      <div v-if="showReviveDialog" class="revive-overlay">
        <div class="revive-stage" @click.stop>
          <video
            v-if="canShowRevive"
            :key="currentReviveAdVideo"
            ref="reviveVideoRef"
            class="revive-video"
            :src="currentReviveAdVideo"
            controls
            playsinline
            autoplay
            preload="auto"
            controlslist="nodownload nofullscreen noremoteplayback noplaybackrate"
            disablepictureinpicture
            disableremoteplayback
            @timeupdate="onReviveTimeUpdate"
            @seeking="lockReviveSeek"
            @seeked="lockReviveSeek"
            @ratechange="lockRevivePlaybackRate"
            @contextmenu.prevent
            @ended="reviveVideoWatched = true"
            @error="reviveVideoError = '视频加载失败，请检查文件是否存在或文件名是否正确'"
          />
          <div v-else class="revive-video revive-video-placeholder" />
          <div class="revive-header">
            <h2>观看视频广告复活</h2>
            <p v-if="reviveStatusLoading">正在查询复活状态…</p>
            <template v-else>
              <p>本局全队限复活 1 次（剩余 {{ reviveUsesLeft }} 次）</p>
              <p>当前血量：{{ reviveStatus?.currentHp ?? 0 }}/{{ reviveStatus?.maxHp ?? 0 }}</p>
              <p v-if="reviveStatus && !reviveStatus.canRevive" class="revive-hint">{{ reviveStatus.message || '当前无法复活' }}</p>
              <p v-else-if="reviveRemainingSeconds != null" class="revive-hint">请看完视频后确认复活，剩余 {{ reviveRemainingSeconds }} 秒</p>
            </template>
            <p v-if="reviveVideoError" class="revive-error">{{ reviveVideoError }}</p>
          </div>
          <div class="revive-actions">
            <el-button @click="handleReviveClose">放弃复活</el-button>
            <el-button type="primary" :disabled="!canConfirmRevive" :loading="reviveSubmitting" @click="submitRevive">确认复活</el-button>
          </div>
        </div>
      </div>
    </Teleport>

    <div class="position-rects" :class="{ 'is-impact': bullyImpact }">
      <div
        ref="customerRectRef"
        class="pos-rect pos-rect-customer"
        :class="customerPortraitClass"
        :style="{ width: '188px', height: '289px', left: '50%', top: '58%' }"
      >
        <img :src="customerImage" alt="顾客" />
      </div>
      <div
        class="pos-rect pos-rect-player1"
        ref="player1RectRef"
        :class="playerRectClass(0)"
        :style="{ width: p1RectW + 'px', height: p1RectH + 'px', left: p1RectLeft + '%', top: p1RectTop + '%' }"
      >
        <img class="player-img" :src="player1Img" alt="玩家1" />
        <div v-if="(players[0]?.defense || 0) > 0" class="player-shield-veil" aria-hidden="true" />
        <div class="player-hp-hud" :class="{ 'is-flash': flashSeats.includes(0) }">
          <PlayerInfo
            v-if="players[0]"
            :dept="players[0].dept"
            :username="resolvePlayerName(players[0].userId)"
            :stamina="players[0].hp"
            :max-stamina="players[0].maxHp"
            :is-self="sameBattleUserId(players[0]?.userId, user.userId)"
            :defense="players[0].defense"
          />
        </div>
        <div v-if="hooksForSeat(0).length" class="armed-dock">
          <div
            v-for="hook in hooksForSeat(0)"
            :key="hook.id"
            class="armed-token"
            :class="{ 'is-flip': flippingHookIds.includes(hook.id), 'is-gold': isNextCardHook(hook) }"
          >
            <img :src="hookImage(hook)" alt="" />
            <span>{{ hookBadge(hook) }}</span>
          </div>
        </div>
        <div v-if="showSeatHandDock(0)" class="teammate-hand-dock">
          <div v-if="isTeammateSeat(0) && canSeeTeammateHand" class="teammate-mini-hand">
            <div
              v-for="(card, index) in teammateHand"
              :key="card.id"
              class="teammate-mini-slot"
              :style="{ zIndex: index + 1 }"
            >
              <div class="teammate-mini-scale">
                <CardItem
                  :name="card.name"
                  :dept="card.dept"
                  :cost="card.cost"
                  :type="card.type"
                  :description="card.description"
                  :damage="card.damage || 0"
                  :shield="card.shield || 0"
                  :image-url="card.imageUrl"
                  disabled
                />
              </div>
            </div>
          </div>
          <div v-if="peekHandForSeat(0).length" class="teammate-mini-hand is-peek">
            <div
              v-for="(card, index) in peekHandForSeat(0)"
              :key="`peek-0-${card.id}`"
              class="teammate-mini-slot"
              :style="{ zIndex: index + 1 }"
            >
              <div class="teammate-mini-scale">
                <CardItem
                  :name="card.name"
                  :dept="card.dept"
                  :cost="card.cost"
                  :type="card.type"
                  :description="card.description"
                  :damage="card.damage || 0"
                  :shield="card.shield || 0"
                  :image-url="card.imageUrl"
                  disabled
                />
              </div>
            </div>
          </div>
        </div>
        <div v-if="isPlayer1Turn" class="turn-fireflies">
          <span v-for="f in fireflies" :key="f.i" class="firefly" :style="f.style" />
        </div>
      </div>
      <div
        class="pos-rect pos-rect-player2"
        ref="player2RectRef"
        :class="playerRectClass(1)"
        :style="{ width: p2RectW + 'px', height: p2RectH + 'px', left: p2RectLeft + '%', top: p2RectTop + '%' }"
      >
        <img class="player-img" :src="player2Img" alt="玩家2" />
        <div v-if="(players[1]?.defense || 0) > 0" class="player-shield-veil" aria-hidden="true" />
        <div class="player-hp-hud" :class="{ 'is-flash': flashSeats.includes(1) }">
          <PlayerInfo
            v-if="players[1]"
            :dept="players[1].dept"
            :username="resolvePlayerName(players[1].userId)"
            :stamina="players[1].hp"
            :max-stamina="players[1].maxHp"
            :is-self="sameBattleUserId(players[1]?.userId, user.userId)"
            :defense="players[1].defense"
          />
        </div>
        <div v-if="hooksForSeat(1).length" class="armed-dock">
          <div
            v-for="hook in hooksForSeat(1)"
            :key="hook.id"
            class="armed-token"
            :class="{ 'is-flip': flippingHookIds.includes(hook.id), 'is-gold': isNextCardHook(hook) }"
          >
            <img :src="hookImage(hook)" alt="" />
            <span>{{ hookBadge(hook) }}</span>
          </div>
        </div>
        <div v-if="showSeatHandDock(1)" class="teammate-hand-dock">
          <div v-if="isTeammateSeat(1) && canSeeTeammateHand" class="teammate-mini-hand">
            <div
              v-for="(card, index) in teammateHand"
              :key="card.id"
              class="teammate-mini-slot"
              :style="{ zIndex: index + 1 }"
            >
              <div class="teammate-mini-scale">
                <CardItem
                  :name="card.name"
                  :dept="card.dept"
                  :cost="card.cost"
                  :type="card.type"
                  :description="card.description"
                  :damage="card.damage || 0"
                  :shield="card.shield || 0"
                  :image-url="card.imageUrl"
                  disabled
                />
              </div>
            </div>
          </div>
          <div v-if="peekHandForSeat(1).length" class="teammate-mini-hand is-peek">
            <div
              v-for="(card, index) in peekHandForSeat(1)"
              :key="`peek-1-${card.id}`"
              class="teammate-mini-slot"
              :style="{ zIndex: index + 1 }"
            >
              <div class="teammate-mini-scale">
                <CardItem
                  :name="card.name"
                  :dept="card.dept"
                  :cost="card.cost"
                  :type="card.type"
                  :description="card.description"
                  :damage="card.damage || 0"
                  :shield="card.shield || 0"
                  :image-url="card.imageUrl"
                  disabled
                />
              </div>
            </div>
          </div>
        </div>
        <div v-if="isPlayer2Turn" class="turn-fireflies">
          <span v-for="f in fireflies" :key="f.i" class="firefly" :style="f.style" />
        </div>
      </div>
      <div class="pos-rect pos-rect-bully" ref="bullyRectRef" :class="{ 'is-charging': bullyCharging, 'is-struck': bullyStruck }" :style="{ width: '188px', height: '289px', left: '51%', top: '16%' }">
        <img :src="bullyImg" alt="霸凌者" />
      </div>
    </div>
    <div v-if="!isSelectingFirstPlayer" class="customer-intro-anchor">
      <EmployerCard />
    </div>

    <div ref="bullyFxLayerRef" class="bully-fx-layer" aria-hidden="true">
      <div v-if="bullySlash" class="bully-slash" :class="{ blocked: bullySlash.blocked }" :style="bullySlash.style" />
      <div
        v-for="hit in bullyFloats"
        :key="hit.id"
        class="bully-float"
        :class="{ blocked: hit.blocked }"
        :style="hit.style"
      >{{ hit.text }}</div>
      <div
        v-for="slash in heroSlashes"
        :key="slash.id"
        class="hero-slash"
        :class="slash.tone"
        :style="slash.style"
      />
      <div
        v-for="bolt in heroBolts"
        :key="bolt.id"
        class="hero-bolt"
        :class="bolt.tone"
        :style="bolt.style"
      />
      <div
        v-for="burst in heroBursts"
        :key="burst.id"
        class="hero-burst"
        :class="burst.tone"
        :style="burst.style"
      />
      <div
        v-for="hit in heroFloats"
        :key="hit.id"
        class="hero-float"
        :class="hit.tone"
        :style="hit.style"
      >{{ hit.text }}</div>
      <div
        v-for="mark in heroMarks"
        :key="mark.id"
        class="hero-mark"
        :class="mark.tone"
        :style="mark.style"
      >{{ mark.text }}</div>
    </div>

    <div v-if="ceremony" class="armed-ceremony" aria-hidden="true">
      <div class="armed-ceremony-card" :class="`is-${ceremony.mode}`">
        <img :src="hookImage(ceremony.hook)" alt="" />
        <span class="armed-ceremony-label">{{ ceremony.label }}</span>
      </div>
    </div>

    <div class="match-chat-dock">
      <button class="match-chat-btn" type="button" :disabled="game.isGameOver" @click="toggleMatchChat" :aria-label="t('对局聊天')">
        <span class="match-chat-btn-text">{{ t('对局聊天') }}</span>
        <span v-if="chatUnread > 0" class="match-chat-unread">{{ chatUnread > 9 ? '9+' : chatUnread }}</span>
      </button>
      <MatchChatPanel
        v-if="chatOpen"
        :messages="chatMessages"
        :phrases="MATCH_CHAT_PHRASES"
        :disabled="game.isGameOver"
        @close="chatOpen = false"
        @send="sendMatchChat"
      />
    </div>
    <p v-if="liveTeammateChat" class="match-chat-live" aria-live="polite">{{ liveTeammateChat }}</p>
    </template>

  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Delete } from '@element-plus/icons-vue'
import { useGameStore } from '@/store/game'
import { useRoomStore } from '@/store/room'
import { useUserStore } from '@/store/user'
import { useTutorialStore } from '@/store/tutorial'
//import { abandonMatch, endMatchTurn, getMatchDeck, getMatchDetail, playMatchCard, reconnectMatch } from '@/api'
import { abandonMatch, cancelStuckMatch, chooseFirstPlayer, declineMatchRevive, endMatchTurn, findSettlementPlayer, getCurrentMatch, getMatchDeck, getMatchDetail, getMatchReviveStatus, getMatchSettlement, playMatchCard, reconnectMatch, requestMatchRevive, unlockedCardFromSettlement } from '@/api'
import type { PlayCardPayload, UnlockedCollectibleCard } from '@/api'
import { subscribeRoomEvent, sendRoomMessage } from '@/utils/roomSocket'
import { getImageUrl } from '@/utils/imageUrl'
import { formatPlayerName } from '@/utils/playerName'
import { lang, t } from '@/i18n'
import { phrases } from '@/i18n/phrases'
import { CARD_NAME_EN } from '@/i18n/cardNames.en'
import { localizeCustomer } from '@/i18n/catalog'
import LangSwitch from '@/components/LangSwitch.vue'
import choosePlayerBg from '@/assets/battle-playerchoose-bg.webp'
import fundsIcon from '@/assets/battle/funds-icon.webp'
import p1BtnBg from '@/assets/p1.webp'
import p2BtnBg from '@/assets/p2.webp'
import customerImg from '@/assets/battle/customer.webp'
import bullyImg from '@/assets/battle/bully.webp'
import playerImg from '@/assets/battle/player.webp'
import purchaseImg from '@/assets/battle/purchase.webp'
import salesImg from '@/assets/battle/sales.webp'
import resultLoseBg from '@/assets/result-lose-bg.webp'
import resultWinBg from '@/assets/result-win-bg.webp'
import bundledCardBack from '@/assets/cards/Card_Back.webp'

import BackButton from '@/components/BackButton.vue'
import PlayerInfo from '@/components/PlayerInfo.vue'
import CardItem from '@/components/CardItem.vue'
import EmployerCard from '@/components/EmployerCard.vue'
import BullyCard from '@/components/BullyCard.vue'
import MatchChatPanel from '@/components/MatchChatPanel.vue'
import type { MatchChatMessage } from '@/components/MatchChatPanel.vue'
type BattleCard = {
  id: string
  instanceId: string
  cardCode?: string
  name: string
  dept: string
  cost: number
  type: 'attack' | 'defend' | 'draw' | 'consume' | 'support' | 'attack_defend' | 'special' | 'trigger' | 'heal' | 'buff' | string
  description: string
  damage: number
  shield: number
  imageUrl?: string | null
  requiresPlayerTarget?: boolean
  zone?: string
}

type BattlePlayer = {
  userId: string
  seatNo: 0 | 1
  dept: string
  maxHp: number
  hp: number
  defense: number
  currentFunds: number
  handCount: number
  deckCount: number
  discardCount: number
  fullDeck: BattleCard[]
  hand: BattleCard[]
  peekHand: BattleCard[]
  discardPile: BattleCard[]
}

const battleBackgroundLoaders = [
  () => import('@/assets/battle-background2.webp'),
  () => import('@/assets/scenes/battle/rooftop.webp'),
  () => import('@/assets/scenes/battle/courtyard.webp'),
  () => import('@/assets/scenes/battle/airship.webp'),
  () => import('@/assets/scenes/battle/shop-ledger.webp'),
  () => import('@/assets/scenes/battle/shop-flowers.webp'),
]

function battleBackgroundIndex(matchId: string) {
  let hash = 0
  const text = String(matchId || '0')
  for (let i = 0; i < text.length; i++) {
    hash = (Math.imul(hash, 31) + text.charCodeAt(i)) >>> 0
  }
  return hash % battleBackgroundLoaders.length
}

function useSharedBattleBackground(matchId: string) {
  const loader = battleBackgroundLoaders[battleBackgroundIndex(matchId)]
  void loader().then((mod) => { bgImage.value = mod.default })
}
const MATCH_CHAT_PHRASES = [
  '这回合我来输出',
  '帮我补点血值',
  '先叠盾再打',
  '调用机会不够了',
  '可以结束回合了',
]
const bgImage = ref('')
const cardBackFallback = getImageUrl('/images/cards/Card_Back.webp') || '/images/cards/Card_Back.webp'
const cardBackImg = bundledCardBack || cardBackFallback
const cardBackStyle = {
  backgroundImage: [cardBackImg, cardBackFallback]
    .filter((url, index, list) => url && list.indexOf(url) === index)
    .map((url) => `url("${url}")`)
    .join(', '),
}
const router = useRouter()
const route = useRoute()
const game = useGameStore()
const room = useRoomStore()
const user = useUserStore()
const tutorial = useTutorialStore()
const px = (n: number) => `${n}px`

const fireflies = Array.from({ length: 8 }, (_, i) => {
  const r = 75 + i * 7 + (i % 3) * 4
  const d = 1.8 + (i % 4) * 0.5 + Math.sin(i * 1.7) * 0.25
  const delay = -(i * 0.35)
  const size = 5 + (i % 3) * 3
  const hue = 45 + (i % 5) * 6
  return {
    i,
    style: {
      '--orbit-r': `${r}px`,
      '--orbit-d': `${d.toFixed(1)}s`,
      '--orbit-delay': `${delay.toFixed(2)}s`,
      '--fly-size': `${size}px`,
      '--fly-hue': hue,
    },
  }
})

const turnNumber = ref(1)
type ActionLogEntry = { key: string; zh: string; en: string }
const actionLog = ref<ActionLogEntry[]>([])
const actionLogListRef = ref<HTMLElement | null>(null)
const loggedActionKeys = new Set<string>()
const bullyRectRef = ref<HTMLElement | null>(null)
const player1RectRef = ref<HTMLElement | null>(null)
const player2RectRef = ref<HTMLElement | null>(null)
const bullyFxLayerRef = ref<HTMLElement | null>(null)
const bullyCharging = ref(false)
const bullyImpact = ref(false)
const bullySlash = ref<{ style: Record<string, string>; blocked: boolean } | null>(null)
const bullyFloats = ref<Array<{ id: number; text: string; blocked: boolean; style: Record<string, string> }>>([])
const struckSeats = ref<number[]>([])
const flashSeats = ref<number[]>([])
const bullyFxPlaying = ref(false)
const pendingReviveAfterFx = ref(false)
const pendingGameOverAfterFx = ref(false)
let pendingGameOverDetail: any = null
let lastBullyFxRound: number | string | null = null
let bullyFloatSeq = 0
let bullyFxChain: Promise<void> = Promise.resolve()
const heroBolts = ref<Array<{ id: number; tone: string; style: Record<string, string> }>>([])
const heroBursts = ref<Array<{ id: number; tone: string; style: Record<string, string> }>>([])
const heroFloats = ref<Array<{ id: number; tone: string; text: string; style: Record<string, string> }>>([])
const heroMarks = ref<Array<{ id: number; tone: string; text: string; style: Record<string, string> }>>([])
const heroSlashes = ref<Array<{ id: number; tone: string; style: Record<string, string> }>>([])
const bullyStruck = ref(false)
const bullyHpFlash = ref(false)
const bullyAtkMode = ref<'down' | 'up' | ''>('')
const heroFxPlaying = ref(false)
const fundsPulse = ref(false)
const pilePulse = ref(false)
const handMultPulse = ref(false)
type ArmedHook = {
  id: string
  sourceUserId: string
  effectType: string
  effectValue: number
  triggerRound: number
  cardName: string
  imageUrl: string
  extraData: string
}
type CeremonyItem = { hook: ArmedHook; mode: 'arm' | 'enter' | 'resolve' | 'shatter'; label: string }
const pendingHooks = ref<ArmedHook[]>([])
const flippingHookIds = ref<string[]>([])
const ceremony = ref<CeremonyItem | null>(null)
let ceremonyToken = 0
let flipTimer = 0
const shownArmedKeys = new Set<string>()
const ROUND_RESOLVE_TYPES = new Set([
  'DAMAGE_BOSS', 'REDUCE_BOSS_ATTACK', 'ADD_SHIELD', 'HEAL_PLAYER', 'DRAW_CARDS', 'ADD_ACTION_POINTS',
])
const ENTRANCE_TYPES = new Set(['COUNTER_ON_HIT', 'DODGE_NEXT_HIT', 'SKIP_BULLY_ATTACK'])
const NEXT_CARD_TYPES = new Set([
  'ADD_NEXT_DAMAGE', 'ADD_NEXT_SHIELD', 'ADD_NEXT_HEAL', 'ADD_NEXT_PIERCE', 'MULTIPLY_NEXT_CARD',
])
const fxGlow = ref<Record<number, string>>({})
const bullyHudRef = ref<HTMLElement | null>(null)
const drawPileRef = ref<HTMLElement | null>(null)
const fundsWrapRef = ref<HTMLElement | null>(null)
let heroFxSeq = 0
let heroFxJobs = 0
let bullyHitLock = 0
const playedHeroFxKeys = new Set<string>()
let heroFxAlive = true
let heroFxChain: Promise<void> = Promise.resolve()

function scrollActionLogToLatest() {
  void nextTick(() => {
    const el = actionLogListRef.value
    if (!el) return
    el.scrollTop = el.scrollHeight
  })
}

function addAction(zh: string, en: string, key?: string) {
  const id = String(key || zh)
  if (!id || loggedActionKeys.has(id)) return
  loggedActionKeys.add(id)
  actionLog.value.push({ key: id, zh, en })
  if (actionLog.value.length > 30) {
    const removed = actionLog.value.shift()
    if (removed) loggedActionKeys.delete(removed.key)
  }
  scrollActionLogToLatest()
}
const showDeckModal = ref(false)
const chatOpen = ref(false)
const chatUnread = ref(0)
const chatMessages = ref<MatchChatMessage[]>([])
const liveTeammateChat = ref('')
let liveTeammateTimer: ReturnType<typeof setTimeout> | null = null
const activePlayer = ref<0 | 1>(0)
const players = ref<BattlePlayer[]>([])
const matchDetail = ref<any>(null)
const battleReady = ref(false)
const turnEnded = ref<[boolean, boolean]>([false, false])
const activeVersion = ref(1)
const activePhase = ref('')
const activeMatchId = ref<string>('')
const choosingFirstPlayer = ref(false)
const refreshStateToken = ref(0)
const firstPlayerUserId = ref('')
const secondPlayerUserId = ref('')

function markBattleReady() {
  if (matchDetail.value && activePhase.value) battleReady.value = true
}

const customerTriggered = ref<number | null>(null)
const customerEffectType = ref('')
const customerEffectValue = ref<number | null>(null)
const customerRectRef = ref<HTMLElement | null>(null)
const customerPortraitClass = ref('')
const customerFxPlaying = ref(false)
const playedCustomerFxKeys = new Set<string>()
let customerFxChain: Promise<void> = Promise.resolve()
let customerFxJobs = 0
const bullyDefense = ref(0)
const bullyActionText = ref('')
const unsubscribeFns: Array<() => void> = []
let disconnectTimer: ReturnType<typeof setInterval> | null = null
let disconnectTimeout: ReturnType<typeof setTimeout> | null = null
let firstPlayerPollTimer: ReturnType<typeof setInterval> | null = null
let actionPhasePollTimer: ReturnType<typeof setInterval> | null = null
const showDisconnectDialog = ref(false)
const showLeaveDialog = ref(false)
const leavingMatch = ref(false)
const showVoidBlockedDialog = ref(false)
const voidBlockedMessage = ref('')
const voidWaitHint = ref('')
const resultVoid = ref(false)
const stuckCancelAvailable = ref(false)
const stuckCancelRemainSeconds = ref(0)
let stuckWaitTimer: ReturnType<typeof setInterval> | null = null
const disconnectCountdown = ref(30)

function formatStuckWait(total: number) {
  const seconds = Math.max(0, Math.ceil(total))
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  if (minutes <= 0) return `${rest} 秒`
  if (rest === 0) return `${minutes} 分钟`
  return `${minutes} 分 ${rest} 秒`
}

function stopStuckWaitTimer() {
  if (stuckWaitTimer) {
    clearInterval(stuckWaitTimer)
    stuckWaitTimer = null
  }
}

function startStuckWaitTimer() {
  stopStuckWaitTimer()
  if (stuckCancelRemainSeconds.value <= 0) return
  stuckWaitTimer = setInterval(() => {
    if (stuckCancelRemainSeconds.value <= 1) {
      stuckCancelRemainSeconds.value = 0
      stopStuckWaitTimer()
      return
    }
    stuckCancelRemainSeconds.value -= 1
  }, 1000)
}
const showReviveDialog = ref(false)
const resultRounds = ref(0)
const settlementFetched = ref(false)
const resultRewardMoney = ref(0)
const resultUnlockedCard = ref<UnlockedCollectibleCard | null>(null)
let settlementPromise: Promise<void> | null = null
let pendingWinnerType: number | undefined
const resultPlayers = ref<Array<{ userId?: number | string; currentHp?: number; maxHp?: number; playerStatus?: string; deptType?: string }>>([])
const resultPlayer1Hp = computed(() => resultPlayers.value[0]?.currentHp ?? 0)
const resultPlayer1MaxHp = computed(() => resultPlayers.value[0]?.maxHp ?? 0)
const resultPlayer1Dead = computed(() => resultPlayers.value[0]?.playerStatus === 'DEAD')
const resultPlayer2Hp = computed(() => resultPlayers.value[1]?.currentHp ?? 0)
const resultPlayer2MaxHp = computed(() => resultPlayers.value[1]?.maxHp ?? 0)
const resultPlayer2Dead = computed(() => resultPlayers.value[1]?.playerStatus === 'DEAD')
// 找出倒下的部门名称
const fallenDeptLabel = computed(() => {
  const dead = resultPlayers.value.filter(p => p.playerStatus === 'DEAD')
  if (dead.length === 0) return ''
  return dead.map(p => normalizeDept(p.deptType) || '未知部门').join('、')
})
const reviveStatus = ref<any>(null)
const reviveStatusLoading = ref(false)
const reviveSubmitting = ref(false)
const reviveAdLoaders = [
  () => import('@/assets/revive-ad.mp4'),
  () => import('@/assets/简介 - 职员 - Kade.mp4'),
]
let reviveVideoLoading = false

async function loadReviveAdVideo() {
  const loaders = user.audience === 'PUBLIC'
    ? [() => import('@/assets/公司环境以及周边 - 快闪介绍.mp4')]
    : reviveAdLoaders
  const loader = loaders[Math.floor(Math.random() * loaders.length)]
  const mod = await loader()
  return mod.default
}

const currentReviveAdVideo = ref('')
const reviveVideoWatched = ref(false)
const reviveVideoError = ref('')
const reviveVideoRef = ref<HTMLVideoElement | null>(null)
const reviveLastTime = ref(0)
let reviveSeekLocking = false
const reviveDialogDismissed = ref(false)
const justRevived = ref(false)
const reviveRemainingSeconds = ref<number | null>(null)
let reviveWatchHeartbeatTimer: ReturnType<typeof setInterval> | null = null
let reviveCountdownTimer: ReturnType<typeof setInterval> | null = null

const reviveUsesLeft = computed(() => {
  const limit = Number(reviveStatus.value?.reviveLimit ?? 1)
  const used = Number(reviveStatus.value?.reviveCount ?? 0)
  const safeLimit = Number.isFinite(limit) ? limit : 1
  const safeUsed = Number.isFinite(used) ? used : 0
  return Math.max(0, safeLimit - safeUsed)
})
const canConfirmRevive = computed(() => {
  if (reviveStatusLoading.value) return false
  if (!reviveStatus.value?.canRevive) return false
  if (!reviveVideoWatched.value) return false
  if (reviveSubmitting.value) return false
  return true
})
const showTargetDialog = ref(false)
const pendingTargetCard = ref<BattleCard | null>(null)
const pendingTargetUserId = ref('')
const frameW = ref(570)
const frameH = ref(330)
const bgW = ref(780)
const bgH = ref(470)
const p1LabelTop = ref(97)
const p1LabelLeft = ref(32)
const p2LabelTop = ref(97)
const p2LabelLeft = ref(32)
const p1BtnTop = ref(-37)
const p1BtnLeft = ref(0)
const p2BtnTop = ref(-37)
const p2BtnLeft = ref(0)
const cardWidth = ref(230)
const HAND_VISUAL_SCALE = 0.88
const HAND_MAX_OVERLAP_RATIO = 0.62
const HAND_MIN_SLOT_WIDTH = 72
const handCardsRef = ref<HTMLElement | null>(null)
const handAreaWidth = ref(0)
let handResizeObserver: ResizeObserver | null = null

function bindHandResizeObserver() {
  if (handResizeObserver || !handCardsRef.value || typeof ResizeObserver === 'undefined') return
  handResizeObserver = new ResizeObserver((entries) => {
    const width = entries[0]?.contentRect.width ?? 0
    if (width > 0) handAreaWidth.value = width
  })
  handResizeObserver.observe(handCardsRef.value)
  handAreaWidth.value = handCardsRef.value.clientWidth
}
const cardCostTop = ref(0)
const cardCostLeft = ref(-1)
const cardCostSize = ref(24)
const cardDeptTop = ref(240)
const cardDeptLeft = ref(20)
const cardNameTop = ref(240)
const cardNameLeft = ref(20)
const cardDescTop = ref(240)
const cardDescLeft = ref(12)
const cardTagTop = ref(240)
const cardTagLeft = ref(20)
const cardEffectTop = ref(0)
const cardEffectLeft = ref(-1)
const cardEffectSize = ref(10)
const titleTop = ref(15)
const titleLeft = ref(0)
const descTop = ref(68)
const descLeft = ref(0)
const finishBtn = reactive({ w: 167, h: 83, bottom: -176, right: -170, imgW: 248, imgH: 64 })
const p1RectW = ref(270)
const p1RectH = ref(234)
const p1RectLeft = ref(27)
const p1RectTop = ref(30)

const p2RectW = ref(270)
const p2RectH = ref(234)
const p2RectLeft = ref(72)
const p2RectTop = ref(30)

const teammateId = computed(() => {
  const selfId = user.userId
  const teammate = players.value.find(p => p.userId !== selfId)
  return teammate?.userId || ''
})
const teammatePlayer = computed(() =>
  players.value.find((player) => player.userId && !sameBattleUserId(player.userId, selfUserId())) || null,
)
const teammateHand = computed(() =>
  (teammatePlayer.value?.hand || []).filter((card) => card.zone !== 'DECK'),
)
function isTeammateSeat(seat: number) {
  const player = players.value[seat]
  return Boolean(player?.userId && !sameBattleUserId(player.userId, selfUserId()))
}
const finishBtnStyle = computed(() => ({
  right: px(finishBtn.right),
  bottom: px(finishBtn.bottom),
  width: px(finishBtn.w),
  height: px(finishBtn.h),
  backgroundSize: `${px(finishBtn.imgW)} ${px(finishBtn.imgH)}`,
}))
const fundsPos = reactive({ top: 220, left: 25 })
const fundsIndicatorStyle = computed(() => ({
  width: '100%',
  transform: `translate(${px(fundsPos.left)}, ${px(fundsPos.top)})`,
}))
const activeFullDeck = computed(() => currentPlayerDetail.value ? players.value[currentUserSeat.value]?.fullDeck || [] : [])
const matchDeckCards = computed(() => activeFullDeck.value)
const activeHand = computed(() => {
  const source = Array.isArray(matchDetail.value?.hand)
    ? matchDetail.value.hand
    : (players.value[currentUserSeat.value]?.hand || [])
  return (source as unknown[]).map(mapCard).filter((card: BattleCard) => card.zone !== 'DECK')
})
const currentPlayerDetail = computed(() => findDetailPlayer(selfUserId()) ?? matchDetail.value?.players?.[currentUserSeat.value] ?? null)
const activeHandCount = computed(() => {
  const fromDetail = Number(currentPlayerDetail.value?.handCount)
  const fromSeat = Number(players.value[currentUserSeat.value]?.handCount)
  const fromDeck = (players.value[currentUserSeat.value]?.fullDeck || []).filter((card: BattleCard) => card.zone === 'HAND').length
  const fromHand = activeHand.value.length
  return Math.max(
    Number.isFinite(fromDetail) ? fromDetail : 0,
    Number.isFinite(fromSeat) ? fromSeat : 0,
    fromDeck,
    fromHand,
    0,
  )
})
const activeDeckCount = computed(() => currentPlayerDetail.value?.deckCount ?? players.value[currentUserSeat.value]?.deckCount ?? 0)
const activeDiscardCount = computed(() => currentPlayerDetail.value?.discardCount ?? players.value[currentUserSeat.value]?.discardCount ?? 0)
const currentFunds = computed(() => currentPlayerDetail.value?.actionPoints ?? 0)
const fundsCap = computed(() => Math.max(3, currentFunds.value))
const currentSelfShield = computed(() => {
  const fromDetail = Number(currentPlayerDetail.value?.shield)
  if (Number.isFinite(fromDetail)) return fromDetail
  return Number(players.value[currentUserSeat.value]?.defense ?? 0)
})
const targetablePlayers = computed(() => players.value.filter((player) => player.userId))
const isSelectingFirstPlayer = computed(() => activePhase.value === 'SELECT_FIRST_PLAYER')
const localCurrentHp = computed(() => currentPlayerDetail.value?.currentHp ?? players.value[currentUserSeat.value]?.hp ?? 0)
const canShowRevive = computed(() => Boolean(reviveStatus.value?.reviveEnabled && reviveStatus.value?.canRevive && localCurrentHp.value <= 0 && !game.isGameOver))
const canChooseFirstPlayer = computed(() => activePhase.value === 'SELECT_FIRST_PLAYER' && room.isHost && !choosingFirstPlayer.value)
const firstPlayerStatusText = computed(() => {
  const first = matchDetail.value?.firstPlayerUserId ?? firstPlayerUserId.value
  const firstDept = players.value.find((player) => sameBattleUserId(player.userId, first))?.dept || '玩家'
  if (activePhase.value === 'SELECT_FIRST_PLAYER') {
    return first ? `已选中：${firstDept}` : '等待房主选择先手'
  }
  if (activePhase.value === 'PLAYER_ACTION') {
    return first ? `已选中：${firstDept}` : '已进入出牌阶段'
  }
  return first ? `已选中：${firstDept}` : '未选择'
})
function sameBattleUserId(a: unknown, b: unknown) {
  const left = String(a ?? '').trim()
  const right = String(b ?? '').trim()
  if (!left || !right || left === 'undefined' || left === 'null') return false
  return left === right
}

function selfUserId() {
  return String(user.userId || room.currentUserId || localStorage.getItem('userId') || '').trim()
}

function findDetailPlayer(userId: unknown) {
  const list = matchDetail.value?.players ?? []
  return list.find((item: any) => sameBattleUserId(item.userId, userId)) ?? null
}

function playerHasEndedTurn(player: { userId?: string; seatNo?: 0 | 1 } | null | undefined) {
  if (!player) return false
  const fromDetail = findDetailPlayer(player.userId)?.endedTurn
  const raw = fromDetail ?? matchDetail.value?.players?.[player.seatNo === 1 ? 1 : 0]?.endedTurn ?? turnEnded.value[player.seatNo === 1 ? 1 : 0]
  return Number(raw) === 1 || raw === true
}

const currentUserSeat = computed<0 | 1>(() => {
  const seat = players.value.findIndex((player) => sameBattleUserId(player.userId, selfUserId()))
  return seat === 1 ? 1 : 0
})
const currentUserPlayer = computed(() => players.value[currentUserSeat.value])
const currentTurnPlayer = computed(() => {
  let firstId = String(matchDetail.value?.firstPlayerUserId ?? firstPlayerUserId.value ?? '').trim()
  let firstPlayer: (typeof players.value)[number] | undefined

  if (firstId) {
    firstPlayer = players.value.find((player) => sameBattleUserId(player.userId, firstId))
  }

  if (!firstPlayer) {
    const secondId = String(matchDetail.value?.secondPlayerUserId ?? secondPlayerUserId.value ?? '').trim()
    if (secondId) {
      firstPlayer = players.value.find((player) => player.userId && !sameBattleUserId(player.userId, secondId))
    }
    if (!firstPlayer) {
      if (!turnEnded.value[0] && turnEnded.value[1]) return players.value[0] || null
      if (turnEnded.value[0] && !turnEnded.value[1]) return players.value[1] || null
      if (turnEnded.value[0] && turnEnded.value[1]) return null
      return players.value[0] || null
    }
  }

  if (!playerHasEndedTurn(firstPlayer)) return firstPlayer

  const secondPlayer = players.value.find((player) => player.userId && !sameBattleUserId(player.userId, firstPlayer.userId))
  if (!secondPlayer) return firstPlayer
  if (!playerHasEndedTurn(secondPlayer)) return secondPlayer
  return null
})
const isPlayer1Turn = computed(() => sameBattleUserId(currentTurnPlayer.value?.userId, players.value[0]?.userId))
const isPlayer2Turn = computed(() => sameBattleUserId(currentTurnPlayer.value?.userId, players.value[1]?.userId))
const player1Img = computed(() => {
  const dept = players.value[0]?.dept
  if (dept === '采购部') return purchaseImg
  if (dept === '销售部') return salesImg
  return playerImg
})
const player2Img = computed(() => {
  const dept = players.value[1]?.dept
  if (dept === '采购部') return purchaseImg
  if (dept === '销售部') return salesImg
  return playerImg
})
const customerImage = computed(() => {
  const url = getImageUrl(game.employerTrait?.imageUrl)
  console.log('[调试] customerImage employerTrait?.imageUrl:', game.employerTrait?.imageUrl, '→ 最终URL:', url, '→ 兜底:', url || customerImg)
  return url || customerImg
})
const isCurrentUserEnded = computed(() => playerHasEndedTurn(currentUserPlayer.value))
const isCurrentUserActiveTurnPlayer = computed(() => {
  if (!currentTurnPlayer.value) return false
  return sameBattleUserId(selfUserId(), currentTurnPlayer.value.userId)
    || sameBattleUserId(currentUserPlayer.value?.userId, currentTurnPlayer.value.userId)
})
const canActWithActivePlayer = computed(() => {
  if (game.isGameOver || isSelectingFirstPlayer.value || isCurrentUserEnded.value) return false
  if (activePhase.value && activePhase.value !== 'PLAYER_ACTION') return false
  return isCurrentUserActiveTurnPlayer.value
})
const canRevealHand = computed(() => {
  if (game.isGameOver) return false
  if (isSelectingFirstPlayer.value) return true
  if (activePhase.value !== 'PLAYER_ACTION') return false
  return isCurrentUserActiveTurnPlayer.value && !isCurrentUserEnded.value
})
const canSeeTeammateHand = computed(() => {
  if (!teammateHand.value.length || game.isGameOver) return false
  if (isSelectingFirstPlayer.value) return true
  return !isCurrentUserActiveTurnPlayer.value
})
function peekHandForSeat(seat: number) {
  return players.value[seat]?.peekHand || []
}
function showSeatHandDock(seat: number) {
  return (isTeammateSeat(seat) && canSeeTeammateHand.value) || peekHandForSeat(seat).length > 0
}
function applyPeekHand(userId: unknown, cards: BattleCard[]) {
  const player = players.value.find((item) => sameBattleUserId(item.userId, userId))
  if (player) player.peekHand = cards
}
const hiddenHandCount = computed(() => Math.max(activeHandCount.value, activeHand.value.length, 5))
const handFlipped = ref(false)
const visibleHandSlots = computed(() => (
  canRevealHand.value ? activeHand.value.length : hiddenHandCount.value
))
const handSlotWidth = computed(() => {
  const base = canRevealHand.value ? Math.round(cardWidth.value * HAND_VISUAL_SCALE) : 90
  const n = visibleHandSlots.value
  const available = handAreaWidth.value
  if (n <= 1 || available <= 0) return base
  const minVisible = base * (1 - HAND_MAX_OVERLAP_RATIO)
  const minTotal = base + (n - 1) * minVisible
  if (minTotal <= available) return base
  const shrunk = available / (1 + (n - 1) * (1 - HAND_MAX_OVERLAP_RATIO))
  return Math.max(HAND_MIN_SLOT_WIDTH, Math.round(shrunk))
})
const handOverlap = computed(() => {
  const n = visibleHandSlots.value
  if (n <= 1) return 0
  const slot = handSlotWidth.value
  const available = handAreaWidth.value
  if (available <= 0) return 0
  const needed = slot * n
  if (needed <= available) return 0
  const overlap = (needed - available) / (n - 1)
  return -Math.round(Math.min(overlap, slot * HAND_MAX_OVERLAP_RATIO))
})

watch(canRevealHand, async (show, wasShow) => {
  if (show && !wasShow) {
    handFlipped.value = false
    await nextTick()
    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        handFlipped.value = true
      })
    })
    return
  }
  if (!show) handFlipped.value = false
})

watch(battleReady, async (ready) => {
  if (!ready) return
  await nextTick()
  bindHandResizeObserver()
})
const customerStatusText = computed(() => {
  const triggered = customerTriggered.value
  const round = Number(turnNumber.value)
  const waiting = triggered === null || !customerEffectType.value || !Number.isFinite(round) || round < 2
  if (lang.value === 'en') {
    if (waiting) return t('顾客机制：等待判定')
    if (triggered === 2) return t('顾客无法行动')
    if (!triggered) return t('本回合未触发')
    const named = localizeCustomer({ code: game.employerTrait?.id, name: game.employerName || '顾客' })
    return `${named.name}: ${customerResultPhrase(customerEffectType.value, Number(customerEffectValue.value ?? 0))}`
  }
  if (waiting) return '顾客机制：等待判定'
  if (triggered === 2) return '顾客无法行动'
  if (!triggered) return '本回合未触发'
  const name = game.employerName || '顾客'
  return `${name}：${customerResultPhrase(customerEffectType.value, Number(customerEffectValue.value ?? 0))}`
})
const actionOrderText = computed(() => {
  if (isSelectingFirstPlayer.value) return t('阶段：选择先手')
  if (!currentTurnPlayer.value) return t('当前行动：等待回合结算')
  const who = t(currentTurnPlayer.value.dept || '玩家')
  return lang.value === 'en' ? `Turn: ${who}` : `当前行动：${currentTurnPlayer.value.dept || '玩家'}`
})
const statusBullyActionText = computed(() => {
  const text = String(bullyActionText.value || '').trim()
  if (!text) return ''
  if (text.startsWith('本回合护盾') || text === '本回合没有护盾') return ''
  return localizeBullyAction(text)
})

function localizeBullyAction(text: string) {
  if (lang.value !== 'en') return text
  const exact = t(text)
  if (exact !== text) return exact
  const marked = text.match(/^本回合点名(.+)$/)
  if (marked) return `Marking ${t(marked[1])}`
  const watching = text.match(/^本回合盯(.+)输出$/)
  if (watching) return `Watching ${t(watching[1])}`
  return text
}

const deptLabelMap: Record<string, string> = {
  sales: '销售部',
  purchase: '采购部',
  public: '公共部',
  neutral: '路人部',
  passerby: '路人部',
  // 下次打开「你的0来了」时恢复下一行
  // zero: '你的0来了',
}

function normalizeDept(dept?: string | null) {
  if (!dept) return ''
  return deptLabelMap[dept.toLowerCase()] || dept
}

function friendNameMap() {
  return new Map(
    user.friends.map((friend) => [String(friend.id), friend.displayName || friend.username || friend.remarkName || '']),
  )
}

function resolvePlayerName(userId: string | number | undefined | null): string {
  const id = String(userId ?? '').trim()
  if (!id || id === 'undefined' || id === 'null') return ''

  if (id === String(user.userId || '')) {
    return formatPlayerName(
      user.username
      || user.profile?.displayName
      || localStorage.getItem('loginUsername')
      || '',
    )
  }

  const friend = user.friends.find((item) => String(item.id) === id)
  if (friend) {
    return formatPlayerName(friend.displayName || friend.username || friend.remarkName || '')
  }

  const roomPlayer = room.players.find((item) => String(item.id) === id)
  if (roomPlayer?.username && !/^玩家\d+$/.test(roomPlayer.username)) {
    if (/tutorial-partner/i.test(roomPlayer.username)) return lang.value === 'en' ? 'AI teammate' : '人机队友'
    return formatPlayerName(roomPlayer.username)
  }

  return ''
}

function syncRoomPlayers(detail: any) {
  // 对局已结束时禁止把 match 详情回写进组队 store，否则会残留已关闭房间的组队 UI
  if (detail?.status === 2 || detail?.phase === 'FINISHED' || game.isGameOver) {
    return
  }
  // 仅在仍有有效房间时同步座位信息，避免用 matchId/roomId 污染 session
  if (!room.roomId && !sessionStorage.getItem('activeRoomId')) {
    return
  }
  room.syncRoomDetail(detail as any, String(user.userId || ''), user.username, friendNameMap())
}

function effectLabel(effectType?: string) {
  const map: Record<string, string> = {
    bully_attack_down: '霸凌者攻击降低',
    bully_attack_up: '霸凌者攻击提升',
    bully_hp_up: '霸凌者血量提升',
    player_hp_up: '我方血值恢复',
    player_action_up: '一名玩家调用机会增加',
    player_draw: '两名玩家抽牌',
    player_discard: '一名玩家弃牌',
    player_shield_next: '下回合两人获得护盾',
    dual_jujube: '好坏两面',
    dual_phone: '好坏两面',
    clear_boss_shield: '清掉霸凌者护盾',
    nullify_next_card: '销售下一张牌无效',
    zero_defense_shield: '采购下一张防御为 0',
    multiply_next_shield: '下一张防御牌护盾翻倍',
    player_action_hp_down: '一名玩家调用机会-1且失血3',
    bully_defense_up: '霸凌者防御提升',
    ADD_BOSS_SHIELD: '霸凌者防御提升',
    REDUCE_BOSS_ATTACK: '霸凌者攻击降低',
    DRAW_CARDS: '抽牌',
    ADD_SHIELD: '增加防御',
    HEAL_PLAYER: '恢复血值',
    GUARD_ALLY: '替队友挡刀',
    CHASE_ALLY_ATTACK: '追击伤害',
    ON_BOSS_HP_LOSS: '掉血追加',
    COUNTER_ON_HIT: '被打反击',
    DODGE_NEXT_HIT: '躲避下次攻击',
    CONVERT_SHIELD_TO_DAMAGE: '防御转化为伤害',
    DAMAGE_PLAYER: '玩家失去生命',
    DAMAGE_BOSS: '对霸凌者造成伤害',
    SKIP_CUSTOMER_EFFECT: '顾客无法行动',
    CLEAR_BOSS_SHIELD: '清空敌人防御',
    SKIP_BULLY_ATTACK: '霸凌者不出手',
  }
  return t(map[effectType || ''] || effectType || '未知效果')
}

function mapCard(card: any): BattleCard {
  const id = String(card.instanceId ?? card.cardId ?? card.cardCode ?? '')
  const cardType = (card.cardType ?? card.type ?? 'attack') as BattleCard['type']
  return {
    id,
    instanceId: id,
    cardCode: card.cardCode ?? card.card_code ?? '',
    name: card.cardName ?? card.name ?? '未知卡牌',
    dept: normalizeDept(card.deptType ?? card.dept),
    cost: card.cost ?? 0,
    type: cardType,
    description: card.description ?? '',
    damage: card.damage ?? card.effectValue ?? card.satisfactionChange ?? 0,
    shield: card.shield ?? card.shieldChange ?? card.defense ?? 0,
    imageUrl: card.imageUrl ?? null,
    requiresPlayerTarget: typeof card.requiresPlayerTarget === 'boolean' ? card.requiresPlayerTarget : undefined,
    zone: card.zone,
  }
}

function mapPendingHooks(detail: any): ArmedHook[] {
  const raw = detail?.pendingHooks ?? detail?.pending_hooks ?? []
  if (!Array.isArray(raw)) return []
  return raw.map((item: any) => ({
    id: String(item?.id ?? ''),
    sourceUserId: String(item?.sourceUserId ?? item?.source_user_id ?? ''),
    effectType: String(item?.effectType ?? item?.effect_type ?? ''),
    effectValue: Number(item?.effectValue ?? item?.effect_value ?? 0) || 0,
    triggerRound: Number(item?.triggerRound ?? item?.trigger_round ?? 0) || 0,
    cardName: String(item?.cardName ?? item?.card_name ?? ''),
    imageUrl: String(item?.imageUrl ?? item?.image_url ?? ''),
    extraData: typeof item?.extraData === 'string' ? item.extraData : JSON.stringify(item?.extraData ?? item?.extra_data ?? ''),
  })).filter((item: ArmedHook) => item.id && item.effectType)
}

function hookExtraTypes(hook: ArmedHook) {
  try {
    const extra = JSON.parse(hook.extraData || '{}')
    const types = extra.multiplyEffectTypes || extra.multiply_effect_types || extra.effectTypes || extra.effect_types || []
    return Array.isArray(types) ? types.map((item: unknown) => String(item)) : []
  } catch {
    return [] as string[]
  }
}

function isNextCardHook(hook: ArmedHook) {
  return NEXT_CARD_TYPES.has(hook.effectType)
}

function selfHookMods() {
  const hooks = pendingHooks.value.filter((hook) => sameBattleUserId(hook.sourceUserId, user.userId))
  let damageMul = 1
  let shieldMul = 1
  let healMul = 1
  let addDamage = 0
  let addShield = 0
  let addHeal = 0
  let addPierce = 0
  for (const hook of hooks) {
    const amount = Math.max(0, Math.round(hook.effectValue))
    if (hook.effectType === 'MULTIPLY_NEXT_CARD') {
      const times = Math.max(2, amount || 2)
      const types = hookExtraTypes(hook)
      if (!types.length || types.includes('DAMAGE_BOSS')) damageMul *= times
      if (types.includes('ADD_SHIELD')) shieldMul *= times
      if (types.includes('HEAL_PLAYER')) healMul *= times
    } else if (hook.effectType === 'ADD_NEXT_DAMAGE') addDamage += amount
    else if (hook.effectType === 'ADD_NEXT_SHIELD') addShield += amount
    else if (hook.effectType === 'ADD_NEXT_HEAL') addHeal += amount
    else if (hook.effectType === 'ADD_NEXT_PIERCE') addPierce += amount
  }
  return { damageMul, shieldMul, healMul, addDamage, addShield, addHeal, addPierce }
}

function scaleNumbers(text: string, pattern: RegExp, mul: number, firstAdd: number) {
  if (mul === 1 && !firstAdd) return text
  let first = true
  return text.replace(pattern, (full, num: string) => {
    const add = first ? firstAdd : 0
    first = false
    const next = Math.max(0, Math.round((Number(num) + add) * mul))
    return full.replace(num, String(next))
  })
}

function isHitCounterCard(card: BattleCard) {
  return /被霸凌者打中|被打中后/.test(card.description || '')
}

function boostedDescription(card: BattleCard) {
  const mods = selfHookMods()
  const idle = mods.damageMul === 1 && mods.shieldMul === 1 && mods.healMul === 1
    && !mods.addDamage && !mods.addShield && !mods.addHeal && !mods.addPierce
  if (idle) return card.description
  let desc = card.description || ''
  const skipDamage = isHitCounterCard(card)
  const hasPierce = !skipDamage && /点穿透/.test(desc)
  const hasPlain = !skipDamage && /\d+\s*点伤害/.test(desc.replace(/\d+\s*点穿透伤害/g, ''))
  if (hasPierce) {
    const pierceAdd = mods.addPierce + (hasPlain ? 0 : mods.addDamage)
    desc = scaleNumbers(desc, /(\d+)(?=\s*点穿透)/g, mods.damageMul, pierceAdd)
  }
  if (hasPlain) desc = scaleNumbers(desc, /(\d+)(?=\s*点伤害)/g, mods.damageMul, mods.addDamage)
  if (/点防御/.test(desc)) desc = scaleNumbers(desc, /(\d+)(?=\s*点防御)/g, mods.shieldMul, mods.addShield)
  if (/恢复|治疗/.test(desc)) desc = scaleNumbers(desc, /(\d+)(?=\s*点(?:血量|生命|体力))/g, mods.healMul, mods.addHeal)
  return desc
}

function boostedBadge(card: BattleCard) {
  const mods = selfHookMods()
  const desc = card.description || ''
  if (!isHitCounterCard(card)) {
    if (mods.damageMul > 1 && /点伤害|点穿透/.test(desc)) return `×${mods.damageMul}`
    if (mods.addPierce && /点穿透/.test(desc)) return `+${mods.addPierce}`
    if (mods.addDamage && /点伤害|点穿透/.test(desc)) return `+${mods.addDamage}`
  }
  if (/点防御/.test(desc) && mods.shieldMul > 1) return `×${mods.shieldMul}`
  if (/点防御/.test(desc) && mods.addShield) return `+${mods.addShield}`
  if (/恢复|治疗/.test(desc) && mods.healMul > 1) return `×${mods.healMul}`
  if (/恢复|治疗/.test(desc) && mods.addHeal) return `+${mods.addHeal}`
  return ''
}

const handStamps = computed(() => {
  const mods = selfHookMods()
  const en = lang.value === 'en'
  const lines: Array<{ text: string; kind: string }> = []
  if (mods.damageMul > 1) lines.push({ text: en ? `Next damage ×${mods.damageMul}` : `下一张伤害 ×${mods.damageMul}`, kind: 'mul' })
  else if (mods.addDamage) lines.push({ text: en ? `Next damage +${mods.addDamage}` : `下一张伤害 +${mods.addDamage}`, kind: 'add' })
  if (mods.addPierce) lines.push({ text: en ? `Next pierce +${mods.addPierce}` : `下一张穿透 +${mods.addPierce}`, kind: 'add' })
  if (mods.shieldMul > 1) lines.push({ text: en ? `Next shield ×${mods.shieldMul}` : `下一张防御 ×${mods.shieldMul}`, kind: 'mul' })
  else if (mods.addShield) lines.push({ text: en ? `Next shield +${mods.addShield}` : `下一张防御 +${mods.addShield}`, kind: 'add' })
  if (mods.healMul > 1) lines.push({ text: en ? `Next heal ×${mods.healMul}` : `下一张治疗 ×${mods.healMul}`, kind: 'mul' })
  else if (mods.addHeal) lines.push({ text: en ? `Next heal +${mods.addHeal}` : `下一张治疗 +${mods.addHeal}`, kind: 'add' })
  return lines
})

function hookImage(hook: ArmedHook) {
  return getImageUrl(hook.imageUrl) || cardBackFallback
}

function hooksForSeat(seat: number) {
  const player = players.value[seat]
  if (!player) return []
  return pendingHooks.value
    .filter((hook) => sameBattleUserId(hook.sourceUserId, player.userId))
    .slice(0, 4)
}

function hookBadge(hook: ArmedHook) {
  const en = lang.value === 'en'
  const n = Math.max(0, Math.round(hook.effectValue))
  switch (hook.effectType) {
    case 'DODGE_NEXT_HIT': return en ? 'Dodge' : '闪'
    case 'SKIP_BULLY_ATTACK': return en ? 'Stop' : '停'
    case 'DRAW_CARDS': return en ? `Draw ${n || 1}` : `抽${n || 1}`
    case 'MULTIPLY_NEXT_CARD': return `×${Math.max(2, n || 2)}`
    case 'REDUCE_BOSS_ATTACK': return `−${n}`
    case 'ADD_ACTION_POINTS': return `+${n}`
    default:
      if (hook.effectType.startsWith('ADD_NEXT') || hook.effectType === 'ADD_SHIELD' || hook.effectType === 'HEAL_PLAYER') return `+${n}`
      return String(n || '')
  }
}

function hookCaption(hook: ArmedHook) {
  const en = lang.value === 'en'
  const n = Math.max(0, Math.round(hook.effectValue))
  switch (hook.effectType) {
    case 'COUNTER_ON_HIT': return en ? `Counter ${n}` : `反击 ${n}`
    case 'DODGE_NEXT_HIT': return en ? 'Dodge' : '躲避'
    case 'SKIP_BULLY_ATTACK': return en ? 'No attack' : '不出手'
    case 'DAMAGE_BOSS': return String(n)
    case 'REDUCE_BOSS_ATTACK': return en ? `Attack −${n}` : `攻击 −${n}`
    case 'ADD_SHIELD': return en ? `Shield +${n}` : `护盾 +${n}`
    case 'HEAL_PLAYER': return en ? `Heal +${n}` : `治疗 +${n}`
    case 'DRAW_CARDS': return en ? `Draw ${n || 1}` : `抽 ${n || 1}`
    case 'ADD_ACTION_POINTS': return en ? `Call +${n}` : `调用 +${n}`
    case 'MULTIPLY_NEXT_CARD': return `×${Math.max(2, n || 2)}`
    default:
      if (hook.effectType.startsWith('ADD_NEXT')) return `+${n}`
      return String(n || '')
  }
}

function rememberArmedKey(key: string) {
  if (shownArmedKeys.has(key)) return false
  shownArmedKeys.add(key)
  if (shownArmedKeys.size > 80) {
    const first = shownArmedKeys.values().next().value
    if (first) shownArmedKeys.delete(first)
  }
  return true
}

function consumedCeremony(before: ArmedHook[]): CeremonyItem[] {
  const left = new Set(pendingHooks.value.map((hook) => hook.id))
  const items: CeremonyItem[] = []
  for (const hook of before) {
    if (left.has(hook.id) || !rememberArmedKey(`gone:${hook.id}`)) continue
    if (ROUND_RESOLVE_TYPES.has(hook.effectType)) items.push({ hook, mode: 'resolve', label: hookCaption(hook) })
    else if (hook.effectType === 'DODGE_NEXT_HIT') items.push({ hook, mode: 'resolve', label: '0' })
    else if (hook.effectType === 'SKIP_BULLY_ATTACK') items.push({ hook, mode: 'resolve', label: hookCaption(hook) })
    else if (hook.effectType === 'COUNTER_ON_HIT') items.push({ hook, mode: 'shatter', label: String(hook.effectValue || 15) })
  }
  return items
}

function ownerPortrait(hook: ArmedHook) {
  const seat = players.value.findIndex((player) => sameBattleUserId(player.userId, hook.sourceUserId))
  return seat >= 0 ? playerRectBySeat(seat) : null
}

function popCeremonyHit(item: CeremonyItem) {
  const n = Math.max(0, Math.round(item.hook.effectValue || (item.mode === 'shatter' ? 15 : 0)))
  if ((item.mode === 'shatter' || item.hook.effectType === 'DAMAGE_BOSS') && n > 0 && bullyRectRef.value) {
    const portrait = ownerPortrait(item.hook)
    if (item.hook.effectType === 'DAMAGE_BOSS' && /ignoreShield/.test(item.hook.extraData) && portrait) {
      spawnHeroSlash(portrait, bullyRectRef.value, 'tone-pierce')
    }
    spawnHeroFloat(bullyRectRef.value, `−${n}`, item.hook.effectType === 'DAMAGE_BOSS' && /ignoreShield/.test(item.hook.extraData) ? 'tone-pierce' : 'tone-harm', 0.24, item.mode === 'shatter' ? 78 : 64)
    flashBullyHit(true)
    return
  }
  if (item.hook.effectType === 'REDUCE_BOSS_ATTACK') {
    flashBullyAttack('down')
    if (bullyRectRef.value) spawnHeroFloat(bullyRectRef.value, `−${n}`, 'tone-shield', 0.2, 56)
    return
  }
  const portrait = ownerPortrait(item.hook)
  if (!portrait || n <= 0) return
  if (item.hook.effectType === 'ADD_SHIELD') spawnHeroFloat(portrait, `+${n}`, 'tone-shield', 0.2, 56)
  else if (item.hook.effectType === 'HEAL_PLAYER') spawnHeroFloat(portrait, `+${n}`, 'tone-heal', 0.2, 56)
  else if (item.hook.effectType === 'DRAW_CARDS') spawnHeroMark(portrait, lang.value === 'en' ? `Draw ${n}` : `抽 ${n}`, 'tone-delay', 0.12)
}

async function playHookCeremonies(items: CeremonyItem[]) {
  if (!items.length) return
  const token = ++ceremonyToken
  for (const item of items) {
    if (token !== ceremonyToken) return
    ceremony.value = item
    if (item.mode === 'resolve' || item.mode === 'shatter') popCeremonyHit(item)
    await waitFx(item.mode === 'shatter' || item.mode === 'resolve' ? 980 : 1100)
  }
  if (token === ceremonyToken) ceremony.value = null
}

function pulseEntrance(hooks: ArmedHook[]) {
  flippingHookIds.value = hooks.map((hook) => hook.id)
  window.clearTimeout(flipTimer)
  flipTimer = window.setTimeout(() => {
    flippingHookIds.value = []
  }, 1300)
}

async function showRoundArmed(before: ArmedHook[]) {
  const staying = pendingHooks.value.filter((hook) => ENTRANCE_TYPES.has(hook.effectType))
  const consumed = consumedCeremony(before)
  const entrance: CeremonyItem[] = staying
    .filter((hook) => rememberArmedKey(`enter:${turnNumber.value}:${hook.id}`))
    .slice(0, 2)
    .map((hook) => ({ hook, mode: 'enter', label: hookCaption(hook) }))
  if (entrance.length) pulseEntrance(staying)
  await playHookCeremonies([...consumed, ...entrance])
}

async function showHitArmed(before: ArmedHook[]) {
  await playHookCeremonies(consumedCeremony(before))
}

function applyBossHp(detail: any) {
  const current = detail?.bossCurrentHp ?? detail?.boss_current_hp ?? detail?.bossRemainingHp
  const max = detail?.bossMaxHp ?? detail?.boss_max_hp
  if (current != null && current !== '') {
    const hp = Number(current)
    if (Number.isFinite(hp)) game.bullyHP = hp
  }
  if (max != null && max !== '') {
    const hp = Number(max)
    if (Number.isFinite(hp) && hp > 0) game.maxBullyHP = hp
  }
}

function syncToStore(detail: any) {
  if (!detail || typeof detail !== 'object') return
  matchDetail.value = detail
  pendingHooks.value = mapPendingHooks(detail)
  activeMatchId.value = String(detail.matchId ?? activeMatchId.value)
  turnNumber.value = detail.currentRound ?? detail.roundNo ?? turnNumber.value
  activeVersion.value = detail.version ?? activeVersion.value
  if (detail.phase) {
    activePhase.value = detail.phase
  }
  stuckCancelAvailable.value = detail.stuckCancelAvailable === true
  const remain = Number(detail.stuckCancelRemainSeconds)
  stuckCancelRemainSeconds.value = Number.isFinite(remain) && remain > 0 ? Math.ceil(remain) : 0
  if (stuckCancelAvailable.value) voidWaitHint.value = ''
  startStuckWaitTimer()
  // 复活后服务器返回非结束状态，重置客户端 game-over 标记
  if (detail.phase !== 'FINISHED' && !detail.matchEnded) {
    game.isGameOver = false
    game.isVictory = false
  }
  firstPlayerUserId.value = detail.firstPlayerUserId != null ? String(detail.firstPlayerUserId) : firstPlayerUserId.value
  const derivedSecond = (detail.players || []).find((item: any) => String(item.userId ?? '') !== String(detail.firstPlayerUserId ?? firstPlayerUserId.value ?? ''))
  secondPlayerUserId.value = detail.secondPlayerUserId != null
    ? String(detail.secondPlayerUserId)
    : (derivedSecond?.userId != null ? String(derivedSecond.userId) : secondPlayerUserId.value)
  customerTriggered.value = detail.customerTriggered ?? customerTriggered.value
  customerEffectType.value = detail.customerEffectType ?? customerEffectType.value
  customerEffectValue.value = detail.customerEffectValue ?? customerEffectValue.value
  bullyDefense.value = Number(detail.bossShield ?? detail.bossDefense ?? detail.bullyShield ?? detail.bullyDefense ?? 0)
  game.bullyDefense = bullyDefense.value
  const bossAction = detail.bossActionText ?? detail.bullyActionText ?? detail.lastBossActionText
  const shieldAction = typeof bossAction === 'string'
    && (bossAction.startsWith('本回合护盾') || bossAction === '本回合没有护盾')
  game.bullyDebuff = shieldAction ? game.bullyDebuff : (detail.bossActionText ?? game.bullyDebuff)
  game.bullyTarget = detail.bullyTarget ?? ''
  bullyActionText.value = bossAction ?? bullyActionText.value
  applyBossHp(detail)
  console.log(`[调试] syncToStore 服务端返回 bossCurrentHp: ${detail.bossCurrentHp}, bossMaxHp: ${detail.bossMaxHp}, 当前本地 bullyHP: ${game.bullyHP}`)
  game.bullyName = detail.bossName ?? game.bullyName
  game.bullyMinDamage = detail.bossCurrentAttack ?? detail.bossBaseAttack ?? game.bullyMinDamage
  game.bullyMaxDamage = detail.bossCurrentAttack ?? detail.bossBaseAttack ?? game.bullyMaxDamage
  console.log('[调试] syncToStore customer 原始数据:', JSON.stringify(detail.customer))
  game.employerName = detail.customer?.customerName ?? game.employerName
  game.employerTrait = detail.customer ? {
    id: String(detail.customer.id ?? detail.customer.customerCode ?? ''),
    name: detail.customer.customerName ?? '顾客',
    description: detail.customer.description ?? '',
    imageUrl: detail.customer.imageUrl ?? null,
    helpChance: 0.4,
    helpMin: 0,
    helpMax: 0,
    hinderMin: 0,
    hinderMax: 0,
    effectType: /player_discard/i.test(detail.customer.effectType || '')
      ? 'player_discard'
      : /player_shield_next|shield_next/i.test(detail.customer.effectType || '')
        ? 'player_shield_next'
        : /dual_jujube/i.test(detail.customer.effectType || '')
          ? 'dual_jujube'
          : /dual_phone/i.test(detail.customer.effectType || '')
            ? 'dual_phone'
            : /player_draw|draw_cards/i.test(detail.customer.effectType || '')
      ? 'player_draw'
      : /player_action_hp|harsh/i.test(detail.customer.effectType || '')
      ? 'player_harsh'
      : detail.customer.effectType?.includes('player_action')
        ? 'player_action'
        : detail.customer.effectType?.includes('player_hp')
          ? 'player_hp'
          : detail.customer.effectType?.includes('hp')
            ? 'hp'
            : 'attack',
    effectValue: detail.customer.effectValue ?? 0,
    effectTriggerRate: (detail.customer.triggerChance ?? 40) / 100,
    bullyName: detail.customer.bullyName ?? null,
    bullyDescription: detail.customer.bullyDescription ?? null,
    bullySkillSummary: detail.customer.bullySkillSummary ?? null,
    bullySkillChance: detail.customer.bullySkillChance == null
      ? null
      : (detail.customer.bullySkillChance > 1 ? detail.customer.bullySkillChance / 100 : detail.customer.bullySkillChance),
  } : game.employerTrait

  const backendPlayers = (detail.players ?? []).slice(0, 2)
  players.value = backendPlayers.map((item: any, index: number) => ({
    userId: String(item.userId ?? ''),
    seatNo: index as 0 | 1,
    dept: normalizeDept(item.deptType),
    maxHp: item.maxHp ?? (index === 0 ? 15 : 20),
    hp: item.currentHp ?? (index === 0 ? 15 : 20),
    defense: item.shield ?? 0,
    currentFunds: item.actionPoints ?? 0,
    handCount: item.handCount ?? 0,
    deckCount: item.deckCount ?? 0,
    discardCount: item.discardCount ?? 0,
    fullDeck: players.value[index]?.fullDeck || [],
    hand: Array.isArray(item.hand) ? item.hand.map(mapCard) : (players.value[index]?.hand || []),
    peekHand: Array.isArray(item.peekHand) ? item.peekHand.map(mapCard) : (players.value[index]?.peekHand || []),
    discardPile: [],
  }))

  if (game.bullyTarget === 'player1' || game.bullyTarget === 'player2' || /^p[12]$/i.test(game.bullyTarget)) {
    const raw = String(game.bullyTarget)
    const seat = raw === 'player2' || raw.toLowerCase() === 'p2' ? 1 : 0
    const dept = players.value[seat]?.dept
    if (dept) {
      game.bullyTarget = dept
    }
  } else if (game.bullyTarget === 'all') {
    const labels = [...new Set(players.value
      .filter((item) => (item.hp || 0) > 0)
      .map((item) => item.dept)
      .filter((dept) => dept === '销售部' || dept === '采购部'))]
    if (labels.length) {
      game.bullyTarget = labels.join('、')
    }
  }

  turnEnded.value = backendPlayers.map((item: any) => Boolean(item.endedTurn)) as [boolean, boolean]
  queueCustomerTriggerFx(detail)
}

async function refreshBattleState() {
  if (!activeMatchId.value) return
  const token = ++refreshStateToken.value
  console.log(`[调试] 调用 GET /api/matches/${activeMatchId.value}，refreshStateToken: ${token}`)
  const detail = await getMatchDetail(activeMatchId.value)
  console.log(`[调试] getMatchDetail 响应 phase: ${detail.phase}, matchEnded: ${detail.matchEnded}, bossCurrentHp: ${detail.bossCurrentHp}`)
  const deck = await getMatchDeck(activeMatchId.value)
  if (token !== refreshStateToken.value) {
    console.log(`[调试] refreshBattleState 跳过 (token ${token} != 当前 ${refreshStateToken.value})`)
    return
  }
  const prevRound = turnNumber.value
  const prevPhase = activePhase.value
  const prevHp = Object.fromEntries(players.value.map((player) => [String(player.userId), { hp: player.hp, defense: player.defense }]))
  syncToStore(detail)
  markBattleReady()
  const queuedFx = queueBossAttackFromHpDrop(prevRound, prevPhase, prevHp, detail)

  // 对局已结束 → 不向 room store 同步 match 数据，避免覆盖 App.vue 已执行的房间清理
  // REVIVE_WAIT 阶段不要当成终局，否则会盖掉复活弹窗
  if ((detail.phase === 'FINISHED' || detail.matchEnded) && detail.phase !== 'REVIVE_WAIT' && !justRevived.value) {
    if (bullyFxPlaying.value || queuedFx || customerFxPlaying.value) {
      pendingGameOverAfterFx.value = true
      pendingGameOverDetail = detail
      return
    }
    applyGameOver(detail)
    stopActionPhasePoll()
    void loadSettlement()
    return
  }

  syncRoomPlayers(detail)

  if (room.currentUserId) {
    const host = (detail.players ?? []).find((item: any) => Number(item.seatNo) === 1)
    if (host?.userId != null) {
      room.hostUserId = String(host.userId)
    }
    room.isHost = String(room.hostUserId || '') === String(room.currentUserId)
  }

  const myUserId = selfUserId()
  const mySeat = players.value.findIndex((item) => sameBattleUserId(item.userId, myUserId))
  const activeSeat = mySeat === -1 ? 0 : mySeat as 0 | 1
  activePlayer.value = activeSeat

  // PLAYER_ACTION / 结算中启动轮询兜底，防止 WebSocket 丢包或双方结束回合后卡住
  if (!game.isGameOver && (detail.phase === 'PLAYER_ACTION' || detail.phase === 'BOSS_ACTION' || detail.phase === 'RECONNECT_WAIT' || detail.phase === 'REVIVE_WAIT')) {
    startActionPhasePoll()
  } else {
    stopActionPhasePoll()
  }

  const activePlayerState = players.value[activeSeat]
  if (!activePlayerState) return
  const myState = (detail.players ?? []).find((item: any) => sameBattleUserId(item.userId, myUserId))
  for (const player of players.value) {
    const state = (detail.players ?? []).find((item: any) => sameBattleUserId(item.userId, player.userId))
    if (!state) continue
    player.handCount = state.handCount ?? player.handCount
    player.deckCount = state.deckCount ?? player.deckCount
    player.discardCount = state.discardCount ?? player.discardCount
    if (Array.isArray(state.hand)) {
      player.hand = state.hand.map(mapCard)
    }
    player.peekHand = Array.isArray(state.peekHand) ? state.peekHand.map(mapCard) : []
  }
  activePlayerState.fullDeck = (deck.cards ?? []).map(mapCard)
  activePlayerState.hand = (detail.hand ?? myState?.hand ?? activePlayerState.hand).map(mapCard)
  activePlayerState.discardPile = []
  activePlayerState.currentFunds = myState?.actionPoints ?? detail.players?.[activeSeat]?.actionPoints ?? activePlayerState.currentFunds
  activePlayerState.handCount = myState?.handCount ?? detail.players?.[activeSeat]?.handCount ?? activePlayerState.hand.length
  activePlayerState.deckCount = myState?.deckCount ?? detail.players?.[activeSeat]?.deckCount ?? activePlayerState.deckCount
  activePlayerState.discardCount = myState?.discardCount ?? detail.players?.[activeSeat]?.discardCount ?? activePlayerState.discardCount

  if (localCurrentHp.value <= 0 && !game.isGameOver && !reviveDialogDismissed.value) {
    if (bullyFxPlaying.value || queuedFx || customerFxPlaying.value) {
      pendingReviveAfterFx.value = true
    } else {
      openReviveDialog()
    }
  } else if (localCurrentHp.value > 0) {
    reviveDialogDismissed.value = false
  }
  resumeTutorialPlay()
}

function resumeTutorialPlay() {
  if (!tutorial.is('battle-end') || !canActWithActivePlayer.value) return
  if (activeHand.value.some(tutorialCardPlayable)) tutorial.setStep('battle-play')
}

function requiresSelfShield(card: BattleCard) {
  const code = String(card.cardCode || '').toUpperCase()
  // 采购部 Kad3（P-37）要先有自己的防御。技术部 Kad3（IT-06）同名，但是攻击牌，不耗防御。
  if (code === 'IT-06') return false
  if (code === 'P-37') return true
  const desc = String(card.description || '')
  if (desc.includes('自己防御 -1') || desc.includes('自己防御-1')) return true
  const dept = String(card.dept || '')
  return String(card.name || '') === 'Kad3' && (dept === '采购部' || dept === 'purchase')
}

function canAffordCard(card: BattleCard) {
  return !(requiresSelfShield(card) && currentSelfShield.value < 1)
}

function tutorialCardPlayable(card: BattleCard) {
  if (!canAffordCard(card)) return false
  if ((card.cost ?? 0) > currentFunds.value) return false
  const cardDept = card.dept || ''
  if (cardDept !== '销售部' && cardDept !== '采购部') return true
  return cardDept === (currentUserPlayer.value?.dept || '')
}

function noteTutorialCard(matchEnded: boolean) {
  if (!tutorial.is('battle-play')) return
  if (matchEnded) {
    tutorial.setStep('hall-quest')
    return
  }
  if (activeHand.value.some(tutorialCardPlayable)) return
  tutorial.setStep('battle-end')
}

function noteTutorialTurn(matchEnded: boolean) {
  if (!tutorial.is('battle-play') && !tutorial.is('battle-end')) return
  tutorial.setStep(matchEnded ? 'hall-quest' : 'battle-bully')
}

async function playCard(card: BattleCard) {
  if (!activeMatchId.value || !canActWithActivePlayer.value) return
  if (!canAffordCard(card)) {
    ElMessage.closeAll()
    ElMessage.error('自身没有足够防御，无法使用该卡牌')
    return
  }
  const skipTarget = card.requiresPlayerTarget === false
    || (card.requiresPlayerTarget !== true && (card.type === 'attack' || card.type === 'consume' || card.type === 'draw' || card.type === 'support'))
  // 攻击 / 抽牌 / 消耗 / 辅助 / 全体效果：无需选择玩家目标
  if (skipTarget) {
    try {
      const payload: PlayCardPayload = {
        cardInstanceId: card.instanceId,
        targetType: card.type === 'support' || card.type === 'draw' || card.type === 'defend' || card.type === 'heal'
          ? 'SELF'
          : 'BOSS',
        targetUserId: null,
        clientActionId: `${room.currentUserId}-${activeMatchId.value}-${Date.now()}`,
        expectedVersion: activeVersion.value,
      }
      console.log(`[调试] 调用 POST /api/matches/${activeMatchId.value}/actions/play-card，参数:`, JSON.stringify(payload, null, 2))
      const res = await playMatchCard(activeMatchId.value, payload)
      console.log(`[调试] play-card 响应:`, JSON.stringify(res, null, 2))
      console.log(`[调试] boss HP 变化 → beforeValue: ${res.beforeValue}, afterValue: ${res.afterValue}, effects:`, JSON.stringify(res.effects ?? []))
      logMatchEvent('card.played', { ...res, deptType: res.deptType ?? card.dept })
      queueHeroAttackFx(enrichHeroFxPayload(res, card))
      if (res.matchEnded) {
        noteTutorialCard(true)
        await heroFxChain
        await loadSettlement()
        return
      }
      const hpBefore = game.bullyHP
      await Promise.race([heroFxChain, waitFx(1800)])
      await refreshBattleState()
      noteTutorialCard(false)
      console.log(`[调试] refreshBattleState 后 boss HP: ${hpBefore} → ${game.bullyHP} (变化: ${game.bullyHP - hpBefore})`)
      await loadReviveStatus().catch(() => {})
      reviveVideoError.value = ''
    } catch (error: any) {
      const msg = error?.message || '出牌失败'
      if (msg.includes('已更新') || msg.includes('刷新')) {
        await refreshBattleState()
        ElMessage.warning('对局状态已刷新，请重新出牌')
      } else {
        ElMessage.closeAll()
        ElMessage.error(msg)
      }
    }
    return
  }

  pendingTargetCard.value = card
  pendingTargetUserId.value = ''
  showTargetDialog.value = true
}

function waitFx(ms: number) {
  return new Promise<void>((resolve) => {
    window.setTimeout(resolve, ms)
  })
}

function collectBossAttackTargets(obj: any): any[] {
  if (!obj || typeof obj !== 'object' || Array.isArray(obj)) return []
  const raw = obj.bossAttackTargets ?? obj.boss_attack_targets ?? obj.targets
  return Array.isArray(raw) ? raw : []
}

function extractBossAttack(payload: any, message?: any) {
  const chain = [
    unwrapMatchEvent(payload, message),
    payload,
    payload?.data,
    message,
    message?.data,
    message?.data?.data,
  ]
  for (const item of chain) {
    const targets = collectBossAttackTargets(item)
    if (!targets.length) continue
    return {
      targets,
      round: item?.resolvedRound ?? item?.resolved_round ?? item?.currentRound ?? item?.current_round ?? item?.version ?? null,
    }
  }
  const data = unwrapMatchEvent(payload, message) ?? payload ?? {}
  return {
    targets: [],
    round: data.resolvedRound ?? data.currentRound ?? data.version ?? null,
  }
}

function shouldSkipBossFx(round: number | string | null) {
  return round != null && lastBullyFxRound != null && String(round) === String(lastBullyFxRound)
}

function queueBossAttackFx(rawTargets: any[], round: number | string | null) {
  if (!Array.isArray(rawTargets) || rawTargets.length === 0) return false
  if (shouldSkipBossFx(round)) return false
  bullyFxChain = bullyFxChain.then(() => playBullyAttackFx(rawTargets, round)).catch(() => {})
  return true
}

function queueBossAttackFromHpDrop(
  prevRound: number,
  prevPhase: string,
  prevHp: Record<string, { hp: number; defense: number }>,
  detail: any,
) {
  const attack = extractBossAttack(detail)
  if (attack.targets.length) {
    return queueBossAttackFx(attack.targets, attack.round ?? prevRound)
  }
  const targets = players.value.map((player) => {
    const before = prevHp[String(player.userId)]
    if (!before) return null
    const hpDamage = Math.max(0, Number(before.hp) - Number(player.hp))
    const absorbed = Math.max(0, Number(before.defense) - Number(player.defense))
    if (hpDamage <= 0 && absorbed <= 0) return null
    return { userId: player.userId, hpDamage, absorbedDamage: absorbed, attack: hpDamage + absorbed }
  }).filter(Boolean) as any[]
  if (!targets.length) return false
  const roundAdvanced = Number(turnNumber.value) === Number(prevRound) + 1
  const enteredRevive = activePhase.value === 'REVIVE_WAIT' && prevPhase !== 'REVIVE_WAIT'
  const enteredBoss = activePhase.value === 'BOSS_ACTION' && prevPhase !== 'BOSS_ACTION'
  const finishedNow = (detail?.phase === 'FINISHED' || detail?.matchEnded) && prevPhase !== 'FINISHED'
  if (!roundAdvanced && !enteredRevive && !enteredBoss && !finishedNow) return false
  return queueBossAttackFx(targets, prevRound || attack.round)
}

function playerRectBySeat(seat: number) {
  return seat === 1 ? player2RectRef.value : player1RectRef.value
}

function playerRectClass(seat: number) {
  const glow = fxGlow.value[seat]
  return {
    'is-struck': struckSeats.value.includes(seat),
    'has-shield': (players.value[seat]?.defense || 0) > 0 || glow === 'guard' || glow === 'shield',
    'is-healed': glow === 'heal',
    'is-shield-glow': glow === 'shield',
    'is-harmed': glow === 'harm' || glow === 'break',
    'is-guarded': glow === 'guard',
  }
}

function layerOffset(el: HTMLElement, fx: number, fy: number) {
  const origin = bullyFxLayerRef.value?.getBoundingClientRect()
  const box = el.getBoundingClientRect()
  return {
    x: box.left + box.width * fx - (origin?.left ?? 0),
    y: box.top + box.height * fy - (origin?.top ?? 0),
  }
}

function slashStyle(fromEl: HTMLElement, toEl: HTMLElement) {
  const from = layerOffset(fromEl, 0.5, 0.62)
  const to = layerOffset(toEl, 0.5, 0.4)
  const dx = to.x - from.x
  const dy = to.y - from.y
  const len = Math.max(90, Math.hypot(dx, dy))
  const angle = Math.atan2(dy, dx) * 180 / Math.PI
  return {
    left: `${from.x}px`,
    top: `${from.y}px`,
    width: `${len}px`,
    transform: `rotate(${angle}deg)`,
  }
}

function floatStyle(targetEl: HTMLElement) {
  const point = layerOffset(targetEl, 0.5, 0.28)
  return {
    left: `${point.x}px`,
    top: `${point.y}px`,
  }
}

function heroFxKey(payload: any) {
  return `hero:${payload?.actionId ?? payload?.clientActionId ?? `${payload?.actorUserId ?? ''}:${payload?.cardInstanceId ?? ''}:${payload?.version ?? ''}`}`
}

function extractBossDamage(payload: any) {
  const effects = payload?.effects ?? payload?.data?.effects ?? []
  if (!Array.isArray(effects)) return 0
  return effects.reduce((sum: number, effect: any) => {
    if (String(effect?.effectType ?? effect?.effect_type ?? '') !== 'DAMAGE_BOSS' || effect?.scheduled) return sum
    const actual = Number(effect.actualValue ?? effect.actual_value ?? 0)
    if (actual > 0) return sum + actual
    const before = Number(effect.beforeValue ?? effect.before_value)
    const after = Number(effect.afterValue ?? effect.after_value)
    if (Number.isFinite(before) && Number.isFinite(after) && before > after) return sum + (before - after)
    return sum
  }, 0)
}

function heroToneForActor(actorUserId: unknown) {
  const player = players.value.find((item) => sameBattleUserId(item.userId, actorUserId))
  const dept = String(player?.dept ?? '').toLowerCase()
  if (dept === 'purchase' || dept.includes('采购')) return 'tone-purchase'
  return 'tone-sales'
}

function nextHeroFxId() {
  heroFxSeq += 1
  return heroFxSeq
}

function heroBoltStyle(fromEl: HTMLElement, toEl: HTMLElement, fromFy = 0.42, toFy = 0.38) {
  const from = layerOffset(fromEl, 0.5, fromFy)
  const to = layerOffset(toEl, 0.5, toFy)
  return {
    left: `${from.x}px`,
    top: `${from.y}px`,
    '--dx': `${to.x - from.x}px`,
    '--dy': `${to.y - from.y}px`,
  }
}

function fxType(effect: any) {
  return String(effect?.effectType ?? effect?.effect_type ?? '').toUpperCase()
}

function fxNum(effect: any, camel: string, snake: string) {
  const value = Number(effect?.[camel] ?? effect?.[snake])
  return Number.isFinite(value) ? value : NaN
}

function fxActual(effect: any) {
  const actual = fxNum(effect, 'actualValue', 'actual_value')
  if (Number.isFinite(actual)) return actual
  const before = fxNum(effect, 'beforeValue', 'before_value')
  const after = fxNum(effect, 'afterValue', 'after_value')
  if (Number.isFinite(before) && Number.isFinite(after)) return after - before
  const base = fxNum(effect, 'baseValue', 'base_value')
  return Number.isFinite(base) ? base : 0
}

function fxSignedText(value: number, prefix = '') {
  const mag = Math.abs(Math.round(value))
  const sign = value < 0 ? '−' : '+'
  return `${prefix}${sign}${mag}`
}

function parseEffectExtra(effect: any) {
  const raw = effect?.extraData ?? effect?.extra_data
  if (!raw) return {} as Record<string, any>
  if (typeof raw === 'object') return raw as Record<string, any>
  try {
    return JSON.parse(String(raw)) as Record<string, any>
  } catch {
    return {} as Record<string, any>
  }
}

function isPierceEffect(payload: any, effect: any) {
  const extra = parseEffectExtra(effect)
  if (extra.ignoreShield === true || extra.ignore_shield === true) return true
  const blob = [
    payload?.cardName, payload?.card_name, payload?.cardCode, payload?.card_code,
    payload?.description, effect?.description,
  ].map((item) => String(item ?? '')).join(' ')
  return /穿透|无视护盾|文艺射手/.test(blob)
}

function isDelayedEffect(effect: any) {
  const type = fxType(effect)
  if (
    type === 'GUARD_ALLY'
    || type === 'MULTIPLY_NEXT_CARD'
    || type === 'ADD_TURN_DAMAGE'
    || type === 'MULTIPLY_TURN_DAMAGE'
    || type === 'MULTIPLY_TURN_SHIELD'
    || type === 'MULTIPLY_CURRENT_SHIELD'
    || type === 'PEEK_NEXT_DRAW'
    || type === 'SKIP_CUSTOMER_EFFECT'
    || type === 'CLEAR_BOSS_SHIELD'
    || type === 'SKIP_BULLY_ATTACK'
  ) return false
  const timing = String(effect?.triggerTiming ?? effect?.trigger_timing ?? '').toUpperCase()
  return Boolean(effect?.scheduled) || timing.includes('ROUND')
}

function listPlayEffects(payload: any) {
  const raw = payload?.effects ?? payload?.data?.effects ?? []
  if (Array.isArray(raw) && raw.length) return raw
  const damage = extractBossDamage(payload)
  if (damage > 0) return [{ effectType: 'DAMAGE_BOSS', actualValue: damage, scheduled: false, targetType: 'BOSS' }]
  return []
}

function actorSeatOf(payload: any) {
  const actor = payload?.actorUserId ?? payload?.actor_user_id ?? payload?.userId
  let seat = players.value.findIndex((item) => sameBattleUserId(item.userId, actor))
  if (seat < 0) seat = players.value.findIndex((item) => sameBattleUserId(item.userId, user.userId))
  return seat < 0 ? 0 : seat
}

function resolveTargetSeats(effect: any, actorUserId: unknown) {
  const targetType = String(effect?.targetType ?? effect?.target_type ?? '').toUpperCase()
  const targetUserId = effect?.targetUserId ?? effect?.target_user_id
  if (targetType === 'BOSS') return [] as number[]
  if (targetUserId != null && String(targetUserId) !== '') {
    const seat = players.value.findIndex((item) => sameBattleUserId(item.userId, targetUserId))
    if (seat >= 0) return [seat]
  }
  if (targetType === 'ALL_PLAYERS') {
    return players.value.map((_, index) => index).filter((index) => players.value[index])
  }
  const actorSeat = players.value.findIndex((item) => sameBattleUserId(item.userId, actorUserId))
  return actorSeat >= 0 ? [actorSeat] : [0]
}

function splitBossHit(effect: any) {
  const extra = parseEffectExtra(effect)
  const shieldFromExtra = Number(extra.shieldAbsorbed ?? extra.shield_absorbed)
  const hpFromExtra = Number(extra.hpLoss ?? extra.hp_loss)
  const before = fxNum(effect, 'beforeValue', 'before_value')
  const after = fxNum(effect, 'afterValue', 'after_value')
  const landed = Math.max(0, Math.round(fxActual(effect)))
  const hpLoss = Number.isFinite(hpFromExtra)
    ? Math.max(0, Math.round(hpFromExtra))
    : (Number.isFinite(before) && Number.isFinite(after) ? Math.max(0, Math.round(before - after)) : landed)
  const shieldHit = Number.isFinite(shieldFromExtra)
    ? Math.max(0, Math.round(shieldFromExtra))
    : Math.max(0, Math.min(landed, landed - hpLoss))
  return { hpLoss, shieldHit, landed, before, after }
}

function pulseGlow(seats: number[], mode: string, ms = 480) {
  const next = { ...fxGlow.value }
  for (const seat of seats) next[seat] = mode
  fxGlow.value = next
  window.setTimeout(() => {
    if (!heroFxAlive) return
    const current = { ...fxGlow.value }
    for (const seat of seats) {
      if (current[seat] === mode) delete current[seat]
    }
    fxGlow.value = current
  }, ms)
}

function pulseFlag(flag: { value: boolean }, ms = 480) {
  flag.value = true
  window.setTimeout(() => {
    if (heroFxAlive) flag.value = false
  }, ms)
}

function flashBullyHit(withHud: boolean) {
  bullyHitLock += 1
  bullyStruck.value = true
  if (withHud) bullyHpFlash.value = true
  window.setTimeout(() => {
    bullyHitLock = Math.max(0, bullyHitLock - 1)
    if (bullyHitLock === 0) {
      bullyStruck.value = false
      bullyHpFlash.value = false
    }
  }, 420)
}

function flashBullyAttack(mode: 'down' | 'up') {
  bullyAtkMode.value = mode
  window.setTimeout(() => {
    if (bullyAtkMode.value === mode) bullyAtkMode.value = ''
  }, 520)
}

function spawnHeroBolt(fromEl: HTMLElement, toEl: HTMLElement, tone: string, ms = 280, fromFy?: number, toFy?: number) {
  const id = nextHeroFxId()
  const style = {
    ...heroBoltStyle(fromEl, toEl, fromFy, toFy),
    animationDuration: `${ms}ms`,
  }
  heroBolts.value = [...heroBolts.value, { id, tone, style }]
  window.setTimeout(() => {
    if (!heroFxAlive) return
    heroBolts.value = heroBolts.value.filter((item) => item.id !== id)
  }, ms)
}

function spawnHeroBurst(el: HTMLElement, tone: string, fx = 0.5, fy = 0.4) {
  const id = nextHeroFxId()
  const point = layerOffset(el, fx, fy)
  heroBursts.value = [...heroBursts.value, {
    id,
    tone,
    style: { left: `${point.x}px`, top: `${point.y}px` },
  }]
  window.setTimeout(() => {
    if (!heroFxAlive) return
    heroBursts.value = heroBursts.value.filter((item) => item.id !== id)
  }, 420)
}

function spawnHeroFloat(el: HTMLElement, text: string, tone: string, fy = 0.28, size?: number) {
  const id = nextHeroFxId()
  const point = layerOffset(el, 0.5, fy)
  heroFloats.value = [...heroFloats.value, {
    id,
    tone,
    text,
    style: {
      left: `${point.x}px`,
      top: `${point.y}px`,
      ...(size ? { fontSize: `${size}px` } : {}),
    },
  }]
  window.setTimeout(() => {
    if (!heroFxAlive) return
    heroFloats.value = heroFloats.value.filter((item) => item.id !== id)
  }, 900)
}

function spawnHeroMark(el: HTMLElement, text: string, tone: string, fy = 0.18) {
  const id = nextHeroFxId()
  const point = layerOffset(el, 0.5, fy)
  heroMarks.value = [...heroMarks.value, {
    id,
    tone,
    text,
    style: { left: `${point.x}px`, top: `${point.y}px` },
  }]
  window.setTimeout(() => {
    if (!heroFxAlive) return
    heroMarks.value = heroMarks.value.filter((item) => item.id !== id)
  }, 980)
}

function spawnHeroSlash(fromEl: HTMLElement, toEl: HTMLElement, tone: string) {
  const id = nextHeroFxId()
  heroSlashes.value = [...heroSlashes.value, { id, tone, style: slashStyle(fromEl, toEl) }]
  window.setTimeout(() => {
    if (!heroFxAlive) return
    heroSlashes.value = heroSlashes.value.filter((item) => item.id !== id)
  }, 280)
}

function drawDestEl(seat: number) {
  if (sameBattleUserId(players.value[seat]?.userId, selfUserId()) && handCardsRef.value) {
    return handCardsRef.value
  }
  return playerRectBySeat(seat)
}

function apDestEl(seat: number) {
  if (sameBattleUserId(players.value[seat]?.userId, selfUserId()) && fundsWrapRef.value) {
    return fundsWrapRef.value
  }
  return playerRectBySeat(seat)
}

function enrichHeroFxPayload(res: any, card?: BattleCard | null) {
  return {
    ...res,
    cardCode: res?.cardCode ?? res?.card_code ?? card?.cardCode,
    cardName: res?.cardName ?? res?.card_name ?? card?.name,
    description: res?.description ?? card?.description,
    imageUrl: res?.imageUrl ?? res?.image_url ?? card?.imageUrl,
  }
}

async function playDamageBossFx(effect: any, ctx: { payload: any; fromEl: HTMLElement | null; bullyEl: HTMLElement | null; actorTone: string }) {
  const { fromEl, bullyEl, actorTone, payload } = ctx
  if (!fromEl || !bullyEl) return
  const { hpLoss, shieldHit, landed, before, after } = splitBossHit(effect)
  const pierce = isPierceEffect(payload, effect)
  const base = fxNum(effect, 'baseValue', 'base_value')
  const extra = parseEffectExtra(effect)
  const chance = Number(extra.chance)
  const rollable = Number.isFinite(chance) && chance < 100
  const nothingLanded = hpLoss <= 0 && shieldHit <= 0
  if (nothingLanded) {
    spawnHeroBolt(fromEl, bullyEl, 'tone-miss', 240)
    await waitFx(240)
    if (!heroFxAlive) return
    if (rollable || landed > 0 || (Number.isFinite(base) && base > 0)) {
      spawnHeroMark(bullyEl, t('未中'), 'tone-miss', 0.22)
    }
    await waitFx(220)
    return
  }
  if (pierce) {
    spawnHeroSlash(fromEl, bullyEl, 'tone-pierce')
    spawnHeroBolt(fromEl, bullyEl, 'tone-pierce', 260)
    await waitFx(260)
    if (!heroFxAlive) return
    spawnHeroBurst(bullyEl, 'tone-pierce')
    flashBullyHit(true)
    if (hpLoss > 0) spawnHeroFloat(bullyEl, `−${hpLoss}`, 'tone-pierce', 0.28, Number(payload?.appliedMultiplier ?? payload?.applied_multiplier ?? 1) > 1 ? 72 : undefined)
    spawnHeroMark(bullyEl, t('无视护盾'), 'tone-pierce', 0.12)
    await waitFx(180)
    return
  }
  spawnHeroBolt(fromEl, bullyEl, actorTone, 260)
  await waitFx(260)
  if (!heroFxAlive) return
  const bossAlreadyDown = Number.isFinite(before) && before <= 0 && Number.isFinite(after) && after <= 0
  if (shieldHit > 0 && !bossAlreadyDown) {
    spawnHeroBurst(bullyEl, 'tone-shield')
    spawnHeroFloat(bullyEl, `−${shieldHit}`, 'tone-shield', hpLoss > 0 ? 0.16 : 0.28)
    flashBullyHit(hpLoss <= 0)
    if (hpLoss > 0) await waitFx(140)
  }
  if (hpLoss > 0) {
    spawnHeroBurst(bullyEl, actorTone)
    flashBullyHit(true)
    const multiplied = Number(payload?.appliedMultiplier ?? payload?.applied_multiplier ?? 1) > 1
    spawnHeroFloat(bullyEl, `−${hpLoss}`, actorTone, 0.28, multiplied ? 72 : undefined)
  }
  await waitFx(base > 1 ? 140 : 160)
}

async function playPlayerValueFx(
  effect: any,
  actorUserId: unknown,
  kind: 'heal' | 'harm' | 'shield' | 'break',
  text: string,
) {
  const seats = resolveTargetSeats(effect, actorUserId)
  const tone = kind === 'heal' ? 'tone-heal' : kind === 'harm' ? 'tone-harm' : 'tone-shield'
  const glow = kind === 'heal' ? 'heal' : kind === 'harm' ? 'harm' : kind === 'break' ? 'break' : 'shield'
  pulseGlow(seats, glow)
  if (kind === 'harm') {
    flashSeats.value = [...new Set([...flashSeats.value, ...seats])]
    window.setTimeout(() => {
      flashSeats.value = flashSeats.value.filter((seat) => !seats.includes(seat))
    }, 450)
  }
  for (const seat of seats) {
    const el = playerRectBySeat(seat)
    if (!el) continue
    spawnHeroBurst(el, tone, 0.5, 0.45)
    spawnHeroFloat(el, text, tone, 0.3)
  }
  await waitFx(280)
}

function hookFromPlay(effect: any, ctx: { payload: any; actorUserId: unknown }): ArmedHook | null {
  const id = String(effect?.pendingEffectId ?? effect?.pending_effect_id ?? '')
  if (!id) return null
  const extra = effect?.extraData ?? effect?.extra_data ?? ''
  return {
    id,
    sourceUserId: String(ctx.actorUserId ?? ''),
    effectType: fxType(effect),
    effectValue: Math.max(0, Math.round(fxNum(effect, 'baseValue', 'base_value') || fxActual(effect) || 0)),
    triggerRound: Number(effect?.triggerRound ?? effect?.trigger_round ?? 0) || 0,
    cardName: String(ctx.payload?.cardName ?? ctx.payload?.card_name ?? ''),
    imageUrl: String(ctx.payload?.imageUrl ?? ctx.payload?.image_url ?? ''),
    extraData: typeof extra === 'string' ? extra : JSON.stringify(extra ?? {}),
  }
}

async function playArmClip(effect: any, ctx: { payload: any; actorUserId: unknown; fromEl: HTMLElement | null }) {
  const hook = hookFromPlay(effect, ctx)
  if (!hook) {
    const dest = handCardsRef.value || ctx.fromEl
    if (dest) spawnHeroMark(dest, t('下回合'), 'tone-delay', 0.16)
    await waitFx(260)
    return
  }
  pendingHooks.value = [...pendingHooks.value.filter((item) => item.id !== hook.id), hook]
  if (isNextCardHook(hook)) pulseFlag(handMultPulse, 720)
  const token = ++ceremonyToken
  ceremony.value = { hook, mode: 'arm', label: hookCaption(hook) }
  await waitFx(860)
  if (token === ceremonyToken) ceremony.value = null
}

async function playEffectClip(effect: any, ctx: {
  payload: any
  fromEl: HTMLElement | null
  bullyEl: HTMLElement | null
  hudEl: HTMLElement | null
  actorUserId: unknown
  actorTone: string
  prev: any
}) {
  const type = fxType(effect)
  const actorUserId = ctx.actorUserId
  if (NEXT_CARD_TYPES.has(type) || ENTRANCE_TYPES.has(type) || (isDelayedEffect(effect) && ROUND_RESOLVE_TYPES.has(type))) {
    await playArmClip(effect, ctx)
    return
  }
  if (isDelayedEffect(effect)) {
    if (type === 'ADD_ACTION_POINTS') {
      const seats = resolveTargetSeats(effect, actorUserId)
      for (const seat of seats) {
        const el = apDestEl(seat)
        if (el) spawnHeroMark(el, t('下回合'), 'tone-delay', 0.2)
      }
      await waitFx(260)
      return
    }
    const seats = resolveTargetSeats(effect, actorUserId)
    const els = type.includes('BOSS') || !seats.length
      ? [ctx.bullyEl]
      : seats.map((seat) => playerRectBySeat(seat))
    for (const el of els) {
      if (el) spawnHeroMark(el, t('下回合'), 'tone-delay', 0.16)
    }
    await waitFx(260)
    return
  }
  const actual = fxActual(effect)
  if (
    (type === 'HEAL_PLAYER' || type === 'DRAW_CARDS' || type === 'ADD_ACTION_POINTS' || type === 'ADD_SHIELD')
    && actual === 0
  ) {
    return
  }
  switch (type) {
    case 'DAMAGE_BOSS':
    case 'CHASE_ALLY_ATTACK':
    case 'ON_BOSS_HP_LOSS':
    case 'CONVERT_SHIELD_TO_DAMAGE':
      await playDamageBossFx(effect, ctx)
      return
    case 'ADD_SHIELD': {
      const prevType = fxType(ctx.prev)
      const prevActual = ctx.prev ? fxActual(ctx.prev) : 0
      if (prevType === 'ADD_SHIELD' && prevActual < 0 && actual > 0 && ctx.fromEl) {
        const destSeat = resolveTargetSeats(effect, actorUserId)[0]
        const destEl = playerRectBySeat(destSeat)
        if (destEl) spawnHeroBolt(ctx.fromEl, destEl, 'tone-shield', 280, 0.45, 0.4)
      }
      await playPlayerValueFx(
        effect,
        actorUserId,
        actual < 0 ? 'break' : 'shield',
        actual < 0
          ? `−${Math.max(0, Math.round(Math.abs(actual)))}`
          : `+${Math.max(0, Math.round(actual))}`,
      )
      return
    }
    case 'HEAL_PLAYER':
      await playPlayerValueFx(effect, actorUserId, 'heal', fxSignedText(Math.max(actual, 0)))
      return
    case 'DAMAGE_PLAYER':
      await playPlayerValueFx(effect, actorUserId, 'harm', `−${Math.max(0, Math.round(actual))}`)
      return
    case 'GUARD_ALLY': {
      const seats = resolveTargetSeats(effect, actorUserId)
      pulseGlow(seats, 'guard', 720)
      for (const seat of seats) {
        const el = playerRectBySeat(seat)
        if (!el) continue
        spawnHeroBurst(el, 'tone-guard', 0.5, 0.42)
        spawnHeroMark(el, t('守护'), 'tone-guard', 0.2)
      }
      await waitFx(300)
      return
    }
    case 'DRAW_CARDS': {
      const drawn = Math.max(0, Math.round(actual))
      if (drawn <= 0) return
      const seats = resolveTargetSeats(effect, actorUserId)
      const fromEl = drawPileRef.value || ctx.fromEl
      pilePulse.value = true
      const hops = Math.min(drawn, 3)
      for (let i = 0; i < hops; i += 1) {
        for (const seat of seats) {
          const dest = fromEl ? drawDestEl(seat) : playerRectBySeat(seat)
          if (fromEl && dest) spawnHeroBolt(fromEl, dest, 'tone-draw', 260, 0.5, 0.5)
        }
        await waitFx(90)
      }
      pulseFlag(pilePulse, 360)
      const dest = drawDestEl(seats[0] ?? actorSeatOf(ctx.payload))
      if (dest) spawnHeroFloat(dest, `抽 +${drawn}`, 'tone-draw', 0.2, 22)
      await waitFx(220)
      return
    }
    case 'ADD_ACTION_POINTS': {
      const seats = resolveTargetSeats(effect, actorUserId)
      for (const seat of seats) {
        const el = apDestEl(seat)
        if (el) spawnHeroFloat(el, `调用 ${fxSignedText(actual)}`, 'tone-ap', 0.2, 22)
      }
      pulseFlag(fundsPulse, 520)
      await waitFx(260)
      return
    }
    case 'REDUCE_BOSS_ATTACK': {
      const el = ctx.hudEl || ctx.bullyEl
      if (!el) return
      spawnHeroFloat(el, `攻 −${Math.max(0, Math.round(actual))}`, 'tone-control', 0.55, 24)
      flashBullyAttack('down')
      const after = fxNum(effect, 'afterValue', 'after_value')
      if (after === 0) spawnHeroMark(el, '✕', 'tone-control', 0.72)
      await waitFx(280)
      return
    }
    case 'INCREASE_BOSS_ATTACK': {
      const el = ctx.hudEl || ctx.bullyEl
      if (!el) return
      spawnHeroFloat(el, `攻 +${Math.max(0, Math.round(actual))}`, 'tone-harm', 0.55, 24)
      flashBullyAttack('up')
      await waitFx(280)
      return
    }
    case 'HEAL_BOSS': {
      if (!ctx.bullyEl) return
      spawnHeroBurst(ctx.bullyEl, 'tone-heal')
      spawnHeroFloat(ctx.bullyEl, fxSignedText(Math.max(actual, 0)), 'tone-heal')
      await waitFx(260)
      return
    }
    case 'MULTIPLY_NEXT_CARD': {
      const dest = handCardsRef.value || ctx.fromEl
      const extra = parseEffectExtra(effect)
      const types = extra.multiplyEffectTypes || extra.multiply_effect_types || []
      const times = Math.max(2, Math.round(actual || 2))
      const label = Array.isArray(types) && types.includes('ADD_SHIELD')
        ? `下一张防御 ×${times}`
        : Array.isArray(types) && types.includes('DAMAGE_BOSS')
          ? `下一张伤害 ×${times}`
          : `下一张 ×${times}`
      if (dest) spawnHeroMark(dest, label, 'tone-mult', 0.15)
      pulseFlag(handMultPulse, 720)
      await waitFx(300)
      return
    }
    case 'ADD_TURN_DAMAGE': {
      const dest = ctx.fromEl
      if (dest) spawnHeroMark(dest, `本回合攻击 +${Math.max(0, Math.round(actual || 2))}`, 'tone-mult', 0.12)
      await waitFx(280)
      return
    }
    case 'MULTIPLY_TURN_DAMAGE': {
      const dest = ctx.fromEl
      if (dest) spawnHeroMark(dest, `本回合攻击 ×${Math.max(2, Math.round(actual || 2))}`, 'tone-mult', 0.12)
      await waitFx(280)
      return
    }
    case 'MULTIPLY_TURN_SHIELD': {
      const dest = ctx.fromEl
      if (dest) spawnHeroMark(dest, `本回合获得的防御 ×${Math.max(2, Math.round(actual || 2))}`, 'tone-mult', 0.12)
      await waitFx(280)
      return
    }
    case 'MULTIPLY_CURRENT_SHIELD': {
      const dest = ctx.fromEl
      if (dest) spawnHeroMark(dest, t('当前防御 ×2'), 'tone-mult', 0.12)
      if (actual !== 0) {
        await playPlayerValueFx(
          effect,
          actorUserId,
          'shield',
          `+${Math.max(0, Math.round(actual))}`,
        )
      }
      await waitFx(280)
      return
    }
    case 'PEEK_NEXT_DRAW': {
      const extra = parseEffectExtra(effect)
      const cards = Array.isArray(extra.peekCards) ? extra.peekCards
        : Array.isArray(extra.peek_cards) ? extra.peek_cards
        : []
      if (cards.length) applyPeekHand(ctx.actorUserId, cards.map(mapCard))
      const dest = ctx.fromEl
      if (dest) spawnHeroMark(dest, t('锁定下回合抽牌'), 'tone-delay', 0.15)
      await waitFx(300)
      return
    }
    case 'SKIP_CUSTOMER_EFFECT': {
      const dest = ctx.hudEl || ctx.bullyEl || ctx.fromEl
      if (dest) spawnHeroMark(dest, t('顾客无法行动'), 'tone-delay', 0.12)
      await waitFx(280)
      return
    }
    case 'CLEAR_BOSS_SHIELD': {
      const dest = ctx.hudEl || ctx.bullyEl || ctx.fromEl
      const cleared = Math.max(0, Math.round(Math.abs(actual)))
      if (dest && cleared > 0) spawnHeroFloat(dest, `−${cleared}`, 'tone-shield', 0.28)
      if (dest) spawnHeroMark(dest, t('护盾清除'), 'tone-mult', 0.12)
      await waitFx(280)
      return
    }
    case 'SKIP_BULLY_ATTACK': {
      const dest = ctx.bullyEl || ctx.hudEl || ctx.fromEl
      if (dest) spawnHeroMark(dest, t('霸凌者不出手'), 'tone-delay', 0.12)
      await waitFx(280)
      return
    }
    default:
      return
  }
}

function customerFxKind(effectType: string) {
  switch (effectType) {
    case 'bully_attack_down': return 'kind'
    case 'bully_hp_up': return 'timid'
    case 'bully_attack_up': return 'anxious'
    case 'player_hp_up': return 'window'
    case 'player_action_up': return 'wealthy'
    case 'player_action_hp_down': return 'harsh'
    case 'player_draw': return 'clement'
    case 'player_discard': return 'hotpot'
    case 'player_shield_next': return 'delayed'
    case 'clear_boss_shield': return 'jujube'
    case 'nullify_next_card': return 'jujube'
    case 'multiply_next_shield': return 'phone'
    case 'zero_defense_shield': return 'phone'
    default: return ''
  }
}

function customerResultPhrase(effectType: string, value: number) {
  const n = Math.abs(Math.round(Number.isFinite(value) ? value : 0))
  if (lang.value === 'en') {
    switch (effectType) {
      case 'bully_attack_down': return `ATK −${n || 1}`
      case 'bully_hp_up': return `HP +${n}`
      case 'bully_attack_up': return `ATK +${n}`
      case 'player_hp_up': return `Both +${n || 1} HP`
      case 'player_action_up': return `Call +${n || 1}`
      case 'player_action_hp_down': return `Call −1, HP −${n || 3}`
      case 'player_draw': return 'Each draws 1'
      case 'player_discard': return 'Discard 1'
      case 'player_shield_next': return 'Next round, both +4 shield'
      case 'clear_boss_shield': return 'Clear bully shield'
      case 'nullify_next_card': return 'Sales next card fizzles'
      case 'zero_defense_shield': return 'Next defense gives 0'
      case 'multiply_next_shield': return 'Next defense ×2'
      default: return effectLabel(effectType)
    }
  }
  switch (effectType) {
    case 'bully_attack_down': return `攻 −${n || 1}`
    case 'bully_hp_up': return `血 +${n}`
    case 'bully_attack_up': return `攻 +${n}`
    case 'player_hp_up': return `双方血 +${n || 1}`
    case 'player_action_up': return `调用 +${n || 1}`
    case 'player_action_hp_down': return `调用 −1，血 −${n || 3}`
    case 'player_draw': return '双方各抽 1'
    case 'player_discard': return '弃 1 张牌'
    case 'player_shield_next': return '下回合双方盾 +4'
    case 'clear_boss_shield': return '清掉护盾'
    case 'nullify_next_card': return '销售下一张无效'
    case 'zero_defense_shield': return '下一张防御为 0'
    case 'multiply_next_shield': return '防御 ×2'
    default: return effectLabel(effectType)
  }
}

function seatsForUserIds(ids: unknown[]) {
  const seats: number[] = []
  for (const id of ids) {
    const seat = players.value.findIndex((item) => sameBattleUserId(item.userId, id))
    if (seat >= 0 && !seats.includes(seat)) seats.push(seat)
  }
  return seats
}

function queueCustomerTriggerFx(detail: any) {
  const round = Number(detail?.currentRound ?? detail?.roundNo ?? 0)
  const phase = String(detail?.phase ?? '')
  const effectType = String(detail?.customerEffectType ?? '')
  const triggered = Number(detail?.customerTriggered)
  if (!Number.isFinite(round) || round < 2 || phase === 'SELECT_FIRST_PLAYER' || !effectType) return
  if (!Number.isFinite(triggered)) return
  const key = `${detail?.matchId ?? activeMatchId.value}:${round}`
  if (playedCustomerFxKeys.has(key)) return
  playedCustomerFxKeys.add(key)
  customerFxJobs += 1
  customerFxPlaying.value = true
  customerFxChain = customerFxChain.then(async () => {
    try {
      await playCustomerTriggerFx({
        effectType,
        triggered,
        value: Number(detail?.customerEffectValue ?? 0),
        targetUserIds: Array.isArray(detail?.customerTargetUserIds) ? detail.customerTargetUserIds : [],
      })
    } catch {
      // 特效失败不打断对局
    } finally {
      customerFxJobs = Math.max(0, customerFxJobs - 1)
      if (customerFxJobs === 0) {
        customerFxPlaying.value = false
        customerPortraitClass.value = ''
        finishPendingAfterBullyFx()
      }
    }
  })
}

async function playCustomerTriggerFx(spec: {
  effectType: string
  triggered: number
  value: number
  targetUserIds: unknown[]
}) {
  await nextTick()
  for (let i = 0; i < 16; i += 1) {
    if (customerRectRef.value && bullyFxLayerRef.value) break
    await waitFx(50)
  }
  const from = customerRectRef.value
  if (!from || !heroFxAlive) return
  const kind = customerFxKind(spec.effectType)
  if (spec.triggered === 2) {
    customerPortraitClass.value = 'is-customer-fx is-silenced'
    spawnHeroMark(from, t('无法行动'), 'tone-customer-silenced', 0.08)
    await waitFx(980)
    return
  }
  if (spec.triggered !== 1 || !kind) {
    customerPortraitClass.value = 'is-customer-fx is-miss'
    spawnHeroMark(from, t('未出手'), 'tone-customer-miss', 0.08)
    await waitFx(860)
    return
  }
  const tone = `tone-customer-${kind}`
  customerPortraitClass.value = `is-customer-fx is-${kind}`
  spawnHeroBurst(from, tone, 0.5, 0.42)
  await waitFx(220)
  if (!heroFxAlive) return
  if (spec.effectType === 'clear_boss_shield') {
    const dest = bullyHudRef.value || bullyRectRef.value
    if (!dest) return
    spawnHeroBolt(from, dest, tone, 680, 0.3, 0.42)
    await waitFx(680)
    if (!heroFxAlive) return
    spawnHeroBurst(dest, tone, 0.5, 0.55)
    spawnHeroFloat(dest, customerResultPhrase(spec.effectType, spec.value), tone, 0.16, 58)
    await waitFx(820)
    return
  }
  const magnitude = Math.abs(Math.round(Number.isFinite(spec.value) ? spec.value : 0))
  if (kind === 'kind' || kind === 'anxious' || kind === 'timid') {
    const dest = bullyHudRef.value || bullyRectRef.value
    if (!dest) return
    spawnHeroBolt(from, dest, tone, 680, 0.3, 0.42)
    await waitFx(680)
    if (!heroFxAlive) return
    spawnHeroBurst(dest, tone, 0.5, 0.55)
    if (kind === 'timid') {
      flashBullyHit(true)
      if (bullyRectRef.value) spawnHeroBurst(bullyRectRef.value, tone, 0.5, 0.4)
      spawnHeroFloat(dest, lang.value === 'en' ? `HP +${magnitude}` : `血 +${magnitude}`, tone, 0.16, 58)
    } else if (kind === 'kind') {
      flashBullyAttack('down')
      spawnHeroFloat(dest, lang.value === 'en' ? `ATK −${magnitude || 1}` : `攻 −${magnitude || 1}`, tone, 0.16, 58)
    } else {
      flashBullyAttack('up')
      spawnHeroFloat(dest, lang.value === 'en' ? `ATK +${magnitude}` : `攻 +${magnitude}`, tone, 0.16, 58)
    }
    await waitFx(820)
    return
  }
  let seats = seatsForUserIds(spec.targetUserIds)
  if (!seats.length && kind === 'window') {
    seats = players.value
      .map((player, index) => ((player.hp || 0) > 0 ? index : -1))
      .filter((index) => index >= 0)
  }
  const destOf = (seat: number) => {
    if (kind === 'wealthy') return apDestEl(seat)
    if (kind === 'clement') return drawDestEl(seat)
    return playerRectBySeat(seat)
  }
  const dests = seats
    .map((seat) => ({ seat, el: destOf(seat) }))
    .filter((item): item is { seat: number; el: HTMLElement } => !!item.el)
  if (!dests.length) {
    spawnHeroFloat(from, customerResultPhrase(spec.effectType, spec.value), tone, 0.1, 48)
    await waitFx(820)
    return
  }
  for (const item of dests) {
    spawnHeroBolt(from, item.el, tone, 680, 0.28, 0.38)
  }
  await waitFx(680)
  if (!heroFxAlive) return
  for (const item of dests) {
    spawnHeroBurst(item.el, tone, 0.5, 0.36)
    if (kind === 'window') {
      pulseGlow([item.seat], 'heal', 860)
      spawnHeroFloat(item.el, `+${magnitude || 1}`, tone, 0.18, 58)
    } else if (kind === 'wealthy') {
      spawnHeroFloat(item.el, lang.value === 'en' ? `Call +${magnitude || 1}` : `调用 +${magnitude || 1}`, tone, 0.12, 50)
    } else if (kind === 'clement') {
      spawnHeroFloat(item.el, lang.value === 'en' ? `Draw +${magnitude || 1}` : `抽 +${magnitude || 1}`, tone, 0.12, 50)
    } else if (kind === 'harsh') {
      pulseGlow([item.seat], 'harm', 980)
      spawnHeroFloat(item.el, t('调用 −1'), tone, 0.06, 44)
    } else if (kind === 'hotpot' || kind === 'delayed' || kind === 'jujube' || kind === 'phone') {
      spawnHeroFloat(item.el, customerResultPhrase(spec.effectType, spec.value), tone, 0.12, 50)
    }
  }
  if (kind === 'harsh') {
    await waitFx(460)
    if (!heroFxAlive) return
    const hpLoss = magnitude || 3
    const hitSeats = dests.map((item) => item.seat)
    flashSeats.value = [...new Set([...flashSeats.value, ...hitSeats])]
    for (const item of dests) {
      spawnHeroFloat(item.el, lang.value === 'en' ? `HP −${hpLoss}` : `血 −${hpLoss}`, tone, 0.4, 58)
    }
    window.setTimeout(() => {
      if (!heroFxAlive) return
      const hit = new Set(hitSeats)
      flashSeats.value = flashSeats.value.filter((seat) => !hit.has(seat))
    }, 720)
  }
  await waitFx(860)
}

async function playHeroCardFx(payload: any) {
  const effects = listPlayEffects(payload)
  if (!effects.length) return
  const key = heroFxKey(payload)
  if (!key || playedHeroFxKeys.has(key)) return
  playedHeroFxKeys.add(key)
  if (playedHeroFxKeys.size > 40) {
    const first = playedHeroFxKeys.values().next().value
    if (first) playedHeroFxKeys.delete(first)
  }
  await nextTick()
  await waitForFxAnchors()
  if (!heroFxAlive) return
  const actorUserId = payload?.actorUserId ?? payload?.actor_user_id ?? payload?.userId
  const fromEl = playerRectBySeat(actorSeatOf(payload))
  const bullyEl = bullyRectRef.value
  const hudEl = bullyHudRef.value
  const actorTone = heroToneForActor(actorUserId)
  const multiplier = Number(payload?.appliedMultiplier ?? payload?.applied_multiplier ?? 1)
  if (multiplier > 1 && fromEl) {
    spawnHeroMark(fromEl, `×${multiplier}`, 'tone-mult', 0.12)
    await waitFx(160)
  }
  const maxWait = Math.max(90, Math.round(1100 / Math.max(effects.length, 1)))
  for (let i = 0; i < effects.length; i += 1) {
    if (!heroFxAlive) return
    const started = Date.now()
    await playEffectClip(effects[i], {
      payload,
      fromEl,
      bullyEl,
      hudEl,
      actorUserId,
      actorTone,
      prev: i > 0 ? effects[i - 1] : null,
    })
    const remain = maxWait - (Date.now() - started)
    if (i < effects.length - 1 && remain > 40) await waitFx(Math.min(remain, 160))
  }
}

function queueHeroAttackFx(payload: any) {
  heroFxChain = heroFxChain.then(async () => {
    heroFxJobs += 1
    heroFxPlaying.value = true
    try {
      await playHeroCardFx(payload)
    } finally {
      heroFxJobs = Math.max(0, heroFxJobs - 1)
      if (heroFxJobs === 0) heroFxPlaying.value = false
    }
  }).catch(() => {
    heroFxJobs = 0
    heroFxPlaying.value = false
  })
  return heroFxChain
}

async function waitForFxAnchors() {
  for (let i = 0; i < 12; i++) {
    if (bullyRectRef.value && (player1RectRef.value || player2RectRef.value) && bullyFxLayerRef.value) return
    await waitFx(50)
  }
}

async function strikeSeat(seat: number, target: any) {
  const toEl = playerRectBySeat(seat)
  const fromEl = bullyRectRef.value
  if (!fromEl || !toEl) return
  const reportedHp = Number(target?.hpDamage ?? target?.hp_damage)
  const hpBefore = Number(target?.hpBefore ?? target?.hp_before)
  const hpAfter = Number(target?.hpAfter ?? target?.hp_after)
  const hpDamage = Number.isFinite(reportedHp)
    ? Math.max(0, reportedHp)
    : (Number.isFinite(hpBefore) && Number.isFinite(hpAfter) ? Math.max(0, hpBefore - hpAfter) : 0)
  const absorbed = Math.max(0, Number(target?.absorbedDamage ?? target?.absorbed_damage ?? 0) || 0)
  const attack = Math.max(0, Number(target?.attack ?? 0))
  const dodged = Boolean(target?.dodged) || (hpDamage <= 0 && absorbed <= 0 && attack > 0)
  if (!dodged && hpDamage <= 0 && absorbed <= 0) return
  const blocked = hpDamage <= 0 && absorbed > 0
  bullySlash.value = { style: slashStyle(fromEl, toEl), blocked: blocked || dodged }
  bullyImpact.value = !dodged
  struckSeats.value = [...new Set([...struckSeats.value, seat])]
  flashSeats.value = [...new Set([...flashSeats.value, seat])]
  const baseStyle = floatStyle(toEl)
  const floats: Array<{ text: string; blocked: boolean; dy: number }> = dodged
    ? [{ text: t('躲避'), blocked: true, dy: 0 }]
    : [
        ...(absorbed > 0 ? [{ text: `−${absorbed}`, blocked: true, dy: hpDamage > 0 ? -28 : 0 }] : []),
        ...(hpDamage > 0 ? [{ text: `−${hpDamage}`, blocked: false, dy: 0 }] : []),
      ]
  const floatIds: number[] = []
  for (const item of floats) {
    bullyFloatSeq += 1
    floatIds.push(bullyFloatSeq)
    const top = Number.parseFloat(String(baseStyle.top))
    bullyFloats.value = [
      ...bullyFloats.value,
      {
        id: bullyFloatSeq,
        text: item.text,
        blocked: item.blocked,
        style: {
          ...baseStyle,
          top: `${(Number.isFinite(top) ? top : 0) + item.dy}px`,
        },
      },
    ]
  }
  window.setTimeout(() => {
    bullyFloats.value = bullyFloats.value.filter((item) => !floatIds.includes(item.id))
  }, 900)
  await waitFx(240)
  bullySlash.value = null
  bullyImpact.value = false
  window.setTimeout(() => {
    struckSeats.value = struckSeats.value.filter((item) => item !== seat)
    flashSeats.value = flashSeats.value.filter((item) => item !== seat)
  }, 420)
}

function finishPendingAfterBullyFx() {
  if (pendingReviveAfterFx.value && localCurrentHp.value <= 0 && !game.isGameOver) {
    pendingReviveAfterFx.value = false
    openReviveDialog()
  }
  if (pendingGameOverAfterFx.value) {
    pendingGameOverAfterFx.value = false
    const detail = pendingGameOverDetail
    pendingGameOverDetail = null
    if (detail) {
      applyGameOver(detail)
      stopActionPhasePoll()
      void loadSettlement()
    }
  }
}

async function playBullyAttackFx(rawTargets: any[], round: number | string | null) {
  if (!rawTargets.length) return
  if (shouldSkipBossFx(round)) return
  if (bullyFxPlaying.value) return
  bullyFxPlaying.value = true
  try {
    await nextTick()
    await waitForFxAnchors()
    const ordered = [...rawTargets]
      .map((target) => ({
        target,
        seat: players.value.findIndex((item) => sameBattleUserId(item.userId, target?.userId ?? target?.user_id)),
      }))
      .filter((item) => item.seat >= 0)
      .sort((a, b) => a.seat - b.seat)
    if (!ordered.length || !bullyRectRef.value) return
    lastBullyFxRound = round
    bullyCharging.value = true
    await waitFx(280)
    for (const item of ordered) {
      await strikeSeat(item.seat, item.target)
      await waitFx(80)
    }
    await waitFx(360)
  } finally {
    bullyCharging.value = false
    bullySlash.value = null
    bullyImpact.value = false
    bullyFxPlaying.value = false
    finishPendingAfterBullyFx()
  }
}

async function handleBossAttackEvent(data: any, message?: any) {
  const attack = extractBossAttack(data, message)
  if (!attack.targets.length) return
  queueBossAttackFx(attack.targets, attack.round)
  await bullyFxChain
}

async function endTurn() {
  if (!activeMatchId.value || !canActWithActivePlayer.value) return
  try {
    const payload = {
      clientActionId: `${room.currentUserId}-${activeMatchId.value}-end-${Date.now()}`,
      expectedVersion: activeVersion.value,
    }
    console.log(`[调试] 调用 POST /api/matches/${activeMatchId.value}/actions/end-turn，参数:`, JSON.stringify(payload, null, 2))
    const res = await endMatchTurn(activeMatchId.value, payload)
    noteTutorialTurn(Boolean(res.matchEnded))
    console.log(`[调试] end-turn 响应:`, JSON.stringify(res, null, 2))
    logMatchEvent('player.turn.ended', res)
    const attack = extractBossAttack(res)
    if (attack.targets.length) {
      queueBossAttackFx(attack.targets, attack.round)
      await bullyFxChain
    }
    if (res.matchEnded) {
      await loadSettlement()
      return
    }
    const hpBefore = game.bullyHP
    await refreshBattleState()
    console.log(`[调试] end-turn 后 refreshBattleState，boss HP: ${hpBefore} → ${game.bullyHP} (变化: ${game.bullyHP - hpBefore})`)
  } catch (error: any) {
    const msg = error?.message || '结束回合失败'
    if (msg.includes('已更新') || msg.includes('刷新')) {
      await refreshBattleState()
      ElMessage.warning('对局状态已刷新，请重新操作')
    } else {
      ElMessage.error(msg)
    }
  }
}

async function confirmTarget(targetUserId: string) {
  if (!pendingTargetCard.value || !activeMatchId.value) return
  if (!canAffordCard(pendingTargetCard.value)) {
    ElMessage.closeAll()
    ElMessage.error('自身没有足够防御，无法使用该卡牌')
    return
  }
  try {
    const res = await playMatchCard(activeMatchId.value, {
      cardInstanceId: pendingTargetCard.value.instanceId,
      targetType: 'PLAYER',
      targetUserId,
      clientActionId: `${room.currentUserId}-${activeMatchId.value}-${Date.now()}`,
      expectedVersion: activeVersion.value,
    })
    const playedDept = pendingTargetCard.value.dept
    const playedCard = pendingTargetCard.value
    showTargetDialog.value = false
    pendingTargetUserId.value = targetUserId
    pendingTargetCard.value = null
    logMatchEvent('card.played', { ...res, deptType: res.deptType ?? playedDept })
    queueHeroAttackFx(enrichHeroFxPayload(res, playedCard))
    if (res.matchEnded) {
      noteTutorialCard(true)
      await heroFxChain
      await loadSettlement()
      return
    }
    await Promise.race([heroFxChain, waitFx(1800)])
    await refreshBattleState()
    noteTutorialCard(false)
  } catch (error: any) {
    const msg = error?.message || '出牌失败'
    if (msg.includes('已更新') || msg.includes('刷新')) {
      await refreshBattleState()
      ElMessage.warning('对局状态已刷新，请重新出牌')
    } else {
      ElMessage.error(msg)
    }
  }
}

function cancelTargetDialog() {
  showTargetDialog.value = false
  pendingTargetUserId.value = ''
  pendingTargetCard.value = null
}

function toggleMatchChat() {
  if (game.isGameOver) return
  chatOpen.value = !chatOpen.value
  if (chatOpen.value) chatUnread.value = 0
}

function sendMatchChat(text: string) {
  const trimmed = text.trim()
  if (!trimmed || game.isGameOver) return
  const ok = sendRoomMessage({
    type: 'match.chat',
    matchId: activeMatchId.value,
    text: trimmed,
  })
  if (!ok) {
    ElMessage.warning('聊天连接已断开，请稍后再试')
  }
}

function handleMatchChat(data: any, message?: any) {
  const payload = data?.data ?? data ?? message?.data ?? {}
  const text = String(payload.text ?? '').trim()
  if (!text) return
  const incomingMatchId = String(payload.matchId ?? '')
  if (incomingMatchId && activeMatchId.value && incomingMatchId !== String(activeMatchId.value)) return
  const id = String(payload.messageId ?? `${payload.fromUserId ?? ''}:${payload.timestamp ?? Date.now()}:${text}`)
  if (chatMessages.value.some((item) => item.id === id)) return
  const fromUserId = String(payload.fromUserId ?? '')
  const mine = sameBattleUserId(fromUserId, user.userId)
  chatMessages.value.push({
    id,
    name: resolvePlayerName(fromUserId) || String(payload.fromName ?? '队友'),
    text,
    mine,
  })
  if (chatMessages.value.length > 40) {
    chatMessages.value.splice(0, chatMessages.value.length - 40)
  }
  if (!mine) {
    liveTeammateChat.value = text
    if (liveTeammateTimer) clearTimeout(liveTeammateTimer)
    liveTeammateTimer = setTimeout(() => {
      liveTeammateChat.value = ''
      liveTeammateTimer = null
    }, 12000)
  }
  if (!chatOpen.value && !mine) {
    chatUnread.value += 1
  }
}

async function loadReviveStatus() {
  if (!activeMatchId.value || !user.userId) return
  reviveStatus.value = await getMatchReviveStatus(activeMatchId.value, user.userId)
  const rawRemaining = reviveStatus.value?.remainingSeconds
  const remaining = rawRemaining == null || rawRemaining === '' ? Number.NaN : Number(rawRemaining)
  reviveRemainingSeconds.value = Number.isFinite(remaining) ? remaining : null
  return reviveStatus.value
}

function stopReviveWatchHeartbeat() {
  if (reviveWatchHeartbeatTimer) {
    clearInterval(reviveWatchHeartbeatTimer)
    reviveWatchHeartbeatTimer = null
  }
  if (reviveCountdownTimer) {
    clearInterval(reviveCountdownTimer)
    reviveCountdownTimer = null
  }
}

function startReviveWatchHeartbeat() {
  stopReviveWatchHeartbeat()
  reviveWatchHeartbeatTimer = setInterval(() => {
    if (!showReviveDialog.value || game.isGameOver) {
      stopReviveWatchHeartbeat()
      return
    }
    void loadReviveStatus().catch(() => {})
  }, 8000)
  reviveCountdownTimer = setInterval(() => {
    if (reviveRemainingSeconds.value == null) return
    reviveRemainingSeconds.value = Math.max(0, reviveRemainingSeconds.value - 1)
  }, 1000)
}

function onReviveTimeUpdate() {
  const video = reviveVideoRef.value
  if (!video || video.seeking || reviveSeekLocking) return
  reviveLastTime.value = video.currentTime
}

function lockReviveSeek() {
  const video = reviveVideoRef.value
  if (!video || reviveSeekLocking) return
  if (Math.abs(video.currentTime - reviveLastTime.value) <= 0.35) return
  reviveSeekLocking = true
  video.currentTime = reviveLastTime.value
  window.setTimeout(() => { reviveSeekLocking = false }, 0)
}

function lockRevivePlaybackRate() {
  const video = reviveVideoRef.value
  if (video && video.playbackRate !== 1) {
    video.playbackRate = 1
  }
}

async function submitRevive() {
  if (!activeMatchId.value || !user.userId || reviveSubmitting.value || !reviveVideoWatched.value) return
  reviveSubmitting.value = true
  try {
    const adRequestId = `revive-${activeMatchId.value}-${user.userId}-${Date.now()}`
    const res = await requestMatchRevive(activeMatchId.value, {
      userId: user.userId,
      adRequestId,
      adPlatform: 'manual',
      reviveReason: 'watch_ad',
      adCallbackRaw: JSON.stringify({ completed: true }),
    })
    const hpGained = (res.afterHp ?? 0) - (res.beforeHp ?? 0)
    const revived = playerTag(user.userId)
    addAction(`${revived.zh} 复活，恢复 ${hpGained} 点血量`, `${revived.en} revived and regained ${hpGained} HP`)
    reviveVideoWatched.value = false
    reviveVideoError.value = ''
    showReviveDialog.value = false
    reviveDialogDismissed.value = false
    justRevived.value = true
    stopReviveWatchHeartbeat()
    await refreshBattleState()
    justRevived.value = false
  } catch (error: any) {
    ElMessage.error(error?.message || '复活失败，请重试')
  } finally {
    reviveSubmitting.value = false
  }
}

async function openReviveDialog() {
  if (showReviveDialog.value || game.isGameOver || reviveDialogDismissed.value || reviveVideoLoading) return
  reviveVideoLoading = true
  try {
    currentReviveAdVideo.value = await loadReviveAdVideo()
  } catch {
    return
  } finally {
    reviveVideoLoading = false
  }
  if (game.isGameOver || reviveDialogDismissed.value) return
  reviveVideoWatched.value = false
  reviveVideoError.value = ''
  reviveLastTime.value = 0
  reviveSeekLocking = false
  reviveRemainingSeconds.value = null
  reviveStatusLoading.value = true
  showReviveDialog.value = true
  startReviveWatchHeartbeat()
  loadReviveStatus().finally(() => { reviveStatusLoading.value = false })
}

function handleReviveClose() {
  const alreadyOver = game.isGameOver
  reviveDialogDismissed.value = true
  showReviveDialog.value = false
  reviveVideoWatched.value = false
  reviveVideoError.value = ''
  reviveLastTime.value = 0
  reviveSeekLocking = false
  reviveRemainingSeconds.value = null
  stopReviveWatchHeartbeat()
  if (reviveVideoRef.value) {
    reviveVideoRef.value.pause()
    reviveVideoRef.value.currentTime = 0
  }
  if (!alreadyOver && activeMatchId.value) {
    void declineMatchRevive(activeMatchId.value).catch(() => {})
  }
}

async function chooseFirst(userId: string) {
  if (!activeMatchId.value || !room.isHost || choosingFirstPlayer.value || !isSelectingFirstPlayer.value) return
  choosingFirstPlayer.value = true
  try {
    await chooseFirstPlayer(activeMatchId.value, userId)
    refreshStateToken.value++
    await refreshBattleState()
    syncRoomPlayers(await getMatchDetail(activeMatchId.value))
  } catch (error: any) {
    ElMessage.error(error?.message || '先手选择失败')
  } finally {
    choosingFirstPlayer.value = false
  }
}

const resultTitle = computed(() => {
  if (game.isVictory) return '胜利'
  if (resultVoid.value) return '本局已作废'
  return '失败'
})

async function handleLeave() {
  if (game.isGameOver) {
    router.push('/game-hall')
    return
  }
  showLeaveDialog.value = true
}

async function leaveToHall() {
  showLeaveDialog.value = false
  sessionStorage.removeItem('activeMatchId')
  sessionStorage.removeItem('activeRoomId')
  room.resetMatchMaking()
  game.resetGame()
  user.loadFriends().catch(() => {})
  router.push('/game-hall')
}

async function confirmAbandon() {
  leavingMatch.value = true
  try {
    if (activeMatchId.value) {
      await abandonMatch(activeMatchId.value)
    }
    ElMessage.warning('已放弃对局，占用今日任务局数')
    await leaveToHall()
  } catch (error: any) {
    ElMessage.error(error?.message || '放弃对局失败')
  } finally {
    leavingMatch.value = false
  }
}

function stuckWaitMessage(seconds: number) {
  return `还不能作废，请再等 ${formatStuckWait(seconds)}。若确定退出请放弃（占用今日任务局数）。`
}

async function confirmVoidStuck() {
  if (!stuckCancelAvailable.value && stuckCancelRemainSeconds.value > 0) {
    showVoidWait(stuckWaitMessage(stuckCancelRemainSeconds.value))
    return
  }
  leavingMatch.value = true
  try {
    if (activeMatchId.value) {
      await cancelStuckMatch(activeMatchId.value)
    }
    showLeaveDialog.value = false
    voidWaitHint.value = ''
    resultVoid.value = true
    game.isGameOver = true
    game.isVictory = false
    ElMessage.success('本局已作废，不占用今日任务局数和每周前三局')
  } catch (error: any) {
    showVoidWait(error?.message || '暂不能按卡死取消')
  } finally {
    leavingMatch.value = false
  }
}

function showVoidWait(message: string) {
  voidWaitHint.value = message
  showVoidBlocked(message)
}

function showVoidBlocked(message: string) {
  voidBlockedMessage.value = message
  showVoidBlockedDialog.value = true
}

function handleVoidBlocked(data: any, message?: any) {
  const payload = data?.message ? data : (data?.data ?? message?.data?.data ?? message?.data ?? data)
  const text = String(payload?.message || '')
  if (!text) return
  const eventMatchId = String(payload?.matchId ?? '')
  const current = String(activeMatchId.value || '')
  if (eventMatchId && current && eventMatchId !== current) return
  showVoidBlocked(text)
}

function resolveIsVoid(detail: any): boolean {
  const winnerType = detail?.winnerType ?? pendingWinnerType
  const reason = String(detail?.reason ?? '')
  return Number(winnerType) === 3 || reason === 'void'
}

function resolveIsVictory(detail: any): boolean {
  const winnerType = detail?.winnerType ?? pendingWinnerType
  if (detail?.victory === true || Number(winnerType) === 1) return true
  if (detail?.victory === false || Number(winnerType) === 2) return false
  const bossHp = Number(detail?.bossCurrentHp ?? detail?.bossRemainingHp)
  const list = detail?.players ?? []
  if (!Number.isFinite(bossHp) || list.length === 0) return false
  const allAlive = list.every((p: any) => Number(p.currentHp ?? p.remainingHp) > 0)
  return bossHp <= 0 && allAlive
}

function normalizeResultPlayers(players: any[] = []) {
  return players.slice(0, 2).map((p) => {
    const currentHp = Number(p.currentHp ?? p.remainingHp ?? 0)
    return {
      ...p,
      currentHp,
      maxHp: Number(p.maxHp ?? 0),
      playerStatus: currentHp <= 0 ? 'DEAD' : (p.playerStatus || 'ACTIVE'),
    }
  })
}

function currentBattleUserId() {
  return String(user.userId || room.currentUserId || localStorage.getItem('userId') || '')
}

function captureUnlockFromPlayers(list: any[] | undefined) {
  const unlocked = unlockedCardFromSettlement(findSettlementPlayer(list, currentBattleUserId()))
  if (unlocked) resultUnlockedCard.value = unlocked
}

function pickRewardMoney(detail: any): number {
  const list = detail?.players ?? []
  const mine = findSettlementPlayer(list, currentBattleUserId()) || list[0]
  const awarded = Number(detail?.moneyAwarded ?? mine?.moneyAwarded ?? 0)
  return Number.isFinite(awarded) ? awarded : 0
}

function applyGameOver(detail: any) {
  if (justRevived.value) return
  game.isGameOver = true
  resultVoid.value = resolveIsVoid(detail)
  game.isVictory = resultVoid.value ? false : resolveIsVictory(detail)
  resultRounds.value = detail.currentRound ?? detail.roundNo ?? detail.totalRounds ?? 0
  applyBossHp(detail)
  resultPlayers.value = normalizeResultPlayers(detail.players)
  const reward = pickRewardMoney(detail)
  resultRewardMoney.value = reward
  game.pointsEarned = reward
  if (game.isVictory) {
    captureUnlockFromPlayers(detail.players)
  } else {
    resultUnlockedCard.value = null
  }
  pendingWinnerType = undefined
  sessionStorage.removeItem('activeMatchId')
  room.resetMatchMaking()
  void user.loadMe().catch(() => {})
}

async function loadSettlement() {
  if (settlementPromise) return settlementPromise
  settlementPromise = (async () => {
    const matchId = activeMatchId.value
    if (!matchId) return
    for (let attempt = 0; attempt < 4; attempt++) {
      try {
        const settlement = await getMatchSettlement(matchId)
        const mine = findSettlementPlayer(settlement.players, currentBattleUserId())
        applyGameOver({
          winnerType: settlement.winnerType,
          victory: settlement.victory,
          currentRound: settlement.totalRounds,
          bossCurrentHp: settlement.bossRemainingHp,
          bossMaxHp: settlement.bossMaxHp,
          players: settlement.players,
          moneyAwarded: mine?.moneyAwarded,
          expAwarded: mine?.expAwarded,
        })
        const unlocked = unlockedCardFromSettlement(mine)
        if (unlocked) resultUnlockedCard.value = unlocked
        settlementFetched.value = true
        return
      } catch {
        await new Promise((resolve) => setTimeout(resolve, 350 * (attempt + 1)))
      }
    }
    try {
      const detail = await getMatchDetail(matchId)
      applyGameOver(detail)
    } catch {
      // ignore
    }
    settlementFetched.value = true
  })()
  try {
    await settlementPromise
  } finally {
    settlementPromise = null
  }
}

function stopDisconnectTimers() {
  if (disconnectTimer) { clearInterval(disconnectTimer); disconnectTimer = null }
  if (disconnectTimeout) { clearTimeout(disconnectTimeout); disconnectTimeout = null }
}

function stopFirstPlayerPoll() {
  if (firstPlayerPollTimer) { clearInterval(firstPlayerPollTimer); firstPlayerPollTimer = null }
}

function startFirstPlayerPoll() {
  stopFirstPlayerPoll()
  firstPlayerPollTimer = setInterval(() => {
    void refreshFirstPlayerState().then(() => {
      if (!isSelectingFirstPlayer.value) stopFirstPlayerPoll()
    })
  }, 1200)
}

function stopActionPhasePoll() {
  if (actionPhasePollTimer) { clearInterval(actionPhasePollTimer); actionPhasePollTimer = null }
}

function startActionPhasePoll() {
  stopActionPhasePoll()
  actionPhasePollTimer = setInterval(() => {
    if (game.isGameOver) {
      stopActionPhasePoll()
      return
    }
    void refreshBattleState().catch(() => {})
  }, 5000)
}

async function endMatchDueToDisconnect() {
  stopDisconnectTimers()
  showDisconnectDialog.value = false
  const matchId = activeMatchId.value || sessionStorage.getItem('activeMatchId') || ''
  activeMatchId.value = ''
  sessionStorage.removeItem('activeMatchId')
  if (matchId) {
    await abandonMatch(matchId).catch(() => {})
  }
  room.setMatchId('')
  room.resetMatchMaking()
  game.resetGame()
  ElMessage.warning('好友掉线，对局已结束，已占用今日任务局数')
  router.push('/game-hall')
}

function startWaitForReconnect(timeoutSeconds = 300) {
  showDisconnectDialog.value = true
  disconnectCountdown.value = timeoutSeconds
  stopDisconnectTimers()

  disconnectTimer = setInterval(() => {
    if (disconnectCountdown.value > 0) {
      disconnectCountdown.value--
    }
    if (disconnectCountdown.value <= 0) {
      stopDisconnectTimers()
    }
  }, 1000)
}

function dismissDisconnectDialog() {
  showDisconnectDialog.value = false
}

function handleTeammatePresence(data: any) {
  const userId = String(data?.userId ?? data?.data?.userId ?? '')
  if (userId !== teammateId.value) return

  const presenceStatus = data?.presenceStatus ?? data?.data?.presenceStatus
  if (presenceStatus && presenceStatus !== 'OFFLINE') {
    if (showDisconnectDialog.value) {
      stopDisconnectTimers()
      showDisconnectDialog.value = false
      ElMessage.success('好友已重新上线，继续对战')
      refreshBattleState()
    }
  }
}

function handleMatchReconnecting(data: any) {
  const payload = unwrapMatchEvent(data)
  const uid = String(payload?.userId ?? data?.userId ?? '')
  if (uid && sameBattleUserId(uid, selfUserId())) {
    void handleMatchEvent(data)
    return
  }
  if (uid && sameBattleUserId(uid, teammateId.value) && !showDisconnectDialog.value) {
    const timeoutSeconds = Number(payload?.timeoutSeconds ?? data?.timeoutSeconds ?? 300)
    startWaitForReconnect(Number.isFinite(timeoutSeconds) && timeoutSeconds > 0 ? timeoutSeconds : 300)
  }
  void handleMatchEvent(data)
}

function handleMatchRecovered(data: any) {
  if (showDisconnectDialog.value) {
    stopDisconnectTimers()
    showDisconnectDialog.value = false
    ElMessage.success('好友已重新连接，继续对战')
  }
  void handleMatchEvent(data)
}

async function recoverBattleAfterSocketReconnect() {
  if (!activeMatchId.value || game.isGameOver) return
  try {
    const detail = await reconnectMatch(activeMatchId.value)
    if (detail && typeof detail === 'object' && (detail.matchId || detail.phase || detail.bossCurrentHp != null)) {
      syncToStore(detail)
      syncRoomPlayers(detail)
      markBattleReady()
    }
  } catch {
    // 对局无需重连或后端拒绝重连时，继续以权威查询恢复页面。
  }
  await refreshBattleState().catch(() => {})
}

function normalizeActorId(v: unknown) {
  const id = String(v ?? '').trim()
  if (!id || id === 'undefined' || id === 'null') return ''
  return id
}

function playerTag(userId: unknown) {
  const uid = normalizeActorId(userId)
  const seat = players.value.findIndex(p => normalizeActorId(p.userId) === uid)
  if (seat >= 0) {
    const label = `P${seat + 1}`
    return { zh: label, en: label }
  }
  return { zh: '玩家', en: 'Player' }
}

function englishPhrase(zh: string) {
  return phrases[zh] ?? zh
}

function englishCardName(name: string) {
  return CARD_NAME_EN[name] ?? name
}

function formatLogCardName(name: unknown, actorUserId?: unknown, extraDept?: unknown) {
  const rawName = String(name ?? '').trim() || '未知卡牌'
  const dept = normalizeDept(String(extraDept ?? ''))
    || players.value.find(p => normalizeActorId(p.userId) === normalizeActorId(actorUserId))?.dept
    || ''
  if (rawName.includes(' - ')) {
    const [left, ...rest] = rawName.split(' - ')
    const right = rest.join(' - ')
    return {
      zh: rawName,
      en: `${englishPhrase(left)} - ${englishCardName(right)}`,
    }
  }
  if (!dept || rawName.includes(dept)) {
    return {
      zh: rawName,
      en: rawName === '未知卡牌' ? 'Unknown card' : englishCardName(rawName),
    }
  }
  return {
    zh: `${dept} - ${rawName}`,
    en: `${englishPhrase(dept)} - ${englishCardName(rawName)}`,
  }
}

function unwrapMatchEvent(data: any, message?: any) {
  if (data && typeof data === 'object' && (data.actorUserId != null || data.cardName != null || data.userId != null || data.currentRound != null || data.actionId != null)) {
    return data
  }
  if (data?.data && typeof data.data === 'object') return data.data
  if (message?.data?.data && typeof message.data.data === 'object') return message.data.data
  return data?.data ?? data
}

function eventBelongsToCurrentMatch(data: any, message?: any) {
  const payload = unwrapMatchEvent(data, message)
  const eventMatchId = String(payload?.matchId ?? data?.matchId ?? message?.data?.matchId ?? '')
  if (!eventMatchId || eventMatchId === 'undefined' || eventMatchId === 'null') return true
  return eventMatchId === String(activeMatchId.value)
}

function logMatchEvent(type: string, data: any, message?: any) {
  const d = unwrapMatchEvent(data, message)
  switch (type) {
    case 'card.played': {
      const actor = d?.actorUserId ?? d?.actor_user_id ?? d?.userId
      const who = playerTag(actor)
      const card = formatLogCardName(d?.cardName ?? d?.card_name, actor, d?.deptType ?? d?.dept_type ?? d?.dept)
      const key = `play:${d?.actionId ?? d?.clientActionId ?? `${actor}:${card.zh}:${d?.version ?? Date.now()}`}`
      addAction(`${who.zh} 打出「${card.zh}」`, `${who.en} played ${card.en}`, key)
      break
    }
    case 'player.turn.ended': {
      const actor = d?.userId ?? d?.actorUserId
      const who = playerTag(actor)
      addAction(`${who.zh} 已结束本回合攻击`, `${who.en} ended this turn's attack`, `end:${d?.version ?? ''}:${actor}:${d?.resolvedRound ?? d?.currentRound ?? ''}`)
      break
    }
    case 'round.started': {
      const r = d?.roundNo ?? d?.round ?? d?.currentRound ?? '?'
      addAction(`—— 第 ${r} 回合 ——`, `—— Round ${r} ——`, `round:${r}`)
      break
    }
    case 'boss.attack.resolved': {
      const hits = extractBossAttack(d).targets
      const bossKey = `boss:${d?.resolvedRound ?? d?.currentRound ?? d?.version ?? Date.now()}`
      if (hits.length) {
        const zhParts: string[] = []
        const enParts: string[] = []
        for (const item of hits) {
          const who = playerTag(item.userId)
          const dmg = Number(item.hpDamage ?? 0)
          const absorbed = Number(item.absorbedDamage ?? 0)
          const attack = Number(item.attack ?? 0)
          const dodged = Boolean(item.dodged) || (dmg <= 0 && absorbed <= 0 && attack > 0)
          if (dodged) {
            zhParts.push(`${who.zh} 躲避`)
            enParts.push(`${who.en} dodged`)
          } else if (dmg > 0) {
            zhParts.push(`${who.zh} -${dmg}`)
            enParts.push(`${who.en} -${dmg}`)
          } else if (absorbed > 0) {
            zhParts.push(`${who.zh} 格挡`)
            enParts.push(`${who.en} blocked`)
          } else {
            zhParts.push(`${who.zh} 未受伤`)
            enParts.push(`${who.en} unhurt`)
          }
        }
        addAction(`霸凌者发动攻击：${zhParts.join('，')}`, `Bully attacks: ${enParts.join(', ')}`, bossKey)
      } else {
        addAction('霸凌者发动攻击', 'Bully attacks', bossKey)
      }
      break
    }
    case 'match.ended': {
      const voided = resolveIsVoid(d)
      const won = !voided && (resolveIsVictory(d) || game.isVictory)
      const deptZh = fallenDeptLabel.value || '护卫'
      const deptEn = fallenDeptLabel.value
        ? fallenDeptLabel.value.split('、').map(part => englishPhrase(part)).join(' / ')
        : 'A guard'
      addAction(
        voided ? '对局异常，本局作废' : won ? '霸凌者倒下，保护成功' : `${deptZh}倒下，保护失败`,
        voided ? 'Match voided' : won ? 'The Bully falls. Protected.' : `${deptEn} fell. Protection failed.`,
        `ended:${d?.winnerType ?? ''}:${d?.version ?? ''}`,
      )
      break
    }
  }
}

function makeMatchHandler(eventType: string) {
  return (data: any, message?: any) => {
    if (!eventBelongsToCurrentMatch(data, message)) return
    if (eventType === 'match.ended') {
      const d = unwrapMatchEvent(data, message)
      applyGameOver({
        winnerType: d?.winnerType,
        reason: d?.reason,
        currentRound: d?.currentRound ?? resultRounds.value,
        bossCurrentHp: d?.bossCurrentHp ?? game.bullyHP,
        bossMaxHp: d?.bossMaxHp ?? game.maxBullyHP,
        players: d?.players ?? players.value,
      })
    }
    logMatchEvent(eventType, data, message)
    if (eventType === 'card.played') {
      const fx = queueHeroAttackFx(unwrapMatchEvent(data, message))
      void Promise.race([fx, waitFx(1800)]).then(() => refreshBattleState()).catch(() => {})
      return
    }
    void refreshBattleState().catch(() => {})
  }
}

async function handleMatchEvent(data: any) {
  const eventMatchId = String(data?.matchId ?? data?.data?.matchId ?? '')
  if (eventMatchId && eventMatchId !== activeMatchId.value) return
  await refreshBattleState()
}

async function handleReviveAvailable(data: any) {
  const eventMatchId = String(data?.matchId ?? data?.data?.matchId ?? '')
  if (eventMatchId && eventMatchId !== activeMatchId.value) return
  await refreshBattleState()
  if (localCurrentHp.value <= 0 && !game.isGameOver) {
    if (bullyFxPlaying.value || customerFxPlaying.value) {
      pendingReviveAfterFx.value = true
    } else {
      openReviveDialog()
    }
  }
}

async function refreshFirstPlayerState() {
  if (!activeMatchId.value || !isSelectingFirstPlayer.value) return
  try {
    const detail = await getMatchDetail(activeMatchId.value)
    syncToStore(detail)
    syncRoomPlayers(detail)
  } catch {
    // ignore
  }
}

watch(canShowRevive, async (ok) => {
  if (!ok) return
  await nextTick()
  try {
    await reviveVideoRef.value?.play()
  } catch {
    // 浏览器拦截自动播放时，玩家手动点播放即可
  }
})

// 对局结束时自动关闭复活弹窗，防止与结算弹窗重叠
watch(() => game.isGameOver, (over) => {
  if (over && showReviveDialog.value) {
    handleReviveClose()
  }
})

function promoteBattleTutorial() {
  if (!tutorial.showing()) return
  const beforeBattle = ['hall-gold', 'hall-start', 'pick-portrait', 'pick-confirm', 'room-invite', 'room-dept', 'room-ready']
  if (beforeBattle.includes(tutorial.step)) tutorial.setStep('battle-goal')
}

onMounted(async () => {
  game.resetGameOver()
  battleReady.value = false
  if (tutorial.step === 'done') await user.loadMe().catch(() => {})
  promoteBattleTutorial()
  console.log('[BattlePage onMounted] route.matchId =', route.params.matchId)
  console.log('[BattlePage onMounted] room.matchId =', room.matchId)
  console.log('[BattlePage onMounted] localStorage =', sessionStorage.getItem('activeMatchId'))
  activeMatchId.value = String(route.params.matchId || room.matchId || sessionStorage.getItem('activeMatchId') || '')
  if (!activeMatchId.value && room.matchId) activeMatchId.value = room.matchId
  if (activeMatchId.value) useSharedBattleBackground(activeMatchId.value)
  if (!activeMatchId.value) {
    const live = await getCurrentMatch().catch(() => null)
    const liveId = live?.matchId != null && live.matchId !== '' ? String(live.matchId) : ''
    if (liveId) {
      activeMatchId.value = liveId
      useSharedBattleBackground(liveId)
    }
  }
  if (!activeMatchId.value) {
    ElMessage.error('缺少 matchId，无法进入对局')
    router.push('/game-hall')
    return
  }
  room.setMatchId(activeMatchId.value)
  sessionStorage.setItem('activeMatchId', activeMatchId.value)
  if (!user.friends.length) {
    await user.loadFriends().catch(() => {})
  }
  try {
    await recoverBattleAfterSocketReconnect()
  } catch {
    await refreshBattleState().catch(() => {})
  }
  markBattleReady()
  if (isSelectingFirstPlayer.value) startFirstPlayerPoll()
  await nextTick()
  bindHandResizeObserver()
  unsubscribeFns.push(
    subscribeRoomEvent('ws.connected', () => { void recoverBattleAfterSocketReconnect() }),
    subscribeRoomEvent('friend.presence.changed', handleTeammatePresence),
    subscribeRoomEvent('match.started', handleMatchEvent),
    subscribeRoomEvent('match.first_player.chosen', handleMatchEvent),
    subscribeRoomEvent('card.played', makeMatchHandler('card.played')),
    subscribeRoomEvent('player.turn.ended', async (data: any, message?: any) => {
      if (!eventBelongsToCurrentMatch(data, message)) return
      logMatchEvent('player.turn.ended', data, message)
      await handleBossAttackEvent(data, message)
      await refreshBattleState().catch(() => {})
    }),
    subscribeRoomEvent('boss.attack.resolved', async (data: any, message?: any) => {
      if (!eventBelongsToCurrentMatch(data, message)) return
      logMatchEvent('boss.attack.resolved', data, message)
      const armedBefore = pendingHooks.value.slice()
      await handleBossAttackEvent(data, message)
      await refreshBattleState().catch(() => {})
      void showHitArmed(armedBefore)
    }),
    subscribeRoomEvent('round.started', async (data: any, message?: any) => {
      if (!eventBelongsToCurrentMatch(data, message)) return
      logMatchEvent('round.started', data, message)
      const armedBefore = pendingHooks.value.slice()
      const roundBefore = turnNumber.value
      await handleBossAttackEvent(data, message)
      await refreshBattleState().catch(() => {})
      if (turnNumber.value > roundBefore && roundBefore > 0) void showRoundArmed(armedBefore)
    }),
    subscribeRoomEvent('match.reconnecting', handleMatchReconnecting),
    subscribeRoomEvent('match.recovered', handleMatchRecovered),
    subscribeRoomEvent('match.void.blocked', handleVoidBlocked),
    subscribeRoomEvent('match.revive.success', (data: any) => {
      const d = data?.data ?? data
      const revivedUserId = String(d?.userId ?? d?.revivedUserId ?? '')
      if (revivedUserId && revivedUserId !== String(user.userId)) {
        const hpGained = (d?.afterHp ?? 0) - (d?.beforeHp ?? 0)
        if (hpGained > 0) {
          const revived = playerTag(revivedUserId)
          addAction(`${revived.zh} 复活，恢复 ${hpGained} 点血量`, `${revived.en} revived and regained ${hpGained} HP`)
        }
      }
      handleMatchEvent(data)
    }),
    subscribeRoomEvent('match.revive.available', handleReviveAvailable),
    subscribeRoomEvent('match.revive.failed', handleMatchEvent),
    subscribeRoomEvent('match.ended', async (data: any, message?: any) => {
      // match.ended 不做 matchId 过滤，确保放弃/掉线等通知不会因 ID 不匹配被静默丢弃
      const d = unwrapMatchEvent(data, message) ?? data?.data ?? data
      if (d?.winnerType != null) pendingWinnerType = Number(d.winnerType)
      logMatchEvent('match.ended', data, message)
      await handleBossAttackEvent(data, message)
      await refreshBattleState()
    }),
    subscribeRoomEvent('match.chat', handleMatchChat),
  )
})

onUnmounted(() => {
  stopStuckWaitTimer()
  heroFxAlive = false
  handResizeObserver?.disconnect()
  handResizeObserver = null
  stopDisconnectTimers()
  stopFirstPlayerPoll()
  stopActionPhasePoll()
  stopReviveWatchHeartbeat()
  if (liveTeammateTimer) {
    clearTimeout(liveTeammateTimer)
    liveTeammateTimer = null
  }
  unsubscribeFns.splice(0).forEach((unsubscribe) => unsubscribe())
  // 离开对局页时重置游戏状态，确保下一局不会残留旧数据
  if (game.isGameOver) {
    game.resetGame()
  }
})
</script>

<style scoped>
.battle-page {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
  isolation: isolate;
}
.battle-lang {
  position: absolute;
  top: 16px;
  right: 24px;
  z-index: 30;
}
.battle-page::before {
  content: '';
  position: absolute;
  inset: 0;
  background-image: var(--battle-bg);
  background-position: center;
  background-size: cover;
  background-repeat: no-repeat;
  filter: blur(0.5px) brightness(0.82) saturate(1.12) contrast(1.04);
  transform: scale(1.01);
  z-index: 0;
  pointer-events: none;
}
.battle-main { position: relative; z-index: 1; flex: 1; min-height: 0; display: flex; overflow: visible; }
.battle-footer { position: relative; z-index: 4; }
.battle-stage { flex: 1; display: flex; align-items: center; justify-content: center; position: relative; }
.stage-bg { position: relative; text-align: center; color: #fff; width: 100%; height: 100%; }
.turn-info {
  position: absolute;
  top: 56px;
  left: var(--space-4);
  font-size: var(--text-3xl);
  font-weight: var(--weight-bold);
  text-align: left;
}
.battle-status-row {
  position: absolute;
  top: 92px;
  left: var(--space-4);
  z-index: 6;
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: flex-start;
  pointer-events: none;
}
.status-col {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.status-pill {
  display: inline-flex;
  align-items: center;
  max-width: 360px;
  padding: 7px 14px 6px;
  border: 1px solid rgba(255, 224, 160, 0.42);
  border-radius: 999px;
  background: rgba(16, 10, 5, 0.82);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
  color: #fff4dc;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: 0.04em;
  text-align: left;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.9);
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.4), inset 0 1px 0 rgba(255, 232, 180, 0.16);
  white-space: nowrap;
}
.status-pill.is-customer-live {
  color: #ffe7a8;
  border-color: rgba(255, 214, 110, 0.95);
  background: rgba(48, 28, 6, 0.92);
  box-shadow: 0 0 18px rgba(255, 186, 48, 0.85), inset 0 0 12px rgba(255, 210, 90, 0.28);
  transform: scale(1.06);
}
.revive-wait-tag {
  color: #ffe08a;
  border-color: rgba(240, 192, 64, 0.7);
  animation: revivePulse 1.5s ease-in-out infinite;
}
.vs-divider { font-size: var(--text-3xl); font-weight: var(--weight-bold); }
.bully-status-hud {
  position: absolute;
  top: 8px;
  right: 280px;
  z-index: 6;
  width: max-content;
  pointer-events: none;
}
.bully-status-hud :deep(.bully-card) {
  padding: 16px 18px 14px;
  min-width: 240px;
}
.bully-status-hud :deep(.bully-status) {
  width: 220px;
  margin-bottom: 8px;
}
.bully-status-hud :deep(.bully-name) {
  font-size: var(--text-xl);
  margin-bottom: 8px;
}
.bully-status-hud :deep(.bully-hp-bar) {
  height: 32px;
}
.bully-status-hud :deep(.bully-hp-row) {
  width: 100%;
}
.bully-status-hud :deep(.bully-hp-text) {
  font-size: var(--text-lg);
}
.bully-status-hud.is-flash :deep(.bully-hp-bar) {
  filter: brightness(1.7) drop-shadow(0 0 10px rgba(255, 200, 70, 0.8));
}
.bully-status-hud.is-atk-down :deep(.bully-damage) {
  filter: grayscale(0.55) brightness(0.9);
  animation: atk-down-flash 0.52s ease-out;
}
.bully-status-hud.is-atk-up :deep(.bully-damage) {
  animation: atk-up-flash 0.52s ease-out;
}
@keyframes atk-down-flash {
  0% { transform: scale(1); }
  40% { transform: scale(0.94); color: #9ab0b8; }
  100% { transform: scale(1); }
}
@keyframes atk-up-flash {
  0% { transform: scale(1); }
  40% { transform: scale(1.08); filter: drop-shadow(0 0 10px rgba(255, 70, 40, 0.8)); }
  100% { transform: scale(1); }
}
.action-log-panel {
  position: absolute;
  top: var(--space-4);
  right: var(--space-6);
  z-index: 5;
  width: 260px;
  background: url('@/assets/action-log-bg.webp') center/cover no-repeat;
  border: 1px solid var(--color-border-subtle);
  border-radius: var(--radius-lg);
  padding: var(--space-4);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  pointer-events: none;
}
.action-log-title {
  font-size: var(--text-sm);
  color: #4a3020;
  margin-bottom: var(--space-2);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid #8b6914;
  flex-shrink: 0;
}
.action-log-list {
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  max-height: 120px;
  pointer-events: auto;
  scrollbar-width: thin;
}
.action-log-empty {
  font-size: var(--text-sm);
  color: rgba(62, 39, 35, 0.55);
  line-height: 1.5;
  padding: var(--space-1) 0;
}
.action-log-item {
  font-size: var(--text-sm);
  color: #3e2723;
  line-height: 1.5;
  padding: var(--space-1) 0;
  border-bottom: 1px dashed rgba(139, 105, 20, 0.3);
}
.action-log-item:last-child {
  border-bottom: none;
  color: #5d3a1a;
  font-weight: var(--weight-bold);
}
.result-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 9999;
}
.result-panel {
  position: relative;
  border: none;
  border-radius: 10px;
  text-align: center;
  width: min(920px, 92vw, calc(86vh * 1.55));
  aspect-ratio: 1026 / 643;
  height: auto;
  overflow: hidden;
  background: #e6d4a8;
}
.result-panel.is-lose {
  aspect-ratio: 1560 / 1031;
}
.result-bg-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  z-index: 0;
  pointer-events: none;
}
.result-content {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  width: 100%;
  height: 100%;
  padding: 10.5% 8% 8.5%;
  font-family: 'Microsoft YaHei', 'PingFang SC', system-ui, sans-serif;
}
.result-content.has-unlock {
  padding-right: 5.5%;
}
.result-content.has-unlock .stats-panel {
  max-width: 40%;
}
.result-header {
  flex-shrink: 0;
  margin: 0;
  text-align: left;
  padding-left: 2%;
}
.result-header h1 {
  font-size: 40px;
  line-height: 1.1;
  margin: 0;
  font-weight: 800;
  letter-spacing: 0.12em;
  color: #1a0e06;
  text-shadow:
    0 1px 0 rgba(255, 248, 230, 0.95),
    0 0 10px rgba(255, 236, 200, 0.45);
}
.result-mid {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
  flex: 1;
  min-height: 0;
  padding: 10px 0 8px;
}
.stats-panel {
  flex: 0 1 44%;
  max-width: 46%;
  background: rgba(247, 236, 214, 0.42);
  border: 1px solid rgba(90, 58, 28, 0.28);
  padding: 12px 16px 10px;
  border-radius: var(--radius-lg);
  text-align: left;
}
.stats-panel p {
  margin: 6px 0;
  color: #1a0e06;
  font-size: 16px;
  font-weight: 700;
  line-height: 1.65;
  letter-spacing: 0.02em;
  text-shadow: 0 1px 0 rgba(255, 248, 230, 0.9);
}
.points-reward {
  color: #6b3a0a;
  font-weight: 800;
  font-size: 17px;
}
.unlock-panel {
  flex: 0 0 auto;
  width: 168px;
  max-height: 100%;
  margin-left: auto;
  margin-right: 0;
  padding: 8px 8px 10px;
  background: rgba(247, 236, 214, 0.72);
  border: 1px solid rgba(107, 74, 40, 0.45);
  border-radius: var(--radius-lg);
  text-align: center;
  transform: translateX(6px);
}
.unlock-complete {
  align-self: flex-start;
  width: auto;
  min-width: 140px;
  padding: 12px 14px;
}
.unlock-title {
  margin: 0 0 6px;
  color: #1a0e06;
  font-size: 16px;
  font-weight: 800;
  letter-spacing: 0.04em;
  text-shadow: 0 1px 0 rgba(255, 248, 230, 0.9);
}
.unlock-card-wrap {
  width: 148px;
  --card-width: 148px;
  pointer-events: none;
  margin: 0 auto;
}
.unlock-hint {
  margin: 6px 0 0;
  color: #2a1810;
  font-size: 13px;
  font-weight: 700;
}
.dead-tag {
  color: #8b3a3a;
  font-size: 13px;
  font-weight: 800;
  margin-left: var(--space-1);
}
.btn-group {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-shrink: 0;
  width: 100%;
  margin-top: auto;
  padding: 4px 0 2px;
}
.btn-hall {
  min-width: 280px;
  height: 52px;
  padding: 0 40px;
  font-size: 22px !important;
  font-weight: 800 !important;
  letter-spacing: 0.16em;
  color: #1a0e06 !important;
  background: #f0c84a !important;
  border: 2px solid #8b5a12 !important;
  border-radius: 10px;
  box-shadow: 0 4px 0 #8b5a12, 0 8px 16px rgba(0, 0, 0, 0.28);
}
.btn-hall:hover,
.btn-hall:focus {
  background: #f6d45c !important;
  color: #1a0e06 !important;
  border-color: #8b5a12 !important;
}
@media (max-height: 700px) {
  .result-header h1 { font-size: 34px; }
  .unlock-card-wrap { width: 128px; --card-width: 128px; }
  .unlock-panel { width: 148px; }
  .btn-hall { min-width: 240px; height: 46px; font-size: 20px !important; }
}

.revive-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.72);
  display: flex;
  align-items: stretch;
  justify-content: center;
  z-index: 10000;
  animation: fadeIn 0.3s ease;
  padding: 0;
}
.revive-stage {
  position: relative;
  width: min(42vw, 640px);
  height: 100%;
  background: #000;
  color: var(--color-text-primary);
  overflow: hidden;
  box-shadow: 0 0 40px rgba(0, 0, 0, 0.55);
}
.revive-header {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  z-index: 2;
  padding: 18px 20px 28px;
  text-align: center;
  background: linear-gradient(to bottom, rgba(0, 0, 0, 0.82), rgba(0, 0, 0, 0.35), transparent);
  pointer-events: none;
}
.revive-header h2 {
  font-size: 22px;
  margin: 0 0 8px;
  color: var(--color-accent);
}
.revive-header p {
  margin: 4px 0;
  font-size: 14px;
}
.revive-video {
  position: absolute;
  inset: 0;
  display: block;
  width: 100%;
  height: 100%;
  max-width: none;
  max-height: none;
  object-fit: contain;
  background: #000;
  border-radius: 0;
  margin: 0;
}
.revive-video::-webkit-media-controls-timeline,
.revive-video::-webkit-media-controls-current-time-display,
.revive-video::-webkit-media-controls-time-remaining-display,
.revive-video::-webkit-media-controls-seek-back-button,
.revive-video::-webkit-media-controls-seek-forward-button {
  display: none !important;
  pointer-events: none !important;
}
.revive-video-placeholder {
  background: #000;
}
.revive-error {
  color: #f56c6c;
  font-size: 13px;
  margin-top: 8px;
}
.revive-hint {
  color: var(--color-text-tertiary);
  font-size: 13px;
}
.revive-actions {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 64px;
  z-index: 2;
  display: flex;
  gap: 12px;
  justify-content: center;
  padding: 0 16px;
}
.revive-actions .el-button {
  font-size: 15px;
  padding: 10px 22px;
  min-width: 120px;
}

.revive-unavailable {
  color: #3a2414;
  font-size: 14px;
  font-weight: 700;
  margin: 0;
  text-shadow: 0 1px 0 rgba(255, 248, 230, 0.85);
}

.pos-adjuster {
  margin-top: var(--space-4);
  padding: var(--space-3) var(--space-4);
  border: 1px dashed rgba(255,255,255,0.3);
  border-radius: var(--radius-md);
}
.pos-adjuster-title { font-size: var(--text-xs); color: #8b6914; margin-bottom: var(--space-2); }
.pos-adjuster-row { display: flex; gap: var(--space-3); justify-content: center; margin-bottom: var(--space-1); }
.pos-adjuster-row label { font-size: var(--text-xs); color: #4a3020; }
.pos-adjuster-row input { width: 52px; margin-left: var(--space-1); text-align: center; background: rgba(255,255,255,0.6); border: 1px solid #8b6914; border-radius: 3px; color: #4a3020; }
.first-player-overlay {
  position: absolute;
  inset: 0;
  z-index: 100000;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.first-player-overlay::before {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(4, 8, 12, 0.42);
}
.teammate-hand-dock {
  position: absolute;
  left: 50%;
  bottom: 0;
  transform: translate(-50%, calc(100% + 8px));
  z-index: 20;
  pointer-events: none;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.teammate-mini-hand {
  --card-width: 150px;
  --mini-scale: 0.52;
  display: flex;
  justify-content: center;
  align-items: flex-start;
  gap: 6px;
  background: transparent;
  pointer-events: none;
}
.teammate-mini-slot {
  width: calc(var(--card-width) * var(--mini-scale));
  height: calc(var(--card-width) * 1023 / 640 * var(--mini-scale));
  flex: 0 0 auto;
  position: relative;
  overflow: hidden;
}
.teammate-mini-scale {
  width: var(--card-width);
  transform: scale(var(--mini-scale));
  transform-origin: top left;
  pointer-events: none;
}
.teammate-mini-scale :deep(.card-item) {
  width: var(--card-width);
  pointer-events: none;
  opacity: 0.78;
  box-shadow: none;
}
.teammate-mini-scale :deep(.card-item.disabled) {
  opacity: 0.78;
  cursor: default;
}
.first-player-card {
  position: relative;
  pointer-events: auto;
  width: min(520px, 88vw);
  padding: var(--space-8);
  border: 1px solid rgba(196, 169, 98, 0.45);
  border-radius: var(--radius-xl);
  background: rgba(11, 19, 27, 0.92);
  color: #fff;
  text-align: center;
  box-shadow: var(--shadow-lg);
}
.first-player-card h2 { margin: 0 0 var(--space-3); font-size: var(--text-3xl); }
.first-player-card p { color: rgba(255,255,255,0.72); }
.first-player-actions { display: flex; gap: var(--space-3); justify-content: center; margin-top: var(--space-6); flex-wrap: wrap; }
.battle-footer {
  padding: 0 var(--space-6) var(--space-2);
  background: transparent;
  border-top: none;
  overflow: visible;
}
.funds-indicator-wrap {
  position: relative;
  z-index: 6;
}
.footer-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-4);
  margin-top: var(--space-4);
}
.draw-pile, .discard-pile {
  width: 92px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  color: #fff;
  cursor: pointer;
  margin-bottom: var(--space-2);
}
.pile-back {
  width: 52px;
  aspect-ratio: 640 / 1023;
  border-radius: 6px;
  border: 1px solid rgba(196, 169, 98, 0.55);
  box-shadow: 0 6px 12px rgba(0, 0, 0, 0.4);
  background-color: #e6d4a8;
  background-position: center;
  background-size: cover;
  background-repeat: no-repeat;
}
.pile-count { font-size: var(--text-2xl); font-weight: var(--weight-bold); }
.pile-label { font-size: var(--text-xs); color: rgba(255,255,255,0.7); }
.center-stack {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 0;
  overflow: visible;
}
.hand-actions-row {
  position: relative;
  width: 100%;
  height: 176px;
  margin-bottom: 4px;
}
.match-chat-dock {
  position: absolute;
  left: 8px;
  bottom: 268px;
  z-index: 50;
  display: flex;
  align-items: flex-end;
  gap: 8px;
  pointer-events: none;
}
.match-chat-btn {
  position: relative;
  left: auto;
  bottom: auto;
  width: 56px;
  height: 152px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 18px 8px 16px;
  cursor: pointer;
  flex: 0 0 auto;
  overflow: visible;
  pointer-events: auto;
  z-index: 2;
  transition: transform 0.2s ease;
  border: 1px solid rgba(93, 58, 26, 0.45);
  border-radius: 10px;
  outline: none;
  background: linear-gradient(180deg, #f6ecd6 0%, #e6d3a8 100%);
  box-shadow: 0 6px 14px rgba(0, 0, 0, 0.28), inset 0 1px 0 rgba(255, 248, 230, 0.7);
}
.match-chat-btn-text {
  writing-mode: vertical-rl;
  letter-spacing: 0.22em;
  font-size: 15px;
  font-weight: 700;
  color: #3e2723;
}
.match-chat-unread {
  position: absolute;
  top: 8px;
  right: 6px;
  min-width: 18px;
  height: 18px;
  padding: 0 4px;
  border-radius: 999px;
  background: #b42318;
  color: #fff8e8;
  font-size: 11px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
}
.match-chat-btn:hover:not(:disabled) {
  transform: translateY(-6px);
}
.match-chat-btn:disabled {
  cursor: not-allowed;
  filter: grayscale(0.35) brightness(0.8);
  opacity: 0.72;
}
.match-chat-live {
  position: absolute;
  left: 72px;
  bottom: 386px;
  z-index: 48;
  width: 280px;
  margin: 0;
  padding: 0;
  border: none;
  background: none;
  box-shadow: none;
  color: #ffe7a0;
  font-family: 'HuiWen MingChao', 'Microsoft YaHei', serif;
  font-size: 24px;
  font-weight: 700;
  line-height: 1.35;
  letter-spacing: 0.1em;
  text-align: left;
  -webkit-text-stroke: 1.5px #2a1408;
  paint-order: stroke fill;
  text-shadow:
    0 0 8px rgba(255, 204, 72, 0.95),
    0 0 18px rgba(255, 168, 32, 0.55),
    0 2px 0 #1a1008,
    0 4px 10px rgba(0, 0, 0, 0.78);
  pointer-events: none;
  word-break: break-word;
  animation: match-chat-live-in 0.25s ease-out;
}
@keyframes match-chat-live-in {
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: translateY(0); }
}
.finish-btn {
  position: absolute;
  background-color: transparent;
  background-image: url('@/assets/battle-finish.webp');
  background-position: center;
  background-repeat: no-repeat;
  padding: 0;
  cursor: pointer;
  flex: 0 0 auto;
  font-size: 0;
  color: transparent;
  overflow: visible;
  transition: transform 0.2s ease;
  border: none;
  outline: none;
}
.battle-page.is-en .finish-btn {
  background-image: url('@/assets/battle-finish-en.webp');
}
.finish-btn:hover:not(:disabled) {
  transform: translateY(-6px);
}
.finish-btn:disabled {
  cursor: not-allowed;
  filter: grayscale(0.35) brightness(0.8);
  opacity: 0.72;
}
.hand-cards {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  align-self: stretch;
  display: flex;
  flex-wrap: nowrap;
  gap: 0;
  justify-content: center;
  align-items: flex-end;
  min-height: 280px;
  padding-top: 0;
  margin-top: 0;
  overflow: visible;
  position: relative;
  z-index: 3;
  perspective: 1400px;
}
.hand-cards.is-waiting {
  min-height: 128px;
  margin-bottom: 8px;
}
.hand-cards :deep(.card-item:hover:not(.disabled)) {
  transform: translateY(-10px);
}
.hand-empty {
  color: rgba(255,255,255,0.7);
  padding: var(--space-4);
  white-space: nowrap;
}
.hand-card-back,
.hand-flip-back {
  background-color: #e6d4a8;
  background-position: center;
  background-size: cover;
  background-repeat: no-repeat;
  border: 1px solid rgba(196, 169, 98, 0.45);
  box-shadow: 0 8px 18px rgba(0, 0, 0, 0.35);
}
.hand-card-back {
  width: var(--hand-slot-width, 90px);
  aspect-ratio: 640 / 1023;
  flex: 0 0 auto;
  border-radius: var(--radius-md);
  pointer-events: none;
}
.hand-flip {
  width: 90px;
  aspect-ratio: 640 / 1023;
  flex: 0 0 auto;
  position: relative;
  overflow: visible;
  transform-origin: center bottom;
  z-index: var(--hand-z, 1);
  transition-property: width, margin-left;
  transition-duration: 0.5s, 0.2s;
  transition-timing-function: cubic-bezier(0.22, 1, 0.36, 1), ease;
  transition-delay: var(--flip-delay, 0ms), 0s;
}
.hand-flip + .hand-flip,
.hand-card-back + .hand-card-back {
  margin-left: var(--hand-overlap, 0px);
}
.hand-flip:hover,
.hand-flip:focus-within {
  z-index: 100;
}
.hand-flip.is-flipped {
  width: var(--hand-slot-width, var(--card-width));
}
.hand-flip-inner {
  width: 100%;
  height: 100%;
  position: relative;
  transform-style: preserve-3d;
  transform: rotateY(180deg);
  transition: transform 0.55s cubic-bezier(0.22, 1, 0.36, 1);
  transition-delay: var(--flip-delay, 0ms);
}
.hand-flip.is-flipped .hand-flip-inner {
  transform: rotateY(0deg);
}
.hand-flip-face {
  position: absolute;
  inset: 0;
  backface-visibility: hidden;
  -webkit-backface-visibility: hidden;
  border-radius: var(--radius-md);
}
.hand-flip-back {
  transform: rotateY(180deg);
  overflow: hidden;
  pointer-events: none;
}
.hand-flip-front {
  transform: rotateY(0deg);
  overflow: visible;
}
.hand-cards .hand-flip-front :deep(.card-item) {
  width: 100%;
  max-width: 100%;
  height: 100%;
}
.hand-wait-hint {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 8px;
  text-align: center;
  color: rgba(255, 248, 230, 0.92);
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-shadow: 0 1px 3px rgba(0, 0, 0, 0.7);
  pointer-events: none;
}
.finish-btn:disabled {
  cursor: not-allowed;
  filter: grayscale(0.35) brightness(0.8);
  opacity: 0.72;
}
.deck-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(168px, 1fr));
  gap: var(--space-4);
  max-height: min(68vh, 720px);
  overflow-y: auto;
  padding: var(--space-2);
  justify-items: center;
}
.deck-privacy-hint {
  margin: 0 0 12px;
  color: var(--color-text-secondary);
  font-size: 13px;
  text-align: center;
}
.deck-backs {
  margin-top: 16px;
}
.deck-backs-title {
  margin: 0 0 10px;
  color: var(--color-text-secondary);
  font-size: 14px;
  text-align: center;
}
.deck-back-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
  max-height: 240px;
  overflow-y: auto;
}
.deck-card-back {
  width: 56px;
  height: 80px;
  border-radius: 8px;
  border: 1px solid rgba(196, 169, 98, 0.45);
  background: #e6d4a8 url('@/assets/cards/Card_Back.webp') center / cover no-repeat;
  box-shadow: 0 4px 10px rgba(0, 0, 0, 0.28);
}
.deck-grid :deep(.card-item) {
  pointer-events: none;
  opacity: 1;
  cursor: default;
}
.deck-empty {
  text-align: center;
  color: var(--color-text-secondary);
  padding: var(--space-8);
}

/* —— 位置矩形 —— */
.position-rects {
  position: absolute;
  inset: 0;
  pointer-events: none;
  z-index: 2;
  overflow: visible;
}
.customer-intro-anchor {
  position: absolute;
  left: 50%;
  top: 58%;
  width: 188px;
  height: 289px;
  transform: translate(-50%, -50%);
  pointer-events: none;
  z-index: 3;
}
.customer-intro-anchor :deep(.employer-card) {
  position: absolute;
  top: 0;
  left: 50%;
  transform: translate(-50%, calc(-100% - 4px));
  pointer-events: auto;
}
.pos-rect {
  position: absolute;
  transform: translate(-50%, -50%);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.pos-rect-player1,
.pos-rect-player2,
.pos-rect-bully {
  overflow: visible;
}
.pos-rect-bully.is-charging img {
  transform-origin: center bottom;
  animation: bully-charge 0.32s ease-in forwards;
  filter: drop-shadow(0 0 18px rgba(255, 64, 32, 0.85));
}
.pos-rect-bully.is-struck img {
  animation: bully-struck 0.4s ease-out;
}
@keyframes bully-charge {
  0% { transform: scale(1) translateY(0) rotate(0deg); }
  55% { transform: scale(1.1) translateY(6px) rotate(-2deg); }
  100% { transform: scale(1.06) translateY(10px) rotate(-3deg); }
}
@keyframes bully-struck {
  0% { filter: brightness(2.2) drop-shadow(0 0 16px rgba(255, 210, 80, 0.95)); transform: translate(0, 0) scale(1); }
  35% { filter: brightness(1.45) drop-shadow(0 0 10px rgba(255, 186, 48, 0.7)); transform: translate(7px, -5px) scale(1.04); }
  100% { filter: none; transform: translate(0, 0) scale(1); }
}
.pos-rect-player1.has-shield .player-img,
.pos-rect-player2.has-shield .player-img {
  filter: drop-shadow(0 0 14px rgba(255, 204, 80, 0.55));
}
@keyframes owl-hit {
  0% { filter: brightness(2) saturate(0.35); transform: translate(0, 0); }
  30% { filter: brightness(1.5) sepia(0.45) hue-rotate(-25deg); transform: translate(8px, 5px); }
  100% { filter: none; transform: translate(0, 0); }
}
.player-hp-hud.is-flash {
  animation: hp-flash 0.45s ease;
}
.player-hp-hud.is-flash :deep(.hp-well) {
  filter: brightness(1.8) saturate(1.4);
}
@keyframes hp-flash {
  0%, 100% { filter: none; }
  40% { filter: drop-shadow(0 0 14px #ff3b2f); }
}
.bully-fx-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
  z-index: 60;
  overflow: hidden;
}
.bully-slash {
  position: absolute;
  height: 12px;
  transform-origin: 0 50%;
  border-radius: 999px;
  background: linear-gradient(90deg, transparent 0%, #fff4c8 12%, #ff4a2a 48%, #ffb24a 82%, transparent 100%);
  box-shadow: 0 0 18px 5px rgba(255, 72, 32, 0.55);
  animation: slash-strike 0.24s ease-out forwards;
}
.bully-slash.blocked {
  background: linear-gradient(90deg, transparent 0%, #d7f2ff 12%, #6cb8ff 50%, #b8e0ff 82%, transparent 100%);
  box-shadow: 0 0 16px 4px rgba(90, 170, 255, 0.5);
}
@keyframes slash-strike {
  0% { opacity: 0; clip-path: inset(0 100% 0 0); }
  30% { opacity: 1; clip-path: inset(0 35% 0 0); }
  100% { opacity: 0; clip-path: inset(0 0 0 0); }
}
.bully-float {
  position: absolute;
  transform: translate(-50%, -50%);
  font-size: 30px;
  font-weight: 800;
  letter-spacing: 0.04em;
  color: #ff5b4a;
  text-shadow: 0 2px 0 #4a1208, 0 0 12px rgba(255, 72, 40, 0.75);
  animation: damage-float 0.9s ease-out forwards;
}
.bully-float.blocked {
  font-size: 22px;
  color: #9ad4ff;
  text-shadow: 0 2px 0 #16324a, 0 0 10px rgba(90, 170, 255, 0.7);
}
@keyframes damage-float {
  0% { opacity: 0; transform: translate(-50%, -30%) scale(0.7); }
  18% { opacity: 1; transform: translate(-50%, -70%) scale(1.12); }
  100% { opacity: 0; transform: translate(-50%, -150%) scale(1); }
}
.hero-bolt {
  position: absolute;
  width: 18px;
  height: 18px;
  margin: -9px 0 0 -9px;
  border-radius: 50%;
  z-index: 2;
  pointer-events: none;
  background: radial-gradient(circle at 35% 30%, #fffdf0 0%, #ffe08a 28%, #f0b430 62%, transparent 78%);
  box-shadow:
    0 0 10px 4px rgba(255, 210, 90, 0.95),
    0 0 22px 8px rgba(255, 168, 40, 0.45);
  animation: hero-bolt-fly 0.32s cubic-bezier(0.22, 0.7, 0.2, 1) forwards;
}
.hero-bolt.tone-purchase {
  background: radial-gradient(circle at 35% 30%, #f5fff6 0%, #c8f0c0 28%, #7ec89a 58%, #d4b06a 78%, transparent 86%);
  box-shadow:
    0 0 10px 4px rgba(170, 230, 160, 0.9),
    0 0 20px 8px rgba(212, 176, 90, 0.4);
}
.hero-bolt::after {
  content: '';
  position: absolute;
  inset: -6px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 236, 170, 0.55) 0%, transparent 70%);
}
@keyframes hero-bolt-fly {
  0% { opacity: 0; transform: translate(0, 0) scale(0.35); }
  16% { opacity: 1; transform: translate(calc(var(--dx) * 0.14), calc(var(--dy) * 0.1 - 22px)) scale(1.08); }
  100% { opacity: 1; transform: translate(var(--dx), var(--dy)) scale(0.82); }
}
.hero-burst {
  position: absolute;
  width: 92px;
  height: 92px;
  margin: -46px 0 0 -46px;
  border-radius: 50%;
  z-index: 2;
  pointer-events: none;
  background: radial-gradient(circle, #fff8d4 0%, rgba(255, 196, 70, 0.7) 26%, rgba(255, 160, 40, 0.18) 52%, transparent 70%);
  box-shadow: 0 0 18px 6px rgba(255, 200, 80, 0.45);
  animation: hero-burst-pop 0.42s ease-out forwards;
}
.hero-burst.tone-purchase {
  background: radial-gradient(circle, #f3ffe8 0%, rgba(150, 220, 150, 0.55) 26%, rgba(212, 176, 90, 0.2) 52%, transparent 70%);
}
.hero-burst::before,
.hero-burst::after {
  content: '';
  position: absolute;
  inset: 18px;
  border-radius: 50%;
  border: 2px solid rgba(255, 228, 150, 0.85);
  animation: hero-burst-ring 0.42s ease-out forwards;
}
.hero-burst::after {
  inset: 8px;
  border-width: 1px;
  border-color: rgba(255, 244, 200, 0.55);
}
@keyframes hero-burst-pop {
  0% { opacity: 0; transform: scale(0.35); }
  30% { opacity: 1; transform: scale(1.08); }
  100% { opacity: 0; transform: scale(1.35); }
}
@keyframes hero-burst-ring {
  0% { opacity: 0.9; transform: scale(0.6); }
  100% { opacity: 0; transform: scale(1.45); }
}
.hero-float {
  position: absolute;
  transform: translate(-50%, -50%);
  z-index: 3;
  font-size: 32px;
  font-weight: 800;
  letter-spacing: 0.04em;
  color: #ffe7a0;
  -webkit-text-stroke: 1.4px #2a1408;
  paint-order: stroke fill;
  text-shadow: 0 0 10px rgba(255, 196, 64, 0.9), 0 2px 0 #1a1008;
  animation: damage-float 0.9s ease-out forwards;
}
.hero-float.tone-purchase {
  color: #e8ffc8;
  text-shadow: 0 0 10px rgba(160, 220, 120, 0.85), 0 2px 0 #1a1008;
}
.hero-bolt.tone-pierce {
  background: radial-gradient(circle at 35% 30%, #fff 0%, #e8d8ff 28%, #9b6cff 62%, transparent 78%);
  box-shadow: 0 0 10px 4px rgba(180, 140, 255, 0.95), 0 0 22px 8px rgba(120, 70, 255, 0.4);
}
.hero-bolt.tone-shield,
.hero-bolt.tone-shield-break {
  background: radial-gradient(circle at 35% 30%, #f4fbff 0%, #9ad4ff 32%, #4aa0ff 64%, transparent 82%);
  box-shadow: 0 0 10px 4px rgba(110, 190, 255, 0.95), 0 0 20px 8px rgba(70, 150, 255, 0.4);
}
.hero-bolt.tone-draw {
  background: radial-gradient(circle at 35% 30%, #fffaf0 0%, #e8d2a4 36%, #b89258 68%, transparent 82%);
  box-shadow: 0 0 8px 3px rgba(210, 180, 120, 0.8);
  width: 14px;
  height: 20px;
  margin: -10px 0 0 -7px;
  border-radius: 3px;
}
.hero-bolt.tone-miss {
  background: radial-gradient(circle at 35% 30%, #ececec 0%, #9a9aa2 42%, transparent 72%);
  box-shadow: 0 0 8px 3px rgba(140, 140, 148, 0.4);
  opacity: 0.7;
}
.hero-burst.tone-pierce {
  background: radial-gradient(circle, #f4e9ff 0%, rgba(160, 110, 255, 0.55) 28%, rgba(90, 40, 180, 0.16) 54%, transparent 72%);
}
.hero-burst.tone-shield,
.hero-burst.tone-shield-break,
.hero-burst.tone-guard {
  background: radial-gradient(circle, #e8f6ff 0%, rgba(110, 190, 255, 0.55) 28%, rgba(40, 110, 200, 0.18) 54%, transparent 72%);
}
.hero-burst.tone-heal {
  background: radial-gradient(circle, #eaffd8 0%, rgba(80, 210, 70, 0.55) 28%, rgba(20, 120, 40, 0.16) 54%, transparent 72%);
}
.hero-burst.tone-harm {
  background: radial-gradient(circle, #ffd4cc 0%, rgba(230, 40, 36, 0.55) 28%, rgba(110, 8, 8, 0.18) 54%, transparent 72%);
}
.hero-burst.tone-control {
  background: radial-gradient(circle, #d8fff6 0%, rgba(40, 200, 170, 0.5) 28%, rgba(10, 90, 80, 0.16) 54%, transparent 72%);
}
.hero-float.tone-heal {
  color: #7dff6a;
  -webkit-text-stroke: 1.2px #0c2a08;
  text-shadow: 0 0 12px rgba(60, 220, 50, 0.95), 0 2px 0 #041808;
}
.hero-float.tone-shield,
.hero-float.tone-shield-break {
  color: #9ad4ff;
  -webkit-text-stroke: 1.3px #082848;
  text-shadow: 0 0 12px rgba(90, 180, 255, 0.95), 0 2px 0 #041828;
}
.hero-float.tone-harm {
  color: #ff4d3c;
  -webkit-text-stroke: 1.3px #3a0606;
  text-shadow: 0 0 12px rgba(255, 48, 32, 0.9), 0 2px 0 #180202;
}
.hero-float.tone-pierce {
  color: #d4b8ff;
  -webkit-text-stroke: 1.2px #2a0c58;
  text-shadow: 0 0 12px rgba(160, 90, 255, 0.95), 0 2px 0 #120428;
}
.hero-float.tone-control {
  color: #3ee0c4;
  -webkit-text-stroke: 1.2px #043830;
  text-shadow: 0 0 10px rgba(40, 210, 180, 0.9), 0 2px 0 #021814;
}
.hero-float.tone-draw {
  color: #efe0b8;
  -webkit-text-stroke: 1.1px #3a2c10;
  font-size: 22px;
  text-shadow: 0 0 8px rgba(200, 170, 100, 0.7), 0 2px 0 #1a1408;
}
.hero-float.tone-ap {
  color: #ff9a32;
  -webkit-text-stroke: 1.1px #3a1800;
  font-size: 22px;
  text-shadow: 0 0 10px rgba(255, 140, 30, 0.9), 0 2px 0 #1a0c00;
}
.hero-float.tone-miss {
  color: #b8b8c0;
  -webkit-text-stroke: 1px #2a2a30;
  font-size: 22px;
  text-shadow: none;
}
.hero-mark {
  position: absolute;
  transform: translate(-50%, -50%);
  z-index: 4;
  padding: 4px 10px 5px;
  border-radius: 999px;
  font-size: 15px;
  font-weight: 800;
  letter-spacing: 0.08em;
  white-space: nowrap;
  color: #fff8e4;
  background: rgba(18, 12, 8, 0.78);
  border: 1px solid rgba(255, 220, 140, 0.55);
  animation: hero-mark-pop 0.98s ease-out forwards;
}
.hero-mark.tone-pierce {
  color: #e6d4ff;
  border-color: rgba(170, 110, 255, 0.85);
}
.hero-mark.tone-guard {
  color: #9ad4ff;
  border-color: rgba(90, 180, 255, 0.85);
}
.hero-mark.tone-mult {
  color: #ffe08a;
  border-color: rgba(255, 200, 80, 0.8);
}
.hero-mark.tone-delay {
  color: #c8b8ff;
  border-color: rgba(150, 130, 230, 0.75);
}
.hero-mark.tone-miss {
  color: #c4c4cc;
  border-color: rgba(150, 150, 160, 0.55);
}
.hero-mark.tone-control {
  color: #7af0d4;
  border-color: rgba(50, 200, 170, 0.8);
}
@keyframes hero-mark-pop {
  0% { opacity: 0; transform: translate(-50%, -20%) scale(0.7); }
  18% { opacity: 1; transform: translate(-50%, -50%) scale(1.08); }
  100% { opacity: 0; transform: translate(-50%, -120%) scale(1); }
}
.hero-slash {
  position: absolute;
  height: 7px;
  transform-origin: 0 50%;
  border-radius: 999px;
  background: linear-gradient(90deg, transparent 0%, #fff 10%, #c9a8ff 48%, #7a4dff 82%, transparent 100%);
  box-shadow: 0 0 16px 4px rgba(140, 90, 255, 0.55);
  animation: slash-strike 0.26s ease-out forwards;
}
.hero-slash.tone-pierce {
  height: 5px;
}
.pos-rect-player1.is-healed .player-img,
.pos-rect-player2.is-healed .player-img {
  filter: drop-shadow(0 0 16px rgba(90, 220, 90, 0.85));
}
.pos-rect-player1.is-shield-glow .player-img,
.pos-rect-player2.is-shield-glow .player-img,
.pos-rect-player1.is-guarded .player-img,
.pos-rect-player2.is-guarded .player-img {
  filter: drop-shadow(0 0 18px rgba(110, 190, 255, 0.9));
}
.pos-rect-player1.is-harmed .player-img,
.pos-rect-player2.is-harmed .player-img {
  animation: owl-hit 0.4s ease-out;
}
.pos-rect-player1.is-guarded .player-shield-veil,
.pos-rect-player2.is-guarded .player-shield-veil {
  opacity: 1;
  filter: brightness(1.35);
}
.funds-indicator-wrap.is-pulse .funds-indicator {
  animation: funds-ap-pulse 0.52s ease-out;
}
.draw-pile.is-pulse .pile-back {
  animation: pile-draw-pulse 0.46s ease-out;
}
.hand-cards.is-mult {
  filter: drop-shadow(0 0 12px rgba(255, 200, 80, 0.55));
}
@keyframes funds-ap-pulse {
  0% { filter: none; transform: scale(1); }
  40% { filter: drop-shadow(0 0 12px rgba(255, 196, 64, 0.9)); transform: scale(1.06); }
  100% { filter: none; transform: scale(1); }
}
@keyframes pile-draw-pulse {
  0% { transform: translateY(0) scale(1); }
  40% { transform: translateY(-8px) scale(1.08); }
  100% { transform: translateY(0) scale(1); }
}
.position-rects.is-impact {
  animation: bully-impact 0.26s linear;
}
@keyframes bully-impact {
  0%, 100% { transform: translate(0, 0); }
  25% { transform: translate(-3px, 2px); }
  50% { transform: translate(3px, -2px); }
  75% { transform: translate(-2px, 1px); }
}
.player-hp-hud {
  position: absolute;
  left: 50%;
  bottom: 14px;
  transform: translateX(-50%);
  z-index: 3;
  pointer-events: none;
}
.player-shield-veil {
  position: absolute;
  inset: -10% -8% 6%;
  z-index: 1;
  pointer-events: none;
  border-radius: 50% 50% 46% 46%;
  background:
    radial-gradient(ellipse at 50% 38%, rgba(154, 212, 255, 0.28) 0%, rgba(74, 160, 255, 0.12) 42%, transparent 72%);
  box-shadow:
    inset 0 0 22px rgba(110, 190, 255, 0.38),
    0 0 18px rgba(90, 170, 255, 0.32);
  animation: player-shield-veil-pulse 1.8s ease-in-out infinite;
}
.player-shield-veil::before,
.player-shield-veil::after {
  content: '';
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}
.player-shield-veil::before {
  top: 8%;
  left: 18%;
  width: 10px;
  height: 10px;
  background: radial-gradient(circle, #f4fbff 0%, #7ecbff 45%, transparent 72%);
  box-shadow:
    0 0 10px 4px rgba(110, 190, 255, 0.7),
    42px 18px 12px 3px rgba(90, 170, 255, 0.5),
    88px 8px 10px 2px rgba(154, 212, 255, 0.45),
    120px 28px 14px 4px rgba(74, 160, 255, 0.35);
  animation: player-shield-spark 2.2s ease-in-out infinite;
}
.player-shield-veil::after {
  top: 22%;
  right: 16%;
  width: 7px;
  height: 7px;
  background: radial-gradient(circle, #f8fcff 0%, #6cb8ff 50%, transparent 74%);
  box-shadow:
    0 0 8px 3px rgba(110, 190, 255, 0.65),
    -36px 24px 10px 2px rgba(90, 170, 255, 0.4),
    -72px 6px 12px 3px rgba(154, 212, 255, 0.38);
  animation: player-shield-spark 2.6s ease-in-out infinite reverse;
}
@keyframes player-shield-veil-pulse {
  0%, 100% { opacity: 0.72; transform: scale(0.98); }
  50% { opacity: 1; transform: scale(1.03); }
}
@keyframes player-shield-spark {
  0%, 100% { opacity: 0.45; transform: translateY(0) scale(0.85); }
  50% { opacity: 1; transform: translateY(-6px) scale(1.12); }
}
.me-tag {
  position: absolute;
  left: -36px;
  top: 50%;
  transform: translateY(-50%);
  padding: 2px 8px;
  border-radius: 10px;
  background: var(--color-accent);
  color: var(--color-bg-base);
  font-size: var(--text-xs);
  font-weight: var(--weight-bold);
  white-space: nowrap;
  pointer-events: none;
}
.turn-fireflies {
  position: absolute;
  top: 50%;
  left: 50%;
  width: 0;
  height: 0;
  pointer-events: none;
  z-index: 2;
}
.firefly {
  position: absolute;
  width: var(--fly-size);
  height: var(--fly-size);
  border-radius: 50%;
  background: radial-gradient(circle at center,
    rgba(255, 250, 220, 1) 0%,
    rgba(255, 235, 140, 1) 15%,
    rgba(255, 200, 60, 0.7) 45%,
    transparent 100%
  );
  box-shadow:
    0 0 6px 3px rgba(255, 235, 140, 0.9),
    0 0 14px 7px rgba(255, 200, 60, 0.5),
    0 0 28px 14px rgba(255, 170, 30, 0.25);
  pointer-events: none;
  animation: firefly-orbit var(--orbit-d) linear infinite;
  animation-delay: var(--orbit-delay);
}
@keyframes firefly-orbit {
  0% {
    transform: translate(-50%, -50%) rotate(0deg) translateX(var(--orbit-r)) translateY(0px);
    opacity: 0.55;
  }
  12% { opacity: 1; }
  25% {
    transform: translate(-50%, -50%) rotate(90deg) translateX(var(--orbit-r)) translateY(-8px);
    opacity: 0.6;
  }
  37% { opacity: 0.95; }
  50% {
    transform: translate(-50%, -50%) rotate(180deg) translateX(var(--orbit-r)) translateY(6px);
    opacity: 0.5;
  }
  62% { opacity: 1; }
  75% {
    transform: translate(-50%, -50%) rotate(270deg) translateX(var(--orbit-r)) translateY(-10px);
    opacity: 0.55;
  }
  87% { opacity: 0.9; }
  100% {
    transform: translate(-50%, -50%) rotate(360deg) translateX(var(--orbit-r)) translateY(0px);
    opacity: 0.55;
  }
}
.pos-rect img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.pos-rect .player-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.funds-icon {
  width: 48px;
  height: 48px;
  vertical-align: middle;
  margin-right: 4px;
}
.funds-indicator {
  font-size: calc(var(--text-base) * 2);
}
.pos-rect-customer.is-customer-fx {
  overflow: visible;
  z-index: 6;
}
.pos-rect-customer.is-customer-fx img {
  animation: customer-fx-pop 0.9s ease-out;
  filter: drop-shadow(0 0 18px var(--customer-glow, #ffe08a));
}
.pos-rect-customer.is-customer-fx::after {
  content: '';
  position: absolute;
  inset: -16px;
  border: 4px solid var(--customer-glow, #ffe08a);
  border-radius: 16px;
  box-shadow: 0 0 28px 8px var(--customer-glow, #ffe08a);
  animation: customer-fx-ring 0.95s ease-out forwards;
  pointer-events: none;
}
.pos-rect-customer.is-kind { --customer-glow: #ffd45a; }
.pos-rect-customer.is-timid { --customer-glow: #d5e4ff; }
.pos-rect-customer.is-anxious { --customer-glow: #ff5a3a; }
.pos-rect-customer.is-window { --customer-glow: #7dff9a; }
.pos-rect-customer.is-wealthy { --customer-glow: #ffcc33; }
.pos-rect-customer.is-harsh { --customer-glow: #ff4d4d; }
.pos-rect-customer.is-clement { --customer-glow: #f3e2b0; }
.pos-rect-customer.is-hotpot { --customer-glow: #e07030; }
.pos-rect-customer.is-delayed { --customer-glow: #7ec8ff; }
.pos-rect-customer.is-jujube { --customer-glow: #d24a3a; }
.pos-rect-customer.is-phone { --customer-glow: #f0c36a; }
.pos-rect-customer.is-miss { --customer-glow: #c8c2b4; }
.pos-rect-customer.is-silenced {
  --customer-glow: #6e6a64;
  filter: grayscale(0.9) brightness(0.62);
}
.pos-rect-customer.is-miss img {
  animation: customer-fx-shake 0.55s ease-in-out;
}
@keyframes customer-fx-pop {
  0% { transform: scale(1); }
  18% { transform: scale(1.18); }
  46% { transform: scale(1.04); }
  100% { transform: scale(1); }
}
@keyframes customer-fx-shake {
  0%, 100% { transform: translateX(0); }
  20% { transform: translateX(-12px) rotate(-2deg); }
  45% { transform: translateX(12px) rotate(2deg); }
  70% { transform: translateX(-7px); }
}
@keyframes customer-fx-ring {
  0% { opacity: 0; transform: scale(0.84); }
  22% { opacity: 1; transform: scale(1.05); }
  100% { opacity: 0; transform: scale(1.16); }
}
.hero-bolt.tone-customer-kind,
.hero-bolt.tone-customer-timid,
.hero-bolt.tone-customer-anxious,
.hero-bolt.tone-customer-window,
.hero-bolt.tone-customer-wealthy,
.hero-bolt.tone-customer-harsh,
.hero-bolt.tone-customer-clement,
.hero-bolt.tone-customer-hotpot,
.hero-bolt.tone-customer-delayed,
.hero-bolt.tone-customer-jujube,
.hero-bolt.tone-customer-phone {
  width: 40px;
  height: 40px;
  margin: -20px 0 0 -20px;
}
.hero-bolt.tone-customer-kind {
  background: radial-gradient(circle, #fff8d0 0%, #ffd45a 36%, #e09a18 72%, transparent 80%);
  box-shadow: 0 0 22px 10px rgba(255, 196, 48, 0.98), 0 0 46px 18px rgba(255, 150, 20, 0.55);
}
.hero-bolt.tone-customer-timid {
  width: 56px;
  height: 56px;
  margin: -28px 0 0 -28px;
  background: radial-gradient(circle, #fff 0%, #e7f0ff 32%, #9eb6d8 70%, transparent 80%);
  box-shadow: 0 0 26px 12px rgba(210, 226, 255, 0.98);
}
.hero-bolt.tone-customer-anxious {
  background: radial-gradient(circle, #fff 0%, #ff5a3c 34%, #c41818 72%, transparent 82%);
  box-shadow: 0 0 20px 10px rgba(255, 50, 24, 0.98), 0 0 42px 16px rgba(160, 0, 0, 0.5);
}
.hero-bolt.tone-customer-window {
  background: radial-gradient(circle, #f4ffe8 0%, #7dff9a 38%, #1f9a48 74%, transparent 82%);
  box-shadow: 0 0 20px 10px rgba(70, 230, 110, 0.98);
}
.hero-bolt.tone-customer-wealthy {
  background: radial-gradient(circle at 35% 30%, #fff6c8, #ffcc33 42%, #b8860b 78%, #6a4a08 100%);
  box-shadow: 0 0 18px 8px rgba(255, 196, 40, 0.98);
}
.hero-bolt.tone-customer-harsh {
  background: radial-gradient(circle, #fff 0%, #ffd0d0 18%, #2a2a2a 46%, #050505 78%, transparent 86%);
  box-shadow: 0 0 16px 6px rgba(0, 0, 0, 0.9), 0 0 0 4px rgba(255, 60, 60, 0.95), 0 0 28px 10px rgba(255, 40, 40, 0.45);
}
.hero-bolt.tone-customer-clement {
  width: 28px;
  height: 40px;
  margin: -20px 0 0 -14px;
  border-radius: 4px;
  border: 3px solid #8a6a32;
  background: linear-gradient(180deg, #fff6df, #e4d2a4 42%, #c4a46a);
  box-shadow: 0 0 16px 6px rgba(230, 200, 120, 0.95);
}
.hero-bolt.tone-customer-hotpot {
  background: radial-gradient(circle, #fff4e0 0%, #e07030 40%, #8a3010 76%, transparent 84%);
  box-shadow: 0 0 18px 8px rgba(224, 96, 32, 0.95);
}
.hero-bolt.tone-customer-delayed {
  background: radial-gradient(circle, #f4fbff 0%, #7ec8ff 40%, #1a6a9a 76%, transparent 84%);
  box-shadow: 0 0 18px 8px rgba(90, 180, 255, 0.95);
}
.hero-bolt.tone-customer-jujube {
  background: radial-gradient(circle, #ffe8dc 0%, #d24a3a 40%, #6a1810 76%, transparent 84%);
  box-shadow: 0 0 18px 8px rgba(210, 70, 50, 0.95);
}
.hero-bolt.tone-customer-phone {
  background: radial-gradient(circle, #fff8e0 0%, #f0c36a 40%, #8a6820 76%, transparent 84%);
  box-shadow: 0 0 18px 8px rgba(240, 190, 80, 0.95);
}
.hero-burst.tone-customer-kind,
.hero-burst.tone-customer-timid,
.hero-burst.tone-customer-anxious,
.hero-burst.tone-customer-window,
.hero-burst.tone-customer-wealthy,
.hero-burst.tone-customer-harsh,
.hero-burst.tone-customer-clement,
.hero-burst.tone-customer-hotpot,
.hero-burst.tone-customer-delayed,
.hero-burst.tone-customer-jujube,
.hero-burst.tone-customer-phone {
  width: 150px;
  height: 150px;
  margin: -75px 0 0 -75px;
}
.hero-float.tone-customer-kind,
.hero-float.tone-customer-wealthy {
  color: #ffe08a;
  -webkit-text-stroke: 2px #5a3a08;
  text-shadow: 0 0 18px rgba(255, 190, 40, 1), 0 4px 0 #2a1600;
}
.hero-float.tone-customer-timid {
  color: #eef4ff;
  -webkit-text-stroke: 2px #243044;
  text-shadow: 0 0 18px rgba(190, 214, 255, 1), 0 4px 0 #101820;
}
.hero-float.tone-customer-anxious,
.hero-float.tone-customer-harsh {
  color: #ff5a3a;
  -webkit-text-stroke: 2px #3a0808;
  text-shadow: 0 0 18px rgba(255, 40, 20, 1), 0 4px 0 #180202;
}
.hero-float.tone-customer-window {
  color: #b6ff9a;
  -webkit-text-stroke: 2px #0c3a18;
  text-shadow: 0 0 18px rgba(80, 255, 120, 1), 0 4px 0 #062010;
}
.hero-float.tone-customer-clement,
.hero-float.tone-customer-delayed,
.hero-float.tone-customer-phone {
  color: #fff4d2;
  -webkit-text-stroke: 2px #4a3818;
  text-shadow: 0 0 16px rgba(255, 220, 140, 1), 0 4px 0 #241808;
}
.hero-float.tone-customer-hotpot,
.hero-float.tone-customer-jujube {
  color: #ffd0b0;
  -webkit-text-stroke: 2px #4a1808;
  text-shadow: 0 0 16px rgba(255, 120, 60, 1), 0 4px 0 #241008;
}
.hero-mark.tone-customer-miss,
.hero-mark.tone-customer-silenced {
  padding: 10px 18px;
  font-size: 28px;
  letter-spacing: 0.12em;
  color: #fff8e8;
  background: rgba(18, 12, 8, 0.9);
  border: 3px solid rgba(240, 210, 140, 0.92);
  box-shadow: 0 0 22px rgba(240, 190, 80, 0.55);
}

.armed-dock {
  position: absolute;
  right: -18px;
  top: 12%;
  z-index: 6;
  display: flex;
  flex-direction: column;
  gap: 6px;
  pointer-events: none;
}

.armed-token {
  position: relative;
  width: 54px;
  height: 74px;
  border-radius: 8px;
  overflow: hidden;
  box-shadow: 0 0 0 2px rgba(255, 214, 120, 0.9), 0 0 16px rgba(255, 180, 40, 0.85);
  animation: armed-glow 1.8s linear infinite;
  transform-style: preserve-3d;
}

.armed-token img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.armed-token span {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 1px 0 2px;
  background: rgba(40, 12, 8, 0.82);
  color: #ffe082;
  font-size: 12px;
  font-weight: 800;
  text-align: center;
}

.armed-token.is-gold {
  box-shadow: 0 0 0 2px #ffd54f, 0 0 18px rgba(255, 193, 7, 0.95);
}

.armed-token.is-flip {
  animation: armed-token-flip 1.15s ease;
}

.hand-stamps {
  position: absolute;
  left: 50%;
  top: -8px;
  z-index: 8;
  display: flex;
  gap: 8px;
  transform: translate(-50%, -100%);
  pointer-events: none;
}

.hand-stamp {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 16px;
  font-weight: 900;
  letter-spacing: 0.04em;
  animation: stamp-in 0.35s ease;
}

.hand-stamp.mul,
.hand-stamp.add {
  color: #4e2700;
  background: linear-gradient(180deg, #ffe082, #ffb300);
  box-shadow: 0 0 16px rgba(255, 179, 0, 0.85);
}

.armed-ceremony {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
  perspective: 900px;
}

.armed-ceremony-card {
  position: relative;
  width: 168px;
  aspect-ratio: 3 / 4;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 0 40px rgba(255, 196, 64, 0.9);
  transform-style: preserve-3d;
}

.armed-ceremony-card img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.armed-ceremony-label {
  position: absolute;
  left: 50%;
  top: 42%;
  transform: translate(-50%, -50%);
  color: #fff8e8;
  font-size: 42px;
  font-weight: 900;
  text-shadow: 0 2px 0 #4e2700, 0 0 18px rgba(0, 0, 0, 0.8);
  white-space: nowrap;
}

.armed-ceremony-card.is-arm { animation: armed-arm 0.86s ease forwards; }
.armed-ceremony-card.is-enter { animation: armed-enter 1.1s ease; }
.armed-ceremony-card.is-resolve { animation: armed-resolve 0.98s ease; }
.armed-ceremony-card.is-shatter { animation: armed-shatter 0.98s ease forwards; }

@keyframes armed-glow {
  0% { filter: brightness(1); }
  50% { filter: brightness(1.25); }
  100% { filter: brightness(1); }
}

@keyframes armed-token-flip {
  0% { transform: scale(1) rotateY(0deg); }
  45% { transform: scale(1.7) rotateY(1080deg); }
  100% { transform: scale(1) rotateY(1080deg); }
}

@keyframes stamp-in {
  0% { transform: scale(0.6); opacity: 0; }
  100% { transform: scale(1); opacity: 1; }
}

@keyframes armed-arm {
  0% { transform: translateY(24px) scale(1.05) rotate(-8deg); opacity: 1; }
  100% { transform: translateY(-16vh) scale(0.42) rotate(8deg); opacity: 0; }
}

@keyframes armed-enter {
  0% { transform: scale(0.35) rotateY(0deg); }
  20% { transform: scale(1.18) rotateY(180deg); }
  70% { transform: scale(1.05) rotateY(900deg); }
  100% { transform: scale(0.72) rotateY(1080deg); }
}

@keyframes armed-resolve {
  0% { transform: scale(0.45) rotate(-8deg); }
  40% { transform: scale(1.28) rotate(4deg); }
  100% { transform: scale(1) rotate(0deg); }
}

@keyframes armed-shatter {
  0% { transform: scale(0.8) rotateY(0deg); opacity: 1; }
  35% { transform: scale(1.2) rotateY(180deg); opacity: 1; }
  100% { transform: scale(1.5) rotate(14deg); opacity: 0; filter: brightness(2.6); }
}

</style>

<style>
.target-overlay {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 320px;
  display: flex;
  justify-content: center;
  pointer-events: none;
  z-index: 3000;
}
.target-dialog {
  width: var(--frame-w, min(760px, calc(100vw - 32px)));
  height: var(--frame-h, auto);
  background: var(--choose-player-bg) center / var(--bg-w, 760px) var(--bg-h, auto) no-repeat;
  border: none;
  border-radius: 18px;
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.4);
  color: #fff;
  padding: 92px 40px 42px;
  pointer-events: auto;
  position: relative;
  overflow: visible;
}
.target-dialog::before {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(11, 19, 27, 0.18);
  pointer-events: none;
}
.target-dialog > * {
  position: relative;
  z-index: 1;
}
.target-dialog-title {
  margin-top: -46px;
  margin-bottom: 6px;
  text-align: center;
}
.target-dialog-desc {
  margin-bottom: 22px;
  text-align: center;
}
.target-title-main {
  font-size: 26px;
  font-weight: 700;
  color: #3d2b1f;
}
.target-title-sub {
  font-size: 18px;
  color: #3d2b1f;
}
.target-player-wrapper {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.target-player-label {
  font-size: 16px;
  font-weight: 700;
  color: #3d2b1f;
  text-align: center;
  white-space: nowrap;
  z-index: 2;
}
.target-player-role {
  font-size: 13px;
  font-weight: 400;
  color: #5b4a3a;
}
.target-dialog-list {
  position: relative;
  display: flex;
  justify-content: center;
  gap: 88px;
  flex-wrap: nowrap;
  padding-top: 10px;
  min-height: 200px;
}
.target-player-btn {
  position: relative;
  border: none;
  background-color: transparent;
  background-position: center;
  background-repeat: no-repeat;
  background-size: contain;
  width: 190px;
  height: 240px;
  padding: 0;
  cursor: pointer;
  flex: 0 0 auto;
  font-size: 0;
  color: transparent;
  overflow: hidden;
}
.target-player-btn-p1 {
  top: 4px;
}
.target-player-btn-p2 {
  top: 10px;
}
.target-player-btn-p1 {
  background-image: var(--p1-btn-bg);
}
.target-player-btn-p2 {
  background-image: var(--p2-btn-bg);
}
.target-player-btn:disabled {
  cursor: not-allowed;
  filter: grayscale(0.35) brightness(0.8);
  opacity: 0.72;
}
.target-dialog-close {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 10;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: 2px solid rgba(255,255,255,0.5);
  background: rgba(0,0,0,0.6);
  color: #fff;
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
}
.target-dialog-close:hover {
  background: rgba(200,60,60,0.7);
  border-color: #fff;
}
.disconnect-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.65);
  backdrop-filter: blur(6px);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 9999;
}
.void-blocked-overlay {
  z-index: 10001;
}
.disconnect-modal {
  background: #2a2520;
  border: 1px solid var(--color-accent, #c4a962);
  border-radius: 12px;
  padding: 40px 48px;
  text-align: center;
  max-width: 420px;
  box-shadow: 0 8px 40px rgba(0, 0, 0, 0.5);
}
.disconnect-title {
  color: var(--color-danger, #e06060);
  font-size: 22px;
  margin: 0 0 12px;
}
.disconnect-desc {
  color: var(--color-text-secondary, #b0a89a);
  font-size: 15px;
  margin: 0 0 10px;
  line-height: 1.6;
}
.disconnect-countdown {
  color: var(--color-accent, #c4a962);
  font-size: 14px;
  margin: 0 0 24px;
}
.disconnect-actions {
  display: flex;
  gap: 16px;
  justify-content: center;
}
.leave-modal {
  max-width: 460px;
}
.leave-actions {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.void-hint {
  color: var(--color-accent, #c4a962);
}

</style>
