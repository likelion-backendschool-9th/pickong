/** 회원 신고 사유 (백엔드 ReportReason). 순서대로 보여 줍니다 */
export const REPORT_REASONS = [
  { value: "SPAM", label: "스팸 · 홍보" },
  { value: "ABUSE", label: "욕설 · 비하" },
  { value: "IMPERSONATION", label: "사칭" },
  { value: "COPYRIGHT", label: "저작권 침해" },
  { value: "INAPPROPRIATE", label: "부적절한 내용" },
  { value: "ETC", label: "기타" },
] as const;

export type ReportReason = (typeof REPORT_REASONS)[number]["value"];

/** 상세 내용 최대 길이 (백엔드 ReportRules.DETAIL_MAX, 코드 포인트 기준) */
export const REPORT_DETAIL_MAX = 500;

const length = (text: string) => [...text].length;

/** 상세 내용 오류 문구. 기타만 필수이고 공백만 있으면 안 쓴 것으로 봅니다(백엔드와 같음). 문제가 없으면 null */
export function reportDetailError(reason: ReportReason | null, detail: string): string | null {
  if (length(detail.trim()) > REPORT_DETAIL_MAX) return `신고 내용은 ${REPORT_DETAIL_MAX}자까지 쓸 수 있어요.`;
  if (reason === "ETC" && !detail.trim()) return "신고 내용을 입력해 주세요.";
  return null;
}
