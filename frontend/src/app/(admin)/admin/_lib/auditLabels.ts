import type { AuditLog } from "../_api/operationsApi";

/** 감사 기록 · 관리자 계정 상세가 같이 쓰는 작업 이름. 모르는 값은 저장된 값을 그대로 보여 줌 */
export const ACTIONS: Record<string, string> = {
  SANCTION_USER: "회원 제재",
  REVOKE_SANCTION: "제재 해제",
  HIDE_CONTENT: "콘텐츠 숨김",
  RESTORE_CONTENT: "콘텐츠 복원",
  BLOCK_COLLECTION_SALE: "컬렉션 판매 중지",
  UNBLOCK_COLLECTION_SALE: "컬렉션 판매 중지 해제",
  DISMISS_REPORT: "신고 기각",
  APPROVE_CREATOR_APPLICATION: "크리에이터 승인",
  REJECT_CREATOR_APPLICATION: "크리에이터 반려",
  CREATE_CREATOR_GRADE: "크리에이터 등급 생성",
  CHANGE_CREATOR_GRADE_FEE: "등급 수수료 변경",
  ASSIGN_CREATOR_GRADE: "크리에이터 등급 부여",
  APPROVE_REFUND: "환불 승인",
  REJECT_REFUND: "환불 거절",
  CLOSE_SETTLEMENT: "정산 마감",
  DOWNLOAD_SALES_LEDGER: "매출 원장 내려받기",
  DOWNLOAD_SALES_MONTHLY: "월별 매출 내려받기",
  CREATE_PLACE: "장소 등록",
  UPDATE_PLACE: "장소 수정",
  DELETE_PLACE: "장소 삭제",
  ADMIN_AUDIT_LOG_CSV_EXPORT: "감사 기록 내보내기 요청",
  CREATE_ADMIN_ACCOUNT: "관리자 계정 생성",
  SUSPEND_ADMIN_ACCOUNT: "관리자 계정 정지",
  RESTORE_ADMIN_ACCOUNT: "관리자 정지 해제",
  DELETE_ADMIN_ACCOUNT: "관리자 계정 삭제",
  CHANGE_ADMIN_ROLE: "관리자 역할 변경",
  RESET_ADMIN_PASSWORD: "관리자 비밀번호 초기화",
  BLOCK_ADMIN_IP: "IP 차단",
  UNBLOCK_ADMIN_IP: "IP 차단 해제",
};

const TARGETS: Record<string, string> = {
  USER: "회원",
  FEED: "게시물",
  COMMENT: "댓글",
  COLLECTION: "컬렉션",
  REPORT: "신고",
  PLACE: "장소",
  CREATOR_APPLICATION: "크리에이터 신청",
  CREATOR_GRADE: "크리에이터 등급",
  CREATOR: "크리에이터",
  ADMIN: "관리자",
  IP_BLOCK: "IP",
};

export function actionLabel(action: string) {
  return ACTIONS[action] ?? action;
}

export function targetLabel(log: Pick<AuditLog, "targetType" | "targetId" | "targetName">) {
  if (!log.targetType) return "-";
  return `${TARGETS[log.targetType] ?? log.targetType} ${log.targetName ?? `#${log.targetId}`}`;
}

export const auditTime = (at: string) => new Date(at).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" });
