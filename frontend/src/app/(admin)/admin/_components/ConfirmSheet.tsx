"use client";

import type { ReactNode } from "react";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";

/** 되돌릴 수 없는 처리 전에 대상을 한 번 더 보여 줌. 처리 중에는 닫히지 않음 */
export function ConfirmSheet({ title, rows, note, confirmLabel, loading, error, onClose, onConfirm }: {
  title: string;
  rows: [string, ReactNode][];
  note: string;
  confirmLabel: string;
  loading: boolean;
  error: unknown;
  onClose: () => void;
  onConfirm: () => void;
}) {
  return (
    <BottomSheet open onClose={onClose} dismissible={!loading} title={title}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={loading} onClick={onClose}>취소</Button>
          <Button block loading={loading} onClick={onConfirm}>{confirmLabel}</Button>
        </div>
      }
    >
      <dl className="space-y-2 text-[13px]">
        {rows.map(([label, value]) => (
          <div key={label} className="flex justify-between gap-3">
            <dt className="text-ink-sub">{label}</dt>
            <dd className="text-right font-bold break-all">{value}</dd>
          </div>
        ))}
      </dl>
      <p className="mt-3 text-[12px] text-ink-sub">{note}</p>
      {!!error && <Notice tone="danger" className="mt-3">{errorMessage(error)}</Notice>}
    </BottomSheet>
  );
}
