import { http } from "@/shared/api/http";
import type { PlanItem, PlanStatus } from "../model/types";
import type { PlanDto, RouteLegsDto, RouteSuggestionDto } from "./dto";
import { toPlan, toPlanItemInput, toRouteLegs, toRouteSuggestion } from "./mapper";

export interface CreatePlanInput {
  title: string;
  date: string;
  region: string;
  memo: string;
  items: PlanItem[];
}

/**
 * 방문 기록. 처음 기록할 때와 다녀온 일정을 고칠 때 모두 씁니다(common 5.19).
 * 기록한 뒤의 장소 목록을 순서대로 보냅니다. 목록에 없는 기존 항목은 일정에서 빠집니다.
 */
export interface RecordVisitsInput {
  items: {
    /** 일정에 있던 항목 id. 일정에 없었지만 들른 곳이면 null (다녀온 곳으로 들어감) */
    id: string | null;
    placeId: string;
    /** false면 ‘안 간 곳’으로 남음 */
    visited: boolean;
  }[];
}

export const planApi = {
  list: async () => (await http.get<PlanDto[]>("/plans")).map(toPlan),
  get: async (id: string) => toPlan(await http.get<PlanDto>(`/plans/${id}`)),
  /** 새 일정은 ‘계획 중’으로 만들어집니다. */
  create: async ({ items, ...rest }: CreatePlanInput) =>
    toPlan(await http.post<PlanDto>("/plans", { ...rest, items: items.map(toPlanItemInput) })),
  updateItems: async (id: string, items: PlanItem[]) =>
    toPlan(await http.put<PlanDto>(`/plans/${id}`, { items: items.map(toPlanItemInput) })),
  /** 날짜 바꾸기 (#495). 다녀온 일정은 409 PLAN_DONE. 일정 알림은 새 날짜에 다시 옵니다 */
  setDate: async (id: string, date: string) => toPlan(await http.put<PlanDto>(`/plans/${id}`, { date })),
  /** 계획 완료(UPCOMING) · 다시 수정(PLANNING) */
  setStatus: async (id: string, status: Exclude<PlanStatus, "DONE">) =>
    toPlan(await http.put<PlanDto>(`/plans/${id}`, { status })),
  remove: (id: string) => http.delete<void>(`/plans/${id}`),
  recordVisits: async (id: string, input: RecordVisitsInput) => toPlan(await http.post<PlanDto>(`/plans/${id}/visits`, input)),
  /** 동선 추천 (#395). 저장된 일정으로 계산하며 DB는 바꾸지 않습니다. */
  routeSuggestion: async (id: string) => toRouteSuggestion(await http.get<RouteSuggestionDto>(`/plans/${id}/route-suggestion`)),
  /** 이 순서로 다닐 때의 구간들(시간 · 거리 · 걷는 길) (#405). 일정의 항목을 빠짐없이 순서대로 보냅니다 */
  routeLegs: async (id: string, itemIds: string[]) =>
    toRouteLegs(await http.get<RouteLegsDto>(`/plans/${id}/route-legs`, { query: { itemIds: itemIds.join(",") } })),
};
