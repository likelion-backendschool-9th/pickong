"use client";

import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { useContentPerformance } from "../../_api/operationsApi";
import { SplitBar, SWATCH } from "../../_components/charts";
import { RankList, ReportCard, ReportPage } from "../../_components/Report";
import { downloadCsv } from "../../_lib/csv";
import { numberOf } from "../../_lib/urlParams";
import { useAdminSearch } from "../../_lib/useAdminSearch";

export function PerformanceScreen() {
  const { params, setParam } = useAdminSearch();
  const days = numberOf(params.get("days"), [0, 7, 30, 90], 0);
  const limit = numberOf(params.get("limit"), [10, 100], 10);
  const { data, isPending, isError, error, refetch } = useContentPerformance(days, limit);
  const field = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";

  // 막대 길이를 맞추는 기준(가장 반응이 많은 게시물)
  const topReaction = Math.max(1, ...(data?.feeds.map((f) => f.likes + f.bookmarks + f.comments) ?? [0]));

  return (
    <ReportPage title="콘텐츠 성과" description="공개 게시물 기준이에요. 반응 합계는 좋아요, 저장, 댓글을 더한 값이고, 막대는 그 구성을 보여 줘요.">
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
                <select className={field} aria-label="기간" value={days} onChange={(e) => setParam("days", e.target.value, "0")}>
                  <option value={0}>전체 기간</option>
                  {[7, 30, 90].map((n) => <option key={n} value={n}>최근 {n}일</option>)}
                </select>
                <select className={field} aria-label="표시 개수" value={limit} onChange={(e) => setParam("limit", e.target.value, "10")}>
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
                <ul className="flex gap-4 px-5 py-2.5 text-[12px] text-ink-sub">
                  {["좋아요", "저장", "댓글"].map((label, k) => <li key={label} className="flex items-center gap-1.5"><span className={`size-2.5 rounded-sm ${SWATCH[k]}`} aria-hidden />{label}</li>)}
                </ul>
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th className="w-10">#</th>
                      <th>게시물</th>
                      <th>작성자</th>
                      <th className="text-right">좋아요</th>
                      <th className="text-right">저장</th>
                      <th className="text-right">댓글</th>
                      <th className="w-[22%]">반응 합계</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.feeds.map((f, i) => (
                      <tr key={f.id}>
                        <td className="text-ink-faint tabular-nums">{i + 1}</td>
                        <td className="max-w-md">
                          <Link href={routes.post(f.id)} target="_blank" className="flex items-center gap-3">
                            <Thumb src={f.imageUrl} alt="" className="size-10" />
                            <span className="truncate">{f.title || "(본문 없음)"}</span>
                          </Link>
                        </td>
                        <td>@{f.authorUsername}</td>
                        <td className="text-right tabular-nums">{f.likes.toLocaleString()}</td>
                        <td className="text-right tabular-nums">{f.bookmarks.toLocaleString()}</td>
                        <td className="text-right tabular-nums">{f.comments.toLocaleString()}</td>
                        <td>
                          <div className="flex items-center gap-2">
                            <div className="flex-1" style={{ width: `${((f.likes + f.bookmarks + f.comments) / topReaction) * 100}%`, maxWidth: "100%" }}><SplitBar total={f.likes + f.bookmarks + f.comments} parts={[{ label: "좋아요", value: f.likes }, { label: "저장", value: f.bookmarks }, { label: "댓글", value: f.comments }]} /></div>
                            <b className="w-9 text-right tabular-nums">{(f.likes + f.bookmarks + f.comments).toLocaleString()}</b>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </ReportCard>
          <div className="grid gap-4 lg:grid-cols-3">
            <ReportCard title="많이 저장한 장소">
              <RankList unit="명" rows={data.places.map((p) => ({ name: p.region ? `${p.name} (${p.region})` : p.name, count: p.saves, imageUrl: p.imageUrl }))} />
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
