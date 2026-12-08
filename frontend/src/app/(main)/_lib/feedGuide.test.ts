import { afterEach, describe, expect, it, vi } from "vitest";
import {
  FEED_GUIDE_COPY,
  FEED_MAP_GUIDE_COPY,
  feedGuideSeen,
  getFeedGuideClient,
  markFeedGuideSeen,
  requestFeedMenu,
  resetFeedGuideMemory,
  subscribeFeedMenu,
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
  it("본 적이 없으면 보여주고, 닫으면 다시 보여 주지 않는다", () => {
    expect(feedGuideSeen()).toBe(false);
    markFeedGuideSeen();
    expect(feedGuideSeen()).toBe(true);
    expect(getFeedGuideClient().seen).toBe(true);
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

  it("안내를 닫으면 추가 메뉴도 닫는다", () => {
    const opens: boolean[] = [];
    const stop = subscribeFeedMenu((open) => {
      opens.push(open);
    });
    requestFeedMenu();
    markFeedGuideSeen();
    expect(opens).toEqual([true, false]);
    stop();
  });

  it("지도와 추가 메뉴를 짧은 문구로 안내한다", () => {
    expect(FEED_MAP_GUIDE_COPY).toBe("찍힌 곳은 여기서 모아봐요");
    expect(FEED_GUIDE_COPY["new-post"]).toBe("사진과 함께 장소를 남겨요");
    expect(FEED_GUIDE_COPY["new-place"]).toBe("검색하거나 지도에서 위치를 찍어요");
    expect(FEED_GUIDE_COPY.import).toBe("링크만 넣어도 장소를 찾아와요");
  });
});
