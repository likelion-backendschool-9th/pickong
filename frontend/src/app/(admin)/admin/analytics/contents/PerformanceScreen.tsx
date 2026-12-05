"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useContentPerformance } from "../../_api/operationsApi";
import { RankList, ReportCard, ReportPage } from "../../_components/Report";
import { downloadCsv } from "../../_lib/csv";

export function PerformanceScreen() {
  const [days, setDays] = useState(0);
  const [limit, setLimit] = useState(10);
  const { data, isPending, isError, error, refetch } = useContentPerformance(days, limit);
  const field = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";

  return (
    <ReportPage title="콘텐츠 성과">
      {isPending ? (
        <Skeleton className="h-64" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <div className="flex flex-wrap items-center gap-2">
            {/* 서버가 기간과 개수를 지원할 때만 보임. 지원하지 않는데 고를 수 있으면 전체 기간 값을 기간 값으로 읽게 됨 */}
            {data.applied && (
              <>
                <select className={field} aria-label="기간" value={days} onChange={(e) => setDays(Number(e.target.value))}>
                  <option value={0}>전체 기간</option>
                  {[7, 30, 90].map((n) => <option key={n} value={n}>최근 {n}일</option>)}
                </select>
                <select className={field} aria-label="표시 개수" value={limit} onChange={(e) => setLimit(Number(e.target.value))}>
                  <option value={10}>상위 10개</option>
                  <option value={100}>상위 100개</option>
                </select>
              </>
            )}
            <Button size="sm" variant="outline" className="ml-auto" disabled={data.feeds.length === 0}
              onClick={() => downloadCsv("게시물성과", ["순위", "게시물", "작성자", "좋아요", "저장", "댓글"],
                data.feeds.map((f, i) => [i + 1, f.title, f.authorUsername, f.likes, f.bookmarks, f.comments]))}>
              게시물 CSV
            </Button>
            <Button size="sm" variant="outline" onClick={() => downloadCsv("장소_지역_회원", ["구분", "이름", "수"], [
              ...data.places.map((p) => ["저장한 장소", p.region ? `${p.name} (${p.region})` : p.name, p.saves]),
              ...data.regions.map((r) => ["게시물 지역", r.name, r.count]),
              ...data.authors.map((a) => ["올린 회원", a.name, a.count]),
            ])}>
              순위 CSV
            </Button>
          </div>
          <ReportCard title="반응 많은 게시물" note={`좋아요 + 저장 + 댓글, 공개 게시물 상위 ${data.applied?.limit ?? 10}개`}>
            {data.feeds.length === 0 ? (
              <EmptyState title="아직 데이터가 없어요" />
            ) : (
              <div className="admin-scroll">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>게시물</th>
                      <th>작성자</th>
                      <th className="text-right">좋아요</th>
                      <th className="text-right">저장</th>
                      <th className="text-right">댓글</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.feeds.map((f) => (
                      <tr key={f.id}>
                        <td className="max-w-md truncate">
                          <Link href={routes.post(f.id)} target="_blank">{f.title || "(본문 없음)"}</Link>
                        </td>
                        <td>@{f.authorUsername}</td>
                        <td className="text-right tabular-nums">{f.likes.toLocaleString()}</td>
                        <td className="text-right tabular-nums">{f.bookmarks.toLocaleString()}</td>
                        <td className="text-right tabular-nums">{f.comments.toLocaleString()}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </ReportCard>
          <div className="grid gap-4 lg:grid-cols-3">
            <ReportCard title="많이 저장한 장소">
              <RankList unit="명" rows={data.places.map((p) => ({ name: p.region ? `${p.name} (${p.region})` : p.name, count: p.saves }))} />
            </ReportCard>
            <ReportCard title="게시물 많은 지역">
              <RankList unit="개" rows={data.regions} />
            </ReportCard>
            <ReportCard title="많이 올린 회원">
              <RankList unit="개" rows={data.authors.map((a) => ({ name: `@${a.name}`, count: a.count }))} />
            </ReportCard>
          </div>
        </>
      )}
    </ReportPage>
  );
}
