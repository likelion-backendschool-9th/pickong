import { describe, expect, it } from "vitest";
import type { Post } from "./model";
import { withoutPost } from "./postCache";

const post = (id: string) => ({ id, author: { id: "u" } }) as unknown as Post;

describe("withoutPost (#327 삭제)", () => {
  it("무한 스크롤 피드의 모든 페이지에서 그 게시물만 뺌", () => {
    const feed = { pages: [{ items: [post("a"), post("b")], nextCursor: "1" }, { items: [post("c")], nextCursor: null }], pageParams: [null, "1"] };
    const next = withoutPost(feed, "b");
    expect(next.pages.map((p) => p.items.map((i) => i.id))).toEqual([["a"], ["c"]]);
    expect(next.pageParams).toEqual(feed.pageParams);
  });

  it("Post[] 목록(프로필)에서도 뺌", () => {
    expect(withoutPost([post("a"), post("b")], "a").map((p) => p.id)).toEqual(["b"]);
  });

  it("없는 게시물 · 다른 모양 · 빈 값은 그대로 (같은 객체)", () => {
    const list = [post("a")];
    expect(withoutPost(list, "x")).toBe(list);
    const places = [{ place: { id: "p" }, postIds: ["a"] }];
    expect(withoutPost(places, "a")).toBe(places);
    expect(withoutPost(undefined, "a")).toBeUndefined();
  });

  it("원래 값은 바꾸지 않음", () => {
    const list = [post("a"), post("b")];
    withoutPost(list, "a");
    expect(list.map((p) => p.id)).toEqual(["a", "b"]);
  });
});
