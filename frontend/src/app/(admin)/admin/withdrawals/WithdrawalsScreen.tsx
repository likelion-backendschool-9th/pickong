"use client";

import { errorMessage } from "@/shared/api/errors";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useWithdrawalStats } from "../_api/operationsApi";
import { Columns, Donut } from "../_components/charts";
import { ReportCard, ReportPage } from "../_components/Report";
import { StatRow, StatTile } from "../_components/StatTile";
import { Delta } from "../_components/Usage";
import { fillMonths, foldSlices, monthLabel, percentOf } from "../_lib/charts";

const REASONS: Record<string, string> = {
  RARELY_USED: "자주 쓰지 않아요",
  MISSING_FEATURE: "원하는 기능이 없어요",
  PRIVACY: "개인정보가 걱정돼요",
  OTHER_SERVICE: "다른 서비스를 써요",
  ETC: "기타",
};

export function WithdrawalsScreen() {
  const { data, isPending, isError, error, refetch } = useWithdrawalStats();
  const months = data ? fillMonths(data.months) : [];
  const slices = data ? foldSlices(data.reasons.map((r) => ({ label: REASONS[r.reason] ?? r.reason, value: r.count }))) : [];
  const answered = data ? data.reasons.reduce((sum, r) => sum + r.count, 0) : 0;
  const top = slices.find((s) => !s.other);
  // 가장 최근 달과 그 앞 달. 기록이 없는 달은 0명이라는 뜻
  const last = months[months.length - 1];
  const before = months[months.length - 2];

  return (
    <ReportPage title="탈퇴 분석" description="왜 떠나는지 알면 무엇을 고칠지 보여요. 탈퇴 사유는 탈퇴할 때 회원이 고른 값이에요.">
      {isPending ? (
        <Skeleton className="h-64" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <StatRow>
            <StatTile label="누적 탈퇴율" value={String(percentOf(data.withdrawnUsers, data.totalUsers) ?? "-")} unit="%" note={`전체 가입 ${data.totalUsers.toLocaleString()}명 중 ${data.withdrawnUsers.toLocaleString()}명`} />
            <StatTile label="탈퇴 회원" value={data.withdrawnUsers.toLocaleString()} unit="명" />
            <StatTile label={last ? `${monthLabel(last.month, 0)} 탈퇴` : "최근 달 탈퇴"} value={last ? last.count.toLocaleString() : "-"} unit="명"
              delta={last && before ? <Delta value={last.count} before={before.count} goodWhenDown /> : undefined} note={before ? `앞 달 ${before.count.toLocaleString()}명` : "비교할 앞 달 기록이 없어요"} />
            <StatTile text label="가장 많은 사유" value={top?.label ?? "-"} note={top ? `사유를 고른 ${answered.toLocaleString()}건 중 ${percentOf(top.value, answered)}%` : undefined} />
          </StatRow>

          <div className="grid gap-4 lg:grid-cols-2">
            <ReportCard title="탈퇴 사유" note="전체 기간">
              <Donut slices={slices} unit="건" totalLabel="사유" />
            </ReportCard>
            <ReportCard title="월별 탈퇴" note="기록이 있는 달부터, 달마다 몇 명">
              <Columns items={months.map((m, i) => ({ label: monthLabel(m.month, i), value: m.count }))} unit="명" />
            </ReportCard>
          </div>

          <ReportCard title="직접 적은 사유" note="최근 20건, 회원과 연결되지 않음">
            {data.recentDetails.length === 0 ? (
              <EmptyState title="직접 적은 사유가 아직 없어요" />
            ) : (
              <ul>
                {data.recentDetails.map((d, i) => (
                  <li key={i} className="flex items-start gap-3 border-b border-line px-5 py-3 text-[13px] last:border-0">
                    <Badge tone="neutral">{REASONS[d.reason] ?? d.reason}</Badge>
                    <div className="min-w-0 flex-1">
                      <p className="break-all">{d.detail}</p>
                      <p className="mt-1 text-[12px] text-ink-faint">{d.requestedOn}</p>
                    </div>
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
