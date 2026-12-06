import { HttpError, RawResponse, type Ctx, type Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";
import { CREATOR_FEE_RATE } from "../feeRate.ts";

/** 매출 현황 mock (#442). 모든 합계를 아래의 구매 목록 하나에서 계산해 서로 어긋나지 않게 함 */
const DAY = 86_400_000;
const PAGE = 20;

interface Purchase {
  id: number;
  orderId: string;
  collectionId: string;
  title: string;
  seller: string | null;
  method: string;
  amount: number;
  feeRate: number;
  fee: number;
  soldAt: number;
  refundedAt: number | null;
}

const COLLECTIONS = [
  { title: "성수 카페 지도", seller: "mock_walker", price: 4900, feeRate: CREATOR_FEE_RATE },
  { title: "마포 야장 모음", seller: "mock_user", price: 3000, feeRate: CREATOR_FEE_RATE },
  { title: "비 오는 날 서울", seller: "mock_cafe", price: 9900, feeRate: CREATOR_FEE_RATE },
  { title: "퇴근길 산책 코스", seller: null, price: 500, feeRate: CREATOR_FEE_RATE },
];

function purchases(now = Date.now()): Purchase[] {
  const list: Purchase[] = [];
  // 요청 시각이 아니라 오늘(한국 시간)의 0시를 기준으로 해야 다시 불러와도 거래의 날짜가 바뀌지 않음
  const today = Math.floor((now + 9 * 3_600_000) / DAY) * DAY - 9 * 3_600_000;
  for (let back = 75; back >= 0; back--) {
    for (let n = 0; n < (back * 7) % 4; n++) {
      const id = list.length + 1;
      const c = (back + n * 3) % COLLECTIONS.length;
      const { title, seller, price, feeRate } = COLLECTIONS[c];
      const soldAt = today - back * DAY + (n + 1) * 60_000;
      // 환불 여부도 날짜로만 정함. 현재 시각과 비교하면 같은 날에도 건수가 달라짐
      const refunded = id % 11 === 0 && back >= 2;
      list.push({
        id, orderId: `pmock${String(id).padStart(8, "0")}`, collectionId: `00000000-0000-0000-0000-00000000000${c + 1}`,
        title, seller, method: n % 2 ? "카드" : "간편결제", amount: price, feeRate, fee: Math.round(price * feeRate),
        soldAt, refundedAt: refunded ? soldAt + 2 * DAY : null,
      });
    }
  }
  return list;
}

const koreaDate = (at: number) => new Date(at + 9 * 3_600_000).toISOString().slice(0, 10);

function entries(list: Purchase[]) {
  return list.flatMap((p) => {
    const row = (type: "SALE" | "REFUND", at: number) => {
      const sign = type === "SALE" ? 1 : -1;
      return {
        type, occurredAt: new Date(at).toISOString(), date: koreaDate(at), purchaseId: String(p.id), orderId: p.orderId,
        collectionId: p.collectionId, collectionTitle: p.title, sellerUsername: p.seller, method: p.method,
        amount: sign * p.amount, feeRate: p.feeRate, fee: sign * p.fee, creatorShare: sign * (p.amount - p.fee),
      };
    };
    return p.refundedAt ? [row("SALE", p.soldAt), row("REFUND", p.refundedAt)] : [row("SALE", p.soldAt)];
  });
}

type Entry = ReturnType<typeof entries>[number];

function amounts(rows: Entry[]) {
  const sales = rows.filter((r) => r.type === "SALE");
  const refunds = rows.filter((r) => r.type === "REFUND");
  const sum = (list: Entry[], key: "amount" | "fee") => list.reduce((total, r) => total + Math.abs(r[key]), 0);
  const gross = sum(sales, "amount");
  const refund = sum(refunds, "amount");
  const fee = sum(sales, "fee");
  const refundedFee = sum(refunds, "fee");
  return {
    salesCount: sales.length, gross, refundCount: refunds.length, refund, net: gross - refund,
    fee, refundedFee, netFee: fee - refundedFee, creatorShare: gross - refund - (fee - refundedFee),
  };
}

function grouped(rows: Entry[], key: (r: Entry) => string) {
  const groups = new Map<string, Entry[]>();
  for (const r of rows) groups.set(key(r), [...(groups.get(key(r)) ?? []), r]);
  return [...groups.values()].map((list) => ({ first: list[0], ...amounts(list) })).sort((a, b) => b.net - a.net || Number(a.first.purchaseId) - Number(b.first.purchaseId));
}

const byCollection = (rows: Entry[]) =>
  grouped(rows, (r) => r.collectionId).map(({ first, ...a }) => ({
    collectionId: first.collectionId, title: first.collectionTitle, sellerUsername: first.sellerUsername, ...a,
  }));

const bySeller = (rows: Entry[]) =>
  grouped(rows, (r) => r.sellerUsername ?? "").map(({ first, ...a }) => ({
    sellerId: first.sellerUsername ?? "withdrawn-1", sellerUsername: first.sellerUsername, ...a,
  }));

function paged<T>(items: T[], query: URLSearchParams) {
  const page = Math.max(0, Number(query.get("page")) || 0);
  return { items: items.slice(page * PAGE, (page + 1) * PAGE), total: items.length, hasNext: (page + 1) * PAGE < items.length };
}

export function groups(kind: "collections" | "sellers", query: URLSearchParams, now = Date.now()) {
  const { from, to } = period(query);
  const rows = within(entries(purchases(now)), from, to);
  return { ...paged<object>(kind === "collections" ? byCollection(rows) : bySeller(rows), query), totals: amounts(rows) };
}

export function monthly(query: URLSearchParams, now = Date.now()) {
  const year = Number(query.get("year"));
  const today = koreaDate(now);
  const thisYear = Number(today.slice(0, 4));
  if (!Number.isInteger(year) || year < 2000 || year > thisYear) throw new HttpError(400, "INVALID_INPUT", "연도를 확인해 주세요.");
  const rows = entries(purchases(now)).filter((r) => r.date.startsWith(`${year}-`));
  const last = year === thisYear ? Number(today.slice(5, 7)) : 12;
  return {
    year, generatedAt: new Date(now).toISOString(),
    months: Array.from({ length: last }, (_, i) => {
      const month = `${year}-${String(i + 1).padStart(2, "0")}`;
      return { month, closed: month < today.slice(0, 7), ...amounts(rows.filter((r) => r.date.startsWith(month))) };
    }),
    total: amounts(rows),
  };
}

export function monthlyCsv(query: URLSearchParams, now = Date.now()) {
  const { months, total, generatedAt } = monthly(query, now);
  const line = (label: string, a: ReturnType<typeof amounts>) =>
    [label, a.salesCount, a.gross, a.refundCount, a.refund, a.net, a.fee, a.refundedFee, a.creatorShare, a.netFee].join(",");
  const lines = [
    "월,판매 건수,총 거래액,환불 건수,환불액,순 거래액,판매 수수료,환불 수수료,크리에이터 몫,회사 매출",
    ...months.map((m) => line(m.closed ? m.month : `${m.month} (진행 중)`, m)),
    line("연간 합계", total),
    `집계 시각(UTC),${generatedAt}`,
    csvText("부가세, PG 수수료, 원천징수를 계산하지 않은 금액"),
  ];
  return `\uFEFF${lines.join("\r\n")}\r\n`;
}

const attachment = (name: string, body: string) =>
  new RawResponse(200, { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": `attachment; filename="${name}"` }, body);

function period(query: URLSearchParams) {
  const from = query.get("from") ?? "";
  const to = query.get("to") ?? "";
  const length = (Date.parse(to) - Date.parse(from)) / DAY + 1;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(from) || !/^\d{4}-\d{2}-\d{2}$/.test(to) || !(length >= 1 && length <= 366)) {
    throw new HttpError(400, "INVALID_INPUT", "기간을 확인해 주세요.");
  }
  return { from, to, length };
}

const within = (rows: Entry[], from: string, to: string) => rows.filter((r) => r.date >= from && r.date <= to);
const newest = (a: Entry, b: Entry) => b.occurredAt.localeCompare(a.occurredAt) || Number(b.purchaseId) - Number(a.purchaseId);
const shift = (date: string, days: number) => new Date(Date.parse(date) + days * DAY).toISOString().slice(0, 10);

export function report(query: URLSearchParams, now = Date.now()) {
  const { from, to, length } = period(query);
  const all = entries(purchases(now));
  const rows = within(all, from, to);
  return {
    from, to, generatedAt: new Date(now).toISOString(),
    summary: amounts(rows),
    previous: amounts(within(all, shift(from, -length), shift(from, -1))),
    daily: Array.from({ length }, (_, i) => {
      const date = shift(from, i);
      return { date, ...amounts(rows.filter((r) => r.date === date)) };
    }),
    collections: byCollection(rows).slice(0, 10),
    sellers: bySeller(rows).slice(0, 10),
    issues: [
      { type: "STUCK_APPROVING", orderId: "pmockstuck0001", amount: 4900, occurredAt: new Date(now - 3 * 3_600_000).toISOString(), code: "INQUIRY_UNRESOLVED" },
      { type: "PG_MISMATCH", orderId: "pmockcheck0002", amount: 9900, occurredAt: new Date(now - 2 * DAY).toISOString(), code: "CANCEL_NOT_FULL" },
    ],
  };
}

export function ledger(query: URLSearchParams, now = Date.now()) {
  const { from, to } = period(query);
  const type = query.get("type");
  if (type && type !== "SALE" && type !== "REFUND") throw new HttpError(400, "INVALID_INPUT", "거래 종류를 확인해 주세요.");
  return within(entries(purchases(now)), from, to).filter((r) => !type || r.type === type).sort(newest);
}

/** 쉼표와 따옴표를 감싸고, 표 계산 프로그램이 수식으로 읽는 글자로 시작하면 앞에 '를 붙임 */
export const csvText = (value: string) => `"${(/^[=+\-@\t\r]/.test(value) ? `'${value}` : value).replaceAll('"', '""')}"`;

export function csv(query: URLSearchParams, now = Date.now()) {
  const head = "구분,일시(한국 시간),구매 ID,주문번호,컬렉션,판매자,결제 수단,금액,수수료율,크리에이터 몫,회사 매출";
  const lines = ledger(query, now).map((r) =>
    [
      r.type === "SALE" ? "판매" : "환불", new Date(Date.parse(r.occurredAt) + 9 * 3_600_000).toISOString().slice(0, 19).replace("T", " "),
      r.purchaseId, csvText(r.orderId), csvText(r.collectionTitle), csvText(r.sellerUsername ?? "탈퇴한 사용자"), csvText(r.method),
      r.amount, r.feeRate, r.creatorShare, r.fee,
    ].join(","),
  );
  // BOM이 없으면 엑셀에서 한글이 깨짐
  return `\uFEFF${[head, ...lines].join("\r\n")}\r\n`;
}

/** 돈 정보는 최고 관리자만 */
function superOnly(handler: (ctx: Ctx) => unknown) {
  return (ctx: Ctx) => {
    if (ctx.adminAccountId !== "mock-super-admin") throw new HttpError(403, "FORBIDDEN", "최고 관리자만 볼 수 있어요.");
    return handler(ctx);
  };
}

export const adminSalesRoutes: Route[] = [
  { method: "GET", path: "/api/v1/admin/sales/report", handler: superOnly(({ query }) => report(query)) },
  {
    method: "GET",
    path: "/api/v1/admin/sales/ledger",
    handler: superOnly(({ query }) => paged(ledger(query), query)),
  },
  { method: "GET", path: "/api/v1/admin/sales/collections", handler: superOnly(({ query }) => groups("collections", query)) },
  { method: "GET", path: "/api/v1/admin/sales/sellers", handler: superOnly(({ query }) => groups("sellers", query)) },
  {
    method: "GET",
    path: "/api/v1/admin/sales/ledger.csv",
    handler: superOnly(({ query }) => {
      const { from, to } = period(query);
      return attachment(`sales-ledger-${from}_${to}.csv`, csv(query));
    }),
  },
  { method: "GET", path: "/api/v1/admin/sales/monthly", handler: superOnly(({ query }) => monthly(query)) },
  {
    method: "GET",
    path: "/api/v1/admin/sales/monthly.csv",
    handler: superOnly(({ query }) => {
      const body = monthlyCsv(query);
      return attachment(`sales-monthly-${Number(query.get("year"))}.csv`, body);
    }),
  },
].map((route) => requireAdmin(route as Route));
