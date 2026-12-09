import { creatorSales } from "./adminCreatorSales.ts";
import { accrual, closeSellerMonth, creatorIds, processSettlement, publicRow, saleDto, salesOf, settlementById, settlementPage, settlementRows, type SettlementRow } from "./settlementLedger.ts";
import { normalizeReason, reasonError } from "../lib/reason.ts";
import { excerpt } from "../lib/reportContentComparison.ts";
import { buildReportTarget, resolveMockVisibility, type ReportSnapshotSource, type ReportVisibility } from "../lib/reportTarget.ts";
import { collectionDto, db, findUser, pauseIneligibleSales, postDto, removeRating } from "../db.ts";
import { HttpError, RawResponse, notFound, type Route } from "../router.ts";
import { requireAdmin, requireSuperAdmin } from "./adminAuth.ts";
import seoulDistricts from "../data/seoulDistricts.json" with { type: "json" };
import { accountDto, creatorState, pendingCreatorCount, reviewApplication, sortedApplications, type CreatorApplication } from "./creator.ts";
import { purchaseDto, refundDeadline } from "./payments.ts";
import { blocksPurchaseAccess, processingStatusOf, refundBlock } from "./refundRules.ts";

/*
 * 관리자 화면 mock. 회원과 별개인 관리자 계정(admin)으로 들어옵니다.
 * 크리에이터 심사만 관리자 세션과 CSRF를 확인합니다. 다른 관리자 mock은 화면의 로그인 게이트에 맡기며, 이 검증을 실제 백엔드 보안과 같은 것으로 보지 않습니다.
 */

const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();

type TargetType = "POST" | "COMMENT" | "USER" | "COLLECTION";
type ReportAction = "DISMISS" | "HIDE_CONTENT" | "SANCTION_USER";
type SanctionType = "WARNING" | "SUSPEND_7" | "SUSPEND_30" | "BAN";

interface ReportRow {
  id: string;
  targetType: TargetType;
  targetId: string;
  reportedUserId: string;
  reporterId: string;
  reason: string;
  detail: string;
  createdAt: string;
  status: "PENDING" | "RESOLVED";
  resolution: { action: ReportAction; memo: string; resolvedAt: string } | null;
  /** textScope는 비교에만 쓰고 응답에는 넣지 않습니다. currentBody가 있으면 대상 본문 대신 씁니다. */
  snapshot?: ReportSnapshotSource | null;
  currentBody?: string | null;
  visibility?: ReportVisibility;
  /** 신고 증거 사진 (#362, 신고 당시 게시물 사진 순서). 백엔드는 report_media 사진의 서명 주소 */
  images?: { url: string; order: number }[];
}

const reports: ReportRow[] = [
  {
    id: "rp-1",
    targetType: "POST",
    targetId: "post-5",
    reportedUserId: "u-walker",
    reporterId: "u-haeun",
    reason: "SPAM",
    detail: "같은 사진을 계속 올려요.",
    createdAt: ago(0.2),
    status: "PENDING",
    resolution: null,
    snapshot: { text: "광고 문구가 포함된 게시물이었어요.\n구매 링크가 반복됐어요.", imageUrl: "/images/photos/park.jpg" },
  },
  {
    id: "rp-2",
    targetType: "COMMENT",
    targetId: "cm-2",
    reportedUserId: "u-minsu",
    reporterId: "u-yujin",
    reason: "ABUSE",
    detail: "",
    createdAt: ago(0.6),
    status: "PENDING",
    resolution: null,
    visibility: "HIDDEN",
  },
  { id: "rp-3", targetType: "USER", targetId: "u-walker", reportedUserId: "u-walker", reporterId: "u-jimin", reason: "IMPERSONATION", detail: "다른 크리에이터를 사칭하는 것 같아요.", createdAt: ago(1), status: "PENDING", resolution: null },
  { id: "rp-4", targetType: "COLLECTION", targetId: "c-jimin-photo", reportedUserId: "u-jimin", reporterId: "u-minsu", reason: "COPYRIGHT", detail: "제 블로그 사진을 그대로 썼어요.", createdAt: ago(3), status: "RESOLVED", resolution: { action: "DISMISS", memo: "직접 촬영한 사진으로 확인", resolvedAt: ago(2) } },
  {
    id: "rp-5",
    targetType: "POST",
    targetId: "post-report-full",
    reportedUserId: "u-walker",
    reporterId: "u-haeun",
    reason: "ABUSE",
    detail: "첫 줄은 같고 뒷줄만 바뀌었어요.",
    createdAt: ago(0.15),
    status: "PENDING",
    resolution: null,
    snapshot: { text: "안녕하세요.\n부적절한 내용입니다.", imageUrl: null, textScope: "FULL" },
    currentBody: "안녕하세요.\n수정된 내용입니다.",
  },
  {
    id: "rp-6",
    targetType: "COMMENT",
    targetId: "comment-report-full",
    reportedUserId: "u-minsu",
    reporterId: "u-yujin",
    reason: "ABUSE",
    detail: "",
    createdAt: ago(0.35),
    status: "PENDING",
    resolution: null,
    snapshot: { text: "첫 줄입니다.\n가운데입니다.\n신고 당시 마지막", imageUrl: null, textScope: "FULL" },
    currentBody: "첫 줄입니다.\n가운데입니다.\n수정된 마지막",
  },
  {
    id: "rp-7",
    targetType: "POST",
    targetId: "post-report-legacy",
    reportedUserId: "u-walker",
    reporterId: "u-jimin",
    reason: "ETC",
    detail: "",
    createdAt: ago(0.8),
    status: "PENDING",
    resolution: null,
    snapshot: { text: "같은 첫 줄\n신고 당시 둘째", imageUrl: null },
    currentBody: "같은 첫 줄\n현재 둘째",
  },
  {
    id: "rp-8",
    targetType: "POST",
    targetId: "post-report-same",
    reportedUserId: "u-seoyeon",
    reporterId: "u-haeun",
    reason: "SPAM",
    detail: "",
    createdAt: ago(1.4),
    status: "PENDING",
    resolution: null,
    snapshot: { text: "동일한 본문\n둘째 줄", imageUrl: null, textScope: "FULL" },
    currentBody: "동일한 본문\n둘째 줄",
  },
  {
    id: "rp-9",
    targetType: "POST",
    targetId: "post-report-deleted",
    reportedUserId: "u-walker",
    reporterId: "u-minsu",
    reason: "SPAM",
    detail: "",
    createdAt: ago(1.8),
    status: "PENDING",
    resolution: null,
    visibility: "DELETED",
    snapshot: { text: "삭제 전 본문\n\n[사진 1] 문제의 한마디\n[텍스트 2] 문제의 텍스트\n[사진 3]", imageUrl: null, textScope: "FULL" },
    currentBody: "지운 뒤의 본문",
    // 작성자가 지운 게시물도 처리 전까지 증거 사진이 남음 (#362). order는 스냅샷 글의 [사진 n] 번호
    images: [
      { url: "/images/photos/street.jpg", order: 1 },
      { url: "/images/photos/shop.jpg", order: 3 },
    ],
  },
  {
    id: "rp-10",
    targetType: "COMMENT",
    targetId: "comment-report-hidden",
    reportedUserId: "u-jimin",
    reporterId: "u-haeun",
    reason: "ABUSE",
    detail: "",
    createdAt: ago(2.2),
    status: "PENDING",
    resolution: null,
    visibility: "HIDDEN",
    snapshot: { text: "숨김 첫 줄\n신고 당시", imageUrl: null, textScope: "FULL" },
    currentBody: "숨김 첫 줄\n현재 본문",
  },
];

/** 숨김 처리한 콘텐츠 ("POST:post-5" 형태). mock은 표시만 하고 피드에서 빼지는 않습니다. */
const hidden = new Set<string>();

interface MockSanction { id: string; type: SanctionType; reason: string; startedAt: string; until: string | null; endedAt: string | null }
let nextSanctionId = 1;
const sanctions: Record<string, MockSanction[]> = {
  "u-walker": [{ id: "1", type: "WARNING", reason: "스팸성 게시물 반복", startedAt: ago(10), until: null, endedAt: null }],
};

const SANCTION_DAYS: Record<SanctionType, number | null> = { WARNING: null, SUSPEND_7: 7, SUSPEND_30: 30, BAN: null };

const userSummary = (id: string) => {
  const u = findUser(id);
  return u ? { id: u.id, username: u.username, nickname: u.nickname, profileImageUrl: u.profileImageUrl } : null;
};

function targetPreview(r: ReportRow) {
  const source = visibleTarget(r);
  const hasCurrent = Object.hasOwn(r, "currentBody");
  const currentVisibility = resolveMockVisibility(r.visibility, source.visibility, hasCurrent);
  const visibility = currentVisibility === "LIVE" && hidden.has(`${r.targetType}:${r.targetId}`) ? "HIDDEN" : currentVisibility;
  const body = hasCurrent ? (r.currentBody ?? null) : source.body;
  return buildReportTarget({
    targetType: r.targetType,
    visibility,
    snapshot: r.snapshot ?? null,
    currentBody: body,
    link: source.link,
    liveFallback: excerpt(body) ?? source.blankTitle,
    deletedText: source.deletedText,
    unavailableText: source.unavailableText,
  });
}

function visibleTarget(r: ReportRow): {
  body: string | null;
  link: string | null;
  visibility: ReportVisibility;
  blankTitle: string;
  deletedText: string;
  unavailableText: string;
} {
  if (r.targetType === "POST") {
    const p = db.posts.find((x) => x.id === r.targetId);
    return {
      body: p ? p.content : null,
      link: p ? `/posts/${r.targetId}` : null,
      visibility: p ? "LIVE" : "UNAVAILABLE",
      blankTitle: "게시물",
      deletedText: "삭제된 게시물",
      unavailableText: "확인할 수 없는 게시물",
    };
  }
  if (r.targetType === "COMMENT") {
    const c = db.comments.find((x) => x.id === r.targetId);
    return {
      body: c ? c.content : null,
      link: c ? `/posts/${c.postId}` : null,
      visibility: c ? "LIVE" : "UNAVAILABLE",
      blankTitle: "댓글",
      deletedText: "삭제된 댓글",
      unavailableText: "확인할 수 없는 댓글",
    };
  }
  if (r.targetType === "COLLECTION") {
    const c = db.collections.find((x) => x.id === r.targetId);
    return {
      body: c ? c.title : null,
      link: c ? `/collections/${r.targetId}` : null,
      visibility: c ? "LIVE" : "UNAVAILABLE",
      blankTitle: "컬렉션",
      deletedText: "확인할 수 없는 컬렉션",
      unavailableText: "확인할 수 없는 컬렉션",
    };
  }
  const u = findUser(r.targetId);
  const label = u ? `${u.nickname} (@${u.username})` : null;
  return {
    body: label,
    link: u ? `/users/${u.username}` : null,
    visibility: u ? "LIVE" : "UNAVAILABLE",
    blankTitle: label ?? "사용자",
    deletedText: "탈퇴한 사용자",
    unavailableText: "확인할 수 없는 사용자",
  };
}

/** 증거 사진(#362): 백엔드처럼 images를 붙이고, 저장된 대표 이미지가 없으면 첫 증거 사진을 imageUrl로 */
function targetWithEvidence(r: ReportRow) {
  const target = targetPreview(r);
  const images = r.images ?? [];
  return { ...target, imageUrl: target.imageUrl ?? images[0]?.url ?? null, images };
}

const reportDto = (r: ReportRow) => ({
  id: r.id,
  targetType: r.targetType,
  targetId: r.targetId,
  target: targetWithEvidence(r),
  reportedUser: userSummary(r.reportedUserId),
  reporter: userSummary(r.reporterId),
  reason: r.reason,
  detail: r.detail,
  createdAt: r.createdAt,
  status: r.status,
  resolution: r.resolution,
});

function activeSanctions(userId: string) {
  return (sanctions[userId] ?? []).filter((s) => !s.endedAt && (!s.until || new Date(s.until).getTime() > Date.now()))
    .sort((a, b) => Number(a.type === "WARNING") - Number(b.type === "WARNING") || b.startedAt.localeCompare(a.startedAt) || Number(b.id) - Number(a.id));
}

const sanctionOf = (userId: string) => activeSanctions(userId)[0] ?? null;
const sanctionDto = (s: MockSanction) => ({ id: s.id, type: s.type, reason: s.reason, startedAt: s.startedAt, until: s.until });

/** 관리자가 바꾼 API 월 한도 */
const apiLimits = new Map<string, { monthlyLimit: number | null; blockOnLimit: boolean }>();

/** 임시 기준: 이 기간 안에 계좌를 바꿨으면 송금 전에 확인하게 알림 */
const ACCOUNT_CHANGE_DAYS = 7;

/** 보내기 전에 사람이 확인해야 하는 것. 송금을 막지는 않음 */
function payoutWarnings(userId: string) {
  const changed = creatorState.accounts[userId]?.updatedAt;
  const own = new Set(db.collections.filter((c) => c.ownerId === userId).map((c) => c.id));
  const refunds = db.purchases.filter((p) => own.has(p.collectionId) && p.status === "REFUND_REQUESTED").length;
  return {
    suspended: activeSanctions(userId).some((s) => s.type !== "WARNING"),
    accountChangedAt: changed && Date.now() - Date.parse(changed) <= ACCOUNT_CHANGE_DAYS * 86_400_000 ? changed : null,
    pendingRefunds: refunds,
  };
}

function adminRefund(p: (typeof db.purchases)[number]) {
  const viewedAt = p.firstViewedAt ?? null;
  const settlementId = settlementRows.find((r) => r.saleIds.includes(p.id))?.id ?? null;
  const blockedReason = p.refund && p.status === "REFUND_REQUESTED"
    ? refundBlock({ viewedAt, requestedAt: p.refund.requestedAt, deadline: refundDeadline(p), settlementId }) : null;
  return { ...purchaseDto(p), viewedAt, settlementId, blockedReason, processedBy: p.refund?.processedBy ?? null };
}

function payoutUnavailable(): never {
  throw new HttpError(409, "SETTLEMENT_PAYOUT_UNAVAILABLE", "지급 정책이 확정될 때까지 사용할 수 없어요.");
}

const adminSettlement = (r: SettlementRow) =>
  ({ ...publicRow(r), creator: userSummary(r.userId), holdReason: r.holdReason, releasable: r.status === "HELD", warnings: payoutWarnings(r.userId) });

const adminUserDto = (id: string) => {
  const u = findUser(id)!;
  const s = sanctionOf(id);
  return {
    ...userSummary(id)!,
    isCreator: !!u.isCreator,
    reportCount: reports.filter((r) => r.reportedUserId === id).length,
    postCount: db.posts.filter((p) => p.authorId === id).length,
    status: !s || s.type === "WARNING" ? "ACTIVE" : s.type === "BAN" ? "BANNED" : "SUSPENDED",
    sanction: s ? sanctionDto(s) : null,
    sanctions: activeSanctions(id).map(sanctionDto),
  };
};

function sanction(userId: string, type: SanctionType, reason: string) {
  if (!findUser(userId)) notFound("사용자");
  if (!Object.hasOwn(SANCTION_DAYS, type)) throw new HttpError(400, "INVALID_INPUT", "제재 종류를 확인해 주세요.");
  const validation = reasonError(reason, true);
  if (validation) throw new HttpError(400, "INVALID_INPUT", validation);
  const restriction = activeSanctions(userId).find((s) => s.type !== "WARNING");
  if (type !== "WARNING" && restriction) {
    if (type !== "BAN" || restriction.type === "BAN") throw new HttpError(409, "ACTIVE_SANCTION_EXISTS", "유효한 이용 제한 제재가 있어요.");
    restriction.endedAt = new Date().toISOString();
  }
  const days = SANCTION_DAYS[type];
  const saved: MockSanction = { id: String(++nextSanctionId), type, reason: normalizeReason(reason), startedAt: new Date().toISOString(), until: days ? ago(-days) : null, endedAt: null };
  (sanctions[userId] ??= []).push(saved);
  if (type !== "WARNING") {
    db.collectionRestrictedUntil[userId] = saved.until ? Date.parse(saved.until) : Infinity;
    pauseIneligibleSales(userId);
  }
  return sanctionDto(saved);
}

function contentList(type: string, q: string) {
  const query = q.trim().toLowerCase();
  if (type === "COLLECTION") {
    return db.collections
      .map((c) => {
        const dto = collectionDto(c);
        return {
          id: c.id,
          type: "COLLECTION" as const,
          title: c.title,
          author: userSummary(c.ownerId),
          imageUrl: dto.coverImageUrl,
          visibility: c.visibility,
          price: c.price ?? null,
          hidden: hidden.has(`COLLECTION:${c.id}`),
          reportCount: reports.filter((r) => r.targetType === "COLLECTION" && r.targetId === c.id).length,
          createdAt: c.createdAt,
          link: `/collections/${c.id}`,
        };
      })
      .filter((c) => !query || (c.title + (c.author?.nickname ?? "")).toLowerCase().includes(query));
  }
  return db.posts
    .map((p) => {
      const dto = postDto(p);
      return {
        id: p.id,
        type: "POST" as const,
        // 백엔드 AdminFeedQueryAdapter와 같음 (#308): 본문이 없으면 항목 순서상 첫 한마디 · 텍스트의 첫 줄
        title: (p.content.trim() ? p.content : (p.items ?? []).map((it) => (it.type === "NOTE" ? it.text : it.caption ?? "")).find((t) => t.trim()) ?? "").split("\n")[0],
        author: userSummary(p.authorId),
        imageUrl: dto.photos[0]?.url ?? null,
        visibility: p.visibility,
        price: null,
        hidden: hidden.has(`POST:${p.id}`),
        reportCount: reports.filter((r) => r.targetType === "POST" && r.targetId === p.id).length,
        createdAt: p.createdAt,
        link: `/posts/${p.id}`,
      };
    })
    .filter((c) => !query || (c.title + (c.author?.nickname ?? "")).toLowerCase().includes(query))
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
}

function applicationListStatus(query: URLSearchParams) {
  const values = query.getAll("status");
  if (values.length > 1) throw new HttpError(400, "INVALID_INPUT", "조회 상태를 확인해 주세요.");
  const status = values.length === 0 ? "PENDING" : values[0];
  if (status !== "PENDING" && status !== "REVIEWED") throw new HttpError(400, "INVALID_INPUT", "조회 상태를 확인해 주세요.");
  return status;
}

function creatorReviewable(app: CreatorApplication) {
  if (app.status !== "PENDING") return false;
  const user = findUser(app.userId);
  if (!user || user.isCreator) return false;
  const sanction = sanctionOf(app.userId);
  return !sanction || sanction.type === "WARNING";
}

function adminApplicationDto(app: CreatorApplication) {
  const user = findUser(app.userId);
  return {
    id: app.id,
    applicant: user ? { username: user.username, nickname: user.nickname, profileImageUrl: user.profileImageUrl } : null,
    category: app.category,
    channelUrl: app.channelUrl,
    intro: app.intro,
    plan: app.plan,
    status: app.status,
    reviewable: creatorReviewable(app),
    submittedAt: app.submittedAt,
    reviewedAt: app.reviewedAt,
    rejectReason: app.rejectReason,
  };
}

/** 댓글 관리 화면용 예시. 숨김 상태만 바뀜 */
const mockComments = [
  { id: 2, feedId: "00000000-0000-0000-0000-000000000001", content: "여기 광고 보고 가세요", authorUsername: "mock_ad", authorName: "광고계정", reply: false, hidden: false, reportCount: 3, createdAt: "2026-12-04T03:10:00Z" },
  { id: 1, feedId: "00000000-0000-0000-0000-000000000001", content: "분위기 좋아 보여요", authorUsername: "mock_user", authorName: "예시회원", reply: true, hidden: false, reportCount: 0, createdAt: "2026-12-03T11:20:00Z" },
];

const mockAuditLogs: {
  id: number; createdAt: string; adminUsername: string; adminRole: string; actionType: string;
  targetType: string | null; targetId: number | null; targetName: string | null;
  reason: string | null; detail: string | null; sourceReportId: number | null;
}[] = [
  { id: 3, createdAt: "2026-12-04T05:20:00Z", adminUsername: "mock-super-admin", adminRole: "SUPER_ADMIN", actionType: "SANCTION_USER", targetType: "USER", targetId: 2, targetName: "@mock_user", reason: "반복적인 광고 게시", detail: null, sourceReportId: 7 },
  { id: 2, createdAt: "2026-12-03T09:02:00Z", adminUsername: "mock-admin", adminRole: "OPERATOR", actionType: "HIDE_CONTENT", targetType: "FEED", targetId: 11, targetName: null, reason: "부적절한 사진", detail: null, sourceReportId: null },
  { id: 1, createdAt: "2026-12-02T01:40:00Z", adminUsername: "mock-super-admin", adminRole: "SUPER_ADMIN", actionType: "CREATE_PLACE", targetType: "PLACE", targetId: 5, targetName: "예시 장소", reason: null, detail: null, sourceReportId: null },
];

function apiUsageSnapshot() {
  const kst = Date.now() + 9 * 3_600_000;
  const date = (back: number) => new Date(kst - back * 86_400_000).toISOString().slice(0, 10);
  const dayOfMonth = Number(date(0).slice(8));
  // 이번 달 합계는 일별 값과 맞춤. 7일보다 앞의 날은 평균값으로 채움
  const api = (id: string, name: string, purpose: string, counts: number[], failedMonth: number) => {
    const daily = counts.map((count, i) => ({ date: date(6 - i), count }));
    const average = Math.round(counts.reduce((n, c) => n + c, 0) / counts.length);
    const month = daily.filter((d) => d.date.slice(0, 7) === date(0).slice(0, 7)).reduce((n, d) => n + d.count, 0)
      + Math.max(0, dayOfMonth - 7) * average;
    const saved = apiLimits.get(id);
    const monthlyLimit = saved?.monthlyLimit ?? null;
    const blockOnLimit = saved?.blockOnLimit ?? false;
    const blocked = blockOnLimit && monthlyLimit !== null && month >= monthlyLimit;
    // mock은 Discord 알림 주소가 없어 보낸 알림도 없음
    const alerts: { percent: 80 | 100; sentAt: string }[] = [];
    const usagePercent = monthlyLimit === null ? null : Math.floor(month * 100 / monthlyLimit);
    return {
      id, name, purpose, today: counts[6], month, failedMonth, monthlyLimit, blockOnLimit, blocked, daily, alerts,
      yearMonth: date(0).slice(0, 7), usagePercent, warning80: (usagePercent ?? 0) >= 80, reached100: (usagePercent ?? 0) >= 100,
    };
  };
  return {
    generatedAt: new Date().toISOString(),
    alertConfigured: false,
    apis: [
      api("gemini", "Gemini", "AI 장소 추출", [31, 44, 28, 52, 61, 39, 17], 2),
      api("kakao-walk", "카카오 도보 경로", "일정 이동 경로", [112, 98, 134, 150, 121, 87, 40], 3),
    ],
  };
}

function workloadCounts() {
  const postIds = new Set(db.posts.map((post) => post.id));
  const existing = new Set([
    ...db.posts.map((post) => "POST:" + post.id),
    ...db.comments.filter((comment) => !comment.deleted && postIds.has(comment.postId)).map((comment) => "COMMENT:" + comment.id),
  ]);
  return {
    pendingRefunds: db.purchases.filter((p) => p.status === "REFUND_REQUESTED").length,
    scheduledSettlements: settlementRows.filter((s) => s.status === "PENDING" || s.status === "CONFIRMED").length,
    sanctionedUsers: db.users.filter((u) => sanctionOf(u.id)).length,
    hiddenContents: [...hidden].filter((key) => existing.has(key)).length,
  };
}

export const adminRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/admin/summary",
    handler: () => ({
      pendingReports: reports.filter((r) => r.status === "PENDING").length,
      pendingCreatorApplications: pendingCreatorCount(),
      ...workloadCounts(),
    }),
  },

  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/stats",
    handler: () => {
      // 방문 기록이 없는 mock이라 화면 확인용 고정 숫자
      const counts = [132, 148, 141, 167, 190, 236, 221, 158, 172, 181, 196, 214, 268, 243];
      const day = 24 * 60 * 60 * 1000;
      const series = (values: number[]) => values.map((count, i) => ({
        date: new Date(Date.now() - (values.length - 1 - i) * day).toISOString().slice(0, 10),
        count,
      }));
      return {
        todayVisitors: counts.at(-1),
        totalUsers: db.users.length,
        totalFeeds: db.posts.length,
        totalPlaces: db.places.length,
        dailyVisitors: series(counts),
        dailySignups: series([3, 5, 2, 4, 6, 9, 7, 3, 4, 5, 6, 8, 11, 9]),
        dailyFeeds: series([12, 15, 11, 18, 22, 31, 27, 16, 19, 21, 20, 25, 34, 29]),
        activeUsers7d: Math.ceil(db.users.length * 0.7),
        todayMemberVisitors: 151,
        ...workloadCounts(),
        publicFeeds: db.posts.filter((p) => p.visibility === "PUBLIC").length,
        feedsWithPlace: Math.ceil(db.posts.length * 0.8),
        sources: [
          { source: null, count: 1210 },
          { source: "instagram", count: 640 },
          { source: "search.naver.com", count: 402 },
          { source: "www.google.com", count: 188 },
          { source: "blog.naver.com", count: 86 },
        ],
      };
    },
  }),

  // 방문 기록은 mock에 남기지 않음
  { method: "POST", path: "/api/v1/visits", handler: () => undefined },

  {
    method: "GET",
    path: "/api/v1/admin/system-status",
    handler: () => ({
      checkedAt: new Date().toISOString(),
      components: [
        { name: "데이터베이스", state: "UP", latencyMs: 4 },
        { name: "Redis", state: "NOT_CONFIGURED", latencyMs: null },
        { name: "사진 저장소", state: "UP", latencyMs: 86 },
      ],
      uptimeSeconds: 93784,
      memoryUsedMb: 412,
      memoryMaxMb: 2048,
      diskFreeGb: 38,
      diskTotalGb: 100,
      importRuns24h: 24,
      importFailures24h: 1,
      alertConfigured: false,
      app: { environment: "DEV", version: "0.9.0", commit: "370ae12c0d4e", builtAt: new Date(Date.now() - 20 * 3_600_000).toISOString(), paymentMode: "TEST" },
      traffic: { requests24h: 48_212, serverErrors24h: 61, slowRequests24h: 214, p95Ms: 420 },
      jobs: [
        { name: "상태 점검과 알림", lastRunAt: new Date(Date.now() - 40_000).toISOString(), lastResult: "SUCCESS", lastDurationMs: 180, nextRunAt: new Date(Date.now() + 20_000).toISOString(), failures24h: 0 },
        { name: "결제 승인 복구", lastRunAt: new Date(Date.now() - 3 * 60_000).toISOString(), lastResult: "SUCCESS", lastDurationMs: 640, nextRunAt: new Date(Date.now() + 2 * 60_000).toISOString(), failures24h: 0 },
        { name: "AI 장소 추출 정리", lastRunAt: new Date(Date.now() - 50 * 60_000).toISOString(), lastResult: "SUCCESS", lastDurationMs: 2300, nextRunAt: new Date(Date.now() + 10 * 60_000).toISOString(), failures24h: 1 },
        { name: "사진 정리", lastRunAt: new Date(Date.now() - 5 * 3_600_000).toISOString(), lastResult: "SUCCESS", lastDurationMs: 12_400, nextRunAt: new Date(Date.now() + 19 * 3_600_000).toISOString(), failures24h: 0 },
      ],
      // 최근 7일 Refresh Token 재사용 집계 (#540, 백엔드 SystemStatus.RefreshReuse와 같은 모양)
      refreshReuse: {
        days: 7,
        graceRetries: 18,
        revoked: 5,
        revokedByReason: [{ reason: "GRACE_EXPIRED", count: 4 }, { reason: "SESSION_ENDED", count: 1 }],
        elapsed: [
          { bucket: "UNDER_30S", graceRetries: 18, revoked: 1 },
          { bucket: "UNDER_5M", graceRetries: 0, revoked: 3 },
          { bucket: "UNDER_1H", graceRetries: 0, revoked: 0 },
          { bucket: "UNDER_1D", graceRetries: 0, revoked: 1 },
          { bucket: "OVER_1D", graceRetries: 0, revoked: 0 },
        ],
      },
    }),
  },

  {
    method: "POST",
    path: "/api/v1/admin/audit-logs/export",
    handler: (ctx) => {
      const { accountId, role } = requireSuperAdmin(ctx, true);
      const { action, adminUsername, from, to, rowCount = 0, truncated = false } = ctx.body ?? {};
      const validDate = (value: unknown) => value == null || typeof value === "string" &&
        /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value)) &&
        new Date(value).toISOString().slice(0, 10) === value;
      if (!ctx.body || !validDate(from) || !validDate(to) || (from && to && from > to) ||
          !Number.isInteger(rowCount) || rowCount < 0 || rowCount > 10_000 || typeof truncated !== "boolean") {
        throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
      }
      const detail = [`rows=${rowCount}`, `truncated=${truncated}`];
      if (typeof action === "string" && action.trim()) {
        detail.push(/^[A-Z][A-Z0-9_]{0,59}$/.test(action.trim()) ? `action=${action.trim()}` : "actionFilter=true");
      }
      if (typeof adminUsername === "string" && adminUsername.trim()) detail.push("adminFilter=true");
      if (from) detail.push(`from=${from}`);
      if (to) detail.push(`to=${to}`);
      mockAuditLogs.unshift({
        id: (mockAuditLogs[0]?.id ?? 0) + 1, createdAt: new Date().toISOString(), adminUsername: accountId, adminRole: role,
        actionType: "ADMIN_AUDIT_LOG_CSV_EXPORT", targetType: null, targetId: null, targetName: null,
        reason: null, detail: detail.join(";"), sourceReportId: null,
      });
    },
  },
  {
    method: "GET",
    path: "/api/v1/admin/audit-logs",
    handler: (ctx) => {
      requireSuperAdmin(ctx);
      const { query } = ctx;
      const action = query.get("action")?.trim();
      const adminUsername = query.get("adminUsername")?.trim();
      const from = query.get("from");
      const to = query.get("to");
      const page = Number(query.get("page") ?? 0);
      if (!Number.isInteger(page) || page < 0 || page > 10_000 || (from && to && from > to)) {
        throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
      }
      const items = mockAuditLogs.filter((row) => {
        const date = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul" }).format(new Date(row.createdAt));
        return (!action || row.actionType === action) && (!adminUsername || row.adminUsername === adminUsername) &&
          (!from || date >= from) && (!to || date <= to);
      });
      const start = page * 50;
      return { items: items.slice(start, start + 50), hasNext: items.length > start + 50 };
    },
  },

  {
    method: "GET",
    path: "/api/v1/admin/comments",
    handler: ({ query }) => {
      const q = (query.get("q") ?? "").trim().toLowerCase();
      const filter = query.get("filter") ?? "ALL";
      const items = mockComments.filter(
        (c) =>
          (filter !== "REPORTED" || c.reportCount > 0) &&
          (filter !== "HIDDEN" || c.hidden) &&
          (!q || `${c.content} ${c.authorUsername} ${c.authorName}`.toLowerCase().includes(q)),
      );
      return { items, hasNext: false };
    },
  },
  {
    method: "PATCH",
    path: "/api/v1/admin/comments/:id",
    handler: ({ params, body }) => {
      if (typeof body?.hidden !== "boolean") throw new HttpError(400, "INVALID_INPUT", "숨김 여부를 확인해 주세요.");
      const validation = reasonError(String(body?.reason ?? ""), body.hidden);
      if (validation) throw new HttpError(400, "INVALID_INPUT", validation);
      const comment = mockComments.find((c) => String(c.id) === params.id);
      if (!comment) notFound("댓글");
      comment!.hidden = body.hidden;
      return null;
    },
  },

  {
    method: "GET",
    path: "/api/v1/admin/stats/withdrawals",
    handler: () => ({
      totalUsers: 120,
      withdrawnUsers: 9,
      reasons: [{ reason: "RARELY_USED", count: 4 }, { reason: "MISSING_FEATURE", count: 3 }, { reason: "ETC", count: 2 }],
      months: [{ month: "2026-12", count: 3 }, { month: "2026-11", count: 6 }],
      recentDetails: [{ requestedOn: "2026-12-02", reason: "ETC", detail: "알림이 너무 자주 와요" }],
    }),
  },
  {
    method: "PUT",
    path: "/api/v1/admin/api-usage/:id/limit",
    handler: (ctx) => {
      requireSuperAdmin(ctx, true);
      const { params, body } = ctx;
      const limit = body?.monthlyLimit;
      const blockOnLimit = body?.blockOnLimit;
      if (typeof blockOnLimit !== "boolean" ||
          (limit !== null && !(Number.isInteger(limit) && limit >= 1 && limit <= 10_000_000)) ||
          (blockOnLimit && limit === null)) {
        throw new HttpError(400, "INVALID_INPUT", "한도를 확인해 주세요.");
      }
      if (params.id !== "gemini" && params.id !== "kakao-walk") {
        throw new HttpError(404, "API_USAGE_NOT_FOUND", "사용량을 관리하는 API를 찾을 수 없어요.");
      }
      apiLimits.set(params.id, { monthlyLimit: limit, blockOnLimit });
      return apiUsageSnapshot().apis.find(({ id }) => id === params.id);
    },
  },
  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/api-usage",
    handler: apiUsageSnapshot,
  }),
  {
    method: "GET",
    path: "/api/v1/admin/stats/contents",
    handler: ({ query }) => {
      const days = Number(query.get("days")?.trim() || 0);
      const limit = Number(query.get("limit")?.trim() || 10);
      if (![0, 7, 30, 90].includes(days) || ![10, 100].includes(limit)) {
        throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
      }
      const photo = (name: string) => `/images/photos/${name}.jpg`;
      const feed = (n: number, title: string, user: string, likes: number, image: string | null) => ({
        id: `00000000-0000-0000-0000-00000000000${n}`, title, authorUsername: user, likes,
        bookmarks: Math.round(likes / 3), comments: Math.round(likes / 6), imageUrl: image && photo(image),
      });
      const feeds = [
        feed(1, "성수 카페 다녀옴", "mock_user", 42, "cafe"),
        feed(2, "주말에 걷기 좋은 길", "mock_walker", 35, "park"),
        feed(3, "숨은 소품샵 발견", "mock_user", 28, "shop"),
        feed(4, "퇴근길 골목", "mock_walker", 19, "street"),
        feed(5, "사진 없는 후기", "mock_user", 11, null),
      ];
      // 예시 데이터는 5건뿐이라 기간은 값만 줄여 바뀌는 것을 확인함
      const scale = days ? days / 120 : 1;
      return {
        applied: { days, limit },
        feeds: feeds.slice(0, limit).map((f) => ({ ...f, likes: Math.round(f.likes * scale) })),
        places: [
          { name: "예시 카페", region: "성동구", saves: 31, imageUrl: photo("cafe") },
          { name: "예시 공원", region: "마포구", saves: 17, imageUrl: photo("park") },
          { name: "예시 소품샵", region: "종로구", saves: 12, imageUrl: photo("shop") },
          { name: "예시 거리", region: "용산구", saves: 8, imageUrl: photo("street") },
          { name: "사진 없는 장소", region: null, saves: 3, imageUrl: null },
        ],
        regions: [{ name: "성동구", count: 24 }, { name: "마포구", count: 15 }],
        authors: [{ name: "mock_user", count: 12 }, { name: "mock_walker", count: 8 }],
      };
    },
  },

  {
    method: "GET",
    path: "/api/v1/admin/stats/usage",
    handler: ({ query }) => {
      const days = Number(query.get("days") ?? 30);
      if (![7, 30, 90].includes(days)) throw new HttpError(400, "INVALID_INPUT", "기간을 확인해 주세요.");
      // 화면 확인용 예시: 날짜마다 조금씩 달라지는 값
      const value = (base: number, i: number) => Math.round(base * (1 + 0.35 * Math.sin(i / 3) + i / days / 4));
      const daily = Array.from({ length: days }, (_, i) => ({
        date: new Date(Date.now() - (days - 1 - i) * 86_400_000).toISOString().slice(0, 10),
        visitors: value(180, i), signups: value(6, i), feeds: value(20, i), likes: value(90, i),
        comments: value(30, i), feedBookmarks: value(18, i), placeSaves: value(40, i),
      }));
      return {
        days,
        daily,
        previous: { visitors: 165 * days, signups: 5 * days, feeds: 19 * days, likes: 80 * days, comments: 32 * days, feedBookmarks: 15 * days, placeSaves: 33 * days },
        activation: { signups: 6 * days, savedPlace: 4 * days, posted: 2 * days },
        waiting: { oldestReportAt: new Date(Date.now() - 3 * 86_400_000).toISOString(), oldestSubmissionAt: new Date().toISOString() },
        ai: { runs: 14 * days, failures: days, costUsd: 0.08 * days, previousCostUsd: 0.06 * days },
      };
    },
  },

  {
    method: "GET",
    path: "/api/v1/admin/stats/region-shapes",
    handler: () => seoulDistricts.map((d) => ({ code: d.code, name: d.name, geometry: JSON.stringify(d.geometry) })),
  },
  {
    method: "GET",
    path: "/api/v1/admin/stats/regions",
    // 화면 확인용 예시 값
    handler: () =>
      seoulDistricts.map((d, i) => {
        const weight = /마포|성동|용산|종로|강남/.test(d.name) ? 6 : (i % 5) / 2;
        return { name: d.name, feeds: Math.round(weight * 14), saves: Math.round(weight * 31) };
      }),
  },
  {
    method: "GET",
    path: "/api/v1/admin/stats/activity",
    handler: () => {
      const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
      const feedId = "00000000-0000-0000-0000-000000000001";
      return [
        { type: "SIGNUP", at: ago(0), username: "mock_newbie", feedId: null },
        { type: "FEED", at: ago(4), username: "mock_walker", feedId },
        { type: "COMMENT", at: ago(11), username: "mock_user", feedId },
        { type: "REPORT", at: ago(38), username: "mock_user", feedId: null },
        { type: "FEED", at: ago(95), username: "mock_user", feedId },
        { type: "SIGNUP", at: ago(180), username: "mock_cafe", feedId: null },
        { type: "COMMENT", at: ago(1500), username: "mock_walker", feedId },
      ];
    },
  },
  {
    method: "GET",
    path: "/api/v1/admin/stats/heatmap",
    handler: ({ query }) => ({
      days: Number(query.get("days") ?? 30),
      cells: Array.from({ length: 7 * 24 }, (_, i) => {
        const dayOfWeek = Math.floor(i / 24) + 1;
        const hour = i % 24;
        const evening = Math.max(0, 9 - Math.abs(hour - 20) * 1.6);
        const lunch = Math.max(0, 5 - Math.abs(hour - 12) * 2);
        return { dayOfWeek, hour, count: Math.round((evening + lunch + (hour > 7 ? 1 : 0)) * (dayOfWeek >= 6 ? 7 : 4)) };
      }).filter((c) => c.count > 0),
    }),
  },

  // ── 신고 ──────────────────────────────────────────
  {
    method: "GET",
    path: "/api/v1/admin/reports",
    handler: ({ query }) => {
      const status = query.get("status") ?? "PENDING";
      return reports.filter((r) => r.status === status).sort((a, b) => b.createdAt.localeCompare(a.createdAt)).map(reportDto);
    },
  },
  {
    /** 신고 처리: 기각 / 콘텐츠 숨김 / 작성자 제재 */
    method: "POST",
    path: "/api/v1/admin/reports/:id/resolve",
    handler: ({ params, body }) => {
      const r = reports.find((x) => x.id === params.id) ?? notFound("신고");
      if (r.status === "RESOLVED") throw new HttpError(409, "ALREADY_RESOLVED", "이미 처리한 신고예요.");
      const action = String(body?.action ?? "") as ReportAction;
      const memo = normalizeReason(String(body?.memo ?? ""));
      const validation = reasonError(memo, action !== "DISMISS");
      if (validation) throw new HttpError(400, "INVALID_INPUT", validation);
      if (r.targetType === "COLLECTION" && action !== "DISMISS") throw new HttpError(501, "NOT_IMPLEMENTED", "컬렉션 관리는 준비 중이에요.");
      if (action === "HIDE_CONTENT") {
        if (r.targetType === "USER") throw new HttpError(400, "INVALID_INPUT", "사용자 신고는 제재로 처리해 주세요.");
        if (["DELETED", "UNAVAILABLE"].includes(targetPreview(r).visibility)) notFound("콘텐츠");
        hidden.add(`${r.targetType}:${r.targetId}`);
      } else if (action === "SANCTION_USER") {
        sanction(r.reportedUserId, String(body?.sanctionType ?? "") as SanctionType, memo);
      } else if (action !== "DISMISS") {
        throw new HttpError(400, "INVALID_INPUT", "처리 방법을 골라 주세요.");
      }
      r.status = "RESOLVED";
      r.resolution = { action, memo, resolvedAt: new Date().toISOString() };
      return reportDto(r);
    },
  },

  // ── 사용자 제재 ────────────────────────────────────
  {
    method: "GET",
    path: "/api/v1/admin/users/:id/overview",
    handler: ({ params }) => {
      if (!findUser(params.id)) notFound("사용자");
      const newest = <T extends { createdAt: string }>(rows: T[]) => [...rows].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      const posts = newest(db.posts.filter((p) => p.authorId === params.id));
      const comments = newest(db.comments.filter((c) => c.authorId === params.id && !c.deleted && c.content));
      return {
        user: adminUserDto(params.id),
        joinedAt: ago(90),
        followerCount: db.follows.length ? 3 : 0,
        followingCount: db.follows.length ? 2 : 0,
        commentCount: comments.length,
        posts: posts.slice(0, 20).map((p) => ({
          id: p.id, title: p.content, imageUrl: p.photos[0]?.url ?? null, createdAt: p.createdAt,
          hidden: hidden.has(`POST:${p.id}`), reportCount: reports.filter((r) => r.targetType === "POST" && r.targetId === p.id).length,
        })),
        comments: comments.slice(0, 20).map((c) => ({
          id: c.id, postId: c.postId, content: c.content, createdAt: c.createdAt, hidden: hidden.has(`COMMENT:${c.id}`),
        })),
        reports: newest(reports.filter((r) => r.reportedUserId === params.id)).slice(0, 20).map((r) => ({
          id: r.id, targetType: r.targetType, reason: r.reason, detail: r.detail ?? null, status: r.status, createdAt: r.createdAt,
        })),
        sanctionHistory: [...(sanctions[params.id] ?? [])].sort((a, b) => b.startedAt.localeCompare(a.startedAt)).slice(0, 20),
      };
    },
  },
  {
    method: "GET",
    path: "/api/v1/admin/users",
    handler: ({ query }) => {
      const q = (query.get("q") ?? "").trim().toLowerCase();
      const filter = query.get("filter") ?? "ALL";
      return db.users
        .map((u) => adminUserDto(u.id))
        .filter((u) => !q || (u.nickname + u.username).toLowerCase().includes(q))
        .filter((u) => filter === "ALL" || (filter === "SANCTIONED" ? !!u.sanction : u.reportCount > 0))
        .sort((a, b) => b.reportCount - a.reportCount);
    },
  },
  {
    method: "POST",
    path: "/api/v1/admin/users/:id/sanctions",
    handler: ({ params, body }) => {
      const result = sanction(params.id, String(body?.type ?? "") as SanctionType, String(body?.reason ?? ""));
      return new RawResponse(201, { "Content-Type": "application/json" }, JSON.stringify(result));
    },
  },
  {
    method: "DELETE",
    path: "/api/v1/admin/users/:id/sanctions/:sanctionId",
    handler: ({ params, body }) => {
      if (!findUser(params.id)) notFound("사용자");
      const selected = (sanctions[params.id] ?? []).find((s) => s.id === params.sanctionId) ?? notFound("제재");
      if (!activeSanctions(params.id).some((s) => s.id === selected.id)) throw new HttpError(409, "SANCTION_ALREADY_ENDED", "이미 종료된 제재예요.");
      const validation = reasonError(String(body?.reason ?? ""), false);
      if (validation) throw new HttpError(400, "INVALID_INPUT", validation);
      selected.endedAt = new Date().toISOString();
      if (selected.type !== "WARNING") delete db.collectionRestrictedUntil[params.id];
      return undefined;
    },
  },

  // ── 콘텐츠 관리 ────────────────────────────────────
  {
    method: "GET",
    path: "/api/v1/admin/feeds",
    handler: ({ query }) => contentList("POST", query.get("q") ?? ""),
  },
  {
    /** 관리자 게시물 상세 (#578, 백엔드 AdminFeedDetailResponse와 같은 모양). 공개 범위 · 숨김과 관계없이 보여 줌 */
    method: "GET",
    path: "/api/v1/admin/feeds/:id",
    handler: ({ params }) => {
      const p = db.posts.find((post) => post.id === params.id);
      if (!p) throw new HttpError(404, "FEED_NOT_FOUND", "피드를 찾을 수 없습니다");
      const dto = postDto(p);
      return {
        id: p.id,
        author: userSummary(p.authorId),
        visibility: p.visibility,
        hidden: hidden.has(`POST:${p.id}`),
        reportCount: reports.filter((r) => r.targetType === "POST" && r.targetId === p.id).length,
        content: dto.content,
        // 본인 전용 값(사진 id)은 넣지 않음
        items: dto.items.map((it) => ({ type: it.type, url: it.url, placeId: it.placeId, caption: it.caption, text: it.text })),
        places: dto.places,
        likeCount: dto.likeCount,
        commentCount: dto.commentCount,
        sponsored: false,
        sponsorName: null,
        createdAt: p.createdAt,
        updatedAt: p.createdAt,
      };
    },
  },
  {
    method: "PATCH",
    path: "/api/v1/admin/feeds/:id",
    handler: ({ params, body }) => {
      const type = "POST";
      if (typeof body?.hidden !== "boolean") throw new HttpError(400, "INVALID_INPUT", "숨김 여부를 확인해 주세요.");
      const validation = reasonError(String(body?.reason ?? ""), body.hidden);
      if (validation) throw new HttpError(400, "INVALID_INPUT", validation);
      const exists = db.posts.some((p) => p.id === params.id);
      if (!exists) notFound("콘텐츠");
      const key = `${type}:${params.id}`;
      if (body?.hidden) hidden.add(key);
      else hidden.delete(key);
      return contentList(type, "").find((c) => c.id === params.id);
    },
  },

  // ── 크리에이터 심사. 목록·건수는 같은 대기 집합을 쓰고, 심사는 관리자 세션과 CSRF를 확인합니다.
  ...([
    {
      method: "GET",
      path: "/api/v1/admin/creators/apply/count",
      includeErrorStatus: true,
      handler: () => ({ pendingCreatorApplications: pendingCreatorCount() }),
    },
    {
      method: "GET",
      path: "/api/v1/admin/creators/apply",
      includeErrorStatus: true,
      handler: ({ query }) => sortedApplications(applicationListStatus(query)).map(adminApplicationDto),
    },
    {
      method: "PATCH",
      path: "/api/v1/admin/creators/apply/:applicationId",
      includeErrorStatus: true,
      handler: ({ params, body }) => {
        if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(params.applicationId)) {
          throw new HttpError(400, "INVALID_INPUT", "신청 번호를 확인해 주세요.");
        }
        if (typeof body?.approve !== "boolean") throw new HttpError(400, "INVALID_INPUT", "승인 여부를 확인해 주세요.");
        const app = creatorState.applications.find((item) => item.id === params.applicationId);
        if (!app) throw new HttpError(404, "CREATOR_APPLICATION_NOT_FOUND", "크리에이터 신청을 찾을 수 없어요.");
        if (app.status === "PENDING" && !creatorReviewable(app)) {
          throw new HttpError(409, "CREATOR_APPLICATION_NOT_REVIEWABLE", "현재 이 신청을 심사할 수 없어요.");
        }
        if (body.approve) {
          if ("rejectReason" in body && body.rejectReason != null) {
            throw new HttpError(400, "INVALID_INPUT", "승인에는 반려 사유를 넣을 수 없어요.");
          }
          reviewApplication(app.id, true, null);
        } else if (typeof body.rejectReason !== "string" || reasonError(body.rejectReason, true)) {
          throw new HttpError(400, "INVALID_INPUT", "반려 사유를 확인해 주세요.");
        } else {
          reviewApplication(app.id, false, normalizeReason(body.rejectReason));
        }
        return adminApplicationDto(app);
      },
    },
  ] satisfies Route[]).map(requireAdmin),

  // ── 환불 처리 ──────────────────────────────────────
  requireAdmin({
    includeErrorStatus: true,
    method: "GET",
    path: "/api/v1/admin/refunds",
    handler: ({ query }) => {
      const status = query.get("status") ?? "PENDING";
      if (status !== "PENDING" && status !== "DONE") throw new HttpError(400, "INVALID_INPUT", "환불 상태를 확인해 주세요.");
      return db.purchases
        .filter((p) => (status === "PENDING" ? blocksPurchaseAccess(p) : ["REJECTED", "COMPLETED"].some((state) => state === processingStatusOf(p))))
        .sort((a, b) => (b.refund?.requestedAt ?? "").localeCompare(a.refund?.requestedAt ?? ""))
        .map(adminRefund);
    },
  }),
  requireAdmin({
    includeErrorStatus: true,
    /** 승인하면 카드 결제를 취소(mock)하고 열람 권한을 회수합니다. */
    method: "POST",
    path: "/api/v1/admin/refunds/:purchaseId",
    delay: 500,
    handler: ({ params, body, adminAccountId }) => {
      const p = db.purchases.find((x) => x.id === params.purchaseId) ?? notFound("구매");
      if (!p.refund) throw new HttpError(404, "PURCHASE_NOT_FOUND", "구매 내역을 찾을 수 없어요.");
      const approve = body?.approve;
      const rawReason = body?.rejectReason ?? "";
      if (typeof approve !== "boolean" || typeof rawReason !== "string" || rawReason.length > 300) {
        throw new HttpError(400, "INVALID_INPUT", "환불 처리 요청을 확인해 주세요.");
      }
      const rejectReason = rawReason.trim();
      const processing = processingStatusOf(p);
      if (approve && (processing === "PROCESSING" || processing === "COMPLETED")) {
        throw new HttpError(409, "REFUND_BLOCKED", "현재 구매 상태에서는 이 요청을 처리할 수 없어요.");
      }
      if (approve && processing === "CANCEL_UNKNOWN") {
        return new RawResponse(202, { "Content-Type": "application/json" }, JSON.stringify(adminRefund(p)));
      }
      if (processing !== "REQUESTED") throw new HttpError(409, "REFUND_BLOCKED", "환불 신청 상태가 아니에요.");
      if (!approve && !rejectReason) throw new HttpError(400, "INVALID_INPUT", "거절 사유를 입력해 주세요.");
      if (approve && adminRefund(p).blockedReason) throw new HttpError(409, "REFUND_BLOCKED", "환불할 수 없는 구매예요. 거절해 주세요.");
      if (approve) removeRating(p.collectionId, p.userId);
      p.status = approve ? "REFUNDED" : "REFUND_REJECTED";
      p.refund = { ...p.refund, processedAt: new Date().toISOString(), rejectReason: approve ? null : rejectReason, processedBy: adminAccountId ?? "mock", processingStatus: approve ? "COMPLETED" : "REJECTED" };
      return adminRefund(p);
    },
  }),

  // 정산 조회 및 보류
  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/settlements/creators/:creatorId/sales",
    handler: ({ params, query }) => {
      if (!findUser(params.creatorId)) notFound("크리에이터");
      const unit = query.get("unit") ?? "MONTH";
      if (!["DAY", "WEEK", "MONTH"].includes(unit)) throw new HttpError(400, "INVALID_INPUT", "집계 단위를 확인해 주세요.");
      const sales = salesOf(params.creatorId);
      const { rows, total } = creatorSales(sales, unit);
      const page = settlementPage(rows, query.get("page"));
      return { rows: page.items, hasNext: page.hasNext, total, sales: settlementPage(sales.map(saleDto), query.get("salePage")) };
    },
  }),
  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/settlements",
    handler: ({ query }) => {
      const filter = query.get("status") ?? "SCHEDULED";
      if (!["SCHEDULED", "DONE", "PENDING", "CONFIRMED", "HELD", "PAID"].includes(filter)) {
        throw new HttpError(400, "INVALID_INPUT", "정산 상태를 확인해 주세요.");
      }
      const statuses = filter === "SCHEDULED" ? ["PENDING", "CONFIRMED", "HELD"] : filter === "DONE" ? ["PAID"] : [filter];
      const term = (query.get("q") ?? "").trim().toLowerCase();
      const rows = settlementRows.filter((r) => statuses.includes(r.status))
        .sort((a, b) => b.requestedAt.localeCompare(a.requestedAt) || b.id.localeCompare(a.id))
        .map(adminSettlement)
        .filter((r) => !term || r.creator?.nickname.toLowerCase().includes(term) || r.creator?.username.toLowerCase().includes(term));
      return settlementPage(rows, query.get("page"));
    },
  }),
  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/settlements/accruals",
    handler: ({ query }) => settlementPage(creatorIds()
      .map((id) => {
        const { minAmount, salesCount, salesAmount, fee, share, pendingShare, eligible } = accrual(id);
        return { creator: userSummary(id), minAmount, salesCount, salesAmount, fee, share, pendingShare, eligible };
      })
      .filter((a) => a.share > 0 || a.pendingShare > 0)
      .sort((a, b) => b.share - a.share), query.get("page")),
  }),
  requireAdmin({
    method: "POST",
    path: "/api/v1/admin/settlements/close",
    handler: ({ body, adminAccountId }) => {
      if (typeof body?.sellerUsername !== "string" || !body.sellerUsername.trim() || typeof body.period !== "string") {
        throw new HttpError(400, "INVALID_INPUT", "판매자와 정산 대상 월을 확인해 주세요.");
      }
      const seller = db.users.find((user) => user.username === body.sellerUsername);
      if (!seller) throw new HttpError(404, "USER_NOT_FOUND", "판매자를 찾을 수 없어요.");
      const result = closeSellerMonth(seller.id, body.period, adminAccountId ?? "mock");
      if (!result) return undefined;
      const [year, month] = body.period.split("-").map(Number);
      return { id: result.id, status: result.status, year, month, sales: result.salesAmount, fees: result.fee, netAmount: result.preTaxAmount };
    },
  }),
  ...["transfers", "paid"].map((path) => requireAdmin({
    method: "POST",
    path: "/api/v1/admin/settlements/" + path,
    handler: payoutUnavailable,
  })),
  requireAdmin({
    method: "POST",
    path: "/api/v1/admin/settlements/:id",
    handler: ({ params, body, adminAccountId }) => {
      const action = String(body?.action ?? "");
      if (action === "CANCEL_TRANSFER") payoutUnavailable();
      const { id, status } = processSettlement(params.id, action, adminAccountId, String(body?.reason ?? ""));
      return { id, status };
    },
  }),
  requireAdmin({
    method: "GET",
    path: "/api/v1/admin/settlements/:id",
    handler: ({ params, query }) => {
      const found = settlementById(params.id);
      const ids = new Set(found.saleIds);
      const sales = salesOf(found.userId).filter((sale) => ids.has(sale.id)).map(saleDto);
      const states = {
        CLOSE: [null, "PENDING"], HOLD: ["PENDING", "HELD"], RELEASE: ["HELD", "PENDING"], PAID: ["CONFIRMED", "PAID"],
      };
      const events = found.events.map((event, index) => ({
        ...event, id: String(index + 1), fromStatus: states[event.action][0], toStatus: states[event.action][1],
      }));
      return { ...adminSettlement(found), account: accountDto(found.userId), accountUnavailable: false,
        sales: settlementPage(sales, query.get("salePage")), events: settlementPage(events, query.get("eventPage")) };
    },
  }),
];
