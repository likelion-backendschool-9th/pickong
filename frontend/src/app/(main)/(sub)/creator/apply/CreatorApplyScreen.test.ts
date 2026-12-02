import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { CreatorApplyScreen } from "./CreatorApplyScreen";

const state = vi.hoisted(() => ({
  query: { data: { status: "NONE", application: null as { category: string; channelUrl: string | null; intro: string; plan: string } | null }, isPending: false, isError: false, error: null as unknown },
  pending: false,
}));

vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }) }));
vi.mock("@/shared/ui/Toast", () => ({ useToast: () => vi.fn() }));
vi.mock("../_api/creatorApi", () => ({
  useCreator: () => state.query,
  useApplyCreator: () => ({ isPending: state.pending, mutate: vi.fn() }),
}));

function render() {
  const client = new QueryClient();
  return renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(CreatorApplyScreen)));
}

beforeEach(() => {
  state.pending = false;
  state.query = { data: { status: "NONE", application: null }, isPending: false, isError: false, error: null };
});

describe("크리에이터 신청 화면", () => {
  it("신청할 수 없는 상태에서는 폼 대신 안내를 보여 준다", () => {
    state.query.data = { status: "PENDING", application: null };
    expect(render()).toContain("심사 중인 신청이 있어요");
    state.query.data = { status: "APPROVED", application: null };
    expect(render()).toContain("이미 크리에이터로 활동 중이에요");
    state.query.data = { status: "SUSPENDED", application: null };
    expect(render()).toContain("정지되어 다시 신청할 수 없어요");
  });

  it("반려 뒤에는 이전 내용을 채운 폼을 열고 제출 중에는 버튼을 막는다", () => {
    state.query.data = {
      status: "REJECTED",
      application: { category: "CAFE", channelUrl: null, intro: "이전 소개입니다. 충분히 길어요", plan: "이전 계획" },
    };
    expect(render()).toContain("이전 소개입니다. 충분히 길어요");
    expect(render()).toContain("이전 계획");
    state.query.data = { status: "NONE", application: null };
    state.pending = true;
    expect(render()).toContain("disabled");
  });
});
