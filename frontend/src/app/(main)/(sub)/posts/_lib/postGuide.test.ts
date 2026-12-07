import { afterEach, describe, expect, it, vi } from "vitest";
import {
  acknowledgePostGuide,
  getPostGuideClient,
  markPostGuideSeen,
  POST_GUIDE_COPY,
  POST_GUIDE_EMPTY_COPY,
  resetPostGuideMemory,
} from "./postGuide";

const store = new Map<string, string>();
const memoryStorage = {
  getItem: (key: string) => store.get(key) ?? null,
  setItem: (key: string, value: string) => void store.set(key, value),
  removeItem: (key: string) => void store.delete(key),
};

afterEach(() => {
  store.clear();
  resetPostGuideMemory();
  vi.stubGlobal("localStorage", memoryStorage);
});

vi.stubGlobal("localStorage", memoryStorage);

describe("게시물 작성 안내", () => {
  it("사진부터 게시하기까지 순서대로 지나가고 마지막에 다시 보여 주지 않는다", () => {
    expect(getPostGuideClient()).toEqual({ seen: false, step: "photos" });
    acknowledgePostGuide("photos");
    expect(getPostGuideClient().step).toBe("caption");
    acknowledgePostGuide("caption");
    expect(getPostGuideClient().step).toBe("place");
    acknowledgePostGuide("place");
    expect(getPostGuideClient().step).toBe("body");
    acknowledgePostGuide("body");
    expect(getPostGuideClient().step).toBe("visibility");
    acknowledgePostGuide("visibility");
    expect(getPostGuideClient().step).toBe("preview");
    acknowledgePostGuide("preview");
    expect(getPostGuideClient().step).toBe("submit");
    acknowledgePostGuide("submit");
    expect(getPostGuideClient().seen).toBe(true);
  });

  it("이미 지난 단계는 되돌리거나 건너뛰지 않는다", () => {
    acknowledgePostGuide("photos");
    acknowledgePostGuide("photos");
    expect(getPostGuideClient().step).toBe("caption");
  });

  it("건너뛰면 남은 단계를 보여 주지 않는다", () => {
    markPostGuideSeen();
    acknowledgePostGuide("photos");
    expect(getPostGuideClient().seen).toBe(true);
  });

  it("저장한 단계부터 다시 보여 준다", () => {
    store.set("pickong:post-guide-2", "visibility");
    resetPostGuideMemory();
    expect(getPostGuideClient()).toEqual({ seen: false, step: "visibility" });
  });

  it("예전 작성 안내 한 단계는 본문부터 보여 준다", () => {
    store.set("pickong:post-guide-2", "publish");
    resetPostGuideMemory();
    expect(getPostGuideClient()).toEqual({ seen: false, step: "body" });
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
    expect(getPostGuideClient().seen).toBe(true);
    expect(() => markPostGuideSeen()).not.toThrow();
    expect(() => acknowledgePostGuide("photos")).not.toThrow();
  });

  it("각 화면에서 할 일과 다음을 안내한다", () => {
    expect(Object.keys(POST_GUIDE_COPY)).toEqual(["photos", "caption", "place", "body", "visibility", "preview", "submit"]);
    for (const copy of [...Object.values(POST_GUIDE_COPY), POST_GUIDE_EMPTY_COPY]) {
      expect(copy.trim().length).toBeGreaterThan(0);
    }
    expect(POST_GUIDE_COPY.photos).toContain("다음");
    expect(POST_GUIDE_COPY.caption).toContain("한마디");
    expect(POST_GUIDE_COPY.place).toContain("본문");
    expect(POST_GUIDE_COPY.body).toContain("이야기");
    expect(POST_GUIDE_COPY.visibility).toContain("공개");
    expect(POST_GUIDE_COPY.preview).toContain("미리보기");
    expect(POST_GUIDE_COPY.submit).toContain("피드");
    expect(POST_GUIDE_EMPTY_COPY).toContain("텍스트");
  });
});
