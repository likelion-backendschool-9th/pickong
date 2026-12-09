import type { FeedTab } from "@/entities/post";

/**
 * 피드를 떠났다가 돌아왔을 때 보던 곳을 되찾기 위한 기억 (#612)
 * 메모리에만 둠: 다른 탭이나 게시물 상세로 갔다 오는 동안만 유지되고, 새로고침 · 앱 재시작이면 사라짐
 * 목록 자체는 TanStack Query 캐시에 있으므로 마지막 탭과 스크롤 위치만 담음
 */
let lastTab: FeedTab = "following";
const positions = new Map<string, number>();

export const getLastFeedTab = (): FeedTab => lastTab;
export const setLastFeedTab = (tab: FeedTab) => {
  lastTab = tab;
};

/** 탭과 지역마다 따로 기억함 (지역이 없으면 빈 문자열) */
export const feedViewKey = (tab: FeedTab, region?: string) => `${tab}|${region ?? ""}`;

export const saveFeedScroll = (key: string, scrollY: number) => {
  positions.set(key, scrollY);
};
export const getFeedScroll = (key: string): number | undefined => positions.get(key);

/** 테스트용: 기억을 모두 지움 */
export const resetFeedViewMemory = () => {
  lastTab = "following";
  positions.clear();
};

/**
 * 돌아왔을 때 올라갈 위치. 기억이 없거나 지금 목록이 짧아 그 위치에 못 닿으면 맨 위
 * (캐시가 비워져 첫 페이지만 있는데 아래쪽 위치로 가면 바닥에 붙어 버리므로)
 */
export function restoredScroll(saved: number | undefined, maxScroll: number): number {
  if (saved === undefined || saved <= 0 || saved > maxScroll) return 0;
  return saved;
}
