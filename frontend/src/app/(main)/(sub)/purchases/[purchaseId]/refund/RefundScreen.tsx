"use client";

import { useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { RadioMark } from "@/shared/ui/controls";
import { ErrorState, Notice, Skeleton, Thumb } from "@/shared/ui/display";
import { Field, Textarea } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { isRefundBlocked, usePurchase, usePurchaseRefund, useRequestRefund } from "../../_api/purchaseApi";
import { REFUND_REASONS, refundDaysLeft } from "../../_lib/refund";

export function RefundScreen({ purchaseId }: { purchaseId: string }) {
  const purchase = usePurchase(purchaseId);
  const { data: p, isPending, isError, error } = usePurchaseRefund(purchaseId);
  const refund = useRequestRefund(purchaseId);
  const router = useRouter();
  const toast = useToast();
  const [reason, setReason] = useState("");
  const [detail, setDetail] = useState("");
  const submitting = useRef(false);

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;

  const eligibility = p;
  if (!eligibility?.refundable) {
    return (
      <Screen>
        <TopBar title="환불 신청" backHref={routes.purchases()} />
        <ErrorState message={!eligibility ? "환불 가능 여부를 확인할 수 없어요."
          : eligibility.status === "REFUND_REJECTED" ? eligibility.refund?.rejectReason ?? "환불 신청이 거절됐어요."
          : eligibility.status !== "PAID" ? "이미 환불을 신청한 구매예요."
            : p.firstViewedAt ? "장소 목록을 연 구매는 환불할 수 없어요."
              : eligibility?.settled ? "정산이 끝난 구매는 환불할 수 없어요."
                : "구매 후 7일이 지나 환불을 신청할 수 없어요."} />
      </Screen>
    );
  }

  const needDetail = reason === "ETC" || reason === "NOT_AS_DESCRIBED";
  const ready = !!reason && (!needDetail || !!detail.trim());

  return (
    <Screen>
      <TopBar title="환불 신청" backHref={routes.purchases()} />
      <div className="px-5 pt-2 pb-6">
        {(eligibility.collection || purchase.data?.title) && (
          <div className="flex gap-3 rounded-card bg-fill p-3">
            <Thumb src={eligibility.collection?.coverImageUrl ?? null} alt="" className="size-14" />
            <div className="min-w-0 flex-1">
              <p className="truncate text-[15px] font-bold">{eligibility.collection?.title ?? purchase.data?.title}</p>
              <p className="mt-0.5 text-[12px] text-ink-sub">
                {formatDotDate(p.purchasedAt)} 결제 · {formatWon(p.amount)}
              </p>
            </div>
          </div>
        )}
        <p className="mt-3 text-[12px] text-ink-sub">
          {formatDotDate(eligibility.refundDeadline)}까지 신청할 수 있어요 ({refundDaysLeft(eligibility.refundDeadline)}일 남음). 장소 목록을 한 번이라도 열면 환불할 수 없어요.
        </p>

        <fieldset className="mt-6">
          <legend className="mb-2 text-[13px] font-bold">환불 사유</legend>
          <div role="radiogroup">
            {REFUND_REASONS.map((r) => (
              <button
                key={r.value}
                type="button"
                role="radio"
                aria-checked={reason === r.value}
                onClick={() => setReason(r.value)}
                className="flex w-full items-center gap-3 py-2.5 text-left text-[14px]"
              >
                <RadioMark checked={reason === r.value} />
                {r.label}
              </button>
            ))}
          </div>
        </fieldset>

        <Field label="자세한 내용" htmlFor="refund-detail" optional={!needDetail} className="mt-4" hint={`${detail.length}/300`}>
          <Textarea
            id="refund-detail"
            value={detail}
            maxLength={300}
            onChange={(e) => setDetail(e.target.value)}
            placeholder={needDetail ? "어떤 점이 달랐는지 적어 주시면 빠르게 확인할게요." : "남기고 싶은 말이 있다면 적어 주세요."}
          />
        </Field>

        <Notice tone="info" className="mt-5">
          운영팀이 확인한 뒤 영업일 기준 3일 안에 결과를 알려 드려요. 승인되면 카드 결제가 취소되고, 컬렉션 열람이 막혀요.
        </Notice>
        {refund.isError && <Notice tone="danger" className="mt-3">{isRefundBlocked(refund.error) ? "현재 구매 상태에서는 환불을 신청할 수 없어요." : errorMessage(refund.error)}</Notice>}
      </div>
      <BottomCta>
        <Button
          block
          disabled={!ready || refund.isPending}
          loading={refund.isPending}
          onClick={() => {
            if (submitting.current) return;
            submitting.current = true;
            void refund.mutateAsync({ reason, detail: detail.trim() }).then(() => {
              toast({ message: "환불을 신청했어요", detail: "결과는 구매 내역에서 확인할 수 있어요" });
              router.replace(routes.purchases());
            }).catch(() => {
              // 요청 오류는 입력 폼에 표시합니다.
            }).finally(() => { submitting.current = false; });
          }}
        >
          {formatWon(p.amount)} 환불 신청
        </Button>
      </BottomCta>
    </Screen>
  );
}
