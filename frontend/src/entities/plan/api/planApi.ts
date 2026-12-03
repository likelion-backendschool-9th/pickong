import { http } from "@/shared/api/http";
import type { PlanItem, PlanStatus } from "../model/types";
import type { PlanDto } from "./dto";
import { toPlan, toPlanItemInput } from "./mapper";

export interface CreatePlanInput {
  title: string;
  date: string;
  region: string;
  memo: string;
  items: PlanItem[];
}

/**
 * 방문 기록. 처음 기록할 때와 다녀온 일정을 고칠 때 모두 씁니다(common 5.19).
 * visitedItemIds에 없는 곳은 ‘안 간 곳’으로 남고, 빼려면 removedItemIds에 넣습니다.
 */
export interface RecordVisitsInput {
  /** 일정에 있던 곳 중 다녀온 곳 */
  visitedItemIds: string[];
  /** 일정에서 뺄 곳 (계획했지만 안 간 곳) */
  removedItemIds: string[];
  /** 일정에 없었지만 다녀온 곳 (일정 끝에 추가되고 다녀온 곳으로 기록) */
  extraPlaceIds: string[];
}

export const planApi = {
  list: async () => (await http.get<PlanDto[]>("/plans")).map(toPlan),
  get: async (id: string) => toPlan(await http.get<PlanDto>(`/plans/${id}`)),
  /** 새 일정은 ‘계획 중’으로 만들어집니다. */
  create: async ({ items, ...rest }: CreatePlanInput) =>
    toPlan(await http.post<PlanDto>("/plans", { ...rest, items: items.map(toPlanItemInput) })),
  updateItems: async (id: string, items: PlanItem[]) =>
    toPlan(await http.put<PlanDto>(`/plans/${id}`, { items: items.map(toPlanItemInput) })),
  /** 계획 완료(UPCOMING) · 다시 수정(PLANNING) */
  setStatus: async (id: string, status: Exclude<PlanStatus, "DONE">) =>
    toPlan(await http.put<PlanDto>(`/plans/${id}`, { status })),
  remove: (id: string) => http.delete<void>(`/plans/${id}`),
  recordVisits: async (id: string, input: RecordVisitsInput) => toPlan(await http.post<PlanDto>(`/plans/${id}/visits`, input)),
};
