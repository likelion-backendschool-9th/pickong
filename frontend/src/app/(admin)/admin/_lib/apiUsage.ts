/** 이번 달 한도를 얼마나 썼는지. 80%부터 주의, 100%부터 초과. 한도가 없으면 null */
export function limitState(month: number, limit: number | null) {
  if (!limit) return null;
  const percent = Math.floor((month / limit) * 100);
  return { percent, level: percent >= 100 ? "over" : percent >= 80 ? "warn" : "ok" } as const;
}

export const MAX_LIMIT = 10_000_000;

/** 입력한 한도. 비우면 null(한도 없음), 1부터 MAX_LIMIT까지의 정수가 아니면 undefined */
export function parseLimit(input: string) {
  const text = input.replaceAll(",", "").trim();
  if (!text) return null;
  const value = /^\d+$/.test(text) ? Number(text) : 0;
  return value >= 1 && value <= MAX_LIMIT ? value : undefined;
}

/** 한도의 80%를 넘긴 API만 */
export const apisOverThreshold = <T extends { month: number; monthlyLimit: number | null }>(apis: T[]) =>
  apis.filter((api) => {
    const state = limitState(api.month, api.monthlyLimit);
    return state !== null && state.level !== "ok";
  });
