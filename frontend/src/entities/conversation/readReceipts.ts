import type { Message, ReadPosition } from "./model";

/**
 * 읽음 표시(카카오톡처럼 메시지마다 안 읽은 사람 수)를 계산하는 순수 함수들.
 * 읽음 위치는 그룹이면 참여 중인 사람만(나간 사람은 세지 않음), 1:1이면 나간 상대도 들어 있고,
 * 보낸 사람은 자기 메시지를 읽은 것으로 칩니다.
 */

const order = (id: string | null): bigint | null => (id && /^\d+$/.test(id) ? BigInt(id) : null);

/** 이 메시지를 아직 안 읽은 사람 수. 보내는 중 · 안내 메시지는 0 */
export function unreadBy(message: Message, positions: ReadPosition[]): number {
  const id = order(message.id);
  if (id === null || message.type !== "TEXT" || message.status) return 0;
  return positions.filter((p) => {
    if (p.userId === message.senderId) return false;
    const read = order(p.lastReadMessageId);
    return read === null || read < id;
  }).length;
}

/** 이 사람의 읽음 위치를 앞으로만 옮깁니다 (READ_UPDATED, 그 사람이 보낸 새 메시지). 모르는 사람이면 그대로 */
export function advanceRead(positions: ReadPosition[], userId: string, messageId: string): ReadPosition[] {
  const next = order(messageId);
  if (next === null) return positions;
  let changed = false;
  const result = positions.map((p) => {
    if (p.userId !== userId) return p;
    const current = order(p.lastReadMessageId);
    if (current !== null && current >= next) return p;
    changed = true;
    return { ...p, lastReadMessageId: messageId };
  });
  return changed ? result : positions;
}
