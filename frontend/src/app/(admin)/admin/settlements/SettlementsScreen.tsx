"use client";

import { useState } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { transferFileUrl, useAccruals, useMarkPaid, useSettlementAction, useSettlements, useStartTransfer, type Settlement } from "../_api/adminApi";
import { ConfirmSheet } from "../_components/ConfirmSheet";
import { visibleSelection } from "../_lib/bulk";
import { downloadCsv } from "../_lib/csv";
import { monthParam, oneOf } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { CreatorButton, type CreatorRef } from "./_components/CreatorButton";
import { CreatorSalesSheet } from "./_components/CreatorSalesSheet";
import { HoldSheet } from "./_components/HoldSheet";
import { SettlementDetailSheet } from "./_components/SettlementDetailSheet";
import { WaitingTable } from "./_components/WaitingTable";
import { hasWarning, Warnings } from "./_components/Warnings";
import { payoutMatches } from "./_lib/checkPayout";
import { monthOf, totalsOf } from "./_lib/totals";

type Tab = "SCHEDULED" | "WAITING" | "TRANSFERRING" | "DONE";
const TABS: readonly Tab[] = ["SCHEDULED", "WAITING", "TRANSFERRING", "DONE"];

const STATUS = {
  SCHEDULED: "지급 대상",
  HELD: "보류",
  TRANSFERRING: "이체 중",
  PAID: "지급 완료",
} as const;

const range = (s: Settlement) => `${formatDotDate(s.periodFrom)} ~ ${formatDotDate(s.periodTo)}`;
const sum = (rows: { amount: number }[]) => rows.reduce((n, s) => n + s.amount, 0);

/** 파일 주소를 눌러 내려받음. 서버가 첨부 파일로 응답 */
function download(url: string) {
  const link = document.createElement("a");
  link.href = url;
  link.download = "";
  link.click();
}

export function SettlementsScreen() {
  const { params, setParam } = useAdminSearch();
  const tab = oneOf(params.get("tab"), TABS, "SCHEDULED");
  const setTab = (value: Tab) => setParam("tab", value, "SCHEDULED");
  // 상단 총액에 모든 상태가 필요해 한 번에 불러옴
  const scheduled = useSettlements("SCHEDULED");
  const transferring = useSettlements("TRANSFERRING");
  const finished = useSettlements("DONE");
  const accruals = useAccruals();
  const current = tab === "TRANSFERRING" ? transferring : tab === "DONE" ? finished : scheduled;
  const { data, isPending, isError, error, refetch } = tab === "WAITING" ? { ...accruals, data: scheduled.data } : current;
  const action = useSettlementAction();
  const transfer = useStartTransfer();
  const paid = useMarkPaid();
  const toast = useToast();
  const query = params.get("q") ?? "";
  const setQuery = (value: string) => setParam("q", value);
  const [checked, setChecked] = useState<ReadonlySet<string>>(new Set());
  // 확인 창을 연 순간의 대상. 처리 중 목록이 갱신돼도 바뀌지 않음
  const [confirming, setConfirming] = useState<Settlement[] | null>(null);
  const [viewing, setViewing] = useState<CreatorRef | null>(null);
  const [detail, setDetail] = useState<string | null>(null);
  const [holding, setHolding] = useState<Settlement | null>(null);
  // 지급 완료는 지급한 달로 고름. 원천징수 신고가 지급 월 기준
  const month = monthParam(params.get("month"));
  const setMonth = (value: string) => setParam("month", value);
  const busy = action.isPending || transfer.isPending || paid.isPending;
  const keyword = query.trim().toLowerCase();
  const found = (s: { creator: Settlement["creator"] }) => !keyword || `${s.creator?.nickname ?? ""} ${s.creator?.username ?? ""}`.toLowerCase().includes(keyword);
  const months = [...new Set((finished.data ?? []).flatMap((s) => (s.paidAt ? [monthOf(s.paidAt)] : [])))].sort().reverse();
  const inMonth = (s: Settlement) => tab !== "DONE" || !month || (!!s.paidAt && monthOf(s.paidAt) === month);
  const rows = tab === "WAITING" ? [] : (data ?? []).filter(found).filter(inMonth);
  const total = totalsOf(rows);
  const held = rows.filter((s) => s.status === "HELD").length;
  const waiting = (accruals.data ?? []).filter((a) => !a.eligible);
  // 최소 금액은 넘었지만 아직 마감 전
  const upcoming = (accruals.data ?? []).filter((a) => a.eligible);
  const payable = (scheduled.data ?? []).filter((s) => s.status === "SCHEDULED");
  const cards = [
    { label: "지급할 총 금액", rows: payable, ready: !!scheduled.data, note: `${payable.length}명, 보류 제외` },
    { label: "이체 중", rows: transferring.data ?? [], ready: !!transferring.data, note: `${transferring.data?.length ?? 0}건` },
    { label: "지급 완료 누적", rows: finished.data ?? [], ready: !!finished.data, note: `${finished.data?.length ?? 0}건` },
    { label: "미충족 이월", rows: waiting.map((a) => ({ amount: a.share })), ready: !!accruals.data, note: `${waiting.length}명, 원천징수 전` },
  ];
  // 계좌가 없거나 보류했거나 금액이 맞지 않는 정산은 고를 수 없음
  const selectable = (s: Settlement) => (tab === "SCHEDULED" || tab === "TRANSFERRING") && s.status !== "HELD" && !!s.account && payoutMatches(s);
  const ids = visibleSelection(checked, rows.filter(selectable).map((s) => s.id));
  const picked = rows.filter((s) => ids.includes(s.id));
  const all = ids.length > 0 && ids.length === rows.filter(selectable).length;
  const mutation = tab === "SCHEDULED" ? transfer : paid;

  const close = () => { setConfirming(null); transfer.reset(); paid.reset(); };
  const done = () => { setConfirming(null); setChecked(new Set()); };
  const confirm = () => {
    if (!confirming) return;
    const targets = confirming.map((s) => s.id);
    if (tab === "SCHEDULED") {
      transfer.mutate(targets, {
        onSuccess: ({ batchId, count }) => {
          download(transferFileUrl(batchId));
          toast({ message: `${count}건을 송금 파일에 담았어요` });
          done();
        },
      });
    } else {
      paid.mutate(targets, { onSuccess: ({ count }) => { toast({ message: `${count}건 지급을 기록했어요` }); done(); } });
    }
  };

  const exportList = () =>
    downloadCsv("정산목록", ["번호", "크리에이터", "마감일", "판매 기간", "판매 건수", "판매액", "수수료", "크리에이터 몫", "원천징수", "지급액", "상태", "지급일", "보류 사유", "송금 묶음"],
      rows.map((s) => [s.id, s.creator?.nickname, formatDotDate(s.requestedAt), range(s), s.salesCount, s.salesAmount, s.fee, s.salesAmount - s.fee, s.withholding, s.amount,
        STATUS[s.status], s.paidAt && formatDotDate(s.paidAt), s.holdReason, s.batchId]));

  // 백엔드 연결 전에는 예시 금액 대신 안내만 보여 줌
  if (scheduled.error instanceof ApiError && scheduled.error.status === 404) {
    return (
      <div>
        <TopBar title="정산 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
        <EmptyState title="정산은 아직 서버에 연결되지 않았어요" />
      </div>
    );
  }

  return (
    <div>
      <TopBar title="정산 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <dl className="grid grid-cols-2 gap-3 px-6 pt-1 pb-4 lg:grid-cols-4">
        {cards.map((card) => (
          <div key={card.label} className="rounded-lg border border-line bg-bg px-4 py-3">
            <dt className="text-[12px] text-ink-sub">{card.label}</dt>
            <dd className="text-[22px] font-bold tabular-nums">{card.ready ? formatWon(sum(card.rows)) : "-"}</dd>
            <dd className="text-[12px] text-ink-faint">{card.note}</dd>
          </div>
        ))}
      </dl>
      <div className="admin-panel">
      <div className="admin-tabs">
        <Tabs
          items={[
            { value: "SCHEDULED", label: "지급 대상" },
            { value: "WAITING", label: "미충족" },
            { value: "TRANSFERRING", label: "이체 중" },
            { value: "DONE", label: "지급 완료" },
          ]}
          value={tab}
          onChange={(value) => { setTab(value); setChecked(new Set()); action.reset(); }}
        />
      </div>
      <div className="admin-toolbar">
        <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="크리에이터 검색" aria-label="정산 검색" />
        <p className="flex items-center gap-1.5 text-[12px] font-bold">
          <Badge tone="warning">임시 기준</Badge> 매월 1일 마감, 최소 100,000원
        </p>
        {tab === "DONE" && (
          <select value={month} onChange={(e) => setMonth(e.target.value)} aria-label="지급한 달">
            <option value="">전체 기간</option>
            {months.map((m) => <option key={m} value={m}>{m}</option>)}
          </select>
        )}
        {tab !== "WAITING" && <p className="ml-auto text-[13px] text-ink-sub">
          {picked.length ? `고른 ${picked.length}건 ` : `${rows.length}건 `}
          <b className="text-[16px] text-ink tabular-nums">{formatWon(sum(picked.length ? picked : rows.filter((s) => s.status !== "HELD")))}</b>
          {!picked.length && held > 0 && " (보류 제외)"}
        </p>}
        {tab !== "WAITING" && <Button size="sm" variant="outline" disabled={rows.length === 0} onClick={exportList}>목록 CSV</Button>}
        {(tab === "SCHEDULED" || tab === "TRANSFERRING") && (
          <Button size="sm" disabled={picked.length === 0 || busy} onClick={() => { transfer.reset(); paid.reset(); setConfirming(picked); }}>
            {tab === "SCHEDULED" ? "송금 파일 내려받기" : "지급 완료 처리"}
          </Button>
        )}
      </div>
      {tab === "TRANSFERRING" && rows.length > 0 && (
        <Notice tone="danger" className="mx-5 mt-3">은행에서 송금이 끝난 건만 지급 완료로 처리해 주세요. 파일을 다시 받아 한 번 더 보내면 이중 송금이 돼요.</Notice>
      )}
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : tab === "WAITING" ? (
        waiting.filter(found).length === 0 ? <EmptyState title="미충족 크리에이터가 없어요" /> : <WaitingTable rows={waiting.filter(found)} onOpen={setViewing} />
      ) : !data || data.length === 0 || (tab === "DONE" && rows.length === 0) ? (
        <EmptyState title={tab === "SCHEDULED" ? "지급 대상이 없어요" : tab === "TRANSFERRING" ? "이체 중인 정산이 없어요" : "지급한 정산이 없어요"} />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table [&_td]:!px-2.5 [&_th]:!px-2.5">
            <thead>
              <tr>
                {tab !== "DONE" && (
                  <th className="w-8">
                    <input type="checkbox" className="size-4 accent-primary" aria-label="모두 선택" checked={all} disabled={busy}
                      onChange={() => setChecked(new Set(all ? [] : rows.filter(selectable).map((s) => s.id)))} />
                  </th>
                )}
                <th>크리에이터</th>
                <th>마감일 / 판매 기간</th>
                <th className="text-right">판매</th>
                <th className="text-right">수수료</th>
                <th className="text-right">크리에이터 몫</th>
                <th className="text-right">원천징수</th>
                <th className="text-right">지급액</th>
                <th>계좌</th>
                <th className="text-right">{tab === "DONE" ? "지급일" : "처리"}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((s) => (
                <tr key={s.id}>
                  {tab !== "DONE" && (
                    <td>
                      <input type="checkbox" className="size-4 accent-primary" aria-label={`${s.creator?.nickname ?? "크리에이터"} 선택`}
                        checked={ids.includes(s.id)} disabled={!selectable(s) || busy}
                        onChange={() => { const next = new Set(checked); if (!next.delete(s.id)) next.add(s.id); setChecked(next); }} />
                    </td>
                  )}
                  <td>
                    <CreatorButton creator={s.creator} onOpen={setViewing} />
                    {s.status !== "PAID" && <Warnings warnings={s.warnings} />}
                    {s.status === "HELD" && (
                      <p className="mt-1 max-w-44 text-[12px] break-words text-danger"><b>보류</b> {s.holdReason}</p>
                    )}
                  </td>
                  <td className="whitespace-nowrap tabular-nums">
                    {formatDotDate(s.requestedAt)}
                    <span className="block text-ink-faint">{range(s)}</span>
                  </td>
                  <td className="text-right tabular-nums">
                    {formatWon(s.salesAmount)}
                    <span className="block text-ink-faint">{s.salesCount}건</span>
                  </td>
                  <td className="text-right tabular-nums">−{formatWon(s.fee)}</td>
                  <td className="text-right tabular-nums">{formatWon(s.salesAmount - s.fee)}</td>
                  <td className="text-right tabular-nums">−{formatWon(s.withholding)}</td>
                  <td className="text-right font-bold tabular-nums">
                    {formatWon(s.amount)}
                    {!payoutMatches(s) && <span className="block text-[12px] text-danger">금액 불일치</span>}
                  </td>
                  <td className="whitespace-nowrap text-ink-sub">
                    {s.account ? (
                      <>
                        {s.account.bank} {s.account.holder}
                        <span className="block text-ink-faint tabular-nums">{s.account.accountNumberMasked}</span>
                      </>
                    ) : "⚠ 정산 계좌가 없어요"}
                  </td>
                  <td>
                    <div className="ml-auto flex w-44 flex-wrap items-center justify-end gap-1.5">
                      <Button size="sm" variant="outline" onClick={() => setDetail(s.id)}>상세</Button>
                      {(s.status === "SCHEDULED" || s.status === "HELD") && (
                        <Button size="sm" variant="outline" disabled={busy} onClick={() => { action.reset(); if (s.status === "HELD") action.mutate({ id: s.id, action: "RELEASE" }); else setHolding(s); }}>
                          {s.status === "HELD" ? "보류 해제" : "보류"}
                        </Button>
                      )}
                      {s.status === "TRANSFERRING" && s.batchId && (
                        <>
                          <Button size="sm" variant="outline" disabled={busy} onClick={() => download(transferFileUrl(s.batchId!))}>파일 다시 받기</Button>
                          <Button size="sm" variant="outline" disabled={busy} onClick={() => action.mutate({ id: s.id, action: "CANCEL_TRANSFER" })}>송금 안 함</Button>
                        </>
                      )}
                      {s.status === "PAID" && <span className="tabular-nums">{s.paidAt && formatDotDate(s.paidAt)}</span>}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr className="font-bold">
                {tab !== "DONE" && <td />}
                <td className="whitespace-nowrap">
                  합계 {rows.length}건
                  {held > 0 && <span className="block text-[12px] font-normal text-danger">보류 {held}건 포함</span>}
                </td>
                <td />
                <td className="text-right tabular-nums">{formatWon(total.salesAmount)}</td>
                <td className="text-right tabular-nums">−{formatWon(total.fee)}</td>
                <td className="text-right tabular-nums">{formatWon(total.share)}</td>
                <td className="text-right tabular-nums">−{formatWon(total.withholding)}</td>
                <td className="text-right tabular-nums">{formatWon(total.amount)}</td>
                <td />
                <td />
              </tr>
            </tfoot>
          </table>
        </div>
      )}
      {tab === "SCHEDULED" && upcoming.length > 0 && (
        <div className="border-t border-line px-5 py-4">
          <h2 className="text-[13px] font-bold">다음 마감 때 지급 대상 ({upcoming.length}명)</h2>
          <ul className="mt-2 space-y-2">
            {upcoming.map((a, i) => (
              <li key={a.creator?.id ?? i} className="flex flex-wrap items-center gap-3 text-[13px]">
                <CreatorButton creator={a.creator} onOpen={setViewing} />
                <span className="ml-auto tabular-nums">크리에이터 몫 <b>{formatWon(a.share)}</b></span>
                {!a.account && <Badge tone="danger">계좌 없음</Badge>}
              </li>
            ))}
          </ul>
        </div>
      )}
      {action.isError && !holding && <Notice tone="danger" className="mx-5 mt-3">{errorMessage(action.error)}</Notice>}
      </div>
      {detail && <SettlementDetailSheet id={detail} onClose={() => setDetail(null)} />}
      {holding && (
        <HoldSheet name={holding.creator?.nickname ?? "크리에이터"} loading={action.isPending} error={action.error}
          onClose={() => { setHolding(null); action.reset(); }}
          onConfirm={(reason) => action.mutate({ id: holding.id, action: "HOLD", reason }, { onSuccess: () => setHolding(null) })} />
      )}
      {viewing && <CreatorSalesSheet creator={viewing} onClose={() => setViewing(null)} />}
      {confirming && (
        <ConfirmSheet
          title={tab === "SCHEDULED" ? "송금 파일 만들기" : "지급 완료 처리"}
          confirmLabel={tab === "SCHEDULED" ? "만들고 내려받기" : "지급 완료로 기록"}
          loading={mutation.isPending} error={mutation.isError ? mutation.error : null}
          rows={[["건수", `${confirming.length}건`], ["원천징수 합계", formatWon(confirming.reduce((n, s) => n + s.withholding, 0))],
            ["보낼 금액 합계", formatWon(sum(confirming))],
            ...(confirming.some(hasWarning) ? [["확인이 필요한 건", `${confirming.filter(hasWarning).length}건`] as [string, string]] : [])]}
          note={tab === "SCHEDULED"
            ? "담은 건은 이체 중으로 옮겨져 다음 파일에 다시 들어가지 않아요. 파일에는 전체 계좌번호가 있으니 보낸 뒤 지워 주세요."
            : "은행에서 송금이 끝난 것을 확인한 뒤에 눌러 주세요. 되돌릴 수 없어요."}
          onClose={close}
          onConfirm={confirm}
        />
      )}
    </div>
  );
}
