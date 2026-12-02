import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AdminDashboard } from "./AdminDashboard";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }),
}));

const state = vi.hoisted(() => ({
  summaryEnabled: false,
  summary: undefined as {
    pendingReports: number;
    pendingCreatorApplications: number;
    pendingRefunds: number;
    scheduledSettlements: number;
    sanctionedUsers: number;
    hiddenContents: number;
  } | undefined,
  count: { data: undefined as { pendingCreatorApplications: number } | undefined, isPending: true, isSuccess: false, isError: false },
}));

vi.mock("./_api/adminApi", () => ({
  useAdminSummary: (enabled: boolean) => {
    state.summaryEnabled = enabled;
    return { data: enabled ? state.summary : undefined };
  },
  usePendingCreatorApplicationCount: () => state.count,
}));

vi.mock("@/entities/place-submission", () => ({
  usePlaceSubmissions: () => ({ data: [] }),
}));

vi.mock("@/shared/auth/authApi", () => ({
  authApi: { logout: vi.fn() },
}));

describe("관리자 대시보드 메뉴", () => {
  beforeEach(() => {
    state.summary = undefined;
    state.summaryEnabled = false;
    state.count = { data: undefined, isPending: true, isSuccess: false, isError: false };
  });

  function html(unifiedSummary?: boolean) {
    const client = new QueryClient();
    return renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(AdminDashboard, unifiedSummary === undefined ? {} : { unifiedSummary })));
  }

  it("지도 관리를 제보 관리 옆에 두고 기존 메뉴 경로는 유지한다", () => {
    const markup = html();
    expect(markup).toContain("지도 관리");
    expect(markup).toContain("공용 장소 조회 및 관리");
    expect(markup).toContain('href="/admin/places"');
    expect(markup.indexOf("제보 관리")).toBeLessThan(markup.indexOf("지도 관리"));
    expect(markup).toContain('href="/admin/reports"');
    expect(markup).toContain('href="/admin/users"');
    expect(markup).toContain('href="/admin/contents"');
    expect(markup).toContain('href="/admin/place-submissions"');
    expect(markup).toContain('href="/admin/creators"');
    expect(markup).toContain('href="/admin/refunds"');
    expect(markup).toContain('href="/admin/settlements"');
    expect(markup).not.toContain('href="/admin/places/new"');
  });

  it("크리에이터 건수는 count API 값만 쓰고 0과 오류를 구분한다", () => {
    state.summary = {
      pendingReports: 1, pendingCreatorApplications: 99, pendingRefunds: 2, scheduledSettlements: 3, sanctionedUsers: 0, hiddenContents: 0,
    };
    state.count = { data: { pendingCreatorApplications: 4 }, isPending: false, isSuccess: true, isError: false };
    const shown = html();
    expect(shown).toContain("10건");
    expect(shown).toContain("대기 4");
    expect(shown).not.toContain("대기 99");
    state.count = { data: { pendingCreatorApplications: 0 }, isPending: false, isSuccess: true, isError: false };
    expect(html()).not.toContain("대기 0");
    state.count = { data: undefined, isPending: false, isSuccess: false, isError: true };
    const failed = html();
    expect(failed).toContain("확인 불가");
    expect(failed).toContain("크리에이터 대기 건수를 확인하지 못했어요.");
    expect(failed).not.toContain("대기 0");
  });

  it("Mixed·Real에서는 summary 건수를 합치지 않고 호출하지 않는다", () => {
    state.summary = {
      pendingReports: 1, pendingCreatorApplications: 99, pendingRefunds: 9, scheduledSettlements: 3, sanctionedUsers: 4, hiddenContents: 5,
    };
    state.count = { data: { pendingCreatorApplications: 2 }, isPending: false, isSuccess: true, isError: false };
    const markup = html(false);
    expect(state.summaryEnabled).toBe(false);
    expect(markup).toContain("합계를 만들지 않아요");
    expect(markup).toContain("미연동");
    expect(markup).toContain("대기 2");
    expect(markup).not.toContain("대기 9");
    expect(markup).toContain('href="/admin/refunds"');
  });
});
