/** 이번 달 한도를 얼마나 썼는지. 80%부터 주의, 100%부터 초과. 한도가 없으면 null */
export function limitState(month: number, limit: number | null) {
  if (!limit) return null;
  const percent = Math.floor((month / limit) * 100);
  return { percent, level: percent >= 100 ? "over" : percent >= 80 ? "warn" : "ok" } as const;
}
