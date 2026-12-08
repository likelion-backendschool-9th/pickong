import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { CreatorReviewScreen } from "./CreatorReviewScreen";

const state = vi.hoisted(() => ({
  session: null as { role: string; sessionKey: string } | null,
  status: "PENDING" as string,
  query: { data: [] as unknown[], isPending: false, isError: false, error: null as unknown, refetch: vi.fn() },
  review: { isPending: false, isError: false, error: null as unknown, variables: undefined as { id?: string } | undefined, mutate: vi.fn(), reset: vi.fn() },
}));

vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(), useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }) }));
vi.mock("@/shared/ui/Toast", () => ({ useToast: () => vi.fn() }));
vi.mock("../_lib/adminSession", () => ({ useAdminSession: () => state.session }));
vi.mock("../_api/adminApi", () => ({
  useCreatorApplications: (status: string) => {
    state.status = status;
    return state.query;
  },
  useReviewCreator: () => state.review,
}));

const pending = {
  id: "6f1c0a2e-7b34-4d1a-9c55-2a0e8f4b6d11",
  applicant: { username: "minsu", nickname: "민수", profileImageUrl: null },
  category: "FOOD",
  channelUrl: null,
  intro: "민수의 첫 신청",
  plan: "점심",
  status: "PENDING",
  reviewable: true,
  submittedAt: "2026-12-01T00:00:00.000Z",
  reviewedAt: null,
  rejectReason: null,
};

function render() {
  const client = new QueryClient();
  return renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(CreatorReviewScreen)));
}

beforeEach(() => {
  state.session = { role: "OPERATOR", sessionKey: "s" };
  state.status = "PENDING";
  state.query = { data: [pending], isPending: false, isError: false, error: null, refetch: vi.fn() };
  state.review = { isPending: false, isError: false, error: null, variables: undefined, mutate: vi.fn(), reset: vi.fn() };
});

describe("크리에이터 심사 화면", () => {
  it("대기 목록과 빈 값, 같은 회원의 다른 회차를 서버 순서로 보여 준다", () => {
    const second = { ...pending, id: "8c2d9b10-4e56-4a78-b901-33c4d5e6f702", intro: "민수의 이전 신청", channelUrl: "https://example.com/minsu" };
    state.query.data = [pending, second];
    const html = render();
    expect(html.indexOf("민수의 첫 신청")).toBeLessThan(html.indexOf("민수의 이전 신청"));
    expect(html).toContain("https://example.com/minsu");
    expect(html).toContain("@minsu");
    expect(html).toContain("승인");
    expect(html).toContain("반려");
  });

  it("로딩·빈 목록·오류를 구분한다", () => {
    state.query.isPending = true;
    expect(render()).not.toContain("심사할 신청이 없어요");
    state.query = { data: [], isPending: false, isError: false, error: null, refetch: vi.fn() };
    expect(render()).toContain("심사할 신청이 없어요");
    state.query = { data: [], isPending: false, isError: true, error: new Error("목록을 불러오지 못했어요"), refetch: vi.fn() };
    expect(render()).toContain("불러오지 못했어요");
    expect(render()).not.toContain("심사할 신청이 없어요");
  });

  it("심사 권한이 있을 때만 버튼을 만들고 진행 중에는 비활성화한다", () => {
    expect(render()).toContain("승인");
    state.session = { role: "STAFF", sessionKey: "s" };
    expect(render()).toContain("조회만 할 수 있어요.");
    expect(render()).not.toContain(">승인<");
    state.session = { role: "AUDITOR", sessionKey: "s" };
    expect(render()).toContain("조회만 할 수 있어요.");
    state.session = null;
    expect(render()).toContain("조회만 할 수 있어요.");
    state.session = { role: "SUPER_ADMIN", sessionKey: "s" };
    state.query.data = [{ ...pending, reviewable: false }];
    expect(render()).toContain("이 신청은 지금 심사할 수 없어요.");
    state.query.data = [{ ...pending, status: "REJECTED", rejectReason: "계획을 보완해 주세요.", reviewedAt: "2026-12-02T00:00:00.000Z" }];
    expect(render()).toContain("반려 사유: 계획을 보완해 주세요.");
    expect(render()).not.toContain(">승인<");
    state.query.data = [pending];
    state.review.isPending = true;
    expect(render()).toContain("disabled");
  });
});
