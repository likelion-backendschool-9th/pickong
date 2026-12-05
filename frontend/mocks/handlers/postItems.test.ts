import { afterEach, describe, expect, it } from "vitest";
import { db } from "../db.ts";
import type { Ctx } from "../router.ts";
import { postRoutes } from "./posts.ts";

/** 게시물 항목 mock (#324 · #317 리뷰 권장 2)이 백엔드 FeedResponse처럼 items · content null을 돌려주는지 확인합니다. */
describe("게시물 항목 mock", () => {
  const create = postRoutes.find((r) => r.method === "POST" && r.path === "/api/v1/feeds")!;
  const detail = postRoutes.find((r) => r.method === "GET" && r.path === "/api/v1/feeds/:id")!;
  const ctx = (body: unknown, params: Record<string, string> = {}): Ctx => ({
    params,
    query: new URLSearchParams(),
    body,
    headers: {},
    cookies: {},
  });
  const created: string[] = [];

  afterEach(() => {
    db.posts = db.posts.filter((p) => !created.includes(p.id));
  });

  const post = (body: unknown) => {
    const dto = create.handler(ctx(body)) as { id: string };
    created.push(dto.id);
    return dto as unknown as Record<string, unknown> & { id: string };
  };

  it("텍스트를 보낸 순서대로 저장하고 응답 items로 돌려줌, 상세도 같음", () => {
    const dto = post({
      content: "본문",
      visibility: "PUBLIC",
      items: [
        { type: "NOTE", placeId: null, text: "첫 텍스트" },
        { type: "NOTE", placeId: null, text: " 둘째 텍스트 " },
      ],
    });
    expect(dto.items).toEqual([
      { type: "NOTE", url: null, placeId: null, caption: null, text: "첫 텍스트" },
      { type: "NOTE", url: null, placeId: null, caption: null, text: "둘째 텍스트" },
    ]);
    expect((detail.handler(ctx(undefined, { id: dto.id })) as { items: unknown }).items).toEqual(dto.items);
  });

  it("사진마다 한마디 쓰기를 켜고 본문을 비우면 content는 null, splitContent는 true", () => {
    const dto = post({ content: null, visibility: "PUBLIC", splitContent: true, items: [{ type: "NOTE", placeId: null, text: "텍스트만" }] });
    expect(dto.content).toBeNull();
    expect(dto.splitContent).toBe(true);
  });

  it("예전 예시 데이터(items 없음)는 사진을 한마디 없는 사진 항목으로", () => {
    const old = db.posts.find((p) => !p.items && p.photos.length > 0)!;
    const dto = detail.handler(ctx(undefined, { id: old.id })) as { items: { type: string; caption: string | null }[] };
    expect(dto.items).toHaveLength(old.photos.length);
    expect(dto.items.every((i) => i.type === "PHOTO" && i.caption === null)).toBe(true);
  });
});
