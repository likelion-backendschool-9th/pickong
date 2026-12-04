"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { errorMessage } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { routes } from "@/shared/config/routes";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { RankList, ReportCard, ReportPage } from "../../_components/Report";

interface ContentPerformance {
  feeds: { id: string; title: string; authorUsername: string; likes: number; bookmarks: number; comments: number }[];
  places: { name: string; region: string | null; saves: number }[];
  regions: { name: string; count: number }[];
  authors: { name: string; count: number }[];
}

export function PerformanceScreen() {
  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ["admin", "stats", "contents"],
    queryFn: () => http.get<ContentPerformance>("/admin/stats/contents"),
    retry: false,
  });

  return (
    <ReportPage title="콘텐츠 성과">
      {isPending ? (
        <Skeleton className="h-64" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <ReportCard title="반응 많은 게시물" note="좋아요 + 저장 + 댓글, 공개 게시물 상위 10개">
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
