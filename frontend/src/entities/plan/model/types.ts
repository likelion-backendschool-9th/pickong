import type { Place } from "@/entities/place";
import type { LatLng } from "@/shared/lib/geo";

/**
 * 일정 상태
 * - PLANNING: 계획 중 (장소 · 순서 · 고정 시간 편집)
 * - UPCOMING: 계획 완료 (보기 전용, 다시 수정 가능)
 * - DONE: 방문 기록까지 마친 지난 일정
 */
export type PlanStatus = "PLANNING" | "UPCOMING" | "DONE";

/**
 * 일정에 넣은 장소 하나.
 * 카페처럼 시간이 정해지지 않은 곳은 fixedTime 없이 순서만 정하고,
 * 영화 · 식당 예약처럼 시간이 정해진 곳만 fixedTime(HH:mm)을 적어 둡니다.
 */
export interface PlanItem {
  id: string;
  place: Place;
  fixedTime: string | null;
  visited: boolean;
}

/**
 * 동선 추천 (#395). 지금 1번 장소에서 출발해 이동 시간 합이 가장 짧은 순서입니다.
 * 고정 시간이 있는 장소끼리는 시간 순서를 지킵니다. 받아들이면 이 순서로 장소 목록을 저장합니다.
 */
export interface RouteSuggestion {
  /** 추천 순서의 항목 id. 추천이 없으면(improved=false) 지금 순서 그대로 */
  itemIds: string[];
  /** 지금 순서의 이동 시간 합(분) */
  currentMinutes: number;
  /** 추천 순서의 이동 시간 합(분). 지금 순서가 고정 시간 순서를 어겼으면 currentMinutes보다 클 수 있음 */
  suggestedMinutes: number;
  /** 추천 순서가 지금보다 나은지: 이동이 짧아지거나, 어긋난 고정 시간 순서를 바로잡음 */
  improved: boolean;
  /** 이동 시간에 직선거리 어림값이 섞였는지 */
  estimated: boolean;
  /** 오늘 도보 경로 조회 횟수(회원별 하루 5번)를 다 써서, 새로 구해야 했던 구간을 직선 어림으로 채웠는지 (#416) */
  walkingLimited: boolean;
}

/**
 * 이 순서로 다닐 때의 구간 하나 (#405). 2km 이하는 카카오맵 도보 경로의 실제 걷는 시간 · 길이고,
 * 더 멀거나 길을 못 찾으면 직선거리 어림값(경로는 출발 · 도착 두 점)입니다.
 */
export interface RouteLeg {
  fromItemId: string;
  toItemId: string;
  minutes: number;
  meters: number;
  estimated: boolean;
  path: LatLng[];
}

export interface RouteLegs {
  legs: RouteLeg[];
  /** 구간 이동 시간 합(분) */
  totalMinutes: number;
  /** 어림 구간이 하나라도 있는지 */
  estimated: boolean;
}

export interface Plan {
  id: string;
  title: string;
  date: string; // YYYY-MM-DD
  region: string;
  memo: string;
  status: PlanStatus;
  items: PlanItem[];
  /** 저장한 실제 도보 구간 중 지금 순서에서 이어지고 만료(7일)되지 않은 것 (#418). 없는 쌍은 직선 어림 */
  routeLegs: RouteLeg[];
}
