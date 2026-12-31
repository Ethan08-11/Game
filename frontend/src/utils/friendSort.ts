export interface FriendSortItem {
  online?: boolean
  presenceStatus?: string
  lastLoginAt?: string | null
}

function isOnline(friend: FriendSortItem): boolean {
  if (friend.presenceStatus) return friend.presenceStatus !== 'OFFLINE'
  return friend.online === true
}

function loginTime(friend: FriendSortItem): number {
  const raw = String(friend.lastLoginAt || '').trim()
  if (!raw) return 0
  const time = Date.parse(raw)
  return Number.isNaN(time) ? 0 : time
}

/** 在线好友在上面；同一组里最近上线的在上面。 */
export function compareFriends(left: FriendSortItem, right: FriendSortItem): number {
  const leftOnline = isOnline(left)
  const rightOnline = isOnline(right)
  if (leftOnline !== rightOnline) return leftOnline ? -1 : 1
  return loginTime(right) - loginTime(left)
}

export function sortFriends<T extends FriendSortItem>(friends: T[]): T[] {
  return [...friends].sort(compareFriends)
}
