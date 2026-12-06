"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { Field, Textarea } from "@/shared/ui/form";

/** 보류 사유를 받음. 다음 담당자가 이유를 알 수 있어야 해서 필수 */
export function HoldSheet({ name, loading, error, onClose, onConfirm }: {
  name: string; loading: boolean; error: unknown; onClose: () => void; onConfirm: (reason: string) => void;
}) {
  const [reason, setReason] = useState("");
  const valid = reason.trim().length >= 2;

  return (
    <BottomSheet open onClose={onClose} dismissible={!loading} title={`${name}님 정산 보류`}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={loading} onClick={onClose}>취소</Button>
          <Button block loading={loading} disabled={!valid} onClick={() => onConfirm(reason.trim())}>보류</Button>
        </div>
      }
    >
      <Field label="보류 사유" htmlFor="hold-reason">
        <Textarea id="hold-reason" rows={3} maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} />
      </Field>
      {!!error && <Notice tone="danger" className="mt-3">{errorMessage(error)}</Notice>}
    </BottomSheet>
  );
}
