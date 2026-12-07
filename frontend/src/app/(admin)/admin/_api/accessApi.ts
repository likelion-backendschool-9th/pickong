import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/** 관리자 접속 기록과 IP 차단 (#502, common_blueprint 5.28). 접속 기록 · IP 차단 · 관리자 계정 상세가 같이 씀 */
export type AccessEvent = "LOGIN_SUCCESS" | "LOGIN_FAILURE" | "LOGOUT";
export type LoginFailure = "BAD_CREDENTIALS" | "INACTIVE_ACCOUNT" | "BLOCKED_IP" | "TOO_MANY_ATTEMPTS";
export type BlockDuration = "1H" | "1D" | "7D" | "30D" | "PERMANENT";

export interface AccessLog {
  id: number;
  createdAt: string;
  event: AccessEvent;
  failureReason: LoginFailure | null;
  /** 없는 아이디로 실패한 기록이면 null */
  adminId: number | null;
  /** 계정 아이디, 없으면 입력한 아이디 */
  username: string;
  adminRole: string | null;
  ip: string;
  userAgent: string | null;
  /** 그 IP가 지금 차단 중인지 */
  ipBlocked: boolean;
}

export interface AccessLogFilter {
  event: string;
  ip: string;
  username: string;
  adminId: string;
  from: string;
  to: string;
}

export interface IpBlock {
  id: number;
  ip: string;
  reason: string;
  blockedBy: string;
  blockedByRole: string;
  createdAt: string;
  /** null이면 무기한 */
  expiresAt: string | null;
  releasedAt: string | null;
  releasedBy: string | null;
  releaseReason: string | null;
  active: boolean;
  /** 내가 지금 풀 수 있는지 (관리자는 관리자가 막은 것만) */
  releasable: boolean;
}

export const accessKeys = {
  logs: ["admin", "access-logs"] as const,
  blocks: ["admin", "ip-blocks"] as const,
};

export const fetchAccessLogs = (filter: Partial<AccessLogFilter>, page: number) => {
  const params = new URLSearchParams({ page: String(page) });
  for (const [key, value] of Object.entries(filter)) if (value?.trim()) params.set(key, value.trim());
  return http.get<{ items: AccessLog[]; hasNext: boolean }>(`/admin/access-logs?${params}`);
};

export const useAccessLogs = (filter: Partial<AccessLogFilter>, page: number) =>
  useQuery({
    queryKey: [...accessKeys.logs, filter, page],
    queryFn: () => fetchAccessLogs(filter, page),
    placeholderData: keepPreviousData,
    retry: false,
  });

export const useIpBlocks = (status: "ACTIVE" | "ENDED", page: number) =>
  useQuery({
    queryKey: [...accessKeys.blocks, status, page],
    queryFn: () => http.get<IpBlock[]>(`/admin/ip-blocks?status=${status}&page=${page}`),
    placeholderData: keepPreviousData,
    retry: false,
  });

/** 차단 · 해제하면 차단 목록과 접속 기록(차단 표시)을 다시 받음 */
function useAccessMutation<T, R>(mutationFn: (input: T) => Promise<R>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () => Promise.all([
      client.invalidateQueries({ queryKey: accessKeys.blocks }),
      client.invalidateQueries({ queryKey: accessKeys.logs }),
    ]),
  });
}

export const useBlockIp = () =>
  useAccessMutation((body: { ip: string; duration: BlockDuration; reason: string }) => http.post<IpBlock>("/admin/ip-blocks", body));

export const useReleaseIpBlock = () =>
  useAccessMutation(({ id, reason }: { id: number; reason: string }) =>
    http.delete<IpBlock>(`/admin/ip-blocks/${id}`, reason ? { reason } : undefined));
