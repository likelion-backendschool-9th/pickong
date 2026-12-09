import { currentUserId } from "./auth.ts";
import { randomUUID } from "node:crypto";
import { db, findUser, ME_ID } from "../db.ts";
import { CREATOR_CATEGORIES, normalizeChannelUrl, trimEdges } from "../lib/creator.ts";
import { HttpError, RawResponse, type Route } from "../router.ts";
import { accrual, publicRow, saleDto, salesOf, settlementPage, settlementRows } from "./settlementLedger.ts";
import { gradeOf } from "../lib/creatorGrades.ts";

/* 크리에이터 신청 · 심사 · 정산 계좌 · 수익 (관리자 화면과 상태를 함께 씁니다) */

const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();

export type ApplicationStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface CreatorApplication {
  id: string;
  userId: string;
  category: string;
  channelUrl: string | null;
  intro: string;
  plan: string;
  status: ApplicationStatus;
  submittedAt: string;
  reviewedAt: string | null;
  rejectReason: string | null;
}

export const creatorState = {
  applications: [
    { id: "6f1c0a2e-7b34-4d1a-9c55-2a0e8f4b6d11", userId: "u-minsu", category: "FOOD", channelUrl: "https://blog.example.com/minsu", intro: "망원 · 합정 맛집을 3년째 기록하고 있어요.", plan: "동네별 점심 코스 컬렉션을 만들고 싶어요.", status: "PENDING", submittedAt: ago(1), reviewedAt: null, rejectReason: null },
    { id: "8c2d9b10-4e56-4a78-b901-33c4d5e6f702", userId: "u-haeun", category: "TRAVEL", channelUrl: "https://instagram.com/haeun.trip", intro: "주말마다 근교 당일치기를 다녀요.", plan: "경기 근교 당일치기 코스", status: "PENDING", submittedAt: ago(2), reviewedAt: null, rejectReason: null },
    { id: "a19e4c30-5f67-4b89-8d12-44e5f6071823", userId: "u-jimin", category: "CAFE", channelUrl: "https://instagram.com/jimin.cafe", intro: "성수 카페 전문", plan: "성수 숨은 카페 지도", status: "APPROVED", submittedAt: ago(60), reviewedAt: ago(58), rejectReason: null },
  ] as CreatorApplication[],
  /** 승인·정지 자격. 없으면 isCreator를 APPROVED로 봅니다. Mock에는 탈퇴 회원이 없습니다. */
  qualifications: db.creatorQualifications,
  /** 정산 계좌 (userId → 계좌). 계좌번호는 응답에서 가려서 보냅니다. */
  accounts: {
    "u-jimin": { bank: "국민은행", accountNumber: "123456789012", holder: "김지민", updatedAt: ago(30) },
    "u-walker": { bank: "신한은행", accountNumber: "110987654321", holder: "박성수", updatedAt: ago(2) },
    "u-minsu": { bank: "우리은행", accountNumber: "100212345678", holder: "이민수", updatedAt: ago(20) },
    "u-haeun": { bank: "하나은행", accountNumber: "210987654321", holder: "최하은", updatedAt: ago(15) },
  } as Record<string, { bank: string; accountNumber: string; holder: string; updatedAt: string }>,

};


export const maskAccount = (n: string) => (n.length <= 4 ? "*".repeat(n.length) : `${"*".repeat(n.length - 4)}${n.slice(-4)}`);

export function accountDto(userId: string) {
  const a = creatorState.accounts[userId];
  return a ? { bank: a.bank, accountNumberMasked: maskAccount(a.accountNumber), holder: a.holder, updatedAt: a.updatedAt } : null;
}

const byNewest = (left: CreatorApplication, right: CreatorApplication) =>
  right.submittedAt.localeCompare(left.submittedAt) || right.id.localeCompare(left.id);

export function sortedApplications(status: "PENDING" | "REVIEWED") {
  return creatorState.applications
    .filter((app) => (status === "PENDING" ? app.status === "PENDING" : app.status === "APPROVED" || app.status === "REJECTED"))
    .sort(byNewest);
}

export function pendingCreatorCount() {
  return sortedApplications("PENDING").length;
}

/** 응답에서 내부 userId를 뺍니다. */
function withoutUserId<T extends { userId: string }>(row: T): Omit<T, "userId"> {
  const copy: Partial<T> = { ...row };
  delete copy.userId;
  return copy as Omit<T, "userId">;
}

const applicationDto = (a: CreatorApplication | null) => (a ? withoutUserId(a) : null);

/** 승인 · 반려 처리 (관리자 화면에서 호출). 사유는 호출 전에 정규화합니다. */
export function reviewApplication(id: string, approve: boolean, rejectReason: string | null) {
  const app = creatorState.applications.find((item) => item.id === id);
  if (!app) throw new HttpError(404, "CREATOR_APPLICATION_NOT_FOUND", "크리에이터 신청을 찾을 수 없어요.");
  if (app.status !== "PENDING") throw new HttpError(409, "ALREADY_REVIEWED", "이미 심사한 신청이에요.");
  if (approve && !creatorState.accounts[app.userId]) {
    throw new HttpError(409, "PAYOUT_ACCOUNT_REQUIRED", "정산 계좌를 먼저 등록해 주세요.");
  }
  app.status = approve ? "APPROVED" : "REJECTED";
  app.reviewedAt = new Date().toISOString();
  app.rejectReason = approve ? null : rejectReason;
  if (approve) {
    const user = findUser(app.userId);
    if (user) user.isCreator = true;
    creatorState.qualifications[app.userId] = "APPROVED";
  }
  return app;
}

export function qualificationOf(userId: string) {
  return creatorState.qualifications[userId] ?? (findUser(userId)?.isCreator ? "APPROVED" : null);
}

function memberOverview(userId: string) {
  const qualification = qualificationOf(userId);
  const history = creatorState.applications.filter((app) => app.userId === userId).sort(byNewest).map((app) => applicationDto(app)!);
  return {
    status: qualification ?? history[0]?.status ?? "NONE",
    application: history[0] ?? null,
    history,
    account: accountDto(userId),
    feeRate: qualification === "APPROVED" || qualification === "SUSPENDED" ? gradeOf(userId).feeRate : null,
  };
}

function submitApplication(userId: string, body: { category?: unknown; intro?: unknown; plan?: unknown; channelUrl?: unknown } | undefined) {
  const qualification = qualificationOf(userId);
  if (qualification === "APPROVED" || qualification === "SUSPENDED") {
    throw new HttpError(409, "ALREADY_CREATOR", "이미 크리에이터 자격이 있어요.");
  }
  if (creatorState.applications.some((app) => app.userId === userId && app.status === "PENDING")) {
    throw new HttpError(409, "ALREADY_PENDING", "이미 심사 중인 신청이 있어요.");
  }
  // 계좌가 없으면 승인돼도 정산금을 보낼 수 없어 신청부터 막음
  if (!creatorState.accounts[userId]) throw new HttpError(409, "PAYOUT_ACCOUNT_REQUIRED", "정산 계좌를 먼저 등록해 주세요.");
  const category = typeof body?.category === "string" ? body.category : "";
  const intro = typeof body?.intro === "string" ? trimEdges(body.intro) : "";
  const plan = typeof body?.plan === "string" ? trimEdges(body.plan) : "";
  if (body?.channelUrl != null && typeof body.channelUrl !== "string") {
    throw new HttpError(400, "INVALID_INPUT", "채널 주소를 확인해 주세요.");
  }
  const channel = normalizeChannelUrl(typeof body?.channelUrl === "string" ? body.channelUrl : "");
  if (!CREATOR_CATEGORIES.some((item) => item.value === category)) throw new HttpError(400, "INVALID_INPUT", "활동 분야를 골라 주세요.");
  if (intro.length < 10) throw new HttpError(400, "INVALID_INPUT", "소개를 10자 이상 써 주세요.");
  if (!plan) throw new HttpError(400, "INVALID_INPUT", "만들고 싶은 컬렉션을 적어 주세요.");
  if (channel === undefined) throw new HttpError(400, "INVALID_INPUT", "채널 주소를 확인해 주세요.");
  const app: CreatorApplication = {
    id: randomUUID(),
    userId,
    category,
    channelUrl: channel,
    intro,
    plan,
    status: "PENDING",
    submittedAt: new Date().toISOString(),
    reviewedAt: null,
    rejectReason: null,
  };
  creatorState.applications.push(app);
  return app;
}

function memberSale(sale: Parameters<typeof saleDto>[0]) {
  const dto = saleDto(sale);
  return {
    collectionId: dto.collectionId,
    collectionTitle: dto.collectionTitle,
    soldAt: dto.soldAt,
    amount: dto.amount,
    fee: dto.fee,
    net: dto.net,
    refunded: dto.refunded,
    refundStatus: dto.refundStatus,
    settlementStatus: dto.settlementStatus,
  };
}

function memberSettlement(row: Parameters<typeof publicRow>[0]) {
  const dto = publicRow(row);
  return {
    requestedAt: dto.requestedAt,
    periodFrom: dto.periodFrom,
    periodTo: dto.periodTo,
    salesCount: dto.salesCount,
    salesAmount: dto.salesAmount,
    fee: dto.fee,
    preTaxAmount: dto.preTaxAmount,
    status: dto.status,
    paidAt: dto.paidAt,
  };
}

function earnings(userId: string, query: URLSearchParams) {
  const sales = salesOf(userId);
  const mine = settlementRows.filter((r) => r.userId === userId).sort((a, b) => b.requestedAt.localeCompare(a.requestedAt) || b.id.localeCompare(a.id));
  const payout = accrual(userId);
  const sum = (paid: boolean) => mine.filter((row) => (row.status === "PAID") === paid).reduce((n, row) => n + row.preTaxAmount, 0);
  return {
    summary: {
      totalSales: sales.filter((sale) => !sale.refunded).reduce((n, sale) => n + sale.amount, 0),
      unsettled: payout.share + payout.pendingShare,
      scheduled: sum(false),
      paidTotal: sum(true),
      feeRate: gradeOf(userId).feeRate,
    },
    payout,
    sales: settlementPage(sales.map(memberSale), query.get("page")),
    settlements: settlementPage(mine.map(memberSettlement), query.get("settlementPage")),
  };
}

export const creatorRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/me/creator/payout-account",
    includeErrorStatus: true,
    handler: (ctx) => {
      const userId = currentUserId(ctx) ?? ME_ID;
      const account = accountDto(userId);
      if (!account) throw new HttpError(404, "PAYOUT_ACCOUNT_NOT_FOUND", "등록된 정산 계좌가 없어요.");
      return account;
    },
  },
  {
    method: "GET",
    path: "/api/v1/me/creator",
    includeErrorStatus: true,
    handler: (ctx) => memberOverview(currentUserId(ctx) ?? ME_ID),
  },
  {
    method: "POST",
    path: "/api/v1/creators/apply",
    includeErrorStatus: true,
    handler: ({ body }) => {
      const created = submitApplication(ME_ID, body);
      return new RawResponse(201, { "Content-Type": "application/json" }, JSON.stringify(applicationDto(created)));
    },
  },
  {
    /** 정산 계좌 등록 · 변경. mock은 예금주 확인 없이 저장합니다. */
    method: "PUT",
    path: "/api/v1/me/creator/payout-account",
    delay: 500,
    handler: ({ body }) => {
      const bank = String(body?.bank ?? "").trim();
      const accountNumber = String(body?.accountNumber ?? "").replace(/\D/g, "");
      const holder = String(body?.holder ?? "").trim();
      if (!bank) throw new HttpError(400, "INVALID_INPUT", "은행을 골라 주세요.");
      if (accountNumber.length < 10 || accountNumber.length > 14) throw new HttpError(400, "INVALID_INPUT", "계좌번호는 숫자 10~14자리로 입력해 주세요.");
      if (!holder) throw new HttpError(400, "INVALID_INPUT", "예금주를 입력해 주세요.");
      creatorState.accounts[ME_ID] = { bank, accountNumber, holder, updatedAt: new Date().toISOString() };
      return accountDto(ME_ID);
    },
  },
  {
    method: "GET",
    path: "/api/v1/me/creator/earnings",
    handler: ({ query }) => {
      if (qualificationOf(ME_ID) !== "APPROVED") throw new HttpError(403, "NOT_CREATOR", "크리에이터 승인 후 볼 수 있어요.");
      return earnings(ME_ID, query);
    },
  },
];
