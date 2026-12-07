/** 게시물 작성의 각 화면을 한꺼번에 비춤. 이 기기에만 남김 */
const KEY = "pickong:post-guide-3";

export type PostGuideStep = "photos" | "caption" | "place" | "body" | "visibility" | "preview" | "submit";
export type PostGuideScreen = "select" | "items" | "write";

export const POST_GUIDE_COPY: Record<PostGuideStep, string> = {
  photos:
    "1. 사진 고르기\n게시물에 넣을 사진을 최대 10장까지 순서대로 골라요. 사진 없이 글만 올려도 돼요.\n다음: 사진마다 한마디를 쓸지 정해요.",
  caption:
    "2. 사진마다 한마디\n켜면 사진마다 짧은 글을 따로 써요. 끄면 다음 화면의 게시물 본문 하나만 써요.\n다음: 사진이나 글에 장소를 붙여요.",
  place:
    "3. 장소 붙이기\n사진이나 글마다 장소를 하나 붙일 수 있어요. 붙인 장소는 게시물에 함께 남고, 같은 장소는 이전 장소에서 다시 골라요.\n다음: 게시물 본문을 써요.",
  body:
    "4. 본문 쓰기\n다녀온 이야기를 전체 설명글로 써요. 사진마다 한마디를 켰다면 이 칸은 비워도 돼요.\n다음: 누가 볼 수 있는지 정해요.",
  visibility:
    "5. 공개 범위\n전체 공개는 누구나, 팔로워 공개는 나를 팔로우한 사람만, 비공개는 나만 볼 수 있어요.\n다음: 미리보기로 확인해요.",
  preview:
    "6. 미리보기\n피드 카드에 보이는 모습 그대로 확인해요. 고칠 곳이 있으면 닫고 수정하고, 맞으면 거기서 바로 올릴 수 있어요.",
  submit:
    "7. 게시하기\n눌러서 올려요. 사진이 있으면 먼저 올라가고, 끝나면 피드에 게시물이 생겨요.",
};

/** 사진도 텍스트도 없을 때 장소 대신 텍스트 추가를 비춤 */
export const POST_GUIDE_EMPTY_COPY =
  "3. 글만 올리기\n사진 없이 올리려면 텍스트를 추가해요. 글 항목이 생기고, 거기에도 장소를 붙일 수 있어요.\n다음: 게시물 본문을 써요.";

const listeners = new Set<() => void>();
let closedWithoutStorage = false;

type GuideState = { seen: boolean; screen: PostGuideScreen };

const SERVER_GUIDE: GuideState = { seen: true, screen: "select" };
let client: GuideState = SERVER_GUIDE;

function readScreen(): PostGuideScreen | "seen" {
  if (closedWithoutStorage) return "seen";
  try {
    const raw = localStorage.getItem(KEY);
    if (raw === "1") return "seen";
    if (
      raw === "write" || raw === "body" || raw === "visibility" || raw === "preview"
      || raw === "submit" || raw === "publish"
    ) {
      return "write";
    }
    if (raw === "items" || raw === "caption" || raw === "place") return "items";
    return "select";
  } catch {
    return "seen";
  }
}

function sync(): GuideState {
  const raw = readScreen();
  const seen = raw === "seen";
  const screen: PostGuideScreen = seen ? "select" : raw;
  if (client.seen !== seen || client.screen !== screen) client = { seen, screen };
  return client;
}

function publish() {
  const prev = client;
  sync();
  if (prev !== client) listeners.forEach((listener) => listener());
}

export function subscribePostGuide(listener: () => void): () => void {
  listeners.add(listener);
  if (typeof window !== "undefined") window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    if (typeof window !== "undefined") window.removeEventListener("storage", listener);
  };
}

export function getPostGuideClient(): GuideState {
  return sync();
}

export function getServerPostGuide(): GuideState {
  return SERVER_GUIDE;
}

const SCREEN_ORDER: Record<PostGuideScreen, number> = { select: 0, items: 1, write: 2 };

/** 안내를 닫지 않고 다음 화면으로 오면 그 화면으로 맞춤. 이전 화면으로는 되돌리지 않음 */
export function catchUpPostGuide(screen: PostGuideScreen): void {
  const raw = readScreen();
  if (raw === "seen" || raw === screen || SCREEN_ORDER[screen] < SCREEN_ORDER[raw]) return;
  try {
    localStorage.setItem(KEY, screen);
  } catch {
    closedWithoutStorage = true;
  }
  publish();
}

/** 지금 화면의 안내를 닫고 다음 화면으로 넘김. 마지막 화면이면 다시 보지 않음 */
export function dismissPostGuide(screen: PostGuideScreen): void {
  if (readScreen() !== screen) return;
  const next = screen === "select" ? "items" : screen === "items" ? "write" : "1";
  try {
    localStorage.setItem(KEY, next);
  } catch {
    closedWithoutStorage = true;
  }
  publish();
}

export function markPostGuideSeen(): void {
  try {
    localStorage.setItem(KEY, "1");
  } catch {
    closedWithoutStorage = true;
  }
  publish();
}

/** 테스트가 모듈 상태를 비움 */
export function resetPostGuideMemory(): void {
  closedWithoutStorage = false;
  client = SERVER_GUIDE;
}
