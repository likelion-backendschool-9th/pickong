/**
 * 공개 범위 필터로 일부만 보이는 동안 바꾼 컬렉션 순서를 전체 순서로 합칩니다 (#585, 내 프로필 컬렉션 탭).
 * 보이는 컬렉션이 있던 자리에만 새 순서대로 채우고, 숨겨진 컬렉션은 제자리에 둡니다.
 * visibleOrder에 있지만 allIds에 없는 id는 버립니다.
 *
 * 예: 전체 [A, b, C, d], 보이는 것(대문자) [C, A] → [C, b, A, d]
 */
export function mergeVisibleOrder(allIds: string[], visibleOrder: string[]): string[] {
  const visible = new Set(visibleOrder.filter((id) => allIds.includes(id)));
  const queue = visibleOrder.filter((id) => visible.has(id));
  let next = 0;
  return allIds.map((id) => (visible.has(id) ? queue[next++] : id));
}
