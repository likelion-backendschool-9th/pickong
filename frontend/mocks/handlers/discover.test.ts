import { afterEach, describe, expect, it, vi } from "vitest";
import { HttpError, type Ctx } from "../router.ts";

// 로그인한 회원을 테스트마다 정합니다. null이면 auth.ts의 requireUser처럼 401입니다.
let viewer: string | null = null;
vi.mock("./auth.ts", async () => {
  const { HttpError } = await import("../router.ts");
  return {
    requireUser: () => {
      if (!viewer) throw new HttpError(401, "UNAUTHORIZED", "로그인이 필요해요.");
      return viewer;
    },
  };
});

const { db, ME_ID } = await import("../db.ts");
const { discoverRoutes } = await import("./discover.ts");

const search = (query: string) => {
  const ctx = { params: {}, query: new URLSearchParams(query), body: null, headers: {}, cookies: {} } as Ctx;
  return discoverRoutes[0].handler(ctx) as { type: string; items: { username?: string }[] };
};

const errorOf = (query: string) => {
  try {
    search(query);
  } catch (error) {
    if (error instanceof HttpError) return { status: error.status, code: error.code };
  }
  return null;
};

afterEach(() => {
  viewer = null;
  db.blocks = [];
});

describe("GET /api/v1/search (mock)", () => {
  it("로그인하지 않으면 대상과 관계없이 401 (백엔드와 같음)", () => {
    for (const type of ["user", "post", "collection"]) {
      expect(errorOf(`type=${type}&q=a`)).toEqual({ status: 401, code: "UNAUTHORIZED" });
    }
  });

  it("type이 없거나 place면 400 INVALID_INPUT", () => {
    viewer = ME_ID;
    expect(errorOf("q=a")).toEqual({ status: 400, code: "INVALID_INPUT" });
    expect(errorOf("type=place&q=a")).toEqual({ status: 400, code: "INVALID_INPUT" });
  });

  it("사용자 검색은 로그인한 회원 기준으로 차단 사이(양방향)를 뺌", () => {
    viewer = ME_ID;
    const other = db.users.find((u) => u.id !== ME_ID)!;
    const usernames = () => search(`type=user&q=${other.username}`).items.map((u) => u.username);

    expect(usernames()).toContain(other.username);
    db.blocks = [[ME_ID, other.id]];
    expect(usernames()).not.toContain(other.username);
    db.blocks = [[other.id, ME_ID]];
    expect(usernames()).not.toContain(other.username);
  });
});
