import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/**
 * VOC(회원 문의) 분석 응답 계약 (#558, 백엔드 연결 전). 원본은 user_inquiries(#556)
 * 문의 내용(content)은 집계에도 응답에도 넣지 않음. 모든 날짜는 한국 시간 기준
 */

export type VocType = "ACCOUNT" | "PLACE" | "CONTENT" | "PAYMENT" | "OTHER";

/**
 * GET /admin/stats/inquiries?days={7|30|90}
 * - 기간은 접수 시각(created_at) 기준이고 취소된 문의도 접수 수에 포함
 * - total = byType 의 count 합 = status 의 세 값 합 = daily 의 날짜별 합의 합
 * - byType 은 5개 유형을 모두 보내고 0건도 포함. 유형마다 count = resolved + pending + cancelled 이고,
 *   previousCount 는 앞 기간의 같은 유형 접수 수(합이 previousTotal), avgResolveMinutes 는 그 유형의 처리 완료 평균(없으면 null)
 * - members 는 기간 안에 문의한 서로 다른 회원 수(inquirers)와 그중 두 번 이상 문의한 회원 수(repeat). 취소한 문의도 셈
 * - daily 는 기간의 모든 날짜를 보내고 문의가 없는 날은 빈 객체
 * - avgResolveMinutes 는 기간 안에 접수되어 처리 완료된 문의의 (처리 시각 - 접수 시각) 평균, 없으면 null
 * - oldestPendingAt 은 기간과 관계없이 지금 접수 중인 문의 중 가장 오래된 접수 시각, 없으면 null
 * - staleCount 는 지금 접수 중이면서 접수 후 3일(임시)이 지난 문의 수. 기간과 관계없음
 * - byAdmin 의 resolved 합 = status.resolved. 처리한 관리자 계정이 없으면 adminName 은 null
 * - resolveTimes 의 네 구간 합 = status.resolved. 경계는 1시간, 24시간, 72시간 이하와 72시간 초과
 * - heatmap 은 한국 시간 월요일부터 일요일까지 7행, 0시부터 23시까지 24열. 전체 합 = total
 * - previousTotal 은 바로 앞의 같은 길이 기간의 접수 수
 */
export interface VocTypeStat {
  type: VocType;
  count: number;
  previousCount: number;
  resolved: number;
  pending: number;
  cancelled: number;
  avgResolveMinutes: number | null;
}

export interface VocReport {
  days: number;
  from: string;
  to: string;
  generatedAt: string;
  total: number;
  previousTotal: number;
  byType: VocTypeStat[];
  daily: { date: string; byType: Partial<Record<VocType, number>> }[];
  status: { pending: number; resolved: number; cancelled: number };
  avgResolveMinutes: number | null;
  oldestPendingAt: string | null;
  staleCount: number;
  byAdmin: { adminName: string | null; resolved: number }[];
  members: { inquirers: number; repeat: number };
  resolveTimes: { within1h: number; within1d: number; within3d: number; over3d: number };
  heatmap: number[][];
}

export const useVoc = (days: number) =>
  useQuery({
    queryKey: ["admin", "stats", "inquiries", days],
    queryFn: () => http.get<VocReport>(`/admin/stats/inquiries?days=${days}`),
    placeholderData: keepPreviousData,
    retry: false,
  });
