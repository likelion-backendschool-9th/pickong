import { afterEach, describe, expect, it, vi } from "vitest";
import {
  catchUpPostGuide,
  dismissPostGuide,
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
  it("사진 화면부터 보여주고, 화면을 닫으면 다음 화면으로 넘어가 마지막에 끝난다", () => {
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "select" });
    dismissPostGuide("select");
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "items" });
    dismissPostGuide("items");
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "write" });
    dismissPostGuide("write");
    expect(getPostGuideClient().seen).toBe(true);
  });

  it("이미 지난 화면은 되돌리거나 건너뛰지 않는다", () => {
    dismissPostGuide("select");
    dismissPostGuide("select");
    expect(getPostGuideClient().screen).toBe("items");
  });

  it("건너뛰면 남은 화면을 보여 주지 않는다", () => {
    markPostGuideSeen();
    dismissPostGuide("select");
    expect(getPostGuideClient().seen).toBe(true);
  });

  it("다음 화면으로 가면 그 화면 안내로 맞추고 이전 화면으로는 되돌리지 않는다", () => {
    catchUpPostGuide("write");
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "write" });
    catchUpPostGuide("select");
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "write" });
  });

  it("이미 본 안내는 화면이 바뀌어도 다시 열지 않는다", () => {
    markPostGuideSeen();
    catchUpPostGuide("items");
    expect(getPostGuideClient().seen).toBe(true);
  });

  it("저장한 화면부터 다시 보여 준다", () => {
    store.set("pickong:post-guide-3", "write");
    resetPostGuideMemory();
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "write" });
  });

  it("예전 단계 값은 그 단계가 있는 화면으로 보여 준다", () => {
    store.set("pickong:post-guide-3", "publish");
    resetPostGuideMemory();
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "write" });
    store.set("pickong:post-guide-3", "caption");
    resetPostGuideMemory();
    expect(getPostGuideClient()).toEqual({ seen: false, screen: "items" });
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
    expect(() => dismissPostGuide("select")).not.toThrow();
  });

  it("각 화면에서 할 일을 안내한다", () => {
    expect(Object.keys(POST_GUIDE_COPY)).toEqual(["photos", "caption", "place", "body", "visibility", "preview", "submit"]);
    for (const copy of [...Object.values(POST_GUIDE_COPY), POST_GUIDE_EMPTY_COPY]) {
      expect(copy.trim().length).toBeGreaterThan(0);
    }
    expect(POST_GUIDE_COPY.caption).toContain("한마디");
    expect(POST_GUIDE_COPY.place).toContain("본문");
    expect(POST_GUIDE_COPY.body).toContain("이야기");
    expect(POST_GUIDE_COPY.visibility).toContain("공개");
    expect(POST_GUIDE_COPY.preview).toContain("미리보기");
    expect(POST_GUIDE_COPY.submit).toContain("피드");
    expect(POST_GUIDE_EMPTY_COPY).toContain("텍스트");
  });
});
