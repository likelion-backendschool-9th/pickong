"use client";

import { useState } from "react";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Notice } from "@/shared/ui/display";
import { Field, Input, Textarea } from "@/shared/ui/form";
import { errorMessage } from "@/shared/api/errors";
import { useToast } from "@/shared/ui/Toast";
import { useBlockIp, type BlockDuration } from "../_api/accessApi";
import { DURATIONS, ipError } from "../_lib/accessLabels";
import { normalizeReason, reasonError } from "../_lib/reason";

/** 관리자 화면 IP 차단. 접속 기록에서 열면 IP가 채워져 있음. 회원 서비스는 막지 않음 */
export function BlockIpSheet({ initialIp = "", onClose }: { initialIp?: string; onClose: () => void }) {
  const block = useBlockIp();
  const toast = useToast();
  const [ip, setIp] = useState(initialIp);
  const [duration, setDuration] = useState<BlockDuration>("1D");
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const addressError = ipError(ip);
  const noteError = reasonError(reason, true);
  const submit = () => {
    setTouched(true);
    if (addressError || noteError || block.isPending) return;
    block.mutate({ ip: ip.trim(), duration, reason: normalizeReason(reason) }, {
      onSuccess: () => { toast({ message: `${ip.trim()}를 차단했어요` }); onClose(); },
    });
  };
  return (
    <BottomSheet open onClose={onClose} dismissible={!block.isPending} title="IP 차단"
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={block.isPending} onClick={onClose}>취소</Button>
          <Button variant="danger" block loading={block.isPending} disabled={touched && (!!addressError || !!noteError)} onClick={submit}>차단</Button>
        </div>
      }
    >
      <p className="mb-4 text-[13px] text-ink-sub">이 IP에서는 관리자 로그인과 관리자 화면을 쓸 수 없어요. 회원 서비스는 그대로예요. 지금 접속한 내 IP는 막을 수 없어요.</p>
      <fieldset disabled={block.isPending} className="space-y-4">
        <Field label="IP" htmlFor="block-ip" error={touched && addressError}>
          <Input id="block-ip" inputMode="decimal" autoComplete="off" placeholder="예: 203.0.113.7" value={ip} onChange={(e) => setIp(e.target.value)} />
        </Field>
        <div>
          <p className="mb-2 text-[13px] font-bold">기간</p>
          <div className="flex flex-wrap gap-2" role="radiogroup" aria-label="차단 기간">
            {DURATIONS.map((d) => (
              <Chip key={d.value} role="radio" aria-checked={duration === d.value} selected={duration === d.value} onClick={() => setDuration(d.value)}>{d.label}</Chip>
            ))}
          </div>
          <p className="mt-1 text-[12px] text-ink-faint">기간이 지나면 저절로 풀려요. 언제든 직접 풀 수도 있어요.</p>
        </div>
        <Field label="사유" htmlFor="block-reason" error={touched && noteError}>
          <Textarea id="block-reason" className="min-h-20" placeholder="차단 사유 (필수, 200자까지)" value={reason} onChange={(e) => setReason(e.target.value)} />
        </Field>
      </fieldset>
      {block.isError && <Notice tone="danger" className="mt-3">{errorMessage(block.error)}</Notice>}
    </BottomSheet>
  );
}
