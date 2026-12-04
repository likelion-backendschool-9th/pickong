import { http } from "@/shared/api/http";

const VISITOR_KEY = "pickong-visitor-id";
/** 로그인하러 다녀온 것은 유입이 아님 */
const AUTH_HOSTS = ["kauth.kakao.com", "accounts.kakao.com", "accounts.google.com"];

/** utm_source가 있으면 그 값, 없으면 다른 사이트에서 들어온 경우의 호스트. 주소 전체는 보내지 않음 */
export function visitSource(search: string, referrer: string, host: string): string | null {
  const utm = new URLSearchParams(search).get("utm_source");
  if (utm) return utm.slice(0, 100);
  try {
    const from = new URL(referrer);
    return from.host === host || AUTH_HOSTS.includes(from.hostname) ? null : from.hostname;
  } catch {
    return null;
  }
}

/** 이 브라우저를 구분하는 임의 값. 저장소를 못 쓰거나 UUID를 만들 수 없으면 null (기록하지 않음) */
function visitorId(): string | null {
  try {
    const saved = window.localStorage.getItem(VISITOR_KEY);
    if (saved) return saved;
    const created = window.crypto.randomUUID();
    window.localStorage.setItem(VISITOR_KEY, created);
    return created;
  } catch {
    return null;
  }
}

/** 탈퇴한 뒤의 방문이 이전 기록과 이어지지 않도록 식별자를 버림 */
export function resetVisitorId() {
  try {
    window.localStorage.removeItem(VISITOR_KEY);
  } catch {
    // 저장소를 못 쓰면 남은 값도 없음
  }
}

export async function recordVisit() {
  const id = visitorId();
  if (!id) return;
  await http.post<void>("/visits", { visitorId: id, source: visitSource(window.location.search, document.referrer, window.location.host) });
}
