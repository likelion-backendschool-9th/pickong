"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { Field, Input } from "@/shared/ui/form";
import { useSetApiLimit, type ApiUsage } from "../../_api/apiUsageApi";
import { MAX_LIMIT, parseLimit } from "../../_lib/apiUsage";

/** API 하나의 월 한도를 바꿈. 비우면 한도 없음 */
export function LimitSheet({ api, onClose }: { api: ApiUsage["apis"][number]; onClose: () => void }) {
  const [input, setInput] = useState(api.monthlyLimit?.toString() ?? "");
  const [block, setBlock] = useState(api.blockOnLimit);
  const save = useSetApiLimit();
  const value = parseLimit(input);

  return (
    <BottomSheet open onClose={onClose} dismissible={!save.isPending} title={`${api.name} 월 한도`}
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={save.isPending} onClick={onClose}>취소</Button>
          <Button block loading={save.isPending} disabled={value === undefined}
            onClick={() => value !== undefined && save.mutate({ id: api.id, monthlyLimit: value, blockOnLimit: block && value !== null }, { onSuccess: onClose })}>
            저장
          </Button>
        </div>
      }
    >
      <Field label="한 달 호출 한도" htmlFor="api-limit" hint={`이번 달 ${api.month.toLocaleString()}건. 비우면 한도를 두지 않아요.`}
        error={value === undefined ? `1부터 ${MAX_LIMIT.toLocaleString()}까지의 숫자로 입력해 주세요.` : null}>
        <Input id="api-limit" inputMode="numeric" value={input} onChange={(e) => setInput(e.target.value)} className="tabular-nums" />
      </Field>
      <label className="mt-3 flex items-center gap-2 text-[13px] font-bold">
        <input type="checkbox" className="size-4 accent-primary" checked={block && value !== null} disabled={value === null} onChange={(e) => setBlock(e.target.checked)} />
        한도 초과 시 차단
      </label>
      <p className="mt-1 text-[12px] text-ink-sub">80%와 100%에 도달하면 Discord로 알려요. 차단을 끄면 한도를 넘어도 호출해요.</p>
      {block && !!value && (
        <Notice tone="danger" className="mt-3">
          {api.month >= value ? "저장하면 바로 차단돼요. " : "한도에 닿으면 차단돼요. "}
          {api.purpose} 기능이 한도를 올리거나 다음 달이 될 때까지 멈춰요.
        </Notice>
      )}
      {save.isError && <Notice tone="danger" className="mt-3">{errorMessage(save.error)}</Notice>}
    </BottomSheet>
  );
}
