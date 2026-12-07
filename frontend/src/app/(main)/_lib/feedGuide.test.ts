import { afterEach, describe, expect, it, vi } from "vitest";
import {
  advanceFeedGuide,
  FEED_GUIDE_COPY,
  feedGuideSeen,
  getFeedGuideClient,
  guidePointsAtNewPost,
  markFeedGuideSeen,
  resetFeedGuideMemory,
  rewindFeedGuide,
} from "./feedGuide";

const store = new Map<string, string>();
const memoryStorage = {
  getItem: (key: string) => store.get(key) ?? null,
  setItem: (key: string, value: string) => void store.set(key, value),
  removeItem: (key: string) => void store.delete(key),
};

afterEach(() => {
  store.clear();
  resetFeedGuideMemory();
  vi.stubGlobal("localStorage", memoryStorage);
});

vi.stubGlobal("localStorage", memoryStorage);

describe("피드 사용 안내", () => {
  it("본 적이 없으면 보여주고, 끝나면 다시 보여 주지 않는다", () => {
    expect(feedGuideSeen()).toBe(false);
    markFeedGuideSeen();
    expect(feedGuideSeen()).toBe(true);
    expect(getFeedGuideClient().seen).toBe(true);
  });

  it("더하기 다음에는 세 갈래를 차례로 비추고, 메뉴를 닫으면 돌아온다", () => {
    advanceFeedGuide();
    expect(getFeedGuideClient().step).toBe("new-post");
    expect(guidePointsAtNewPost()).toBe(true);
    advanceFeedGuide();
    expect(getFeedGuideClient().step).toBe("new-place");
    advanceFeedGuide();
    expect(getFeedGuideClient().step).toBe("import");
    rewindFeedGuide();
    expect(getFeedGuideClient().step).toBe("compose");
    expect(guidePointsAtNewPost()).toBe(false);
  });

  it("안내를 끝내면 단계를 되돌리지 않는다", () => {
    advanceFeedGuide();
    markFeedGuideSeen();
    rewindFeedGuide();
    expect(getFeedGuideClient().step).toBe("new-post");
  });

  it("저장소를 쓸 수 없으면 안내를 띄우지 않는다", () => {
    vi.stubGlobal("localStorage", {
      getItem: () => {
        throw new Error("blocked");
      },
      setItem: () => {
        throw new Error("blocked");
      },
    });
    expect(feedGuideSeen()).toBe(true);
    expect(() => markFeedGuideSeen()).not.toThrow();
  });

  it("추가 버튼과 세 갈래를 안내한다", () => {
    expect(FEED_GUIDE_COPY.compose).toContain("+");
    expect(FEED_GUIDE_COPY["new-post"]).toContain("게시물 올리기");
    expect(FEED_GUIDE_COPY["new-place"]).toContain("장소 직접 추가");
    expect(FEED_GUIDE_COPY.import).toContain("링크로 가져오기");
  });
});
