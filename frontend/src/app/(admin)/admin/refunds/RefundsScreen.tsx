"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Notice, Skeleton, Thumb } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useProcessRefund, useRefundRequests, type RefundRequest } from "../_api/adminApi";
import { ReasonSheet } from "../_components/ReasonSheet";

const REASON: Record<string, string> = {
  WRONG_PURCHASE: "실수로 잘못 구매",
  NOT_AS_DESCRIBED: "소개와 내용이 다름",
  CLOSED_PLACES: "폐업한 장소가 많음",
  DUPLICATE: "중복 결제",
  ETC: "기타",
};

export function RefundsScreen() {
  const [status, setStatus] = useState<"PENDING" | "DONE">("PENDING");
  const { data, isPending, isError, error, refetch } = useRefundRequests(status);
  const process = useProcessRefund();
  const toast = useToast();
  const [rejecting, setRejecting] = useState<RefundRequest | null>(null);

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
              {data.map((p) => (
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
                      {p.status === "REFUNDED" && <Badge tone="neutral">환불 완료</Badge>}
                      {p.status === "REFUND_REJECTED" && <Badge tone="danger">거절</Badge>}
                      {p.status === "REFUND_REQUESTED" && (
                        <>
                          <Button size="sm" variant="outline" onClick={() => setRejecting(p)}>
                            거절
                          </Button>
                          <Button
                            size="sm"
                            loading={process.isPending && process.variables?.id === p.id}
                            onClick={() =>
                              process.mutate(
                                { id: p.id, approve: true, rejectReason: "" },
                                { onSuccess: () => toast({ message: `${formatWon(p.amount)} 환불을 승인했어요`, detail: "카드 결제가 취소되고 열람 권한이 회수돼요" }) },
                              )
                            }
                          >
                            승인 · 결제 취소
                          </Button>
                        </>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {process.isError && !rejecting && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(process.error)}</Notice>}

      </div>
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
        onConfirm={(reason) =>
          rejecting &&
          process.mutate(
            { id: rejecting.id, approve: false, rejectReason: reason },
            {
              onSuccess: () => {
                toast({ message: "환불 신청을 거절했어요" });
                setRejecting(null);
              },
            },
          )
        }
      />
    </div>
  );
}
