import { beforeEach, describe, expect, it, vi } from "vitest";

// 백엔드 댓글 API 흉내: 경로 · cursor별로 미리 정한 페이지를 돌려줌
const pages = new Map<string, unknown>();
vi.mock("@/shared/api/http", () => ({
  http: {
    get: vi.fn(async (path: string, options?: { query?: Record<string, string | undefined> }) => {
      const key = `${path}?cursor=${options?.query?.cursor ?? ""}`;
      if (!pages.has(key)) throw new Error(`예상하지 못한 요청: ${key}`);
      return pages.get(key);
    }),
  },
}));

const { http } = await import("@/shared/api/http");
const { postApi } = await import("./postApi");

const author = { id: "u1", username: "jimin", nickname: "jimin", profileImageUrl: null, region: null };
const comment = (id: string, parentId: string | null, replyCount = 0, deleted = false) => ({
  id,
  postId: "12",
  parentId,
  author,
  content: deleted ? null : `댓글 ${id}`,
  deleted,
  replyCount,
  createdAt: "2026-11-29T08:00:00Z",
});

describe("postApi.commentPage · replyPage (#233)", () => {
  beforeEach(() => {
    pages.clear();
    vi.mocked(http.get).mockClear();
    vi.mocked(http.get).mockImplementation((async (path: string, options?: { query?: Record<string, string | undefined> }) => {
      const key = `${path}?cursor=${options?.query?.cursor ?? ""}`;
      if (!pages.has(key)) throw new Error(`예상하지 못한 요청: ${key}`);
      return pages.get(key);
    }) as never);
  });

  it("최상위 댓글은 한 페이지만 부르고, 답글은 부르지 않는다 (답글은 펼칠 때 replyPage로)", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [comment("1", null, 2), comment("2", null)], nextCursor: 2, hasNext: true });

    const page = await postApi.commentPage("12", "oldest");

    expect(page.items.map((c) => [c.id, c.replyCount])).toEqual([
      ["1", 2],
      ["2", 0],
    ]);
    expect(page.nextCursor).toBe("2");
    expect(http.get).toHaveBeenCalledTimes(1);
  });

  it("다음 페이지는 받은 nextCursor로 부르고, 마지막 페이지는 nextCursor가 null", async () => {
    pages.set("/feeds/12/comments?cursor=2", { comments: [comment("3", null, 1, true)], nextCursor: null, hasNext: false });

    const page = await postApi.commentPage("12", "oldest", "2");

    expect(page.nextCursor).toBeNull();
    // 답글이 남아 있는 삭제된 댓글은 '삭제됨'으로 남고 작성자는 게시물과 같은 요약
    expect(page.items[0]).toMatchObject({ deleted: true, content: null, author: { username: "jimin", region: "" } });
  });

  it("hasNext가 false면 nextCursor가 와도 마지막 페이지로 봄", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [], nextCursor: 9, hasNext: false });

    expect((await postApi.commentPage("12", "oldest")).nextCursor).toBeNull();
  });

  it("정렬과 한 번에 부를 개수(20)를 붙임", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [], nextCursor: null, hasNext: false });

    await postApi.commentPage("12", "newest");

    expect(vi.mocked(http.get).mock.calls[0][1]).toMatchObject({ query: { sort: "newest", limit: 20 } });
  });

  it("답글은 그 댓글의 답글 경로로 한 페이지씩", async () => {
    pages.set("/feeds/12/comments/1/replies?cursor=", { comments: [comment("4", "1"), comment("5", "1")], nextCursor: 5, hasNext: true });

    const page = await postApi.replyPage("12", "1");

    expect(page.items.map((c) => [c.id, c.parentId])).toEqual([
      ["4", "1"],
      ["5", "1"],
    ]);
    expect(page.nextCursor).toBe("5");
  });
});

describe("postApi.commentThread (#319)", () => {
  beforeEach(() => {
    pages.clear();
  });

  it("답글이면 원래 댓글과 답글을 함께 돌려준다", async () => {
    pages.set("/feeds/12/comments/5?cursor=", { comment: comment("4", null, 1, true), reply: comment("5", "4") });

    const thread = await postApi.commentThread("12", "5");

    expect(thread.comment).toMatchObject({ id: "4", deleted: true, replyCount: 1 });
    expect(thread.reply).toMatchObject({ id: "5", parentId: "4", content: "댓글 5" });
  });

  it("최상위 댓글이면 reply는 null", async () => {
    pages.set("/feeds/12/comments/4?cursor=", { comment: comment("4", null), reply: null });

    expect((await postApi.commentThread("12", "4")).reply).toBeNull();
  });
});

describe("postApi.search (#372)", () => {
  it("통합 검색을 type=post로 부르고, 결과마다 상세를 다시 부르지 않고 바로 게시물로 바꿈", async () => {
    const post = {
      id: "12", author, photos: [], places: [], content: "성수 카페 후기", visibility: "PUBLIC",
      likeCount: 0, commentCount: 0, isLiked: false, isBookmarked: false,
      createdAt: "2026-11-29T08:00:00Z", updatedAt: "2026-11-29T08:00:00Z",
    };
    vi.mocked(http.get).mockClear();
    vi.mocked(http.get).mockResolvedValueOnce({ type: "post", items: [post] } as never);

    const result = await postApi.search("카페");

    expect(http.get).toHaveBeenCalledTimes(1);
    expect(http.get).toHaveBeenCalledWith("/search", { query: { q: "카페", type: "post" }, signal: undefined });
    expect(result.map((p) => [p.id, p.content])).toEqual([["12", "성수 카페 후기"]]);
  });
});
