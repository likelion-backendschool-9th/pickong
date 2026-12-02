/**
 * 관리자 처리 사유 · 메모 검사 (백엔드와 같은 규칙).
 * Java · PostgreSQL과 같이 양끝의 Unicode 공백을 지우고, 길이는 코드 포인트로 셉니다.
 * 프론트 입력 화면에도 같은 규칙의 검사가 따로 있습니다(서버와 화면은 각자 검사).
 */
const UNICODE_TRIM = /^[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+|[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+$/gu;

export const REASON_MAX_LENGTH = 200;

export function normalizeReason(value: string): string {
  return value.replace(UNICODE_TRIM, "");
}

/** 오류 문구. 문제가 없으면 null */
export function reasonError(value: string, required: boolean): string | null {
  const reason = normalizeReason(value);
  if (required && !reason) return "처리 사유를 입력해 주세요.";
  if (Array.from(reason).length > REASON_MAX_LENGTH) return "사유는 200자까지 입력할 수 있어요.";
  return null;
}
