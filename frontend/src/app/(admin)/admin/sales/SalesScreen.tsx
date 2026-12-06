"use client";

import { ChevronLeft, ChevronRight, Download } from "lucide-react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { ErrorState, Skeleton } from "@/shared/ui/display";
import { TrendChart } from "../_components/TrendChart";
import {
  ledgerCsvUrl, useSalesGroups, useSalesLedger, useSalesReport,
  type Amounts, type CollectionSales, type DailyAmounts, type IssueType, type Period, type SalesPage, type SalesReport, type SellerSales,
} from "./_api/salesApi";
import { Statement } from "./_components/Statement";
import { ledgerTypeFrom, periodFrom, salesHref } from "./_lib/salesUrl";
import { COMPANY_CELL, koreaDateTime, koreaToday, monthPeriod, periodError, presetPeriod, verify, won, type Preset } from "./_lib/salesReport";

const PRESETS: { key: Preset; label: string }[] = [
  { key: "thisMonth", label: "이번 달" },
  { key: "lastMonth", label: "지난달" },
  { key: "last7", label: "최근 7일" },
  { key: "last30", label: "최근 30일" },
];

const ISSUES: Record<IssueType, string> = {
  STUCK_APPROVING: "승인 중에 머묾",
  PG_MISMATCH: "토스와 불일치",
  AMOUNT_MISMATCH: "결제 금액과 구매 금액이 다름",
  MISSING_PURCHASE: "승인됐는데 구매 기록 없음",
};

const VIEWS = [
  { key: "", label: "요약" },
  { key: "statement", label: "회사 매출표" },
  { key: "daily", label: "일별 집계" },
  { key: "collections", label: "컬렉션별" },
  { key: "sellers", label: "크리에이터별" },
  { key: "ledger", label: "거래 원장" },
  { key: "issues", label: "확인 필요" },
] as const;

type View = (typeof VIEWS)[number]["key"];

/** 요약 화면에서 영역마다 보여 줄 줄 수 */
const PREVIEW = 5;


const FIELD = "h-9 rounded-md border border-line bg-bg px-3 text-[13px]";
const CARD = "overflow-hidden rounded-xl border border-line bg-bg shadow-sm";
const TH = "px-4 py-2.5 text-right font-medium whitespace-nowrap first:text-left";
const TD = "px-4 py-2.5 text-right whitespace-nowrap tabular-nums first:text-left";

const seller = (name: string | null) => (name ? `@${name}` : "탈퇴한 사용자");
const money = (value: number) => <span className={cn(value < 0 && "text-danger")}>{won(value)}</span>;

function Section({ title, aside, children }: { title: string; aside?: React.ReactNode; children: React.ReactNode }) {
  return (
    <section className={CARD}>
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-5 py-3.5">
        <h2 className="text-[15px] font-bold">{title}</h2>
        {aside && <div className="text-[12px] text-ink-faint">{aside}</div>}
      </div>
      {children}
    </section>
  );
}

/** 주소만 바꾸고 화면 기록은 늘리지 않음. 입력칸이 늦게 따라오지 않게 router 대신 history 사용 */
const replaceUrl = (href: string) => window.history.replaceState(null, "", href);

function ViewAll({ view, count }: { view: View; count?: number }) {
  const params = useSearchParams();
  return (
    <Link href={salesHref(params, { view })} className="flex items-center gap-0.5 text-[13px] font-medium text-primary-deep hover:underline">
      전체보기{count !== undefined && ` ${count.toLocaleString()}`} <ChevronRight size={14} aria-hidden />
    </Link>
  );
}

function Pager({ total, page, hasNext, onPage }: { total: number; page: number; hasNext: boolean; onPage: (page: number) => void }) {
  if (total === 0) return null;
  return (
    <div className="flex items-center justify-between border-t border-line px-5 py-3 text-[12px] text-ink-faint">
      <span className="tabular-nums">전체 {total.toLocaleString()}건, {page + 1}쪽</span>
      <span className="flex gap-2">
        <button type="button" className={cn(FIELD, "disabled:opacity-40")} disabled={page === 0} onClick={() => onPage(page - 1)}>이전</button>
        <button type="button" className={cn(FIELD, "disabled:opacity-40")} disabled={!hasNext} onClick={() => onPage(page + 1)}>다음</button>
      </span>
    </div>
  );
}

function Table({ head, rows, foot, empty }: { head: string[]; rows: { key: string; cells: React.ReactNode[] }[]; foot?: React.ReactNode[]; empty: string }) {
  if (rows.length === 0) return <p className="px-5 py-10 text-center text-[13px] text-ink-faint">{empty}</p>;
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-[13px]">
        <thead className="text-[12px] text-ink-faint">
          <tr>{head.map((h) => <th key={h} className={cn(TH, h === "회사 매출" && COMPANY_CELL)}>{h}</th>)}</tr>
        </thead>
        <tbody>
          {rows.map((row) => <tr key={row.key} className="border-t border-line">{row.cells.map((cell, i) => <td key={i} className={cn(TD, head[i] === "회사 매출" && COMPANY_CELL)}>{cell}</td>)}</tr>)}
        </tbody>
        {foot && (
          <tfoot className="bg-fill font-bold">
            <tr>{foot.map((cell, i) => <td key={i} className={cn(TD, head[i] === "회사 매출" && COMPANY_CELL)}>{cell}</td>)}</tr>
          </tfoot>
        )}
      </table>
    </div>
  );
}

/** 직전 같은 일수와의 차이 */
function Compare({ now, before, format }: { now: number; before: number; format: (v: number) => string }) {
  const diff = now - before;
  return <p className="mt-1 text-[12px] text-ink-faint tabular-nums">직전 {format(before)}{diff !== 0 && ` (${diff > 0 ? "+" : ""}${format(diff)})`}</p>;
}

function Summary({ report }: { report: SalesReport }) {
  const { summary, previous } = report;
  const items: { label: string; key: keyof Amounts; hint: string; count?: keyof Amounts }[] = [
    { label: "총 거래액", key: "gross", hint: "기간에 결제된 금액", count: "salesCount" },
    { label: "환불액", key: "refund", hint: "기간에 환불된 금액", count: "refundCount" },
    { label: "순 거래액", key: "net", hint: "총 거래액 - 환불액" },
    { label: "크리에이터 몫", key: "creatorShare", hint: "순 거래액 - 회사 매출. 지급 완료 아님" },
    { label: "회사 매출", key: "netFee", hint: "수수료. 토스 수수료, 부가세 차감 전" },
  ];
  return (
    <div className={cn(CARD, "grid sm:grid-cols-2 xl:grid-cols-5")}>
      {items.map((item) => (
        <div key={item.key} className={cn("border-line px-5 py-4 not-first:border-t sm:border-t-0 xl:not-first:border-l", item.key === "netFee" && "bg-primary/10")}>
          <p className="text-[13px] text-ink-sub">{item.label}{item.count && <span className="ml-1.5 text-ink-faint">{summary[item.count].toLocaleString()}건</span>}</p>
          <p className={cn("mt-1 text-[24px] leading-8 font-bold tracking-[-0.5px] tabular-nums", item.key === "netFee" && "text-[30px]")}>{money(summary[item.key])}</p>
          <Compare now={summary[item.key]} before={previous[item.key]} format={won} />
          <p className="mt-2 text-[11px] text-ink-faint">{item.hint}</p>
        </div>
      ))}
    </div>
  );
}

function Check({ report }: { report: SalesReport }) {
  const failures = verify(report);
  return failures.length ? (
    <p role="alert" className="rounded-lg bg-danger-soft px-4 py-3 text-[13px] font-bold text-danger">
      합계가 맞지 않아요: {failures.join(", ")}. 이 화면의 숫자를 사용하지 말고 개발 담당자에게 알려 주세요.
    </p>
  ) : (
    <p className="text-[12px] text-ink-faint">합계 확인: 일별 합과 기간 합계, 계산식이 일치해요.</p>
  );
}

function Issues({ issues, preview }: { issues: SalesReport["issues"]; preview?: boolean }) {
  return (
    <Section title={`확인 필요 결제 ${issues.length}건`}
      aside={preview && issues.length > PREVIEW ? <ViewAll view="issues" count={issues.length} /> : "기간과 관계없이 남아 있는 것 전부"}>
      <Table empty="확인이 필요한 결제가 없어요" head={["상태", "주문번호", "금액", "발생 시각", "코드"]}
        rows={(preview ? issues.slice(0, PREVIEW) : issues).map((issue) => ({
          key: `${issue.type}-${issue.orderId}`,
          cells: [<b key="t" className="text-danger">{ISSUES[issue.type]}</b>, issue.orderId, won(issue.amount), koreaDateTime(issue.occurredAt), issue.code ?? "-"],
        }))} />
    </Section>
  );
}

const DAILY_HEAD = ["날짜", "판매", "총 거래액", "환불", "환불액", "순 거래액", "크리에이터 몫", "회사 매출"];

const amountCells = (a: Amounts) => [
  `${a.salesCount}건`, won(a.gross), `${a.refundCount}건`, won(a.refund), money(a.net), money(a.creatorShare), money(a.netFee),
];

function Daily({ report, preview }: { report: SalesReport; preview?: boolean }) {
  const newest: DailyAmounts[] = [...report.daily].reverse();
  return (
    <Section title="일별 집계" aside={preview ? <ViewAll view="daily" count={report.daily.length} /> : "최신 날짜부터"}>
      <Table empty="기록이 없어요" head={DAILY_HEAD}
        rows={(preview ? newest.slice(0, PREVIEW) : newest).map((d) => ({ key: d.date, cells: [d.date, ...amountCells(d)] }))}
        foot={["기간 합계", ...amountCells(report.summary)]} />
    </Section>
  );
}

const GROUP_HEAD = ["판매", "총 거래액", "환불", "환불액", "순 거래액", "크리에이터 몫", "회사 매출"];

const collectionRow = (c: CollectionSales) => ({ key: c.collectionId, cells: [c.title, seller(c.sellerUsername), ...amountCells(c)] });
const sellerRow = (s: SellerSales) => ({ key: s.sellerId, cells: [seller(s.sellerUsername), ...amountCells(s)] });

/** 컬렉션별, 크리에이터별 전체. 모든 쪽의 합이 기간 합계와 다르면 알려 줌 */
function AllGroups<T extends CollectionSales | SellerSales>({ kind, title, head, row, period, summary }: {
  kind: "collections" | "sellers";
  title: string;
  head: string[];
  row: (item: T) => { key: string; cells: React.ReactNode[] };
  period: Period;
  summary: Amounts;
}) {
  const [page, setPage] = useState(0);
  const { data, isError, error } = useSalesGroups<T>(kind, period, page);
  const pageData: SalesPage<T> | undefined = data;
  const mismatch = pageData && (Object.keys(summary) as (keyof Amounts)[]).some((key) => pageData.totals[key] !== summary[key]);
  return (
    <Section title={title} aside="순 거래액이 큰 순서">
      {isError ? (
        <ErrorState message={errorMessage(error)} />
      ) : !pageData ? (
        <Skeleton className="m-5 h-40" />
      ) : (
        <>
          {mismatch && (
            <p role="alert" className="bg-danger-soft px-5 py-3 text-[13px] font-bold text-danger">
              이 목록의 합이 기간 합계와 달라요. 다시 불러와도 같으면 개발 담당자에게 알려 주세요.
            </p>
          )}
          <Table empty="아직 판매가 없어요" head={[...head, ...GROUP_HEAD]} rows={pageData.items.map(row)}
            foot={["전체 합계", ...head.slice(1).map(() => ""), ...amountCells(pageData.totals)]} />
          <Pager total={pageData.total} page={page} hasNext={pageData.hasNext} onPage={setPage} />
        </>
      )}
    </Section>
  );
}

function Ledger({ period, preview }: { period: Period; preview?: boolean }) {
  const params = useSearchParams();
  // 요약의 미리보기는 종류를 고를 수 없으므로 전부
  const type = preview ? "" : ledgerTypeFrom(params);
  const [page, setPage] = useState(0);
  const { data, isError, error } = useSalesLedger(period, type, page, true);
  return (
    <Section title="거래 원장" aside={
      <div className="flex items-center gap-3">
        {!preview && (
          <select className={FIELD} aria-label="거래 종류" value={type} onChange={(e) => { replaceUrl(salesHref(params, { type: e.target.value })); setPage(0); }}>
            <option value="">판매와 환불</option>
            <option value="SALE">판매만</option>
            <option value="REFUND">환불만</option>
          </select>
        )}
        <a href={ledgerCsvUrl(period)} download className={cn(FIELD, "flex items-center gap-1.5 font-bold text-ink hover:bg-fill")}>
          <Download size={14} aria-hidden /> CSV (기간 전체)
        </a>
        {preview && <ViewAll view="ledger" count={data?.total} />}
      </div>
    }>
      {isError ? (
        <ErrorState message={errorMessage(error)} />
      ) : !data ? (
        <Skeleton className="m-5 h-40" />
      ) : (
        <>
          <Table empty="이 기간에 거래가 없어요" head={["일시 (한국 시간)", "구분", "주문번호", "컬렉션", "판매자", "수단", "금액", "수수료율", "크리에이터 몫", "회사 매출"]}
            rows={(preview ? data.items.slice(0, PREVIEW) : data.items).map((row) => ({
              key: `${row.type}-${row.purchaseId}`,
              cells: [
                koreaDateTime(row.occurredAt), row.type === "SALE" ? "판매" : <b key="r" className="text-danger">환불</b>,
                <span key="o" className="text-[12px] text-ink-sub">{row.orderId}</span>, row.collectionTitle, seller(row.sellerUsername),
                row.method ?? "-", money(row.amount), `${Math.round(row.feeRate * 100)}%`, money(row.creatorShare), money(row.fee),
              ],
            }))} />
          {!preview && <Pager total={data.total} page={page} hasNext={data.hasNext} onPage={setPage} />}
        </>
      )}
    </Section>
  );
}

function Overview({ report, period }: { report: SalesReport; period: Period }) {
  return (
    <>
      <Summary report={report} />
      <Check report={report} />
      {report.issues.length > 0 && <Issues issues={report.issues} preview />}

      <Section title="일별 총 거래액">
        <div className="px-5 py-4">
          <TrendChart days={report.daily.map((d) => ({ date: d.date, count: d.gross }))} label="총 거래액" unit="원" />
        </div>
      </Section>

      <Daily report={report} preview />

      <div className="grid items-start gap-5 2xl:grid-cols-2">
        <Section title="컬렉션별 판매" aside={<ViewAll view="collections" />}>
          <Table empty="아직 판매가 없어요" head={["컬렉션", "판매", "환불", "순 거래액", "회사 매출"]}
            rows={report.collections.slice(0, PREVIEW).map((c) => ({
              key: c.collectionId,
              cells: [c.title, `${c.salesCount}건`, `${c.refundCount}건`, money(c.net), money(c.netFee)],
            }))} />
        </Section>
        <Section title="크리에이터별 판매" aside={<ViewAll view="sellers" />}>
          <Table empty="아직 판매가 없어요" head={["크리에이터", "판매", "환불", "순 거래액", "크리에이터 몫", "회사 매출"]}
            rows={report.sellers.slice(0, PREVIEW).map((s) => ({
              key: s.sellerId,
              cells: [seller(s.sellerUsername), `${s.salesCount}건`, `${s.refundCount}건`, money(s.net), money(s.creatorShare), money(s.netFee)],
            }))} />
        </Section>
      </div>

      <Ledger period={period} preview />

      <Section title="집계 기준과 한계">
        <ul className="list-disc space-y-1 py-4 pr-5 pl-9 text-[13px] text-ink-sub">
          <li>판매는 토스 승인 시각, 환불은 서버가 취소를 확인한 시각의 날짜에 잡아요.</li>
          <li>수수료는 구매할 때 저장한 금액의 합이에요. 지금 수수료율로 다시 계산하지 않아요.</li>
          <li>삭제하거나 숨긴 컬렉션, 탈퇴한 판매자의 금액도 포함해요.</li>
          <li>뒤늦게 복구된 결제는 승인 날짜에 들어가서, 지난 기간의 합계가 늘 수 있어요. 마감 자료는 CSV를 집계 시각과 함께 보관해 주세요.</li>
          <li>부분 취소와 전달받지 못한 취소 알림은 반영되지 않아요. 정산 전에 토스 상점관리자와 대조해 주세요.</li>
        </ul>
      </Section>
    </>
  );
}

/** useSearchParams를 쓰는 부분은 Suspense 안에 둠 */
export function SalesScreen() {
  return (
    <Suspense fallback={<Skeleton className="m-8 h-72" />}>
      <SalesContent />
    </Suspense>
  );
}

function SalesContent() {
  const params = useSearchParams();
  const requested = params?.get("view") ?? "";
  const view: View = VIEWS.find((v) => v.key === requested)?.key ?? "";
  const [today] = useState(() => koreaToday());
  const period = periodFrom(params, today);
  const setPeriod = (next: Period) => replaceUrl(salesHref(params, next));
  const invalid = periodError(period, today);
  const router = useRouter();
  // 매출표는 연도로 고르므로 기간 선택을 쓰지 않음
  const yearly = view === "statement";
  const openMonth = (month: string) => {
    router.push(salesHref(params, { view: "ledger", type: "", ...monthPeriod(month, today) }));
  };
  const { data, isError, error, refetch, isPlaceholderData } = useSalesReport(period, !invalid);
  const selected = PRESETS.find(({ key }) => {
    const p = presetPeriod(key, today);
    return p.from === period.from && p.to === period.to;
  })?.key;

  return (
    <div className="space-y-5 px-8 py-8 print:p-0">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">매출 현황</h1>
          <p className="mt-1 text-[13px] text-ink-sub print:hidden">
            {data && !yearly ? `${data.from} ~ ${data.to}, 한국 시간. ${koreaDateTime(data.generatedAt)} 집계` : "최고 관리자만 볼 수 있어요."}
          </p>
        </div>
        <div className={cn("flex flex-wrap items-center gap-2 print:hidden", yearly && "hidden")}>
          {PRESETS.map(({ key, label }) => (
            <button key={key} type="button" aria-pressed={selected === key} onClick={() => setPeriod(presetPeriod(key, today))}
              className={cn(FIELD, selected === key && "border-primary bg-primary font-bold text-white")}>
              {label}
            </button>
          ))}
          <input type="date" className={FIELD} aria-label="시작일" max={today} value={period.from} onChange={(e) => setPeriod({ ...period, from: e.target.value })} />
          <span className="text-ink-faint">~</span>
          <input type="date" className={FIELD} aria-label="종료일" max={today} value={period.to} onChange={(e) => setPeriod({ ...period, to: e.target.value })} />
        </div>
      </div>

      <nav aria-label="매출 보기" className="flex flex-wrap gap-1 border-b border-line print:hidden">
        {VIEWS.map((v) => (
          <Link key={v.key} href={salesHref(params, { view: v.key })} aria-current={view === v.key ? "page" : undefined}
            className={cn("-mb-px border-b-2 px-3 py-2 text-[13px]", view === v.key ? "border-primary font-bold text-ink" : "border-transparent text-ink-sub hover:text-ink")}>
            {v.label}
          </Link>
        ))}
      </nav>

      {yearly ? (
        <Statement thisYear={Number(today.slice(0, 4))} onMonth={openMonth} />
      ) : invalid ? (
        <p role="alert" className={cn(CARD, "px-5 py-10 text-center text-[13px] text-danger")}>{invalid}</p>
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : !data ? (
        <Skeleton className="h-72" />
      ) : (
        // 기간을 바꾼 직후에는 이전 기간의 숫자가 남아 있으므로 흐리게 표시
        <div key={`${period.from}-${period.to}`} className={cn("space-y-5", isPlaceholderData && "opacity-40")} aria-busy={isPlaceholderData}>
          {view !== "" && (
            <Link href={salesHref(params, { view: "" })} className="flex w-fit items-center gap-0.5 text-[13px] text-ink-sub hover:text-ink">
              <ChevronLeft size={14} aria-hidden /> 요약으로
            </Link>
          )}
          {view === "" && <Overview report={data} period={period} />}
          {view === "daily" && <Daily report={data} />}
          {view === "collections" && (
            <AllGroups kind="collections" title="컬렉션별 판매 전체" head={["컬렉션", "판매자"]} row={collectionRow} period={period} summary={data.summary} />
          )}
          {view === "sellers" && (
            <AllGroups kind="sellers" title="크리에이터별 판매 전체" head={["크리에이터"]} row={sellerRow} period={period} summary={data.summary} />
          )}
          {view === "ledger" && <Ledger period={period} />}
          {view === "issues" && <Issues issues={data.issues} />}
        </div>
      )}
    </div>
  );
}
