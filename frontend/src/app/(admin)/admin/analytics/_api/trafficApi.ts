import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

/**
 * 유입 분석과 활성 재방문 응답 계약 (#466, 백엔드 연결 전). 원본은 daily_visits(#428)
 * 모든 날짜는 한국 시간 기준이고, 방문 기록에는 IP와 기기 정보가 없음
 */

/** 직접 방문(출처 없음)은 daily 의 bySource 에서 이 키로 옴 */
export const DIRECT = "";

export interface InflowSource {
  /** utm_source 또는 들어온 사이트의 호스트. 출처가 없으면 null */
  source: string | null;
  /** 기간 안에서 이 출처로 처음 들어온 방문자 수 (한 사람은 한 출처에만 셈) */
  visitors: number;
  /** 기간 안에 가입한 회원 중 첫 방문 출처가 이것인 수 */
  signups: number;
  /** 바로 앞의 같은 길이 기간의 방문자 수 */
  previousVisitors: number;
}

/**
 * GET /admin/stats/inflow?days={7|30|90}
 * - visitors 는 기간 안의 서로 다른 방문자 수이고, sources 의 visitors 합과 같아야 함
 * - signups 도 sources 의 signups 합과 같아야 함. 가입 전환율은 화면이 signups ÷ visitors 로 계산
 * - daily 의 bySource 는 그날 방문한 사람의 그날 출처 기준이라 sources 와 값이 다를 수 있음.
 *   날마다 bySource 의 합은 그날 visitors 와 같아야 함
 * - previous* 는 바로 앞의 같은 길이 기간
 */
export interface InflowReport {
  days: number;
  from: string;
  to: string;
  generatedAt: string;
  visitors: number;
  previousVisitors: number;
  signups: number;
  previousSignups: number;
  sources: InflowSource[];
  daily: { date: string; visitors: number; bySource: Record<string, number> }[];
}

export const useInflow = (days: number) =>
  useQuery({
    queryKey: ["admin", "stats", "inflow", days],
    queryFn: () => http.get<InflowReport>(`/admin/stats/inflow?days=${days}`),
    placeholderData: keepPreviousData,
    retry: false,
  });

/**
 * GET /admin/stats/retention
 * - asOf 는 하루가 끝난 가장 최근 날(어제)이고, 아래 활성 값은 이 날까지 기준
 * - dau 는 asOf 하루, wau 는 asOf 까지 7일, mau 는 asOf 까지 30일에 방문한 로그인 회원 수 (dau ≤ wau ≤ mau)
 * - daily 는 asOf 까지 30일. members 는 로그인 방문자, guests 는 로그인하지 않은 방문자
 * - cohorts 는 가입 주(월요일 시작) 오래된 순 8개. retained[k] 는 가입한 다음 주부터 k+1주째에
 *   한 번이라도 방문한 회원 수이고, 아직 지나지 않은 주는 배열에 넣지 않음
 */
export interface RetentionReport {
  generatedAt: string;
  asOf: string;
  dau: number;
  wau: number;
  mau: number;
  daily: { date: string; members: number; guests: number }[];
  cohorts: { weekStart: string; size: number; retained: number[] }[];
}

export const useRetention = () =>
  useQuery({
    queryKey: ["admin", "stats", "retention"],
    queryFn: () => http.get<RetentionReport>("/admin/stats/retention"),
    retry: false,
  });

export interface ReturningEngagementReport {
  from: string;
  to: string;
  status: "AVAILABLE" | "NOT_CONFIGURED" | "UNAVAILABLE";
  limited: boolean;
  pages: { path: string; activeUsers: number; averageEngagementSeconds: number; engagementSeconds: number }[];
}

export const useReturningEngagement = () =>
  useQuery({
    queryKey: ["admin", "stats", "returning-engagement"],
    queryFn: () => http.get<ReturningEngagementReport>("/admin/stats/returning-engagement"),
    staleTime: 60_000,
    retry: false,
  });
