export type TutorialLang = 'zh' | 'en'

const TEXT: Record<string, { zh: string; en: string }> = {
  'hall-gold': {
    zh: '金币不会在对局结束时直接加上。打完任务后，到「任务」里领取。',
    en: 'Gold is not added when a match ends. Claim it from Quests after you finish a task.',
  },
  'hall-start': {
    zh: '点「开始游戏」。',
    en: 'Tap Start game.',
  },
  'pick-portrait': {
    zh: '选择你要保护的顾客。',
    en: 'Choose the customer you want to protect.',
  },
  'pick-portrait:no-portrait': {
    zh: '今天还没有可点的新形象。请有生成资格的账号先在「今日顾客」生成，生成后你再回到这里点选。',
    en: 'No new portrait yet today. An account that can create one needs to use Today’s customers first. Then come back and choose it.',
  },
  'pick-portrait:internal': {
    zh: '看完这位顾客，再点「保护我们的顾客」。',
    en: 'Read this customer, then tap Protect our customer.',
  },
  'pick-confirm': {
    zh: '再点「保护我们的顾客」。',
    en: 'Then tap Protect our customer.',
  },
  'room-invite': {
    zh: '在好友列表里邀请「人机队友」，邀请方式和普通好友一样。搭档进房后会按正常规则出牌，帮你一起打赢。',
    en: 'Invite AI teammate from the friend list, the same way you invite a friend. The partner then plays by the normal rules and helps you win.',
  },
  'room-invite:no-friend': {
    zh: '点「人机队友」。不需要真实好友，搭档会自己出牌。',
    en: 'Tap AI teammate. You do not need a real friend. The partner plays cards on their own.',
  },
  'room-dept': {
    zh: '点「选择部门」。销售血值 50，采购血值 75。',
    en: 'Tap Choose department. Sales has 50 HP. Procurement has 75 HP.',
  },
  'room-dept:dept-modal': {
    zh: '选一个部门，再点「确定」。销售血值 50，采购血值 75。',
    en: 'Pick a department, then tap Confirm. Sales has 50 HP. Procurement has 75 HP.',
  },
  'room-ready': {
    zh: '点「准备」。双方都准备后开局。',
    en: 'Tap Ready. The match starts after both players are ready.',
  },
  'battle-goal': {
    zh: '两人一起把霸凌者血值打到 0。房主先决定谁先出牌。',
    en: 'Both players bring the Bully’s HP to 0. The host chooses who plays first.',
  },
  'battle-play': {
    zh: '点一张牌打出。每回合有 3 点调用机会，费用从牌上扣。',
    en: 'Tap a card to play it. Each turn has 3 calls. The card cost spends them.',
  },
  'battle-play:first-player': {
    zh: '房主点一个部门，决定谁先出牌。之后轮到你时，再点一张手牌。',
    en: 'The host taps a department to choose who plays first. When it is your turn, tap a card.',
  },
  'battle-end': {
    zh: '出完想出的牌后，点「结束回合」。没出的牌会弃掉。',
    en: 'After you play the cards you want, tap End turn. Cards left in hand are discarded.',
  },
  'battle-bully': {
    zh: '双方都结束后，霸凌者会打人。护盾先挡伤，结算后清空。',
    en: 'After both players end the turn, the Bully attacks. Shield blocks damage first, then clears.',
  },
  'hall-quest': {
    zh: '点「任务」。今天前 3 局，打完第 1、2、3 局可领 30、40、50 金币，该局获胜再领 10。',
    en: 'Tap Quests. The first 3 matches today pay 30, 40 and 50 gold. A win on that match adds 10.',
  },
  'quest-claim': {
    zh: '点「领取」。今天前 3 局打完可领 30、40、50，获胜再领 10。',
    en: 'Tap Claim. The first 3 matches today pay 30, 40 and 50, plus 10 for a win.',
  },
  'quest-claim:no-claim': {
    zh: '今天前 3 局，打完第 1、2、3 局可领 30、40、50 金币，该局获胜再领 10。打完一局后，点这里的领取。',
    en: 'The first 3 matches today pay 30, 40 and 50 gold, plus 10 for a win. After a match, tap Claim here.',
  },
  ack: { zh: '知道了', en: 'Got it' },
  skip: { zh: '跳过', en: 'Skip' },
  close: { zh: '关闭', en: 'Close' },
  label: { zh: '教学', en: 'Guide' },
}

export function tutorialCopy(key: string, language: TutorialLang): string {
  const row = TEXT[key] || TEXT['hall-gold']
  return language === 'en' ? row.en : row.zh
}

export function tutorialLabel(language: TutorialLang): string {
  return tutorialCopy('label', language)
}
