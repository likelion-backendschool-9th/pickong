import type { Place } from "@/entities/place";
import type { PlanItem } from "@/entities/plan";

export interface VisitDraft {
  /** 체크한 항목 id (다녀온 곳) */
  visited: string[];
  /** 뺀 항목 id (계획했지만 안 간 곳) */
  removed: string[];
  /** 일정에 없었지만 들른 곳 */
  extras: Place[];
}

/** 방문 기록 요청 본문. 뺀 항목은 체크했더라도 다녀온 곳으로 보내지 않습니다. */
export function visitRecordInput(items: PlanItem[], draft: VisitDraft) {
  const removed = new Set(draft.removed);
  const known = new Set(items.map((i) => i.id));
  return {
    visitedItemIds: draft.visited.filter((id) => known.has(id) && !removed.has(id)),
    removedItemIds: draft.removed.filter((id) => known.has(id)),
    extraPlaceIds: draft.extras.map((p) => p.id),
  };
}

/** 기록한 뒤 일정에 남는 장소 수. 0이면 기록할 수 없습니다(서버 EMPTY_PLAN). */
export function remainingCount(items: PlanItem[], draft: VisitDraft) {
  const removed = new Set(draft.removed);
  return items.filter((i) => !removed.has(i.id)).length + draft.extras.length;
}

/** 일정에 없던 곳 중 내 지도에 저장하지 않은 곳. 기록하기 전에 저장할지 묻습니다. */
export function unsavedExtras(extras: Place[], savedPlaceIds: ReadonlySet<string>) {
  return extras.filter((p) => !savedPlaceIds.has(p.id));
}
