import type { AccessLog, BlockDuration } from "../_api/accessApi";

export const EVENTS: Record<AccessLog["event"], string> = { LOGIN_SUCCESS: "로그인", LOGIN_FAILURE: "로그인 실패", LOGOUT: "로그아웃" };

const FAILURES: Record<string, string> = {
  BAD_CREDENTIALS: "아이디 · 비밀번호 틀림",
  INACTIVE_ACCOUNT: "정지 · 삭제된 계정",
  BLOCKED_IP: "차단된 IP",
  TOO_MANY_ATTEMPTS: "시도 횟수 초과",
};

/** 결과 한 줄: 로그인 / 로그인 실패 (사유) / 로그아웃 */
export function eventLabel(log: Pick<AccessLog, "event" | "failureReason">) {
  const base = EVENTS[log.event] ?? log.event;
  return log.failureReason ? `${base} · ${FAILURES[log.failureReason] ?? log.failureReason}` : base;
}

export const DURATIONS: { value: BlockDuration; label: string }[] = [
  { value: "1H", label: "1시간" },
  { value: "1D", label: "1일" },
  { value: "7D", label: "7일" },
  { value: "30D", label: "30일" },
  { value: "PERMANENT", label: "무기한" },
];

/** 서버와 같은 형식 검사(IPv4 · IPv6 주소 하나). 최종 판단은 서버가 함 */
export function ipError(value: string): string | null {
  const ip = value.trim();
  if (!ip) return "IP를 입력해 주세요.";
  const v4 = /^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$/.test(ip);
  const v6 = ip.includes(":") && /^[0-9a-fA-F:.]{2,45}$/.test(ip);
  return v4 || v6 ? null : "IPv4 또는 IPv6 주소 하나만 입력해 주세요. (대역은 안 돼요)";
}

/** 브라우저 정보를 짧게: "Chrome · macOS" 처럼. 모르면 원문 앞부분 */
export function browserLabel(userAgent: string | null): string {
  if (!userAgent) return "-";
  const browser = /Edg\//.test(userAgent) ? "Edge" : /Whale\//.test(userAgent) ? "Whale" : /Chrome\//.test(userAgent) ? "Chrome"
    : /Firefox\//.test(userAgent) ? "Firefox" : /Safari\//.test(userAgent) ? "Safari" : null;
  const os = /iPhone|iPad/.test(userAgent) ? "iOS" : /Android/.test(userAgent) ? "Android" : /Mac OS X/.test(userAgent) ? "macOS"
    : /Windows/.test(userAgent) ? "Windows" : /Linux/.test(userAgent) ? "Linux" : null;
  if (!browser && !os) return userAgent.length > 40 ? `${userAgent.slice(0, 40)}…` : userAgent;
  return [browser, os].filter(Boolean).join(" · ");
}
