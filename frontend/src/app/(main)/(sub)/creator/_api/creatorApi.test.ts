import { MutationObserver, QueryClient, QueryObserver } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { applyCreatorMutation, creatorKey, creatorOverviewQuery, earningsQuery } from "./creatorApi";

const overview = { status: "NONE", application: null, history: [], account: null, feeRate: null };

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

function client() {
  return new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
}

afterEach(() => vi.unstubAllGlobals());

describe("회원 크리에이터 API", () => {
  it("본인 조회는 /me/creator이고 실패를 NONE으로 바꾸지 않는다", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json(200, overview))
      .mockResolvedValueOnce(json(500, { code: "INTERNAL_SERVER_ERROR", message: "오류" }));
    vi.stubGlobal("fetch", fetchMock);
    const qc = client();
    expect(await qc.fetchQuery(creatorOverviewQuery())).toEqual(overview);
    await expect(qc.fetchQuery(creatorOverviewQuery())).rejects.toMatchObject({ status: 500 });
    expect(fetchMock.mock.calls[0][0]).toBe("/api/v1/me/creator");
  });

  it("신청은 POST /creators/apply이고 성공과 409에서 본인 조회만 다시 받는다", async () => {
    const urls: string[] = [];
    vi.stubGlobal("fetch", vi.fn(async (url: string, init?: RequestInit) => {
      urls.push(`${init?.method ?? "GET"} ${url}`);
      if (init?.method === "POST") {
        expect(JSON.parse(String(init.body))).toEqual({
          category: "CAFE", intro: "성수 카페를 소개합니다", plan: "숨은 카페", channelUrl: null,
        });
        expect(String(init.body)).not.toContain("userId");
        return urls.filter((item) => item.startsWith("POST")).length === 1
          ? json(201, { id: "new", status: "PENDING" })
          : json(409, { code: "ALREADY_PENDING", message: "이미 심사 중인 신청이 있어요." });
      }
      return json(200, overview);
    }));
    const qc = client();
    const stop = new QueryObserver(qc, creatorOverviewQuery()).subscribe(() => {});
    await vi.waitFor(() => expect(urls).toContain("GET /api/v1/me/creator"));
    const observer = new MutationObserver(qc, applyCreatorMutation(qc));
    await observer.mutate({ category: "CAFE", intro: "성수 카페를 소개합니다", plan: "숨은 카페", channelUrl: null });
    await vi.waitFor(() => expect(urls.filter((item) => item === "GET /api/v1/me/creator").length).toBeGreaterThanOrEqual(2));
    await expect(observer.mutate({ category: "CAFE", intro: "성수 카페를 소개합니다", plan: "숨은 카페", channelUrl: null })).rejects.toMatchObject({
      status: 409, code: "ALREADY_PENDING",
    });
    await vi.waitFor(() => expect(urls.filter((item) => item === "GET /api/v1/me/creator").length).toBeGreaterThanOrEqual(3));
    expect(urls.some((item) => item.includes("/admin/"))).toBe(false);
    expect(qc.getQueryCache().findAll({ queryKey: ["admin"] })).toHaveLength(0);
    expect(creatorKey).toEqual(["me", "creator"]);
    stop();
  });

  it("수익 조회는 켜져 있을 때만 요청한다", async () => {
    const fetchMock = vi.fn(async () => json(200, { summary: {}, sales: [], settlements: [] }));
    vi.stubGlobal("fetch", fetchMock);
    const qc = client();
    const idle = new QueryObserver(qc, earningsQuery(false));
    const stopIdle = idle.subscribe(() => {});
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(fetchMock).not.toHaveBeenCalled();
    stopIdle();
    const stop = new QueryObserver(qc, earningsQuery(true)).subscribe(() => {});
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledWith("/api/v1/me/creator/earnings", expect.anything()));
    stop();
  });
});
