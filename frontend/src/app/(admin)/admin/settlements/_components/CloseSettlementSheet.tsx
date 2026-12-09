"use client";

import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { Field } from "@/shared/ui/form";
import type { AdminUserSummary } from "../../_lib/models";
import { useCloseSettlement } from "../_api/creatorSalesApi";

export function latestClosedMonth(now = new Date()) {
  const current = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul", year: "numeric", month: "2-digit" }).format(now);
  return new Date(Date.parse(current + "-01T00:00:00Z") - 1).toISOString().slice(0, 7);
}

export function isClosedMonth(period: string, latest: string) {
  return /^(?!0000)\d{4}-(0[1-9]|1[0-2])$/.test(period) && period <= latest;
}

export function CloseSettlementSheet({ creator, onClose, onComplete }: {
  creator: AdminUserSummary; onClose: () => void; onComplete: (id?: string) => void;
}) {
  const latest = latestClosedMonth();
  const [period, setPeriod] = useState(latest);
  const [confirming, setConfirming] = useState(false);
  const submit = useRef(false);
  const close = useCloseSettlement();
  const valid = isClosedMonth(period, latest);

  const confirm = () => {
    if (!claimSubmit(submit, confirming && valid && !close.isPending)) return;
    close.mutate({ sellerUsername: creator.username, period }, {
      onSuccess: (result) => onComplete(result?.id),
      onSettled: () => { submit.current = false; },
    });
  };

  return (
    <BottomSheet open onClose={onClose} dismissible={!close.isPending} title={confirming ? "정산 마감 확인" : "정산 수동 마감"}
      footer={<div className="grid grid-cols-2 gap-2">
        <Button variant="outline" block disabled={close.isPending} onClick={() => {
          if (confirming) { close.reset(); setConfirming(false); }
          else onClose();
        }}>{confirming ? "이전" : "취소"}</Button>
        <Button block loading={close.isPending} disabled={!valid} onClick={confirming ? confirm : () => setConfirming(true)}>
          {confirming ? "마감 실행" : "마감 대상 확인"}
        </Button>
      </div>}
    >
      <p className="mb-3">판매자 <strong>{creator.nickname}</strong> (@{creator.username})</p>
      {confirming ? <p><strong>{period}</strong> 정산을 마감할까요? 대상 판매와 금액은 서버가 확인해요.</p> : (
        <Field label="정산 월" htmlFor="settlement-close-period">
          <input id="settlement-close-period" type="month" max={latest} value={period}
            onChange={(event) => setPeriod(event.target.value)}
            className="h-10 w-full rounded-md border border-line bg-bg px-3" />
        </Field>
      )}
      {close.isError && <Notice tone="danger" className="mt-3">{errorMessage(close.error)}</Notice>}
    </BottomSheet>
  );
}
