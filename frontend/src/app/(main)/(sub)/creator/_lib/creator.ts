/** 크리에이터 신청 · 정산 계좌 입력 검증 (오류가 없으면 null) */

export const CREATOR_CATEGORIES = [
  { value: "CAFE", label: "카페" },
  { value: "FOOD", label: "맛집" },
  { value: "TRAVEL", label: "여행 · 나들이" },
  { value: "CULTURE", label: "전시 · 문화" },
  { value: "ETC", label: "기타" },
] as const;

export const BANKS = ["국민은행", "신한은행", "우리은행", "하나은행", "농협은행", "기업은행", "카카오뱅크", "토스뱅크", "케이뱅크"];

export const INTRO_MIN = 10;

/** Java Character.isWhitespace·isSpaceChar와 NEL(U+0085)에 맞춘 양끝 공백 제거. 길이는 UTF-16 코드 유닛입니다. */
const UNICODE_EDGE = /[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]/u;

export function trimEdges(value: string): string {
  let start = 0;
  let end = value.length;
  while (start < end && UNICODE_EDGE.test(value[start] ?? "")) start += 1;
  while (end > start && UNICODE_EDGE.test(value[end - 1] ?? "")) end -= 1;
  return value.slice(start, end);
}

export function introError(intro: string): string | null {
  return trimEdges(intro).length < INTRO_MIN ? `소개를 ${INTRO_MIN}자 이상 써 주세요.` : null;
}

export function planError(plan: string): string | null {
  return trimEdges(plan) ? null : "만들고 싶은 컬렉션을 적어 주세요.";
}

/**
 * 채널 주소는 선택입니다.
 * 비어 있으면 null, 유효한 http(s) 절대 주소면 양끝 공백을 뺀 원문, 그 외는 undefined.
 */
export function normalizeChannelUrl(url: string): string | null | undefined {
  const value = trimEdges(url);
  if (!value) return null;
  try {
    const parsed = new URL(value);
    if ((parsed.protocol === "http:" || parsed.protocol === "https:") && parsed.hostname) return value;
  } catch {
    // 상대 주소와 잘못된 문자는 아래에서 거절합니다.
  }
  return undefined;
}

/** 채널 주소는 선택. 쓰면 http(s) 절대 주소여야 합니다. */
export function channelUrlError(url: string): string | null {
  return normalizeChannelUrl(url) === undefined ? "https://로 시작하는 주소를 입력해 주세요." : null;
}

/** 신청 본문. 회원 ID는 넣지 않고, 비어 있는 채널은 null입니다. 검증에 걸리면 null. */
export function applyPayload(input: { category: string | null; channelUrl: string; intro: string; plan: string }) {
  const category = CREATOR_CATEGORIES.find((item) => item.value === input.category)?.value;
  if (!category || introError(input.intro) || planError(input.plan)) return null;
  const channelUrl = normalizeChannelUrl(input.channelUrl);
  if (channelUrl === undefined) return null;
  return { category, channelUrl, intro: trimEdges(input.intro), plan: trimEdges(input.plan) };
}

/** PENDING·REJECTED는 상태 카드에 나온 최신 회차를 이력에서 뺍니다. */
export function creatorHistoryRows<T extends { id: string }>(data: { status: string; application: { id: string } | null; history: T[] }) {
  if (data.status !== "PENDING" && data.status !== "REJECTED") return data.history;
  return data.history.filter((item) => item.id !== data.application?.id);
}

export const accountDigits = (value: string) => value.replace(/\D/g, "").slice(0, 14);

export function accountNumberError(value: string): string | null {
  const n = accountDigits(value).length;
  if (n === 0) return "계좌번호를 입력해 주세요.";
  return n < 10 ? "계좌번호는 숫자 10~14자리예요." : null;
}

/** 수수료를 뗀 정산 예정 금액 */
export const netAmount = (amount: number, feeRate: number) => amount - Math.round(amount * feeRate);

/** React 상태가 반영되기 전, 같은 차례의 두 번째 제출을 막습니다. */
export function claimSubmit(inFlight: { current: boolean }, allowed: boolean) {
  if (!allowed || inFlight.current) return false;
  inFlight.current = true;
  return true;
}
