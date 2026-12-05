import { afterEach, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import type { Ctx } from "../router.ts";
import { userRoutes } from "./users.ts";

/** 프로필 방문 지도 mock이 백엔드 GET /users/{username}/places (#360)와 같은 규칙인지 확인합니다. */
const route = userRoutes.find((r) => r.method === "GET" && r.path === "/api/v1/users/:username/places")!;
const places = (username: string) =>
  route.handler({ params: { username }, query: new URLSearchParams(), body: undefined, headers: {}, cookies: {} } as Ctx) as {
    place: { id: string };
    postIds: string[];
    postCount: number;
  }[];

const author = db.users.find((u) => u.id !== ME_ID && db.posts.some((p) => p.authorId === u.id && p.visibility === "PUBLIC" && p.photos.some((ph) => ph.placeId)))!;
const blocks = [...db.blocks];
afterEach(() => {
  db.blocks = [...blocks];
});

it("게시물에 올린 장소를 장소별로 한 번씩, postCount는 postIds 개수", () => {
  const list = places(author.username);
  expect(list.length).toBeGreaterThan(0);
  expect(new Set(list.map((d) => d.place.id)).size).toBe(list.length);
  for (const d of list) expect(d.postCount).toBe(d.postIds.length);
});

it("차단 사이(어느 쪽이든)면 빈 목록", () => {
  db.blocks.push([ME_ID, author.id]);
  expect(places(author.username)).toEqual([]);
  db.blocks = [[author.id, ME_ID]];
  expect(places(author.username)).toEqual([]);
});
