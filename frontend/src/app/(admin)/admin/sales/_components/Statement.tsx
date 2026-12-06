"use client";

import { Download, Printer } from "lucide-react";
import { useSearchParams } from "next/navigation";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { ErrorState, Skeleton } from "@/shared/ui/display";
import { statementCsvUrl, useSalesStatement, type Amounts } from "../_api/salesApi";
import { COMPANY_CELL, koreaDateTime, verifyStatement, won } from "../_lib/salesReport";
import { StatementCharts } from "./StatementCharts";
import { salesHref, yearFrom } from "../_lib/salesUrl";

/** 매출표를 볼 수 있는 첫 해 (서비스 시작) */
const FIRST_YEAR = 2026;

const FIELD = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";
const HEAD = ["월", "총 거래액", "환불액", "순 거래액", "판매 수수료", "환불 수수료", "크리에이터 몫", "회사 매출"];
const TH = "px-4 py-2.5 text-right font-medium whitespace-nowrap first:text-left print:px-1.5 print:py-1";
const TD = "px-4 py-2.5 text-right whitespace-nowrap tabular-nums first:text-left print:px-1.5 print:py-1";

const cells = (a: Amounts) => [a.gross, a.refund, a.net, a.fee, a.refundedFee, a.creatorShare, a.netFee];
const money = (value: number, key: number) => <td key={key} className={cn(TD, value < 0 && "text-danger", key === 6 && COMPANY_CELL)}>{won(value)}</td>;

export function Statement({ thisYear, onMonth }: { thisYear: number; onMonth: (month: string) => void }) {
  const params = useSearchParams();
  const year = yearFrom(params, FIRST_YEAR, thisYear);
  const { data, isError, error, refetch } = useSalesStatement(year);
  const failures = data ? verifyStatement(data) : [];

  return (
    <section className="overflow-hidden rounded-xl border border-line bg-bg shadow-sm print:border-0 print:shadow-none">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-5 py-3.5">
        <div>
          <h2 className="text-[15px] font-bold">{year}년 월별 매출표</h2>
          {data && <p className="mt-0.5 text-[12px] text-ink-faint">{koreaDateTime(data.generatedAt)} 집계, 한국 시간, 단위 원</p>}
        </div>
        <div className="flex items-center gap-2 print:hidden">
          <select className={FIELD} aria-label="연도" value={year} onChange={(e) => window.history.replaceState(null, "", salesHref(params, { year: e.target.value }))}>
            {Array.from({ length: Math.max(1, thisYear - FIRST_YEAR + 1) }, (_, i) => thisYear - i).map((y) => <option key={y} value={y}>{y}년</option>)}
          </select>
          <a href={statementCsvUrl(year)} download className={cn(FIELD, "flex items-center gap-1.5 font-bold hover:bg-fill")}>
            <Download size={14} aria-hidden /> CSV
          </a>
          <button type="button" className={cn(FIELD, "flex items-center gap-1.5 font-bold hover:bg-fill disabled:opacity-40")}
            disabled={!data || failures.length > 0} onClick={() => window.print()}>
            <Printer size={14} aria-hidden /> 인쇄, PDF 저장
          </button>
        </div>
      </div>

      {isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : !data ? (
        <Skeleton className="m-5 h-72" />
      ) : (
        <>
          {failures.length > 0 && (
            <p role="alert" className="bg-danger-soft px-5 py-3 text-[13px] font-bold text-danger">
              합계가 맞지 않아요: {failures.join(", ")}. 이 표를 사용하지 말고 개발 담당자에게 알려 주세요.
            </p>
          )}
          <div className="flex flex-wrap items-end gap-x-3 gap-y-1 border-b border-line px-5 py-4 print:px-1.5 print:py-2">
            <p className="text-[14px] font-bold">{year}년 회사 매출</p>
            <p className={cn("text-[32px] leading-9 font-bold tracking-[-0.8px] tabular-nums print:text-[20px]", data.total.netFee < 0 && "text-danger")}>{won(data.total.netFee)}</p>
            <p className="pb-0.5 text-[12px] text-ink-faint">순 거래액 {won(data.total.net)} 중 수수료. 토스 수수료, 부가세, 비용을 빼기 전</p>
          </div>
          {/* 합계가 맞지 않는 자료는 그래프로 보여 주지 않음 */}
          {failures.length === 0 && <StatementCharts statement={data} />}
          <div className="overflow-x-auto">
            <table className="w-full text-[13px] print:text-[10px]">
              <thead className="text-[12px] text-ink-faint print:text-[10px]">
                <tr>{HEAD.map((h) => <th key={h} className={cn(TH, h === "회사 매출" && COMPANY_CELL)}>{h}</th>)}</tr>
              </thead>
              <tbody>
                {data.months.map((m) => (
                  <tr key={m.month} className="border-t border-line">
                    <td className={TD}>
                      <button type="button" className="font-medium text-primary-deep hover:underline print:text-ink" onClick={() => onMonth(m.month)}>{m.month}</button>
                      {!m.closed && <span className="ml-1.5 rounded-full bg-fill px-1.5 py-0.5 text-[11px] text-ink-sub">진행 중</span>}
                    </td>
                    {cells(m).map(money)}
                  </tr>
                ))}
              </tbody>
              <tfoot className="border-t border-line bg-fill font-bold">
                <tr>
                  <td className={TD}>연간 합계</td>
                  {cells(data.total).map(money)}
                </tr>
              </tfoot>
            </table>
          </div>
          <ul className="list-disc space-y-1 border-t border-line py-4 pr-5 pl-9 text-[12px] text-ink-sub">
            <li>회사 매출은 중개 방식(판매 수수료 - 환불 수수료)으로 계산했어요. 총액 방식으로 신고한다면 총 거래액을 써요. 어느 쪽으로 신고할지는 세무 담당자가 정해요.</li>
            <li>부가세, PG 수수료, 원천징수, 서버비 같은 비용은 계산하거나 빼지 않았어요. 손익계산서나 세금 신고서가 아니에요.</li>
            <li>환불은 환불한 달에서 빼요. 월을 누르면 그 달의 거래를 한 건씩 볼 수 있어요.</li>
          </ul>
        </>
      )}
    </section>
  );
}
