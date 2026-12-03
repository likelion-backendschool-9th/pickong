/**
 * 컬렉션 상세에서 소유자가 끌어서 바꾸는 장소 순서 (#146, 저장은 PUT /collections/{id}/items/reorder).
 * 순서는 장소 id 목록으로만 들고, 서버 목록이 바뀌어도(장소 추가 · 빼기) 어긋나지 않게 맞춥니다.
 */

/**
 * 서버 목록(items)을 내가 옮긴 순서(order)대로 보여 줍니다.
 * order에 있지만 서버에 없는 장소는 빼고, order에 없는 장소(새로 담긴 장소)는 서버 순서대로 뒤에 붙입니다.
 * order가 null이면 서버 순서 그대로입니다.
 */
export function applyOrder<T extends { id: string }>(items: T[], order: string[] | null): T[] {
  if (!order) return items;
  const byId = new Map(items.map((item) => [item.id, item]));
  const front = order.flatMap((id) => {
    const item = byId.get(id);
    return item ? [item] : [];
  });
  const placed = new Set(order);
  return [...front, ...items.filter((item) => !placed.has(item.id))];
}

/** 옮긴 순서가 서버 순서와 같은지 (같으면 '위치 변경 완료'를 보이지 않음) */
export function isSameOrder(items: { id: string }[], order: string[] | null): boolean {
  if (!order) return true;
  return applyOrder(items, order).every((item, i) => item.id === items[i].id);
}

/** 장소 하나를 다른 장소 자리로 옮긴 새 순서. 둘 중 하나라도 목록에 없으면 그대로 돌려줍니다. */
export function moveId(ids: string[], activeId: string, overId: string): string[] {
  const from = ids.indexOf(activeId);
  const to = ids.indexOf(overId);
  if (from === -1 || to === -1 || from === to) return ids;
  const next = [...ids];
  next.splice(from, 1);
  next.splice(to, 0, activeId);
  return next;
}
