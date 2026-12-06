import { estimateTravelMinutes } from "@/shared/lib/geo";
import type { PlanItem } from "./types";

/** 순서 변경. 모든 장소를 옮길 수 있습니다 (고정 시간은 순서를 막지 않고 표시만 합니다). */
export function moveItem(items: PlanItem[], fromIndex: number, toIndex: number): PlanItem[] {
  if (fromIndex === toIndex || fromIndex < 0 || toIndex < 0 || fromIndex >= items.length || toIndex >= items.length) return items;
  const next = items.slice();
  const [item] = next.splice(fromIndex, 1);
  next.splice(toIndex, 0, item);
  return next;
}

export function removeItem(items: PlanItem[], itemId: string): PlanItem[] {
  return items.filter((i) => i.id !== itemId);
}

/** 고정 시간 설정 · 해제 (null이면 해제) */
export function setFixedTime(items: PlanItem[], itemId: string, fixedTime: string | null): PlanItem[] {
  return items.map((i) => (i.id === itemId ? { ...i, fixedTime } : i));
}

export function appendItem(items: PlanItem[], item: PlanItem): PlanItem[] {
  return [...items, item];
}

/**
 * 고정 시간이 목록 순서와 어긋난 곳: 앞에 있는데 뒤의 고정 시간보다 늦은 경우.
 * 예) 1. 영화관 19:00 → 3. 식당 18:00 이면 { earlier: 영화관, later: 식당 }
 */
export function fixedTimeOrderIssue(items: PlanItem[]): { earlier: PlanItem; later: PlanItem } | null {
  const fixed = items.filter((i) => i.fixedTime);
  for (let a = 0; a < fixed.length; a++) {
    for (let b = a + 1; b < fixed.length; b++) {
      if (fixed[a].fixedTime! > fixed[b].fixedTime!) return { earlier: fixed[a], later: fixed[b] };
    }
  }
  return null;
}

/**
 * 동선 추천 순서(항목 id 목록)로 다시 늘어놓습니다. 고정 시간 · 방문 여부는 그대로입니다.
 * 추천을 받은 뒤 장소를 넣거나 빼서 id가 맞지 않으면 null (다시 추천받아야 함)
 */
export function applyOrder(items: PlanItem[], itemIds: string[]): PlanItem[] | null {
  if (itemIds.length !== items.length || new Set(itemIds).size !== itemIds.length) return null;
  const byId = new Map(items.map((i) => [i.id, i]));
  const next = itemIds.map((id) => byId.get(id));
  return next.every((i): i is PlanItem => i !== undefined) ? next : null;
}

/** 다음 장소까지 이동 시간 어림값(분). 직선거리 기반 참고용입니다. */
export const travelEstimate = (from: PlanItem, to: PlanItem) => estimateTravelMinutes(from.place.location, to.place.location);

/** 지금 순서의 이동 시간 어림값 합(분). 화면 구간 값(travelEstimate)의 합이라 동선 추천의 currentMinutes와 같습니다. */
export const totalTravelEstimate = (items: PlanItem[]) =>
  items.reduce((sum, item, i) => (i === 0 ? 0 : sum + travelEstimate(items[i - 1], item)), 0);
