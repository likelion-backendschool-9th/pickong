import type { AdminAccount, AdminAccountStatus } from "../_api/accountsApi";

/** 서버 규칙(common_blueprint 5.28)과 같음. 최종 검사는 서버가 함 */
const USERNAME = /^[a-z][a-z0-9._-]{3,29}$/;

export function usernameError(value: string): string | null {
  const name = value.trim();
  if (!name) return "아이디를 입력해 주세요.";
  return USERNAME.test(name) ? null : "영문 소문자로 시작하는 4~30자로, 영문 소문자 · 숫자 · _ . - 만 쓸 수 있어요.";
}

export function passwordError(value: string): string | null {
  if (!value) return "비밀번호를 입력해 주세요.";
  if (Array.from(value).length < 8) return "8자 이상 입력해 주세요.";
  if (new TextEncoder().encode(value).length > 72) return "너무 길어요. 72바이트 이하로 입력해 주세요.";
  if (!/\p{L}/u.test(value) || !/\p{Nd}/u.test(value)) return "영문과 숫자를 함께 써 주세요.";
  return null;
}

export const STATUS_LABEL: Record<AdminAccountStatus, { label: string; tone: "lime" | "warning" | "neutral" }> = {
  ACTIVE: { label: "활성", tone: "lime" },
  DISABLED: { label: "정지", tone: "warning" },
  DELETED: { label: "삭제", tone: "neutral" },
};

export const STATUS_TABS: AdminAccountStatus[] = ["ACTIVE", "DISABLED", "DELETED"];

/** 상태별 개수. 목록 탭에 씀 */
export function countByStatus(accounts: readonly Pick<AdminAccount, "status">[]): Record<AdminAccountStatus, number> {
  const counts: Record<AdminAccountStatus, number> = { ACTIVE: 0, DISABLED: 0, DELETED: 0 };
  for (const account of accounts) counts[account.status] += 1;
  return counts;
}

/** 한국 시간 날짜와 시각. 없으면 - */
export function dateTime(at: string | null): string {
  if (!at) return "-";
  return new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", dateStyle: "medium", timeStyle: "short" }).format(new Date(at));
}
