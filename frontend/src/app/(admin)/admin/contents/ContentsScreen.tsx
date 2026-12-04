"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { visibilityLabel } from "@/shared/config/visibility";
import { cn } from "@/shared/lib/cn";
import { formatDotDate } from "@/shared/lib/date";
import { useDebounced } from "@/shared/lib/useDebounced";
import { formatWon } from "@/shared/lib/money";
import { Switch, Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useAdminContents, useSetContentHidden } from "../_api/adminApi";
import type { AdminContent } from "../_lib/models";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { ReasonSheet } from "../_components/ReasonSheet";
import { useBulkHide } from "../_components/useBulkHide";

/** 게시물 · 컬렉션 숨김 관리. 숨기면 작성자 외에는 볼 수 없어요. */
export function ContentsScreen() {
  const { params, setParam } = useAdminSearch();
  const type = params.get("type") === "COLLECTION" ? "COLLECTION" : "POST";
  const query = params.get("q") ?? "";
  const q = useDebounced(query.trim());
  const { data, isPending, isError, error, refetch } = useAdminContents(type, q);
  const setHidden = useSetContentHidden();
  const toast = useToast();
  const [opened, setOpened] = useState<string | null>(null);
  // 검색어를 입력하는 중에는 이전 결과가 남아 있어 고를 수 없게 함
  const bulk = useBulkHide(
    type === "POST" && q === query.trim() ? (data ?? []).filter((c) => !c.hidden).map((c) => c.id) : [],
    (id, reason) => setHidden.mutateAsync({ id, hidden: true, reason }),
    "게시물",
  );
  const [target, setTarget] = useState<{ content: AdminContent; hidden: boolean } | null>(null);

  return (
    <div>
      <TopBar title="게시물 · 컬렉션" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "POST", label: "게시물" },
            { value: "COLLECTION", label: "컬렉션" },
          ]}
          value={type}
          onChange={(value) => setParam("type", value, "POST")}
        />
      </div>
      <div className="admin-toolbar">
        <SearchInput value={query} onChange={(e) => setParam("q", e.target.value)} disabled={type === "COLLECTION"} placeholder="제목 · 작성자 검색" aria-label="콘텐츠 검색" />
        {type === "POST" && <div className="ml-auto">{bulk.button}</div>}
      </div>
      {type === "COLLECTION" ? (
        <EmptyState title="컬렉션 관리 연동 준비 중이에요" description="컬렉션 서비스가 준비되면 조회와 숨김 관리를 연결할 예정이에요." />
      ) : isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : !data || data.length === 0 ? (
        <EmptyState title="해당하는 콘텐츠가 없어요" />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th className="w-8">{bulk.headCheckbox}</th>
                <th>게시물</th>
                <th>작성자</th>
                <th>공개 범위</th>
                <th>작성일</th>
                <th className="text-right">신고</th>
                <th className="text-right">숨김</th>
              </tr>
            </thead>
            <tbody>
              {data.map((c) => (
                <tr key={c.id} className={cn(c.hidden && "bg-fill")}>
                  <td>{bulk.checkbox(c.id, c.title || "게시물")}</td>
                  <td className="max-w-0 pr-3" style={{ width: "45%" }}>
                    <button type="button" aria-expanded={opened === c.id} onClick={() => setOpened(opened === c.id ? null : c.id)}
                      className="flex w-full min-w-0 items-center gap-3 text-left">
                      <ContentPreview content={c} />
                    </button>
                    {opened === c.id && (
                      <div className="mt-2 space-y-2">
                        {c.imageUrl && <Thumb src={c.imageUrl} alt="" className="size-60" />}
                        <p className="break-words whitespace-pre-wrap text-[13px]">{c.title || "내용 없는 게시물"}</p>
                        {c.link && <Link href={c.link} target="_blank" className="text-[12px] text-primary-deep hover:underline">서비스에서 보기</Link>}
                      </div>
                    )}
                  </td>
                  <td>
                    {c.author ? (
                      <Link href={routes.adminUser(c.author.id)} className="text-primary-deep hover:underline">{c.author.nickname}</Link>
                    ) : "알 수 없음"}
                  </td>
                  <td>{visibilityLabel(c.visibility)}</td>
                  <td className="tabular-nums">{formatDotDate(c.createdAt)}</td>
                  <td className="text-right tabular-nums">
                    {c.reportCount > 0 ? <Badge tone="danger">{c.reportCount}</Badge> : 0}
                  </td>
                  <td>
                    <div className="flex justify-end">
                      <Switch
                        label={`${c.title || "게시물"} 숨김`}
                        hideLabel
                        checked={c.hidden}
                        disabled={setHidden.isPending || bulk.running || q !== query.trim()}
                        onChange={(hidden) => { setHidden.reset(); setTarget({ content: c, hidden }); }}
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      </div>
      {bulk.sheet}
      <ReasonSheet
        open={!!target}
        title={target?.hidden ? "게시물 숨김" : "게시물 복구"}
        description={target?.hidden ? "작성자와 관리자만 조회할 수 있어요. 기존 공개 범위와 반응은 유지해요." : "관리자 숨김을 해제해요. 기존 공개 범위를 그대로 유지해요."}
        placeholder={target?.hidden ? "숨김 사유 (필수)" : "복구 사유 (선택)"}
        required={target?.hidden ?? true}
        confirmLabel={target?.hidden ? "숨김 적용" : "복구"}
        loading={setHidden.isPending}
        error={setHidden.isError ? setHidden.error : null}
        onClose={() => { setTarget(null); setHidden.reset(); }}
        onConfirm={(reason) => target && setHidden.mutate(
          { id: target.content.id, hidden: target.hidden, reason },
          { onSuccess: () => { toast({ message: target.hidden ? "게시물을 숨겼어요" : "게시물을 복구했어요" }); setTarget(null); } },
        )}
      />
    </div>
  );
}

function ContentPreview({ content: c }: { content: AdminContent }) {
  return <>
    <Thumb src={c.imageUrl} alt="" className="size-12" />
    <span className="min-w-0">
      <span className="block truncate text-[14px] font-bold">{c.title || "내용 없는 게시물"}</span>
      <span className="mt-0.5 flex gap-1">
        {c.hidden && <Badge tone="neutral">숨김</Badge>}
        {c.price != null && c.price > 0 && <Badge>{formatWon(c.price)}</Badge>}
      </span>
    </span>
  </>;
}
