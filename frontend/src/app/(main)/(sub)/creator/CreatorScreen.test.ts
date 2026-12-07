import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { CreatorScreen } from "./CreatorScreen";

const state = vi.hoisted(() => ({
  query: { data: undefined as unknown, isPending: true, isError: false, error: null as unknown, refetch: vi.fn() },
  earningsEnabled: false,
}));

vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }) }));
vi.mock("@/entities/user", () => ({
  useMe: () => ({
    data: { username: "mock_user", profileImageUrl: null, bio: "", region: "서울", postCount: 3, followerCount: 12 },
  }),
}));
vi.mock("./_api/creatorApi", () => ({
  useCreator: () => state.query,
  useEarnings: (enabled: boolean) => {
    state.earningsEnabled = enabled;
    return { data: undefined };
  },
  useRefreshMeOnApproval: () => vi.fn(),
}));

const application = {
  id: "6f1c0a2e-7b34-4d1a-9c55-2a0e8f4b6d11",
  category: "CAFE",
  channelUrl: null,
  intro: "소개",
  plan: "계획",
  status: "REJECTED",
  submittedAt: "2026-12-01T00:00:00.000Z",
  reviewedAt: "2026-12-02T00:00:00.000Z",
  rejectReason: "계획을 보완해 주세요.",
};

function render(mockExtras = false) {
  state.earningsEnabled = false;
  const client = new QueryClient();
  return renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(CreatorScreen, { mockExtras })));
}

beforeEach(() => {
  state.query = { data: { status: "NONE", application: null, history: [], account: null }, isPending: false, isError: false, error: null, refetch: vi.fn() };
});

describe("회원 크리에이터 화면", () => {
  it("맨 위에 내 회원 정보를 보여 준다", () => {
    const html = render(false);
    expect(html).toContain("mock_user");
    expect(html).toContain("팔로워 12");
    expect(html).toContain("프로필 수정");
  });

  it("NONE은 신청으로 이동하고 조회 오류를 신청 가능으로 바꾸지 않는다", () => {
    expect(render()).toContain('href="/creator/apply"');
    state.query = { data: undefined, isPending: false, isError: true, error: new Error("결과를 불러오지 못했어요"), refetch: vi.fn() };
    const html = render();
    expect(html).toContain("불러오지 못했어요");
    expect(html).not.toContain("크리에이터 신청하기");
  });

  it("PENDING은 대기를 보여 주고 다시 신청하지 않는다", () => {
    state.query.data = { status: "PENDING", application: { ...application, status: "PENDING", rejectReason: null }, history: [application], account: null };
    const html = render();
    expect(html).toContain("심사 중이에요");
    expect(html).not.toContain("크리에이터 신청하기");
    expect(html).not.toContain("다시 신청");
    expect(html).not.toContain("발송");
  });

  it("REJECTED는 사유와 이전 회차를 남기고 재신청할 수 있다", () => {
    const older = { ...application, id: "8c2d9b10-4e56-4a78-b901-33c4d5e6f702", rejectReason: "이전 반려" };
    state.query.data = { status: "REJECTED", application, history: [application, older], account: null };
    const html = render();
    expect(html).toContain("계획을 보완해 주세요.");
    expect(html).toContain("이전 반려");
    expect(html).toContain("다시 신청하기");
    expect(html.match(/계획을 보완해 주세요\./g)).toHaveLength(1);
  });

  it("APPROVED는 account null을 오류로 보지 않고 Mixed에서는 수익을 호출하지 않는다", () => {
    state.query.data = { status: "APPROVED", application, history: [application], account: null };
    state.query.data = { ...state.query.data, feeRate: null };
    const mixed = render(false);
    expect(mixed).toContain("크리에이터로 활동 중이에요");
    expect(mixed).toContain("수수료율은 등급이 정해지면 보여 드려요");
    expect(mixed).not.toContain("30%");
    expect(mixed).toContain('href="/creator/account"');
    expect(mixed).toContain("수익·정산 내역은 아직 연결되지 않았어요");
    expect(mixed).not.toContain('href="/creator/earnings"');
    expect(state.earningsEnabled).toBe(false);
    state.query.data = { ...state.query.data, feeRate: 0.3, account: { bank: "국민은행", accountNumberMasked: "********9012", holder: "김지민", updatedAt: "2026-11-01T00:00:00Z" } };
    const mockOnly = render(true);
    expect(mockOnly).toContain('href="/creator/earnings"');
    expect(mockOnly).toContain("판매 수수료 30%");
    expect(mockOnly).toContain("국민은행 ********9012");
    expect(state.earningsEnabled).toBe(true);
  });

  it("SUSPENDED는 다시 신청하지 않는다", () => {
    state.query.data = { status: "SUSPENDED", application: null, history: [application], account: null };
    const html = render();
    expect(html).toContain("자격이 정지됐어요");
    expect(html).not.toContain('href="/creator/apply"');
    expect(html).not.toContain('href="/creator/account"');
    expect(html).toContain("계획을 보완해 주세요.");
  });
});
