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

describe("postApi.comments", () => {
  beforeEach(() => {
    pages.clear();
    vi.mocked(http.get).mockClear();
    vi.mocked(http.get).mockImplementation((async (path: string, options?: { query?: Record<string, string | undefined> }) => {
      const key = `${path}?cursor=${options?.query?.cursor ?? ""}`;
      if (!pages.has(key)) throw new Error(`예상하지 못한 요청: ${key}`);
      return pages.get(key);
    }) as never);
  });

  it("최상위 댓글 페이지를 끝까지 따라가고, 답글이 있는 댓글만 답글을 불러 평평하게 합친다", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [comment("1", null, 2), comment("2", null)], nextCursor: 2, hasNext: true });
    pages.set("/feeds/12/comments?cursor=2", { comments: [comment("3", null, 1, true)], nextCursor: null, hasNext: false });
    pages.set("/feeds/12/comments/1/replies?cursor=", { comments: [comment("4", "1"), comment("5", "1")], nextCursor: null, hasNext: false });
    pages.set("/feeds/12/comments/3/replies?cursor=", { comments: [comment("6", "3")], nextCursor: null, hasNext: false });

    const result = await postApi.comments("12");

    expect(result.map((c) => [c.id, c.parentId])).toEqual([
      ["1", null],
      ["2", null],
      ["3", null],
      ["4", "1"],
      ["5", "1"],
      ["6", "3"],
    ]);
    // 답글이 없는 2번은 답글 API를 부르지 않음
    expect(vi.mocked(http.get).mock.calls.map(([path]) => path)).not.toContain("/feeds/12/comments/2/replies");
    // 답글이 남아 있는 삭제된 댓글은 '삭제됨'으로 남고 작성자는 게시물과 같은 요약
    expect(result.find((c) => c.id === "3")).toMatchObject({ deleted: true, content: null, author: { username: "jimin", region: "" } });
  });

  it("정렬을 최상위 댓글 요청에 붙이고, 기본은 oldest", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [], nextCursor: null, hasNext: false });

    await postApi.comments("12");
    await postApi.comments("12", "newest");

    const sorts = vi.mocked(http.get).mock.calls.map(([, options]) => (options as { query: { sort?: string } }).query.sort);
    expect(sorts).toEqual(["oldest", "newest"]);
  });

  it("답글 요청은 한 번에 5개까지만 동시에 보낸다", async () => {
    const roots = Array.from({ length: 12 }, (_, i) => comment(String(i + 1), null, 1));
    pages.set("/feeds/12/comments?cursor=", { comments: roots, nextCursor: null, hasNext: false });
    let running = 0;
    let peak = 0;
    vi.mocked(http.get).mockImplementation(async (path: string) => {
      if (path === "/feeds/12/comments") return pages.get("/feeds/12/comments?cursor=");
      running += 1;
      peak = Math.max(peak, running);
      await new Promise((r) => setTimeout(r, 5));
      running -= 1;
      return { comments: [], nextCursor: null, hasNext: false };
    });

    await postApi.comments("12");

    expect(peak).toBe(5);
  });

  it("댓글이 없으면 답글 요청 없이 빈 배열", async () => {
    pages.set("/feeds/12/comments?cursor=", { comments: [], nextCursor: null, hasNext: false });

    expect(await postApi.comments("12")).toEqual([]);
    expect(http.get).toHaveBeenCalledTimes(1);
  });
});
