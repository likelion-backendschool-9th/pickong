"use client";

import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { BackendPending } from "../../_components/BackendPending";
import { ReportCard } from "../../_components/Report";
import { Donut } from "../../_components/charts";
import { isBackendMissing } from "../../_lib/backendMissing";
import { foldSlices, percentOf } from "../../_lib/charts";
import { useReturningEngagement, type ReturningEngagementReport } from "../_api/trafficApi";

const labels: Record<string, string> = {
  "/": "시작",
  "/feed": "피드",
  "/map": "내 지도",
  "/search": "검색",
  "/collections": "컬렉션",
  "/plans": "일정",
  "/notifications": "알림",
  "/login": "로그인",
  "/signup": "회원가입",
  "/tags": "태그",
  "/posts/new": "게시물 작성",
  "/places/new": "장소 등록",
  "/places/mine": "내가 등록한 장소",
  "/collections/new": "컬렉션 만들기",
  "/plans/new": "일정 만들기",
};
const detailLabels: Record<string, string> = {
  posts: "게시물 상세",
  places: "장소 상세",
  collections: "컬렉션 상세",
  plans: "일정 상세",
};
const formatTime = (seconds: number) => {
  const total = Math.round(seconds);
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor(total / 60) % 60;
  const remainder = total % 60;
  if (hours) return minutes ? `${hours}시간 ${minutes}분` : `${hours}시간`;
  if (minutes) return remainder ? `${minutes}분 ${remainder}초` : `${minutes}분`;
  return `${remainder}초`;
};

function EngagementBreakdown({ report }: { report: ReturningEngagementReport }) {
  const rows = report.pages.map((page) => ({
    ...page,
    label: labels[page.path] ?? detailLabels[page.path.split("/")[1]] ?? page.path,
  }));
  const total = rows.reduce((sum, row) => sum + row.engagementSeconds, 0);
  const slices = foldSlices(rows.map((row) => ({
    label: labels[row.path] ?? `${row.label} (${row.path})`,
    value: row.engagementSeconds,
  })));

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="text-[16px] font-bold">GA4 재방문 페이지별 참여 시간</h2>
        <p className="text-[12px] tabular-nums text-ink-sub">{report.from} ~ {report.to}</p>
      </div>
      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
        <ReportCard title="참여 시간 비중" note={`표시된 ${rows.length}개 페이지 기준`}>
          {total > 0
            ? <Donut slices={slices} unit="초" totalLabel="총 참여 시간" formatValue={formatTime} stacked large />
            : <EmptyState title="이 기간에 집계된 참여 시간이 없어요" />}
        </ReportCard>
        <ReportCard title="페이지별 상세" note="총 참여 시간 상위 10개">
          <div className="admin-scroll">
            <table className="admin-table min-w-[420px]!">
              <thead>
                <tr>
                  <th>페이지</th>
                  <th className="text-right whitespace-nowrap">재방문 사용자</th>
                  <th className="text-right whitespace-nowrap">1인당 평균</th>
                  <th className="text-right whitespace-nowrap">시간 비중</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => {
                  const share = percentOf(row.engagementSeconds, total);
                  return (
                    <tr key={row.path}>
                      <td>
                        <div className="font-medium">{row.label}</div>
                        <div className="max-w-48 truncate text-[12px] text-ink-faint" title={row.path}>{row.path}</div>
                      </td>
                      <td className="text-right whitespace-nowrap tabular-nums">{row.activeUsers.toLocaleString("ko-KR")}명</td>
                      <td className="text-right whitespace-nowrap tabular-nums">{formatTime(row.averageEngagementSeconds)}</td>
                      <td className="text-right font-medium tabular-nums">{share === null ? "—" : `${share}%`}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <p className="border-t border-line px-5 py-3 text-[12px] leading-5 text-ink-sub">
            GA4가 식별한 이전 방문 세션이 있는 사용자 기준이며, 로그인 회원 통계와는 다릅니다.
            화면이 활성 상태였던 시간만 집계합니다.
            {report.limited && " GA4 집계 제한으로 일부 데이터가 생략되거나 추정됐을 수 있어요."}
          </p>
        </ReportCard>
      </div>
    </div>
  );
}

export function ReturningEngagementCard() {
  const { data, isPending, isError, error, refetch } = useReturningEngagement();
  let content;
  if (isPending) {
    content = <Skeleton className="m-5 h-28" />;
  } else if (isError) {
    content = isBackendMissing(error) ? <BackendPending />
      : <ErrorState message="GA4 참여 시간을 불러오지 못했어요." onRetry={() => refetch()} />;
  } else if (data.status === "NOT_CONFIGURED") {
    content = <EmptyState title="GA4가 연결되지 않았어요" description="서버에 GA4 조회를 설정하면 참여 시간이 표시돼요." />;
  } else if (data.status === "UNAVAILABLE") {
    content = <EmptyState title="GA4 참여 시간을 불러오지 못했어요" description="잠시 뒤 다시 열어 보세요. 계속 실패하면 GA4 속성 설정과 조회 권한을 확인해 주세요." />;
  } else if (data.pages.length === 0) {
    content = <EmptyState title={data.limited ? "GA4가 표시할 수 있는 페이지 기록이 없어요" : "이 기간에 표시할 재방문 기록이 없어요"} />;
  } else {
    return <EngagementBreakdown report={data} />;
  }

  return (
    <ReportCard title="GA4 재방문 페이지별 참여 시간"
      note={data ? `${data.from} ~ ${data.to}` : "최근 30일"}>
      {content}
    </ReportCard>
  );
}
