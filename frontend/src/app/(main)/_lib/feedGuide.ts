/** 피드의 추가 버튼과 세 갈래를 한 번씩 비춤. 이 기기에만 남김 */
const KEY = "pickong:feed-guide-2";

export type FeedGuideStep = "compose" | "new-post" | "new-place" | "import";

const ORDER: FeedGuideStep[] = ["compose", "new-post", "new-place", "import"];

export const FEED_GUIDE_TARGET: Record<FeedGuideStep, string> = {
  compose: "[data-guide='compose']",
  "new-post": "[data-guide='new-post']",
  "new-place": "[data-guide='new-place']",
  import: "[data-guide='import']",
};

export const FEED_GUIDE_COPY: Record<FeedGuideStep, string> = {
  compose: "1. 추가하기\n아래 + 를 누르면 올릴 수 있는 것이 세 가지 나와요.\n다음: 게시물, 장소, 링크 중에서 고르는 법을 봐요.",
  "new-post": "2. 게시물 올리기\n다녀온 이야기를 사진과 글로 남길 때 써요. 장소를 붙이고 공개 범위를 정해 피드에 올려요.",
  "new-place": "3. 장소 직접 추가\n글 없이 가고 싶은 곳만 저장할 때 써요. 검색하거나 지도에서 위치를 찍으면 내 지도에 담겨요.",
  import: "4. AI 링크로 가져오기\n블로그나 영상 링크 속 장소를 한꺼번에 모을 때 써요. AI가 찾은 곳 중 위치를 확인한 곳만 저장해요.",
};

const listeners = new Set<() => void>();
let closedWithoutStorage = false;
let step: FeedGuideStep = "compose";

type GuideState = { seen: boolean; step: FeedGuideStep };

const SERVER_GUIDE: GuideState = { seen: true, step: "compose" };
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
  if (client.seen !== seen || client.step !== step) client = { seen, step };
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

export function getFeedGuideClient(): GuideState {
  return sync();
}

export function getServerFeedGuide(): GuideState {
  return SERVER_GUIDE;
}

/** 지금 단계를 지나 다음 갈래로 옮김 */
export function advanceFeedGuide(): void {
  if (readSeen()) return;
  const next = ORDER[ORDER.indexOf(step) + 1];
  if (!next) return;
  step = next;
  publish();
}

/** 추가 메뉴를 닫으면 다시 + 를 비춤 */
export function rewindFeedGuide(): void {
  if (readSeen() || step === "compose") return;
  step = "compose";
  publish();
}

export function guidePointsAtNewPost(): boolean {
  return !readSeen() && step === "new-post";
}

export function markFeedGuideSeen(): void {
  try {
    localStorage.setItem(KEY, "1");
  } catch {
    closedWithoutStorage = true;
  }
  publish();
}

/** 테스트가 모듈 상태를 비움 */
export function resetFeedGuideMemory(): void {
  closedWithoutStorage = false;
  step = "compose";
  client = SERVER_GUIDE;
}
