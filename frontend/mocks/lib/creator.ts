/** 크리에이터 신청에 허용되는 활동 분야입니다. */
export const CREATOR_CATEGORIES = [
  { value: "CAFE", label: "카페" },
  { value: "FOOD", label: "맛집" },
  { value: "TRAVEL", label: "여행 · 나들이" },
  { value: "CULTURE", label: "전시 · 문화" },
  { value: "ETC", label: "기타" },
] as const;

/** Java Character.isWhitespace·isSpaceChar와 NEL(U+0085)에 맞춘 양끝 공백 제거. */
const UNICODE_EDGE = /[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]/u;

export function trimEdges(value: string): string {
  let start = 0;
  let end = value.length;
  while (start < end && UNICODE_EDGE.test(value[start] ?? "")) start += 1;
  while (end > start && UNICODE_EDGE.test(value[end - 1] ?? "")) end -= 1;
  return value.slice(start, end);
}

/** 빈 주소는 null, 유효한 http(s) 절대 주소는 양끝 공백을 뺀 원문, 그 외는 undefined. */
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
