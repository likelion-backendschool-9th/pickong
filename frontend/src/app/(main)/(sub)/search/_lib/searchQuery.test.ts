import { describe, expect, it } from "vitest";
import { parseSearchTab, receiveSearchParams, resolveSearch, searchParamsOf, selectSearchTab } from "./searchQuery";

describe("parseSearchTab", () => {
  it("게시물 · 사용자 · 컬렉션은 그대로", () => {
    expect(parseSearchTab("post")).toBe("post");
    expect(parseSearchTab("user")).toBe("user");
    expect(parseSearchTab("collection")).toBe("collection");
  });

  it("없거나 모르는 값(예전 장소 탭 포함)이면 게시물 탭", () => {
    expect(parseSearchTab(null)).toBe("post");
    expect(parseSearchTab(undefined)).toBe("post");
    expect(parseSearchTab("place")).toBe("post");
    expect(parseSearchTab("USER")).toBe("post");
  });
});

describe("resolveSearch", () => {
  it("@가 없으면 원래 탭에서 입력 그대로 검색", () => {
    expect(resolveSearch("성수 카페", "post")).toEqual({ activeTab: "post", query: "성수 카페", mention: false });
    expect(resolveSearch("저녁", "collection")).toEqual({ activeTab: "collection", query: "저녁", mention: false });
  });

  it("@로 시작하면 원래 탭과 관계없이 사용자 탭이고, @를 떼고 보냄", () => {
    for (const tab of ["post", "user", "collection"] as const) {
      expect(resolveSearch("@jaehyeok", tab)).toEqual({ activeTab: "user", query: "jaehyeok", mention: true });
    }
  });

  it("@만 입력하면 사용자 탭이지만 검색어는 비어 검색하지 않음", () => {
    expect(resolveSearch("@", "post")).toEqual({ activeTab: "user", query: "", mention: true });
    expect(resolveSearch("  @  ", "collection")).toEqual({ activeTab: "user", query: "", mention: true });
  });

  it("앞뒤 공백을 지운 뒤 판단하고, @ 뒤 공백도 지움", () => {
    expect(resolveSearch("  @jae ", "post")).toEqual({ activeTab: "user", query: "jae", mention: true });
    expect(resolveSearch("@ jae", "post")).toEqual({ activeTab: "user", query: "jae", mention: true });
  });

  it("맨 앞의 @ 하나만 뗌 (서버와 같은 규칙)", () => {
    expect(resolveSearch("@@jae", "post").query).toBe("@jae");
  });

  it("중간의 @는 사용자 검색이 아님", () => {
    expect(resolveSearch("a@b", "post")).toEqual({ activeTab: "post", query: "a@b", mention: false });
  });

  it("사용자 탭에서 @ 없이 입력하면 입력 그대로 사용자 검색", () => {
    expect(resolveSearch("jaehyeok", "user")).toEqual({ activeTab: "user", query: "jaehyeok", mention: false });
  });

  it("빈 입력은 검색하지 않음", () => {
    expect(resolveSearch("   ", "post").query).toBe("");
  });
});

describe("selectSearchTab", () => {
  it("@ 없이 다른 탭을 누르면 입력은 두고 탭만 바꿈", () => {
    expect(selectSearchTab("카페", "post", "collection")).toEqual({ input: "카페", tab: "collection" });
    expect(selectSearchTab("카페", "post", "user")).toEqual({ input: "카페", tab: "user" });
  });

  it("@로 사용자를 찾는 중에 게시물 · 컬렉션 탭을 누르면 @를 떼고 그 탭으로", () => {
    expect(selectSearchTab("@jaehyeok", "post", "collection")).toEqual({ input: "jaehyeok", tab: "collection" });
    expect(selectSearchTab("  @ jae", "collection", "post")).toEqual({ input: "jae", tab: "post" });
    expect(selectSearchTab("@", "post", "post")).toEqual({ input: "", tab: "post" });
  });

  it("이미 보이는 탭을 누르면 그대로", () => {
    expect(selectSearchTab("@jae", "post", "user")).toEqual({ input: "@jae", tab: "post" });
    expect(selectSearchTab("카페", "collection", "collection")).toEqual({ input: "카페", tab: "collection" });
  });

  it("@를 지우면 원래 탭으로 돌아감 (원래 탭을 바꾸지 않았으므로)", () => {
    const typed = selectSearchTab("@jae", "collection", "user");
    expect(resolveSearch(typed.input, typed.tab).activeTab).toBe("user");
    expect(resolveSearch("jae", typed.tab).activeTab).toBe("collection");
  });
});

describe("searchParamsOf", () => {
  it("탭과 입력 그대로의 검색어(@ 포함)를 담음", () => {
    expect(searchParamsOf("post", "@jaehyeok")).toBe("tab=post&q=%40jaehyeok");
    expect(searchParamsOf("collection", " 성수 카페 ")).toBe("tab=collection&q=%EC%84%B1%EC%88%98+%EC%B9%B4%ED%8E%98");
  });

  it("검색어가 비면 q를 뺌", () => {
    expect(searchParamsOf("user", "  ")).toBe("tab=user");
  });
});

describe("receiveSearchParams", () => {
  it("화면이 요청한 값이 도착하면 바깥 변경이 아니고, 그 값까지 목록에서 뺌", () => {
    expect(receiveSearchParams(["tab=post&q=a"], "tab=post&q=a")).toEqual({ external: false, pending: [] });
    expect(receiveSearchParams(["tab=post&q=a", "tab=post&q=ab"], "tab=post&q=ab")).toEqual({ external: false, pending: [] });
  });

  it("연달아 요청한 것 중 이전 값이 늦게 도착해도 바깥 변경이 아니고, 이후 요청은 남김", () => {
    expect(receiveSearchParams(["tab=post&q=a", "tab=post&q=ab"], "tab=post&q=a")).toEqual({ external: false, pending: ["tab=post&q=ab"] });
  });

  it("요청하지 않은 값이 오면 바깥 변경이고, 남은 요청은 버림", () => {
    expect(receiveSearchParams([], "tab=user&q=hong")).toEqual({ external: true, pending: [] });
    expect(receiveSearchParams(["tab=post&q=%EC%B9%B4"], "tab=user&q=hong")).toEqual({ external: true, pending: [] });
  });
});
