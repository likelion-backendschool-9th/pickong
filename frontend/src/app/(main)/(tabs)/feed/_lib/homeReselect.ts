/** 맨 위로 본다고 치는 범위(px). 이보다 아래로 스크롤돼 있으면 맨 위가 아님 */
export const TOP_THRESHOLD = 8;

export type HomeReselectAction = "scroll-top" | "refresh" | "ignore";

/**
 * 피드에서 홈 탭을 다시 눌렀을 때 할 일 (#612)
 * 1. 스크롤돼 있음 → 맨 위로만 올림 (올라가는 중에 또 눌러도 같음)
 * 2. 이미 맨 위 → 새로고침 한 번
 * 3. 이미 새로고침 중 → 무시
 */
export function homeReselectAction({ scrollY, refreshing }: { scrollY: number; refreshing: boolean }): HomeReselectAction {
  if (scrollY > TOP_THRESHOLD) return "scroll-top";
  return refreshing ? "ignore" : "refresh";
}
