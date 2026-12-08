"use client";

import { ExternalLink } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatRelative } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Chip, Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useReports, useResolveReport, type Report, type ReportAction } from "../_api/adminApi";
import type { SanctionType } from "../_lib/models";
import { ReasonSheet } from "../_components/ReasonSheet";
import { useAdminSession } from "../_lib/adminSession";
import { REPORT_ACTION, REPORT_TARGET, reportReasonLabel, reportVisibilityLabel, sanctionTypesFor } from "../_lib/labels";
import { ReportChangeNote } from "./_components/ReportChangeNote";
import { arrangeReports, sameTargetCounts, type ReportListFilter } from "./_lib/reportList";

export function ReportsScreen() {
  const [status, setStatus] = useState<Report["status"]>("PENDING");
  const { data, isPending, isError, error, refetch } = useReports(status);
  const resolve = useResolveReport();
  const toast = useToast();
  const [target, setTarget] = useState<{ report: Report; action: ReportAction } | null>(null);
  const [sanctionType, setSanctionType] = useState<SanctionType>("WARNING");
  const role = useAdminSession()?.role;
  const [filter, setFilter] = useState<ReportListFilter>({ targetType: "", reason: "", order: "newest" });
  const all = data ?? [];
  const shown = arrangeReports(all, filter);
  const sameTarget = sameTargetCounts(all);
  // 탭을 바꾸거나 처리해서 그 사유의 신고가 없어져도 고른 값은 선택 칸에 남김
  const reasons = [...new Set([...all.map((r) => r.reason), ...(filter.reason ? [filter.reason as Report["reason"]] : [])])];
  const field = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";

  return (
    <div>
      <TopBar title="신고 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "PENDING", label: "대기" },
            { value: "RESOLVED", label: "처리 완료" },
          ]}
          value={status}
          onChange={setStatus}
        />
      </div>
      <div className="admin-toolbar">
        <select className={field} aria-label="신고 대상" value={filter.targetType} onChange={(e) => setFilter({ ...filter, targetType: e.target.value })}>
          <option value="">모든 대상</option>
          {Object.entries(REPORT_TARGET).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
        <select className={field} aria-label="신고 사유" value={filter.reason} onChange={(e) => setFilter({ ...filter, reason: e.target.value })}>
          <option value="">모든 사유</option>
          {reasons.map((value) => <option key={value} value={value}>{reportReasonLabel(value)}</option>)}
        </select>
        <select className={field} aria-label="정렬" value={filter.order} onChange={(e) => setFilter({ ...filter, order: e.target.value as ReportListFilter["order"] })}>
          <option value="newest">최신순</option>
          <option value="oldest">오래된 순</option>
          <option value="most">신고 많은 대상 순</option>
        </select>
        {data && <p className="ml-auto text-[12px] text-ink-faint tabular-nums">{shown.length} / {all.length}건</p>}
      </div>
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title={status === "PENDING" ? "처리할 신고가 없어요" : "처리한 신고가 없어요"} />
      ) : shown.length === 0 ? (
        <EmptyState title="조건에 맞는 신고가 없어요" />
      ) : (
        <ul className="divide-y divide-line">
          {shown.map((r) => (
            <li key={r.id} className="px-5 py-4">
              <div className="flex items-center gap-1.5">
                <Badge tone="neutral">{REPORT_TARGET[r.targetType]}</Badge>
                <Badge tone="danger">{reportReasonLabel(r.reason)}</Badge>
                {reportVisibilityLabel(r.target.visibility) && (
                  <Badge tone={r.target.visibility === "HIDDEN" ? "warning" : "neutral"}>
                    {reportVisibilityLabel(r.target.visibility)}
                  </Badge>
                )}
                {sameTarget(r) > 1 && <Badge tone="warning">같은 대상 {sameTarget(r)}건</Badge>}
                <span className="ml-auto text-[11px] text-ink-faint">{formatRelative(r.createdAt)}</span>
              </div>
              <div className="mt-3 flex gap-3">
                {r.target.imageUrl && <Thumb src={r.target.imageUrl} alt="" className="size-14" />}
                <div className="min-w-0 flex-1">
                  <p className="line-clamp-2 break-words text-[14px] font-bold">{r.target.text}</p>
                  <ReportChangeNote report={r} />
                  <p className="mt-0.5 text-[12px] text-ink-sub">
                    작성자{" "}
                    {r.reportedUser ? (
                      <Link href={routes.adminUser(r.reportedUser.id)} className="text-primary-deep hover:underline">{r.reportedUser.nickname}</Link>
                    ) : "알 수 없음"}{" "}
                    · 신고자 {r.reporter?.nickname ?? "알 수 없음"}
                  </p>
                </div>
                {r.target.link && (
                  <Link href={r.target.link} target="_blank" aria-label="신고 대상 열기" className="shrink-0 text-ink-faint">
                    <ExternalLink size={16} />
                  </Link>
                )}
              </div>
              {/* 신고 증거 사진 (#362): 신고 당시 게시물 사진. 작성자가 지워도 처리 전까지 볼 수 있음 */}
              {r.target.images.length > 0 && (
                <div className="mt-2">
                  <p className="text-[11px] text-ink-faint">신고 당시 사진 {r.target.images.length}장 · 사진 교체는 변경 감지에 포함되지 않아요</p>
                  <div className="mt-1 flex gap-1.5 overflow-x-auto">
                    {r.target.images.map(({ url, order }) => (
                      <a key={url} href={url} target="_blank" rel="noreferrer" aria-label={`신고 당시 사진 ${order} 크게 보기`} className="shrink-0">
                        <Thumb src={url} alt={`신고 당시 사진 ${order}`} className="size-16" />
                        <span className="mt-0.5 block text-center text-[11px] text-ink-faint">사진 {order}</span>
                      </a>
                    ))}
                  </div>
                </div>
              )}
              {r.detail && <p className="mt-2 rounded-lg bg-fill px-3 py-2 text-[13px] text-ink-sub">“{r.detail}”</p>}

              {r.status === "PENDING" ? (
                <div className="mt-3 flex justify-end gap-1.5 [&>button]:min-w-20">
                  <Button size="sm" variant="outline" disabled={resolve.isPending} onClick={() => { resolve.reset(); setTarget({ report: r, action: "DISMISS" }); }}>
                    기각
                  </Button>
                  <Button size="sm" variant="secondary" disabled={resolve.isPending || r.targetType === "USER" || r.targetType === "COLLECTION" || r.target.visibility === "DELETED" || r.target.visibility === "UNAVAILABLE"} onClick={() => { resolve.reset(); setTarget({ report: r, action: "HIDE_CONTENT" }); }}>
                    숨김
                  </Button>
                  <Button size="sm" variant="danger" disabled={resolve.isPending || r.targetType === "COLLECTION"} onClick={() => { resolve.reset(); setSanctionType("WARNING"); setTarget({ report: r, action: "SANCTION_USER" }); }}>
                    제재
                  </Button>
                </div>
              ) : (
                r.resolution && (
                  <p className="mt-3 text-[12px] text-ink-sub">
                    <b className="text-ink">{REPORT_ACTION[r.resolution.action]}</b>
                    {r.resolution.memo && ` · ${r.resolution.memo}`} · {formatRelative(r.resolution.resolvedAt)}
                  </p>
                )
              )}
            </li>
          ))}
        </ul>
      )}

      </div>
      <ReasonSheet
        open={!!target}
        title={target ? `신고 ${REPORT_ACTION[target.action]}` : ""}
        description={
          target?.action === "DISMISS"
            ? "문제가 없다고 판단해 이 신고만 닫아요."
            : target?.action === "HIDE_CONTENT"
              ? "콘텐츠를 일반 사용자에게 숨겨요. 작성자와 관리자는 조회할 수 있어요."
              : `${target?.report.reportedUser?.nickname ?? "작성자"}님에게 제재를 적용해요.`
        }
        placeholder={target?.action === "DISMISS" ? "처리 메모 (선택)" : "처리 사유 (필수)"}
        required={target?.action !== "DISMISS"}
        confirmLabel={target ? REPORT_ACTION[target.action] : ""}
        danger={target?.action === "SANCTION_USER"}
        loading={resolve.isPending}
        error={resolve.isError ? resolve.error : null}
        onClose={() => {
          setTarget(null);
          resolve.reset();
        }}
        onConfirm={(memo) =>
          target &&
          resolve.mutate(
            { id: target.report.id, action: target.action, memo, sanctionType: target.action === "SANCTION_USER" ? sanctionType : undefined },
            {
              onSuccess: () => {
                toast({ message: `신고를 ${REPORT_ACTION[target.action]} 처리했어요` });
                setTarget(null);
              },
              onError: (error) => {
                if (!(error instanceof ApiError) || error.code !== "ALREADY_RESOLVED") return;
                toast({ message: "다른 관리자가 이미 처리한 신고예요." });
                setTarget(null);
                resolve.reset();
              },
            },
          )
        }
      >
        {target?.action === "SANCTION_USER" && (
          <div className="mb-3 flex flex-wrap gap-2">
            {sanctionTypesFor(role).map((t) => (
              <Chip key={t.value} selected={sanctionType === t.value} onClick={() => setSanctionType(t.value)}>
                {t.label}
              </Chip>
            ))}
          </div>
        )}
      </ReasonSheet>
    </div>
  );
}
