import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { Plan, PlanItem, PlanStatus } from "../model/types";
import { planApi, type RecordVisitsInput } from "./planApi";

export const planKeys = {
  all: ["plans"] as const,
  list: () => [...planKeys.all, "list"] as const,
  detail: (id: string) => [...planKeys.all, "detail", id] as const,
  routeSuggestion: (id: string) => [...planKeys.all, "route-suggestion", id] as const,
  routeLegs: (id: string, itemIds: string[]) => [...planKeys.all, "route-legs", id, itemIds.join(",")] as const,
};

export const usePlans = () => useQuery({ queryKey: planKeys.list(), queryFn: planApi.list });
export const usePlan = (id: string, enabled = true) =>
  useQuery({ queryKey: planKeys.detail(id), queryFn: () => planApi.get(id), enabled });

/**
 * 동선 추천. 시트를 열 때만 조회하고, 장소 목록이 바뀌면 결과가 달라지므로 닫으면 버립니다(다시 열면 새로 계산).
 * 캐시를 버리려면 이 훅을 쓰는 컴포넌트가 닫을 때 언마운트돼야 합니다(gcTime은 관찰자가 없을 때부터 셈).
 */
export const useRouteSuggestion = (id: string, enabled: boolean) =>
  useQuery({ queryKey: planKeys.routeSuggestion(id), queryFn: () => planApi.routeSuggestion(id), enabled, gcTime: 0, staleTime: 0 });

/**
 * 이 순서의 구간들 (#405). 순서마다 따로 캐시하므로, 시트에서 옮겼다가 되돌리면 다시 부르지 않습니다.
 * 장소가 2곳 미만이면 부르지 않습니다.
 */
export const useRouteLegs = (id: string, itemIds: string[]) =>
  useQuery({
    queryKey: planKeys.routeLegs(id, itemIds),
    queryFn: () => planApi.routeLegs(id, itemIds),
    enabled: itemIds.length >= 2,
    staleTime: 5 * 60_000,
  });

export function useCreatePlan() {
  const qc = useQueryClient();
  return useMutation({ mutationFn: planApi.create, onSuccess: () => qc.invalidateQueries({ queryKey: planKeys.all }) });
}

/** 일정 항목 저장. 화면은 낙관적으로 먼저 바뀌고, 실패하면 이전 상태로 되돌립니다. */
export function useUpdatePlanItems(planId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (items: PlanItem[]) => planApi.updateItems(planId, items),
    onMutate: async (items) => {
      await qc.cancelQueries({ queryKey: planKeys.detail(planId) });
      const previous = qc.getQueryData<Plan>(planKeys.detail(planId));
      if (previous) qc.setQueryData<Plan>(planKeys.detail(planId), { ...previous, items });
      return { previous };
    },
    onError: (_e, _items, ctx) => {
      if (ctx?.previous) qc.setQueryData(planKeys.detail(planId), ctx.previous);
    },
    // 저장하면 서버가 새 순서의 도보 구간(routeLegs, #418)을 돌려주므로 상세를 그 응답으로 바꿉니다.
    onSuccess: (saved) => qc.setQueryData(planKeys.detail(planId), saved),
    onSettled: () => qc.invalidateQueries({ queryKey: planKeys.list() }),
  });
}

export function useDeletePlan() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: planApi.remove,
    onSuccess: (_r, id) => {
      qc.removeQueries({ queryKey: planKeys.detail(id) });
      return qc.invalidateQueries({ queryKey: planKeys.list() });
    },
  });
}

/** 계획 완료 · 다시 수정 */
export function useSetPlanStatus(planId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (status: Exclude<PlanStatus, "DONE">) => planApi.setStatus(planId, status),
    onSuccess: (plan) => {
      qc.setQueryData(planKeys.detail(planId), plan);
      return qc.invalidateQueries({ queryKey: planKeys.list() });
    },
  });
}

/** 날짜 바꾸기 (#495). 목록은 날짜순이라 다시 불러옵니다. */
export function useChangePlanDate(planId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (date: string) => planApi.setDate(planId, date),
    onSuccess: (plan) => {
      qc.setQueryData(planKeys.detail(planId), plan);
      return qc.invalidateQueries({ queryKey: planKeys.list() });
    },
  });
}

export function useRecordVisits(planId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: RecordVisitsInput) => planApi.recordVisits(planId, input),
    onSuccess: (plan) => {
      qc.setQueryData(planKeys.detail(planId), plan);
      return Promise.all([
        qc.invalidateQueries({ queryKey: planKeys.all }),
        qc.invalidateQueries({ queryKey: ["saved-places"] }),
      ]);
    },
  });
}
