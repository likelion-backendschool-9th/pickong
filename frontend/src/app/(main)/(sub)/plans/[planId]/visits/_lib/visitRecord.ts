import type { Place } from "@/entities/place";
import type { PlanItem } from "@/entities/plan";

/**
 * 방문 기록 화면의 한 줄. 일정에 있던 곳(itemId 있음)과 일정에 없었지만 들른 곳(itemId null)을 한 목록에 순서대로 둡니다.
 */
export interface VisitRow {
  /** 목록 key · 드래그 id */
  key: string;
  /** 일정에 있던 항목 id. 새로 추가한 곳이면 null */
  itemId: string | null;
  place: Place;
  fixedTime: string | null;
  /** 다녀왔는지. 새로 추가한 곳은 언제나 true */
  visited: boolean;
}

export const rowOfItem = (item: PlanItem): VisitRow => ({
  key: item.id,
  itemId: item.id,
  place: item.place,
  fixedTime: item.fixedTime,
  visited: item.visited,
});

export const rowOfExtra = (place: Place): VisitRow => ({
  key: `extra-${place.id}`,
  itemId: null,
  place,
  fixedTime: null,
  visited: true,
});

/** 줄 순서 옮기기. 범위를 벗어나거나 같은 자리면 그대로 */
export function moveRow(rows: VisitRow[], from: number, to: number): VisitRow[] {
  if (from === to || from < 0 || to < 0 || from >= rows.length || to >= rows.length) return rows;
  const next = [...rows];
  const [moved] = next.splice(from, 1);
  next.splice(to, 0, moved);
  return next;
}

/** 다녀온 곳 체크 · 해제. 새로 추가한 곳은 바꾸지 않습니다(들른 곳이라 넣은 것). */
export function toggleRow(rows: VisitRow[], key: string): VisitRow[] {
  return rows.map((r) => (r.key === key && r.itemId !== null ? { ...r, visited: !r.visited } : r));
}

/** 전체 선택 · 해제 (일정에 있던 곳만) */
export function setAllVisited(rows: VisitRow[], visited: boolean): VisitRow[] {
  return rows.map((r) => (r.itemId === null ? r : { ...r, visited }));
}

/** 방문 기록 요청 본문: 기록한 뒤의 장소 목록을 순서대로 (common 5.19). 목록에 없는 항목은 일정에서 빠집니다. */
export function visitRecordInput(rows: VisitRow[]) {
  return { items: rows.map((r) => ({ id: r.itemId, placeId: r.place.id, visited: r.itemId === null ? true : r.visited })) };
}

/** 일정에 없던 곳 중 내 지도에 저장하지 않은 곳. 기록하기 전에 저장할지 묻습니다. */
export function unsavedExtras(rows: VisitRow[], savedPlaceIds: ReadonlySet<string>): Place[] {
  return rows.filter((r) => r.itemId === null && !savedPlaceIds.has(r.place.id)).map((r) => r.place);
}
