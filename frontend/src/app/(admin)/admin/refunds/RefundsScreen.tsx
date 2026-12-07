"use client";

import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Notice, Skeleton, Thumb } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useProcessRefund, useRefundRequests, type RefundRequest } from "../_api/adminApi";
import { ConfirmSheet } from "../_components/ConfirmSheet";
import { ReasonSheet } from "../_components/ReasonSheet";
import { downloadCsv } from "../_lib/csv";
import { oneOf } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { RefundDetailSheet } from "./_components/RefundDetailSheet";
import { BLOCK_LABEL, REASON, refundReviewable, refundStatusLabel } from "./_lib/labels";

export function RefundsScreen() {
  const { params, setParam } = useAdminSearch();
  const status = oneOf(params.get("status"), ["PENDING", "DONE"] as const, "PENDING");
  const setStatus = (value: "PENDING" | "DONE") => setParam("status", value, "PENDING");
  const { data, isPending, isError, error, refetch } = useRefundRequests(status);
  const process = useProcessRefund();
  const toast = useToast();
  const [rejecting, setRejecting] = useState<RefundRequest | null>(null);
  const [approving, setApproving] = useState<RefundRequest | null>(null);
  const query = params.get("q") ?? "";
  const setQuery = (value: string) => setParam("q", value);
  const [detail, setDetail] = useState<RefundRequest | null>(null);
  const submitting = useRef(false);
  const selectedDetail = data?.find((item) => item.id === detail?.id) ?? detail;
  const review = async (item: RefundRequest, approve: boolean, reason: string) => {
    const current = data?.find((row) => row.id === item.id);
    if (submitting.current || !current || !refundReviewable(current) || (approve && !!current.blockedReason)) return;
    const rejectReason = reason.trim();
    if (!approve && (!rejectReason || rejectReason.length > 300)) {
      toast({ message: "거절 사유를 300자 이내로 입력해 주세요" });
      return;
    }
    submitting.current = true;
    try {
      const result = await process.mutateAsync({ id: item.id, approve, rejectReason });
      const label = refundStatusLabel(result);
      toast({ message: result.status === "REFUNDED" ? `${formatWon(result.amount)} 환불이 완료됐어요` : label });
      setDetail((previous) => previous?.id === result.id ? result : previous);
      setApproving(null);
      setRejecting(null);
    } catch {
      // 현재 입력을 유지하고 처리 오류를 시트에 표시합니다.
    } finally {
      submitting.current = false;
    }
  };
  const keyword = query.trim().toLowerCase();
  const rows = (data ?? []).filter((p) => !keyword
    || [p.buyer?.nickname, p.buyer?.username, p.collection?.title, p.collection?.ownerNickname].join(" ").toLowerCase().includes(keyword));
  const total = rows.reduce((sum, p) => sum + p.amount, 0);
  const exportRows = () =>
    downloadCsv("환불", ["번호", "컬렉션", "구매자", "판매자", "금액", "구매일", "사유", "상세", "신청일", "처리일", "상태", "거절 사유", "첫 열람", "승인 불가 이유", "처리자"],
      rows.map((p) => [p.id, p.collection?.title, p.buyer?.username, p.collection?.ownerNickname, p.amount, formatDotDate(p.purchasedAt),
        p.refund && (REASON[p.refund.reason] ?? p.refund.reason), p.refund?.detail, p.refund && formatDotDate(p.refund.requestedAt),
        p.refund?.processedAt && formatDotDate(p.refund.processedAt),
        refundStatusLabel(p), p.refund?.rejectReason, p.viewedAt && formatDotDate(p.viewedAt),
        p.blockedReason && BLOCK_LABEL[p.blockedReason], p.processedBy]));


  return (
    <div>
      <TopBar title="환불 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "PENDING", label: "대기" },
            { value: "DONE", label: "처리 완료" },
          ]}
          value={status}
          onChange={setStatus}
        />
      </div>
      <div className="admin-toolbar">
        <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="구매자, 컬렉션, 판매자 검색" aria-label="환불 검색" />
        <p className="ml-auto text-[13px] text-ink-sub tabular-nums">{rows.length}건, {formatWon(total)}</p>
        <Button size="sm" variant="outline" disabled={rows.length === 0} onClick={exportRows}>CSV 내려받기</Button>
      </div>
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title={status === "PENDING" ? "처리할 환불 신청이 없어요" : "처리한 환불이 없어요"} />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>컬렉션</th>
                <th>구매자 / 판매자</th>
                <th>구매일 / 수단</th>
                <th>환불 사유</th>
                <th className="text-right">금액</th>
                <th className="text-right">상태 / 처리</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((p) => (
                <tr key={p.id}>
                  <td>
                    <div className="flex items-center gap-3">
                      <Thumb src={p.collection?.coverImageUrl ?? null} alt="" className="size-10" />
                      <span className="font-bold">{p.collection?.title ?? "삭제된 컬렉션"}</span>
                    </div>
                  </td>
                  <td>
                    {p.buyer?.nickname ?? "알 수 없음"}
                    <span className="block text-ink-faint">{p.collection?.ownerNickname}</span>
                  </td>
                  <td className="tabular-nums">
                    {formatDotDate(p.purchasedAt)}
                    <span className="block text-ink-faint">{p.method === "CARD" ? p.card?.company : "테스트 결제"}</span>
                  </td>
                  <td>
                    {p.refund && (
                      <>
                        <p className="font-bold">{REASON[p.refund.reason] ?? p.refund.reason}</p>
                        {p.refund.detail && <p className="text-ink-sub">“{p.refund.detail}”</p>}
                        <p className="text-[11px] text-ink-faint">{formatDotDate(p.refund.requestedAt)} 신청</p>
                        {p.refund.rejectReason && <p className="text-danger">거절 사유: {p.refund.rejectReason}</p>}
                      </>
                    )}
                  </td>
                  <td className="text-right font-bold tabular-nums">{formatWon(p.amount)}</td>
                  <td>
                    <div className="flex justify-end gap-1.5">
                      <Button size="sm" variant="outline" onClick={() => setDetail(p)}>상세</Button>
                      {p.status === "REFUNDED" && <Badge tone="neutral">환불 완료</Badge>}
                      {p.status === "REFUND_REJECTED" && <Badge tone="danger">거절</Badge>}
                      {p.status === "REFUND_REQUESTED" && !refundReviewable(p) && <Badge tone="warning">{refundStatusLabel(p)}</Badge>}
                      {refundReviewable(p) && (
                        <>
                          <Button size="sm" variant="outline" disabled={process.isPending} onClick={() => { process.reset(); setRejecting(p); }}>
                            거절
                          </Button>
                          <Button size="sm" disabled={process.isPending || !!p.blockedReason} onClick={() => { process.reset(); setApproving(p); }}>
                            승인 · 결제 취소
                          </Button>
                        </>
                      )}
                    </div>
                    {refundReviewable(p) && (
                      <p className={`mt-1 text-right text-[12px] ${p.blockedReason ? "text-danger" : "text-ink-faint"}`}>
                        {p.blockedReason ? `승인 불가: ${BLOCK_LABEL[p.blockedReason]}` : "승인 가능"}
                      </p>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {process.isError && !rejecting && !approving && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(process.error)}</Notice>}

      </div>
      {selectedDetail && <RefundDetailSheet refund={selectedDetail} onClose={() => setDetail(null)} />}
      {approving && (
        <ConfirmSheet title="환불 승인" confirmLabel="승인하고 결제 취소" loading={process.isPending} error={process.isError ? process.error : null}
          rows={[["컬렉션", approving.collection?.title ?? "삭제된 컬렉션"], ["구매자", approving.buyer?.nickname ?? "알 수 없음"], ["환불 금액", formatWon(approving.amount)]]}
          note="카드 결제가 취소되고 열람 권한이 회수돼요. 되돌릴 수 없어요."
          onClose={() => { setApproving(null); process.reset(); }}
          onConfirm={() => void review(approving, true, "")}
        />
      )}
      <ReasonSheet
        open={!!rejecting}
        title="환불 거절"
        description="구매자에게 거절 사유가 안내돼요."
        placeholder="거절 사유 (예: 장소 목록을 모두 열람해 환불 대상이 아니에요)"
        confirmLabel="거절"
        danger
        loading={process.isPending}
        error={process.isError ? process.error : null}
        onClose={() => {
          setRejecting(null);
          process.reset();
        }}
        onConfirm={(reason) => { if (rejecting) void review(rejecting, false, reason); }}
      />
    </div>
  );
}
