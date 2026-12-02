import { MutationObserver, QueryClient, QueryObserver } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/shared/api/errors";
import {
  creatorApplicationCountQuery,
  creatorApplicationsQuery,
  creatorReviewKey,
  reviewCreatorMutation,
  type CreatorApplicationReview,
} from "./adminApi";

const id = "6f1c0a2e-7b34-4d1a-9c55-2a0e8f4b6d11";

const application: CreatorApplicationReview = {
  id,
  applicant: { username: "minsu", nickname: "민수", profileImageUrl: null },
  category: "FOOD",
  channelUrl: null,
  intro: null,
  plan: null,
  status: "PENDING",
  reviewable: true,
  submittedAt: "2026-12-01T00:00:00.000Z",
  reviewedAt: null,
  rejectReason: null,
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

function client() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 30_000, refetchOnWindowFocus: false },
      mutations: { retry: false },
    },
  });
}

afterEach(() => vi.unstubAllGlobals());

describe("관리자 크리에이터 API", () => {
  it("목록은 GET과 상태 쿼리를 보내고 빈 배열과 nullable 필드를 그대로 둔다", async () => {
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => json(
      init?.method === "GET" ? 200 : 500,
      String(url).includes("REVIEWED") ? [] : [application],
    ));
    vi.stubGlobal("fetch", fetchMock);
    const qc = client();
    expect(await qc.fetchQuery(creatorApplicationsQuery("PENDING"))).toEqual([application]);
    expect(await qc.fetchQuery(creatorApplicationsQuery("REVIEWED"))).toEqual([]);
    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      "/api/v1/admin/creators/apply?status=PENDING",
      "/api/v1/admin/creators/apply?status=REVIEWED",
    ]);
    expect(fetchMock.mock.calls.every((call) => call[1]?.method === "GET")).toBe(true);
  });

  it("목록 오류를 빈 배열로 바꾸지 않는다", async () => {
    vi.stubGlobal("fetch", vi.fn(async () => json(500, { code: "INTERNAL_SERVER_ERROR", message: "오류" })));
    await expect(client().fetchQuery(creatorApplicationsQuery("PENDING"))).rejects.toBeInstanceOf(ApiError);
  });

  it("대기 건수는 별도 경로와 키를 쓰고 0과 500을 구분한다", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json(200, { pendingCreatorApplications: 0 }))
      .mockResolvedValueOnce(json(500, { code: "INTERNAL_SERVER_ERROR", message: "오류" }));
    vi.stubGlobal("fetch", fetchMock);
    const qc = client();
    expect(await qc.fetchQuery(creatorApplicationCountQuery())).toEqual({ pendingCreatorApplications: 0 });
    await expect(qc.fetchQuery(creatorApplicationCountQuery())).rejects.toMatchObject({ status: 500 });
    expect(fetchMock.mock.calls[0][0]).toBe("/api/v1/admin/creators/apply/count");
    expect(creatorApplicationCountQuery().queryKey).not.toEqual(creatorApplicationsQuery("PENDING").queryKey);
  });

  it("승인은 PATCH이고 rejectReason 필드를 만들지 않는다", async () => {
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => json(
      url.includes(id) && init?.method === "PATCH" ? 200 : 500,
      { ...application, status: "APPROVED" as const, reviewable: false },
    ));
    vi.stubGlobal("fetch", fetchMock);
    await new MutationObserver(client(), reviewCreatorMutation(client())).mutate({ id, approve: true });
    const call = fetchMock.mock.calls[0];
    expect(call?.[0]).toBe(`/api/v1/admin/creators/apply/${id}`);
    expect(call?.[1]?.method).toBe("PATCH");
    expect(JSON.parse(String(call?.[1]?.body))).toEqual({ approve: true });
    expect(String(call?.[1]?.body)).not.toContain("rejectReason");
    expect(String(call?.[0])).not.toContain("/review");
  });

  it("반려는 정규화된 사유를 보내고 오류 응답을 성공으로 바꾸지 않는다", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json(200, { ...application, status: "REJECTED", rejectReason: "활동 계획을 보완해 주세요." }))
      .mockResolvedValueOnce(json(409, { code: "ALREADY_REVIEWED", message: "이미 심사한 신청이에요." }));
    vi.stubGlobal("fetch", fetchMock);
    const qc = client();
    const observer = new MutationObserver(qc, reviewCreatorMutation(qc));
    await observer.mutate({ id, approve: false, rejectReason: "활동 계획을 보완해 주세요." });
    expect(JSON.parse(String((fetchMock.mock.calls[0][1] as RequestInit).body))).toEqual({
      approve: false,
      rejectReason: "활동 계획을 보완해 주세요.",
    });
    await expect(observer.mutate({ id, approve: false, rejectReason: "다시" })).rejects.toMatchObject({
      status: 409,
      code: "ALREADY_REVIEWED",
    });
  });

  it("성공과 404·409는 목록과 건수를 다시 받고 그 밖에는 재요청하지 않는다", async () => {
    const urls: string[] = [];
    vi.stubGlobal("fetch", vi.fn(async (url: string) => {
      urls.push(url);
      if (url.includes("/apply/")) return json(urls.filter((item) => item.includes(id)).length === 1 ? 200 : 404, { code: "CREATOR_APPLICATION_NOT_FOUND", message: "없음" });
      return json(200, url.includes("count") ? { pendingCreatorApplications: 1 } : []);
    }));
    const qc = client();
    const list = new QueryObserver(qc, creatorApplicationsQuery("PENDING"));
    const reviewed = new QueryObserver(qc, creatorApplicationsQuery("REVIEWED"));
    const count = new QueryObserver(qc, creatorApplicationCountQuery());
    const stop = [list, reviewed, count].map((observer) => observer.subscribe(() => {}));
    await vi.waitFor(() => expect(urls.length).toBe(3));
    await new MutationObserver(qc, reviewCreatorMutation(qc)).mutate({ id, approve: true });
    await vi.waitFor(() => expect(urls.length).toBeGreaterThanOrEqual(7));
    const before = urls.length;
    await expect(new MutationObserver(qc, reviewCreatorMutation(qc)).mutate({ id, approve: true })).rejects.toMatchObject({ status: 404 });
    await vi.waitFor(() => expect(urls.length).toBeGreaterThan(before + 1));
    const afterRefresh = urls.length;
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(urls.length).toBe(afterRefresh);
    stop.forEach((unsubscribe) => unsubscribe());
  });

  it("관리자 401로 회원 토큰을 갱신하지 않는다", async () => {
    const urls: string[] = [];
    vi.stubGlobal("fetch", vi.fn(async (url: string) => {
      urls.push(url);
      return json(401, { code: "UNAUTHORIZED", message: "관리자 인증 필요" });
    }));
    await expect(client().fetchQuery(creatorApplicationsQuery("PENDING"))).rejects.toMatchObject({ status: 401, code: "UNAUTHORIZED" });
    expect(urls).toEqual(["/api/v1/admin/creators/apply?status=PENDING"]);
  });

  it("구독 중인 조회만 무효화 뒤 다시 받고 쉬는 조회는 stale로 남긴다", async () => {
    let calls = 0;
    vi.stubGlobal("fetch", vi.fn(async () => {
      calls += 1;
      return json(200, []);
    }));
    const qc = client();
    await qc.fetchQuery(creatorApplicationsQuery("REVIEWED"));
    const active = new QueryObserver(qc, creatorApplicationsQuery("PENDING"));
    const stop = active.subscribe(() => {});
    await vi.waitFor(() => expect(calls).toBe(2));
    await vi.waitFor(() => expect(qc.isFetching()).toBe(0));
    await qc.invalidateQueries({ queryKey: creatorReviewKey.all });
    await vi.waitFor(() => expect(calls).toBe(3));
    expect(qc.getQueryCache().find({ queryKey: creatorReviewKey.list("REVIEWED") })?.state.isInvalidated).toBe(true);
    expect(calls).toBe(3);
    stop();
  });
});
