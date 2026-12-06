import { beforeEach, describe, expect, it, vi } from "vitest";

const redirect = vi.hoisted(() => vi.fn());
vi.mock("next/navigation", () => ({ redirect }));
vi.mock("./ContentsScreen", () => ({ ContentsScreen: () => null }));

import Page from "./page";

const render = (searchParams: Record<string, string>) => Page({ searchParams: Promise.resolve(searchParams) } as never);

describe("게시물 관리 주소", () => {
  beforeEach(() => redirect.mockClear());

  it("예전 컬렉션 탭 주소는 컬렉션 화면으로 보낸다", async () => {
    await render({ type: "COLLECTION" });
    expect(redirect).toHaveBeenCalledWith("/admin/collections");
  });

  it("그 밖의 주소는 게시물 화면을 그대로 보여 준다", async () => {
    await render({});
    await render({ type: "POST", q: "카페" });
    expect(redirect).not.toHaveBeenCalled();
  });
});
