import { afterEach, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { HttpError, type Ctx } from "../router.ts";
import { postRoutes } from "./posts.ts";

/** 게시물 수정 mock (#327)이 백엔드 PUT /feeds/{id}처럼 404 → 403 → 작성과 같은 확인 → 통째로 바꾸는지 확인합니다. */
describe("게시물 수정 mock", () => {
  const create = postRoutes.find((r) => r.method === "POST" && r.path === "/api/v1/feeds")!;
  const update = postRoutes.find((r) => r.method === "PUT" && r.path === "/api/v1/feeds/:id")!;
  const ctx = (body: unknown, id = ""): Ctx => ({ params: { id }, query: new URLSearchParams(), body, headers: {}, cookies: {} });
  const created: string[] = [];
  afterEach(() => {
    db.posts = db.posts.filter((p) => !created.includes(p.id));
  });
  const status = (fn: () => unknown) => {
    try {
      fn();
      return 200;
    } catch (e) {
      return e instanceof HttpError ? e.status : -1;
    }
  };

  it("내 글은 항목 · 본문 · 공개 범위를 통째로 바꿈", () => {
    const post = create.handler(ctx({ content: "처음", visibility: "PUBLIC", items: [{ type: "NOTE", placeId: null, text: "처음 메모" }] })) as { id: string };
    created.push(post.id);
    const dto = update.handler(
      ctx({ content: "바꿈", visibility: "FOLLOWERS", items: [{ type: "NOTE", placeId: null, text: "바꾼 메모" }, { type: "NOTE", placeId: null, text: "새 메모" }] }, post.id),
    ) as { content: string; visibility: string; items: { text: string }[] };
    expect(dto.content).toBe("바꿈");
    expect(dto.visibility).toBe("FOLLOWERS");
    expect(dto.items.map((i) => i.text)).toEqual(["바꾼 메모", "새 메모"]);
  });

  it("작성과 같은 확인 (텍스트 글 필수 400), 남의 글 403, 없는 글 404", () => {
    const post = create.handler(ctx({ content: "처음", visibility: "PUBLIC" })) as { id: string };
    created.push(post.id);
    expect(status(() => update.handler(ctx({ content: "x", visibility: "PUBLIC", items: [{ type: "NOTE", placeId: null, text: " " }] }, post.id)))).toBe(400);
    const others = db.posts.find((p) => p.authorId !== ME_ID && p.visibility === "PUBLIC")!;
    expect(status(() => update.handler(ctx({ content: "x", visibility: "PUBLIC" }, others.id)))).toBe(403);
    expect(status(() => update.handler(ctx({ content: "x", visibility: "PUBLIC" }, "no-such-post")))).toBe(404);
  });
});

describe("게시물 작성 mock 예전 형식 (#330 리뷰)", () => {
  it("photos[{ mediaFileId, placeId }]도 사진 항목으로 바꿔 받음 (형식이 틀리면 백엔드처럼 400)", () => {
    const create = postRoutes.find((r) => r.method === "POST" && r.path === "/api/v1/feeds")!;
    const ctx: Ctx = { params: {}, query: new URLSearchParams(), body: { content: "본문", visibility: "PUBLIC", photos: [{ mediaFileId: "x", placeId: null }] }, headers: {}, cookies: {} };
    // 사진 id가 숫자가 아니면 items로 보낸 것과 같은 확인(400)을 거침 = photos를 사진 항목으로 읽었다는 뜻
    expect(() => create.handler(ctx)).toThrowError(HttpError);
    const empty = create.handler({ ...ctx, body: { content: "본문", visibility: "PUBLIC", photos: [] } }) as { id: string; items: unknown[] };
    expect(empty.items).toEqual([]);
    db.posts = db.posts.filter((p) => p.id !== empty.id);
  });
});
