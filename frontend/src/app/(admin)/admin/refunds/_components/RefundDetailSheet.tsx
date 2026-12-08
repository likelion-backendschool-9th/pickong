"use client";

import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Notice } from "@/shared/ui/display";
import type { RefundRequest } from "../../_api/adminApi";
import { BLOCK_LABEL, REASON, refundStatusLabel } from "../_lib/labels";

const time = (iso: string | null) => (iso ? new Date(iso).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" }) : null);

/** 환불 한 건의 판정 근거와 처리 기록 */
export function RefundDetailSheet({ refund: p, onClose }: { refund: RefundRequest; onClose: () => void }) {
  const rows: [string, string][] = [
    ["컬렉션", p.collection?.title ?? "삭제된 컬렉션"],
    ["구매자 / 판매자", `${p.buyer?.nickname ?? "알 수 없음"} / ${p.collection?.ownerNickname ?? "알 수 없음"}`],
    ["결제 금액", formatWon(p.amount)],
    ["결제 수단", p.method === "CARD" ? `${p.card?.company ?? "카드"} ${p.card?.installment ? `${p.card.installment}개월` : "일시불"}` : "테스트 결제"],
    ["구매 시각", time(p.purchasedAt)!],
    ["신청 기한", formatDotDate(p.refundDeadline)],
    ["첫 열람", time(p.viewedAt) ?? "열람하지 않음"],
    ["정산", p.settlementId ?? "포함 안 됨"],
    ["환불 신청", p.refund ? `${time(p.refund.requestedAt)}, ${REASON[p.refund.reason] ?? p.refund.reason}` : "-"],
    ["처리", p.refund?.processedAt ? `${time(p.refund.processedAt)}, ${p.processedBy ?? "-"}, ${refundStatusLabel(p)}` : "대기 중"],
  ];

  return (
    <BottomSheet open onClose={onClose} title="환불 상세" className="lg:max-w-[560px]">
      {p.blockedReason && <Notice tone="danger" className="mb-3">{BLOCK_LABEL[p.blockedReason]}. 승인할 수 없어요.</Notice>}
      <dl className="grid grid-cols-[110px_1fr] gap-y-2 text-[13px]">
        {rows.map(([name, value]) => (
          <div key={name} className="contents">
            <dt className="text-ink-faint">{name}</dt>
            <dd className="break-words">{value}</dd>
          </div>
        ))}
      </dl>
      {p.refund?.detail && <p className="mt-3 text-[13px] text-ink-sub">“{p.refund.detail}”</p>}
      {p.refund?.rejectReason && <p className="mt-2 text-[13px] text-danger">거절 사유: {p.refund.rejectReason}</p>}
    </BottomSheet>
  );
}
