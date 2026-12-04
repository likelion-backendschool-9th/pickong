import { describe, expect, it } from "vitest";
import { isSearchType, SEARCH_LIMIT, searchCollections, searchPosts, searchUsers } from "./search.ts";

const users = (...names: string[]) => names.map((username) => ({ username }));

describe("isSearchType", () => {
  it("user · post · collection만 받음 (place · 빈 값은 아님)", () => {
    expect(["user", "post", "collection"].every(isSearchType)).toBe(true);
    expect(isSearchType("place")).toBe(false);
    expect(isSearchType(null)).toBe(false);
  });
});

describe("searchUsers", () => {
  it("아이디만 대소문자 무시로 찾고, 완전 일치 > 앞부분 일치 > 포함 > 아이디순", () => {
    const found = searchUsers(users("xjae", "jae_b", "Jae", "jae_a", "min"), "JAE");
    expect(found.map((u) => u.username)).toEqual(["Jae", "jae_a", "jae_b", "xjae"]);
  });

  it("맨 앞의 @ 하나는 떼고, @만 있으면 찾지 않음", () => {
    expect(searchUsers(users("jae", "min"), " @jae").map((u) => u.username)).toEqual(["jae"]);
    expect(searchUsers(users("jae"), "@")).toEqual([]);
  });

  it("이름 · 소개 등 다른 필드는 보지 않음", () => {
    expect(searchUsers([{ username: "u1", nickname: "재혁", bio: "재혁" }], "재혁")).toEqual([]);
  });

  it(`최대 ${SEARCH_LIMIT}명`, () => {
    expect(searchUsers(users(...Array.from({ length: 60 }, (_, i) => `jae${i}`)), "jae")).toHaveLength(SEARCH_LIMIT);
  });
});

describe("searchPosts", () => {
  const doc = (id: string, createdAt: string, texts: string[], placeNames: string[] = []) => ({ id, createdAt, texts, placeNames });

  it("본문 · 텍스트 항목 · 사진 한마디 · 장소 이름에서 찾고 최신순", () => {
    const found = searchPosts(
      [
        doc("p1", "2026-01-01", ["누리 본문"]),
        doc("p2", "2026-03-01", ["다른 본문", "누리 한마디"]),
        doc("p3", "2026-02-01", ["장소 글"], ["누리카페"]),
        doc("p4", "2026-04-01", ["관계없음"]),
      ],
      "누리",
    );
    expect(found.map((p) => p.id)).toEqual(["p2", "p3", "p1"]);
  });

  it("글은 대소문자만 무시하고 띄어쓰기는 그대로, 장소 이름은 띄어쓰기도 무시", () => {
    const docs = [doc("a", "2026-01-01", ["Nuri Coffee 후기"]), doc("b", "2026-01-02", ["맥도날드 다녀옴"], ["한국맥도날드강남2호점"])];
    expect(searchPosts(docs, "nuri coffee").map((p) => p.id)).toEqual(["a"]);
    expect(searchPosts(docs, "nuricoffee")).toEqual([]);
    expect(searchPosts(docs, "맥도날드 강남").map((p) => p.id)).toEqual(["b"]);
  });

  it("작성 시각이 같으면 id 내림차순, 빈 검색어는 빈 목록", () => {
    const docs = [doc("p1", "2026-01-01", ["누리"]), doc("p2", "2026-01-01", ["누리"])];
    expect(searchPosts(docs, "누리").map((p) => p.id)).toEqual(["p2", "p1"]);
    expect(searchPosts(docs, "  ")).toEqual([]);
  });
});

describe("searchCollections", () => {
  const col = (title: string, createdAt = "2026-01-01", description = "") => ({ title, createdAt, description });

  it("제목만 띄어쓰기 · 대소문자 무시로 찾고, 완전 일치 > 앞부분 일치 > 포함 > 최신순", () => {
    const found = searchCollections(
      [col("나의 성수 카페", "2026-03-01"), col("성수카페 모음", "2026-01-01"), col("성수 카페"), col("성수카페 지도", "2026-02-01")],
      "성수카페",
    );
    expect(found.map((c) => c.title)).toEqual(["성수 카페", "성수카페 지도", "성수카페 모음", "나의 성수 카페"]);
  });

  it("설명은 찾지 않음", () => {
    expect(searchCollections([col("주말 산책", "2026-01-01", "성수 카페")], "카페")).toEqual([]);
  });
});
