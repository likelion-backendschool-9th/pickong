"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Avatar, Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useSettlementAction, useSettlements } from "../_api/adminApi";

const periodLabel = (period: string) => `${period.replace("-", "년 ")}월`;

export function SettlementsScreen() {
  const [status, setStatus] = useState<"SCHEDULED" | "PAID">("SCHEDULED");
  const { data, isPending, isError, error, refetch } = useSettlements(status);
  const action = useSettlementAction();
  const toast = useToast();
  const total = (data ?? []).filter((s) => s.status === "SCHEDULED").reduce((n, s) => n + s.amount, 0);

  return (
    <div>
      <TopBar title="정산 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "SCHEDULED", label: "지급 예정" },
            { value: "PAID", label: "지급 완료" },
          ]}
          value={status}
          onChange={setStatus}
        />
      </div>
      {status === "SCHEDULED" && data && data.length > 0 && (
        <div className="admin-toolbar justify-between">
          <p className="text-[12px] text-ink-sub">이번 지급 예정 합계 (보류 제외)</p>
          <p className="text-[18px] font-bold tabular-nums">{formatWon(total)}</p>
        </div>
      )}
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title={status === "SCHEDULED" ? "지급할 정산이 없어요" : "지급한 정산이 없어요"} />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>크리에이터</th>
                <th>정산 월</th>
                <th className="text-right">판매</th>
                <th className="text-right">수수료</th>
                <th className="text-right">지급액</th>
                <th>계좌</th>
                <th className="text-right">상태 / 처리</th>
              </tr>
            </thead>
            <tbody>
              {data.map((s) => {
                const busy = action.isPending && action.variables?.id === s.id;
                return (
                  <tr key={s.id}>
                    <td>
                      <div className="flex items-center gap-2.5">
                        <Avatar src={s.creator?.profileImageUrl} name={s.creator?.nickname ?? "?"} size={28} />
                        <span className="font-bold">{s.creator?.nickname}</span>
                      </div>
                    </td>
                    <td className="tabular-nums">{periodLabel(s.period)}</td>
                    <td className="text-right tabular-nums">{formatWon(s.salesAmount)}</td>
                    <td className="text-right tabular-nums">−{formatWon(s.fee)}</td>
                    <td className="text-right font-bold tabular-nums">{formatWon(s.amount)}</td>
                    <td className="text-ink-sub">
                      {s.account ? `${s.account.bank} ${s.account.accountNumberMasked} · ${s.account.holder}` : "⚠ 정산 계좌가 없어요"}
                      {s.paidAt && ` · ${formatDotDate(s.paidAt)} 지급`}
                    </td>
                    <td>
                      <div className="flex justify-end gap-1.5">
                        {s.status === "HELD" && <Badge tone="danger">보류</Badge>}
                        {s.status === "PAID" && <Badge>지급 완료</Badge>}
                        {s.status !== "PAID" && (
                          <>
                            {s.status === "HELD" ? (
                              <Button size="sm" variant="outline" loading={busy} onClick={() => action.mutate({ id: s.id, action: "RELEASE" })}>
                                보류 해제
                              </Button>
                            ) : (
                              <Button size="sm" variant="outline" loading={busy} onClick={() => action.mutate({ id: s.id, action: "HOLD" }, { onSuccess: () => toast({ message: "정산을 보류했어요" }) })}>
                                보류
                              </Button>
                            )}
                            <Button
                              size="sm"
                              disabled={!s.account || s.status === "HELD"}
                              loading={busy}
                              onClick={() =>
                                action.mutate(
                                  { id: s.id, action: "PAY" },
                                  { onSuccess: () => toast({ message: `${s.creator?.nickname}님에게 ${formatWon(s.amount)} 지급 처리했어요` }) },
                                )
                              }
                            >
                              지급 완료
                            </Button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {action.isError && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(action.error)}</Notice>}
      </div>
    </div>
  );
}
