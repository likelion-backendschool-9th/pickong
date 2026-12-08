import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { AuditLog } from "../../_api/operationsApi";
import type { AdminRole } from "../../_lib/permissions";

/** 관리자 · 스태프 계정 (#502, common_blueprint 5.28) */
export interface AdminAccount {
  id: string;
  username: string;
  role: AdminRole;
  /** DISABLED = 정지, DELETED = 삭제 */
  status: AdminAccountStatus;
  statusReason: string | null;
  statusChangedAt: string | null;
  /** 만든 관리자 아이디. SQL로 넣은 계정이면 null */
  createdBy: string | null;
  lastLoginAt: string | null;
  createdAt: string;
  actionCount: number;
  lastActionAt: string | null;
  /** 정지 · 해제 · 삭제 · 비밀번호 초기화 가능 */
  manageable: boolean;
  /** 관리자 ↔ 스태프 역할 변경 가능 (최고 관리자만) */
  roleChangeable: boolean;
  self: boolean;
}

export type AdminAccountStatus = "ACTIVE" | "DISABLED" | "DELETED";

export const accountKeys = {
  all: ["admin", "accounts"] as const,
  detail: (id: string) => ["admin", "accounts", "detail", id] as const,
  actions: (id: string, page: number) => ["admin", "accounts", "actions", id, page] as const,
};

const path = (id: string) => `/admin/accounts/${encodeURIComponent(id)}`;

export const useAdminAccounts = () =>
  useQuery({ queryKey: accountKeys.all, queryFn: () => http.get<AdminAccount[]>("/admin/accounts"), retry: false });

export const useAdminAccount = (id: string) =>
  useQuery({ queryKey: accountKeys.detail(id), queryFn: () => http.get<AdminAccount>(path(id)), retry: false });

/** 그 관리자가 한 작업. 형식은 감사 기록과 같음 */
export const useAdminAccountActions = (id: string, page: number) =>
  useQuery({
    queryKey: accountKeys.actions(id, page),
    queryFn: () => http.get<{ items: AuditLog[]; hasNext: boolean }>(`${path(id)}/actions?page=${page}`),
    placeholderData: keepPreviousData,
    retry: false,
  });

/** 바꾼 계정은 목록 · 상세 · 작업 기록을 모두 다시 받음 (작업 기록에 계정 관리도 남음) */
function useAccountMutation<T>(mutationFn: (input: T) => Promise<unknown>) {
  const client = useQueryClient();
  return useMutation({ mutationFn, onSuccess: () => client.invalidateQueries({ queryKey: accountKeys.all }) });
}

export const useCreateAdminAccount = () =>
  useAccountMutation((body: { username: string; password: string; role: AdminRole }) =>
    http.post<AdminAccount>("/admin/accounts", body));

export const useSuspendAdminAccount = () =>
  useAccountMutation(({ id, reason }: { id: string; reason: string }) => http.post<AdminAccount>(`${path(id)}/suspend`, { reason }));

export const useRestoreAdminAccount = () =>
  useAccountMutation((id: string) => http.post<AdminAccount>(`${path(id)}/restore`));

export const useDeleteAdminAccount = () =>
  useAccountMutation(({ id, reason }: { id: string; reason: string }) => http.delete<AdminAccount>(path(id), { reason }));

export const useChangeAdminRole = () =>
  useAccountMutation(({ id, role }: { id: string; role: AdminRole }) => http.patch<AdminAccount>(`${path(id)}/role`, { role }));

export const useResetAdminPassword = () =>
  useAccountMutation(({ id, password }: { id: string; password: string }) => http.put<void>(`${path(id)}/password`, { password }));
