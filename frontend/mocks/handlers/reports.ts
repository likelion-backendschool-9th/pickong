import { db, ME_ID } from "../db.ts";
import { HttpError, type Route } from "../router.ts";

/**
 * 회원 신고 접수 POST /reports (백엔드 ReportController와 같은 검사). 관리자 신고 화면의 mock 목록과는 따로입니다.
 * 이미 대기 중인 신고는 409, 내 글은 400, 없는 대상은 404.
 */
const REASONS = ["SPAM", "ABUSE", "IMPERSONATION", "COPYRIGHT", "INAPPROPRIATE", "ETC"];
const pending = new Set<string>();

export const reportRoutes: Route[] = [
  {
    method: "POST",
    path: "/api/v1/reports",
    handler: ({ body }) => {
      const targetType = String(body?.targetType ?? "");
      const targetId = String(body?.targetId ?? "").trim();
      if (!["POST", "FEED", "COMMENT"].includes(targetType) || !targetId)
        throw new HttpError(400, "INVALID_REPORT_TARGET", "게시물이나 댓글만 신고할 수 있어요.");
      const reason = String(body?.reason ?? "");
      if (!REASONS.includes(reason)) throw new HttpError(400, "INVALID_REPORT_REASON", "신고 사유를 골라 주세요.");
      const detail = typeof body?.detail === "string" ? body.detail.trim() : "";
      if ([...detail].length > 500) throw new HttpError(400, "REPORT_DETAIL_TOO_LONG", "신고 내용은 500자까지 쓸 수 있어요.");
      if (reason === "ETC" && !detail) throw new HttpError(400, "REPORT_DETAIL_REQUIRED", "신고 내용을 입력해 주세요.");

      const authorId =
        targetType === "COMMENT"
          ? db.comments.find((c) => c.id === targetId && !c.deleted)?.authorId
          : db.posts.find((p) => p.id === targetId)?.authorId;
      if (!authorId) throw new HttpError(404, "REPORT_TARGET_NOT_FOUND", "신고할 대상을 찾을 수 없어요.");
      if (authorId === ME_ID) throw new HttpError(400, "SELF_REPORT", "내가 쓴 글은 신고할 수 없어요.");
      const key = `${targetType === "COMMENT" ? "COMMENT" : "FEED"}:${targetId}`;
      if (pending.has(key)) throw new HttpError(409, "DUPLICATE_REPORT", "이미 대기 중인 신고가 있어요.");
      pending.add(key);
      return { id: String(pending.size), targetType: targetType === "COMMENT" ? "COMMENT" : "POST", targetId, reason, status: "PENDING" };
    },
  },
];
