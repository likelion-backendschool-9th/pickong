/** 피드의 추가 메뉴 세 갈래를 한꺼번에 비춤. 이 기기에만 남김 */
const KEY = "pickong:feed-guide-4";

export type FeedGuideStep = "compose" | "new-post" | "new-place" | "import";

export const FEED_GUIDE_TARGET: Record<FeedGuideStep, string> = {
  compose: "[data-guide='compose']",
  "new-post": "[data-guide='new-post']",
  "new-place": "[data-guide='new-place']",
  import: "[data-guide='import']",
};

export const FEED_MAP_GUIDE_COPY = "찍힌 곳은 여기서 모아봐요";

export const FEED_GUIDE_COPY: Record<FeedGuideStep, string> = {
  compose: "아래 + 로 세 가지를 올려요",
  "new-post": "사진과 함께 장소를 남겨요",
  "new-place": "검색하거나 지도에서 위치를 찍어요",
  import: "링크만 넣어도 장소를 찾아와요",
};

const listeners = new Set<() => void>();
const menuListeners = new Set<(open: boolean) => void>();
let menuRequested = false;
let closedWithoutStorage = false;

type GuideState = { seen: boolean };

const SERVER_GUIDE: GuideState = { seen: true };
let client: GuideState = SERVER_GUIDE;

function readSeen(): boolean {
  if (closedWithoutStorage) return true;
  try {
    return localStorage.getItem(KEY) === "1";
  } catch {
    return true;
  }
}

function sync(): GuideState {
  const seen = readSeen();
  if (client.seen !== seen) client = { seen };
  return client;
}

function publish() {
  const prev = client;
  sync();
  if (prev !== client) listeners.forEach((listener) => listener());
}

/** 같은 탭에서 닫은 것과 다른 탭의 storage 이벤트를 구독 */
export function subscribeFeedGuide(listener: () => void): () => void {
  listeners.add(listener);
  if (typeof window !== "undefined") window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    if (typeof window !== "undefined") window.removeEventListener("storage", listener);
  };
}

export function feedGuideSeen(): boolean {
  return readSeen();
}

/** 안내가 보이는 동안 추가 메뉴를 열라고 알림 */
export function requestFeedMenu(): void {
  if (readSeen()) return;
  menuRequested = true;
  menuListeners.forEach((listener) => listener(true));
}

/** 피드를 떠나면 안내 때문에 연 메뉴를 닫음 */
export function releaseFeedMenu(): void {
  menuRequested = false;
  menuListeners.forEach((listener) => listener(false));
}

export function subscribeFeedMenu(listener: (open: boolean) => void): () => void {
  menuListeners.add(listener);
  if (menuRequested) queueMicrotask(() => listener(true));
  return () => menuListeners.delete(listener);
}

export function getFeedGuideClient(): GuideState {
  return sync();
}

export function getServerFeedGuide(): GuideState {
  return SERVER_GUIDE;
}

/** 안내를 닫고 안내가 열어 둔 추가 메뉴도 닫음 */
export function markFeedGuideSeen(): void {
  try {
    localStorage.setItem(KEY, "1");
  } catch {
    closedWithoutStorage = true;
  }
  releaseFeedMenu();
  publish();
}

/** 테스트가 모듈 상태를 비움 */
export function resetFeedGuideMemory(): void {
  closedWithoutStorage = false;
  menuRequested = false;
  client = SERVER_GUIDE;
}
