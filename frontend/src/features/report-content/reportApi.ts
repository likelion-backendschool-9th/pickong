import { http } from "@/shared/api/http";
import type { ReportReason } from "./reportRules";

/** 신고할 대상. 게시물은 공개 id, 댓글은 댓글 id (common 5.8 · #200) */
export interface ReportTarget {
  type: "POST" | "COMMENT";
  id: string;
}

/**
 * 회원 신고 접수 POST /reports (201). 상세 내용은 기타만 필수.
 * 오류: 내 글 400 SELF_REPORT, 이미 대기 중인 신고 409 DUPLICATE_REPORT, 볼 수 없거나 지워진 대상 404 REPORT_TARGET_NOT_FOUND
 */
export const reportContent = (target: ReportTarget, reason: ReportReason, detail: string) =>
  http.post<unknown>("/reports", {
    targetType: target.type,
    targetId: target.id,
    reason,
    detail: detail.trim() || null,
  });
