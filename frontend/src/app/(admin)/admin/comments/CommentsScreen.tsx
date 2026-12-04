"use client";

import Link from "next/link";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { http } from "@/shared/api/http";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { ReasonSheet } from "../_components/ReasonSheet";

interface AdminComment {
  id: number;
  feedId: string;
  content: string;
  authorUsername: string;
  authorName: string;
  reply: boolean;
  hidden: boolean;
  reportCount: number;
  createdAt: string;
}

const FILTERS = [
  { value: "ALL", label: "전체" },
  { value: "REPORTED", label: "신고됨" },
  { value: "HIDDEN", label: "숨김" },
] as const;

export function CommentsScreen() {
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<(typeof FILTERS)[number]["value"]>("ALL");
  const [page, setPage] = useState(0);
  const [target, setTarget] = useState<AdminComment | null>(null);
  const client = useQueryClient();
  const toast = useToast();
  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: ["admin", "comments", query.trim(), filter, page],
    queryFn: () => {
      const params = new URLSearchParams({ q: query.trim(), filter, page: String(page) });
      return http.get<{ items: AdminComment[]; hasNext: boolean }>(`/admin/comments?${params}`);
    },
    placeholderData: keepPreviousData,
    retry: false,
  });
  const change = useMutation({
    mutationFn: ({ id, hidden, reason }: { id: number; hidden: boolean; reason: string }) =>
      http.patch<void>(`/admin/comments/${id}`, { hidden, reason: reason || null }),
    onSuccess: (_, { hidden }) => {
      toast({ message: hidden ? "댓글을 숨겼어요" : "댓글을 다시 보이게 했어요" });
      setTarget(null);
      return client.invalidateQueries({ queryKey: ["admin", "comments"] });
    },
  });

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">댓글 관리</h1>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="admin-toolbar">
          <SearchInput value={query} onChange={(e) => { setQuery(e.target.value); setPage(0); }} placeholder="내용 · 작성자 검색" aria-label="댓글 검색" />
          <div className="flex gap-1.5">
            {FILTERS.map(({ value, label }) => (
              <Chip key={value} selected={filter === value} onClick={() => { setFilter(value); setPage(0); }}>{label}</Chip>
            ))}
          </div>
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
                    <td className="max-w-md break-all">
                      <Link href={routes.postComment(c.feedId, String(c.id))} target="_blank" className="line-clamp-2">
                        {c.reply && <span className="mr-1 text-ink-faint">답글</span>}
                        {c.content}
                      </Link>
                      {c.hidden && <Badge tone="warning">숨김</Badge>}
                    </td>
                    <td>
                      <span className="block font-bold">{c.authorName}</span>
                      <span className="block text-ink-faint">@{c.authorUsername}</span>
                    </td>
                    <td className="whitespace-nowrap tabular-nums">{formatDotDate(c.createdAt)}</td>
                    <td className={cn("text-right tabular-nums", c.reportCount > 0 && "font-bold text-danger")}>{c.reportCount}</td>
                    <td className="text-right">
                      <Button size="sm" variant="outline" disabled={change.isPending}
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
        onConfirm={(reason) => target && change.mutate({ id: target.id, hidden: !target.hidden, reason })}
      />
    </div>
  );
}
