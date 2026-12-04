"use client";

import { useQuery } from "@tanstack/react-query";
import { errorMessage } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { ErrorState, Skeleton } from "@/shared/ui/display";
import { RankList, ReportCard, ReportPage } from "../_components/Report";

interface WithdrawalStats {
  totalUsers: number;
  withdrawnUsers: number;
  reasons: { reason: string; count: number }[];
  months: { month: string; count: number }[];
  recentDetails: { requestedOn: string; reason: string; detail: string }[];
}

const REASONS: Record<string, string> = {
  RARELY_USED: "자주 쓰지 않아요",
  MISSING_FEATURE: "원하는 기능이 없어요",
  PRIVACY: "개인정보가 걱정돼요",
  OTHER_SERVICE: "다른 서비스를 써요",
  ETC: "기타",
};

export function WithdrawalsScreen() {
  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ["admin", "stats", "withdrawals"],
    queryFn: () => http.get<WithdrawalStats>("/admin/stats/withdrawals"),
    retry: false,
  });

  return (
    <ReportPage title="탈퇴 분석">
      {isPending ? (
        <Skeleton className="h-64" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <p className="rounded-lg border border-line px-5 py-4 text-[14px]">
            전체 가입 <b>{data.totalUsers.toLocaleString()}명</b> 중 탈퇴 <b>{data.withdrawnUsers.toLocaleString()}명</b>
            {data.totalUsers > 0 && ` (${((data.withdrawnUsers / data.totalUsers) * 100).toFixed(1)}%)`}
          </p>
          <div className="grid gap-4 lg:grid-cols-2">
            <ReportCard title="탈퇴 사유" note="전체 기간">
              <RankList unit="건" rows={data.reasons.map((r) => ({ name: REASONS[r.reason] ?? r.reason, count: r.count }))} />
            </ReportCard>
            <ReportCard title="월별 탈퇴" note="최근 12개월 중 기록이 있는 달">
              <RankList unit="건" rows={data.months.map((m) => ({ name: m.month, count: m.count }))} />
            </ReportCard>
          </div>
          <ReportCard title="직접 적은 사유" note="최근 20건, 회원과 연결되지 않음">
            {data.recentDetails.length === 0 ? (
              <p className="px-5 py-8 text-center text-[13px] text-ink-faint">아직 데이터가 없어요</p>
            ) : (
              <ul>
                {data.recentDetails.map((d, i) => (
                  <li key={i} className="border-b border-line px-5 py-3 text-[13px] last:border-0">
                    <p className="break-all">{d.detail}</p>
                    <p className="mt-1 text-[12px] text-ink-faint">{d.requestedOn} · {REASONS[d.reason] ?? d.reason}</p>
                  </li>
                ))}
              </ul>
            )}
          </ReportCard>
        </>
      )}
    </ReportPage>
  );
}
