"use client";

import { useState } from "react";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { runBulk, visibleSelection } from "../_lib/bulk";
import { ReasonSheet } from "./ReasonSheet";

/**
 * 여러 건을 골라 한 번에 숨김. 서버의 한 건 숨김을 차례로 부르므로 감사 기록은 건마다 남음
 * visible은 지금 화면에서 숨길 수 있는 항목의 식별자
 */
export function useBulkHide<T>(visible: T[], hide: (id: T, reason: string) => Promise<unknown>, noun: string) {
  const [selected, setSelected] = useState<ReadonlySet<T>>(new Set());
  // 확인 창을 연 순간의 대상. 처리 중 목록이 갱신돼도 대상과 건수가 바뀌지 않음
  const [asking, setAsking] = useState<T[] | null>(null);
  const [running, setRunning] = useState(false);
  const toast = useToast();
  const ids = visibleSelection(selected, visible);

  const toggle = (id: T) => {
    const next = new Set(selected);
    if (!next.delete(id)) next.add(id);
    setSelected(next);
  };
  const all = visible.length > 0 && ids.length === visible.length;

  const confirm = async (reason: string) => {
    setRunning(true);
    const { done, failed } = await runBulk(asking ?? [], (id) => hide(id, reason));
    setRunning(false);
    setAsking(null);
    // 실패한 것은 선택된 채로 두어 다시 시도할 수 있게 함
    setSelected(new Set(failed));
    toast({ message: failed.length ? `${done}건 숨김, ${failed.length}건 실패` : `${noun} ${done}건을 숨겼어요` });
  };

  return {
    running,
    checkbox: (id: T, label: string) => (
      <input type="checkbox" className="size-4 accent-primary" aria-label={`${label} 선택`} disabled={running || !visible.includes(id)}
        checked={ids.includes(id)} onChange={() => toggle(id)} />
    ),
    headCheckbox: (
      <input type="checkbox" className="size-4 accent-primary" aria-label="모두 선택" disabled={running || visible.length === 0}
        checked={all} onChange={() => setSelected(new Set(all ? [] : visible))} />
    ),
    button: (
      <Button size="sm" variant="danger" disabled={running || ids.length === 0} onClick={() => setAsking(ids)}>
        선택 {ids.length}건 숨김
      </Button>
    ),
    sheet: (
      <ReasonSheet open={!!asking} title={`${noun} ${asking?.length ?? 0}건 숨김`} description="고른 항목에 같은 사유를 남겨요." placeholder="숨김 사유 (필수)"
        confirmLabel="숨김 적용" danger loading={running} error={null} onClose={() => !running && setAsking(null)} onConfirm={confirm} />
    ),
  };
}
