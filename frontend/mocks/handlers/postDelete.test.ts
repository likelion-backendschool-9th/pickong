import { describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { HttpError, type Ctx } from "../router.ts";
import { postRoutes } from "./posts.ts";

/** 게시물 삭제 mock (#327)이 백엔드 DELETE /feeds/{id}처럼 404 → 403 → 하드 삭제(댓글도) · 204인지 확인합니다. */
describe("게시물 삭제 mock", () => {
  const remove = postRoutes.find((r) => r.method === "DELETE" && r.path === "/api/v1/feeds/:id")!;
  const ctx = (id: string): Ctx => ({ params: { id }, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} });
  const status = (fn: () => unknown) => {
    try {
      fn();
      return 204;
    } catch (e) {
      return e instanceof HttpError ? e.status : -1;
    }
  };

  it("내 글은 지우고(204) 댓글도 같이 지움", () => {
    const mine = db.posts.find((p) => p.authorId === ME_ID)!;
    db.comments.push({ ...db.comments[0], id: "c-del-test", postId: mine.id });
    expect(remove.handler(ctx(mine.id))).toBeUndefined();
    expect(db.posts.some((p) => p.id === mine.id)).toBe(false);
    expect(db.comments.some((c) => c.postId === mine.id)).toBe(false);
  });

  it("남의 글은 403, 없는 글은 404", () => {
    const others = db.posts.find((p) => p.authorId !== ME_ID && p.visibility === "PUBLIC")!;
    expect(status(() => remove.handler(ctx(others.id)))).toBe(403);
    expect(db.posts.some((p) => p.id === others.id)).toBe(true);
    expect(status(() => remove.handler(ctx("no-such-post")))).toBe(404);
  });
});
