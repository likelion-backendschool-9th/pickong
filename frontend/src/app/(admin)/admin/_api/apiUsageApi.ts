import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/**
 * 유료 API 호출 횟수 계약 (#445, 백엔드 연결 전). GET /admin/api-usage
 * - 서버가 외부로 요청을 보낼 때마다 1건. 재시도와 실패한 요청도 셈 (요금이 붙을 수 있음)
 * - 날짜와 월은 한국 시간. daily는 오늘까지 7일이고 호출이 없는 날도 0
 * - monthlyLimit은 관리자가 정한 값. 정하지 않았으면 null
 * - PUT /admin/api-usage/{id}/limit {monthlyLimit: 1~10,000,000 정수 또는 null, blockOnLimit}. 한도 없이 blockOnLimit=true면 400. 응답은 바뀐 API 한 건. 감사 기록 남김
 * - 서버는 호출 때마다 확인해 80%와 100%에 처음 도달하면 Discord로 알림. 같은 달 같은 단계는 한 번만 보내고 alerts에 남김
 * - 한도를 바꿔 이미 넘은 상태가 되면 그때 알림. 달이 바뀌면 alerts는 비움
 * - 알림 주소가 없거나 전송에 실패하면 alerts에 남기지 않고 다음 호출 때 다시 보냄
 * - blockOnLimit=false(기본)면 한도를 넘어도 호출함. true면 이번 달 횟수가 한도에 닿은 뒤에는 호출하지 않음
 *   동시 요청이 한도를 넘지 않게 호출 전에 횟수를 원자적으로 올리고, 한도 안일 때만 호출
 *   막힌 요청은 호출 수에 세지 않고, 사용자에게는 지금 이용할 수 없다는 오류를 보냄
 * - blocked는 지금 막고 있는지. 한도를 올리거나 스위치를 끄거나 달이 바뀌면 바로 풀림
 * - 한도를 바꿀 수 있는 role은 서버에서 정함
 * - 어떤 API를 유료로 볼지는 서버가 정해 목록으로 보냄. 키나 요청 내용은 보내지 않음
 */
export interface ApiUsage {
  generatedAt: string;
  /** Discord 알림 주소가 설정돼 있는지 */
  alertConfigured: boolean;
  apis: {
    id: string;
    name: string;
    purpose: string;
    today: number;
    month: number;
    failedMonth: number;
    monthlyLimit: number | null;
    blockOnLimit: boolean;
    blocked: boolean;
    daily: { date: string; count: number }[];
    /** 이번 달에 보낸 알림 */
    alerts: { percent: 80 | 100; sentAt: string }[];
  }[];
}

export const useApiUsage = (enabled = true) =>
  useQuery({
    queryKey: ["admin", "api-usage"],
    queryFn: () => http.get<ApiUsage>("/admin/api-usage"),
    enabled,
    refetchInterval: 60_000,
    retry: false,
  });

export function useSetApiLimit() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...body }: { id: string; monthlyLimit: number | null; blockOnLimit: boolean }) =>
      http.put<ApiUsage["apis"][number]>(`/admin/api-usage/${encodeURIComponent(id)}/limit`, body),
    onSuccess: () => client.invalidateQueries({ queryKey: ["admin", "api-usage"] }),
  });
}
