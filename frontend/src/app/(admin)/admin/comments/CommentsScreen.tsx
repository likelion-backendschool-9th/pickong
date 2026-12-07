"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { useAdminComments, useSetCommentHidden, type AdminComment } from "../_api/operationsApi";
import { ReasonSheet } from "../_components/ReasonSheet";
import { useBulkHide } from "../_components/useBulkHide";
import { oneOf, pageOf, pageParam } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";

const FILTERS = [
  { value: "ALL", label: "전체" },
  { value: "REPORTED", label: "신고됨" },
  { value: "HIDDEN", label: "숨김" },
] as const;

export function CommentsScreen() {
  const { params, setParam, setParams } = useAdminSearch();
  const query = params.get("q") ?? "";
  const filter = oneOf(params.get("filter"), FILTERS.map((f) => f.value), "ALL");
  const page = pageOf(params.get("page"));
  const resetPage = { name: "page", value: "1", defaultValue: "1" } as const;
  const setQuery = (value: string) => setParams([{ name: "q", value }, resetPage]);
  const setFilter = (value: (typeof FILTERS)[number]["value"]) => setParams([{ name: "filter", value, defaultValue: "ALL" }, resetPage]);
  const setPage = (next: number) => setParam("page", pageParam(next), "1");
  const [target, setTarget] = useState<AdminComment | null>(null);
  const toast = useToast();
  const { data, isPending, isError, error, refetch } = useAdminComments(query.trim(), filter, page);
  const change = useSetCommentHidden();
  const [opened, setOpened] = useState<number | null>(null);
  const bulk = useBulkHide(
    (data?.items ?? []).filter((c) => !c.hidden).map((c) => c.id),
    (id, reason) => change.mutateAsync({ id, hidden: true, reason }),
    "댓글",
  );

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">댓글 관리</h1>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="admin-toolbar">
          <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="내용 · 작성자 검색" aria-label="댓글 검색" />
          <div className="flex gap-1.5">
            {FILTERS.map(({ value, label }) => (
              <Chip key={value} selected={filter === value} onClick={() => setFilter(value)}>{label}</Chip>
            ))}
          </div>
          <div className="ml-auto">{bulk.button}</div>
        </div>

        {isPending ? (
          <Skeleton className="m-5 h-48" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : data.items.length === 0 ? (
          <EmptyState title="해당하는 댓글이 없어요" />
        ) : (
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th className="w-8">{bulk.headCheckbox}</th>
                  <th>내용</th>
                  <th>작성자</th>
                  <th>작성일</th>
                  <th className="text-right">신고</th>
                  <th className="text-right">작업</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((c) => (
                  <tr key={c.id} className={cn(c.hidden && "bg-fill")}>
                    <td>{bulk.checkbox(c.id, `${c.authorName} 댓글`)}</td>
                    <td className="max-w-md break-all">
                      <button type="button" aria-expanded={opened === c.id} onClick={() => setOpened(opened === c.id ? null : c.id)}
                        className={cn("block text-left", opened !== c.id && "line-clamp-2")}>
                        {c.reply && <span className="mr-1 text-ink-faint">답글</span>}
                        {c.content}
                      </button>
                      {opened === c.id && (
                        <Link href={routes.postComment(c.feedId, String(c.id))} target="_blank" className="mt-1 block text-[12px] text-primary-deep hover:underline">원문 게시물에서 보기</Link>
                      )}
                      {c.hidden && <Badge tone="warning">숨김</Badge>}
                    </td>
                    <td>
                      <Link href={`${routes.adminUsers()}?q=${encodeURIComponent(c.authorUsername)}`} className="block font-bold text-primary-deep hover:underline">{c.authorName}</Link>
                      <span className="block text-ink-faint">@{c.authorUsername}</span>
                    </td>
                    <td className="whitespace-nowrap tabular-nums">{formatDotDate(c.createdAt)}</td>
                    <td className={cn("text-right tabular-nums", c.reportCount > 0 && "font-bold text-danger")}>{c.reportCount}</td>
                    <td className="text-right">
                      <Button size="sm" variant="outline" disabled={change.isPending || bulk.running}
                        aria-label={`${c.authorName} 댓글 ${c.hidden ? "다시 보이기" : "숨기기"}`}
                        onClick={() => { change.reset(); setTarget(c); }}>
                        {c.hidden ? "해제" : "숨김"}
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <div className="flex items-center justify-end gap-3 border-t border-line px-5 py-3 text-[13px]">
          <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
          <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setPage(page - 1)}>이전</Button>
          <Button size="sm" variant="outline" disabled={!data?.hasNext} onClick={() => setPage(page + 1)}>다음</Button>
        </div>
      </div>

      {bulk.sheet}
      <ReasonSheet
        open={!!target}
        title={target?.hidden ? "댓글 다시 보이기" : "댓글 숨기기"}
        description={target?.content}
        placeholder={target?.hidden ? "해제 사유 (선택)" : "숨기는 사유"}
        required={!target?.hidden}
        confirmLabel={target?.hidden ? "해제" : "숨기기"}
        danger={!target?.hidden}
        loading={change.isPending}
        error={change.isError ? change.error : null}
        onClose={() => { setTarget(null); change.reset(); }}
        onConfirm={(reason) => target && change.mutate(
          { id: target.id, hidden: !target.hidden, reason },
          { onSuccess: () => { toast({ message: target.hidden ? "댓글을 다시 보이게 했어요" : "댓글을 숨겼어요" }); setTarget(null); } },
        )}
      />
    </div>
  );
}
