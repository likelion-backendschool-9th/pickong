import type { Amounts, Period, SalesReport, SalesStatement } from "../_api/salesApi";

const DAY = 86_400_000;
export const MAX_DAYS = 366;

/** 표에서 회사 매출 칸을 강조. 표마다 가장 오른쪽에 둠 */
export const COMPANY_CELL = "bg-primary/10 text-[15px] font-bold print:text-[11px]";

export const won = (value: number) => `${value < 0 ? "-" : ""}${Math.abs(value).toLocaleString("ko-KR")}원`;

/** 한국 시간의 오늘 (YYYY-MM-DD) */
export const koreaToday = (now = new Date()) => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Seoul" }).format(now);

export const koreaDateTime = (at: string) =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul", dateStyle: "short", timeStyle: "medium" }).format(new Date(at));

const shift = (date: string, days: number) => new Date(Date.parse(date) + days * DAY).toISOString().slice(0, 10);

export type Preset = "thisMonth" | "lastMonth" | "last7" | "last30";

export function presetPeriod(preset: Preset, today: string): Period {
  const first = `${today.slice(0, 8)}01`;
  if (preset === "thisMonth") return { from: first, to: today };
  if (preset === "lastMonth") {
    const last = shift(first, -1);
    return { from: `${last.slice(0, 8)}01`, to: last };
  }
  return { from: shift(today, preset === "last7" ? -6 : -29), to: today };
}

/** 문제가 없으면 null */
export function periodError({ from, to }: Period, today: string): string | null {
  if (!from || !to) return "시작일과 종료일을 모두 골라 주세요.";
  if (from > to) return "시작일이 종료일보다 늦어요.";
  if (to > today) return "오늘 이후는 고를 수 없어요.";
  if ((Date.parse(to) - Date.parse(from)) / DAY + 1 > MAX_DAYS) return `한 번에 ${MAX_DAYS}일까지 볼 수 있어요.`;
  return null;
}

const KEYS: (keyof Amounts)[] = ["salesCount", "gross", "refundCount", "refund", "net", "fee", "refundedFee", "netFee", "creatorShare"];

const identities = (a: Amounts) =>
  KEYS.every((key) => Number.isSafeInteger(a[key])) &&
  a.net === a.gross - a.refund &&
  a.netFee === a.fee - a.refundedFee &&
  a.creatorShare === a.net - a.netFee;

/** 서버가 준 숫자끼리 맞는지 확인. 틀린 항목의 설명을 돌려 줌 (비어 있으면 일치) */
export function verify(report: SalesReport): string[] {
  const failures: string[] = [];
  if (!identities(report.summary)) failures.push("기간 합계의 계산식");
  const broken = report.daily.filter((day) => !identities(day)).map((day) => day.date);
  if (broken.length) failures.push(`일별 계산식 (${broken.join(", ")})`);
  const differing = KEYS.filter((key) => report.daily.reduce((sum, day) => sum + day[key], 0) !== report.summary[key]);
  if (differing.length) failures.push("일별 합과 기간 합계");
  const days = (Date.parse(report.to) - Date.parse(report.from)) / DAY + 1;
  if (report.daily.length !== days || report.daily.some((day, i) => day.date !== shift(report.from, i))) failures.push("빠진 날짜");
  return failures;
}

/** 그 달의 첫날부터 말일까지. 진행 중인 달은 오늘까지 */
export function monthPeriod(month: string, today: string): Period {
  const [year, number] = month.split("-").map(Number);
  const last = new Date(Date.UTC(year, number, 0)).toISOString().slice(0, 10);
  return { from: `${month}-01`, to: last > today ? today : last };
}

/** 월별 합과 연간 합계, 계산식 확인 (비어 있으면 일치) */
export function verifyStatement(statement: SalesStatement): string[] {
  const failures: string[] = [];
  if (!identities(statement.total)) failures.push("연간 합계의 계산식");
  const broken = statement.months.filter((m) => !identities(m)).map((m) => m.month);
  if (broken.length) failures.push(`월별 계산식 (${broken.join(", ")})`);
  if (KEYS.some((key) => statement.months.reduce((sum, m) => sum + m[key], 0) !== statement.total[key])) failures.push("월별 합과 연간 합계");
  if (statement.months.some((m, i) => m.month !== `${statement.year}-${String(i + 1).padStart(2, "0")}`)) failures.push("빠진 달");
  return failures;
}

/**
 * 월별 회사 매출 통계. 첫 거래가 있는 달부터 셈
 * - 평균, 최고, 전월 대비는 마감한 달만. 진행 중인 달과 비교하면 늘 줄어든 것처럼 보임
 * - change는 바로 전 마감 달이 0 이하면 null (비율이 뜻을 잃음)
 */
export function statementStats({ months, total }: SalesStatement) {
  const first = months.findIndex((m) => m.salesCount > 0 || m.refundCount > 0);
  const closed = first < 0 ? [] : months.slice(first).filter((m) => m.closed);
  const [before, last] = [closed.at(-2), closed.at(-1)];
  return {
    current: months.find((m) => !m.closed) ?? null,
    last: last ?? null,
    change: before && last && before.netFee > 0 ? (last.netFee - before.netFee) / before.netFee : null,
    average: closed.length ? Math.round(closed.reduce((n, m) => n + m.netFee, 0) / closed.length) : null,
    closedCount: closed.length,
    best: closed.length ? closed.reduce((a, b) => (b.netFee > a.netFee ? b : a)) : null,
    refundRate: total.gross > 0 ? total.refund / total.gross : null,
  };
}
