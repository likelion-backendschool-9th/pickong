import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/**
 * 유료 API 호출 횟수 계약 (#445, 백엔드 연결 전). GET /admin/api-usage
 * - 서버가 외부로 요청을 보낼 때마다 1건. 재시도와 실패한 요청도 셈 (요금이 붙을 수 있음)
 * - 날짜와 월은 한국 시간. daily는 오늘까지 7일이고 호출이 없는 날도 0
 * - monthlyLimit은 서버 설정값. 정하지 않았으면 null
 * - 어떤 API를 유료로 볼지는 서버가 정해 목록으로 보냄. 키나 요청 내용은 보내지 않음
 */
export interface ApiUsage {
  generatedAt: string;
  apis: {
    id: string;
    name: string;
    purpose: string;
    today: number;
    month: number;
    failedMonth: number;
    monthlyLimit: number | null;
    daily: { date: string; count: number }[];
  }[];
}

export const useApiUsage = () =>
  useQuery({
    queryKey: ["admin", "api-usage"],
    queryFn: () => http.get<ApiUsage>("/admin/api-usage"),
    refetchInterval: 60_000,
    retry: false,
  });
