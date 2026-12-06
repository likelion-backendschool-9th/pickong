import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AdminDashboard } from "./AdminDashboard";
import { AdminNav } from "./_components/AdminShell";

vi.mock("next/navigation", () => ({
  usePathname: () => "/admin",
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), back: vi.fn() }),
}));

const state = vi.hoisted(() => ({
  summaryEnabled: false,
  statsFailed: false,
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

vi.mock("./_lib/useAdminBadges", () => ({
  usePendingReportCount: () => 1,
  useAdminBadges: () => ({}),
}));

vi.mock("./_api/adminApi", () => ({
  useAdminSummary: (enabled: boolean) => {
    state.summaryEnabled = enabled;
    return { data: enabled ? state.summary : undefined };
  },
  useAdminStats: () => state.statsFailed ? { data: undefined, isError: true } : {
    data: { todayVisitors: 1234, totalUsers: 5, totalFeeds: 6, totalPlaces: 7, dailyVisitors: [{ date: "2026-12-04", count: 1234 }] },
    isError: false,
  },
  usePendingCreatorApplicationCount: () => state.count,
}));

vi.mock("./_api/operationsApi", () => ({
  useUsageTrend: () => ({ data: undefined, isError: false }),
  useContentPerformance: () => ({ data: undefined, isError: false }),
  useRegionStats: () => ({ data: undefined, isError: false }),
  useRegionShapes: () => ({ data: undefined, isError: false }),
  useRecentActivity: () => ({ data: undefined, isError: false }),
  useHeatmap: () => ({ data: undefined, isError: false }),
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
    state.statsFailed = false;
    state.count = { data: undefined, isPending: true, isSuccess: false, isError: false };
  });

  function html(unifiedSummary?: boolean) {
    const client = new QueryClient();
    return renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(AdminDashboard, unifiedSummary === undefined ? {} : { unifiedSummary })));
  }

  /** 숫자와 단위가 다른 태그에 있어 보이는 글자만 비교 */
  const text = (markup: string) => markup.replace(/<[^>]+>/g, "").replace(/\s+/g, " ");

  it("왼쪽 메뉴에 모든 관리 화면을 두고 지금 화면을 표시한다", () => {
    const markup = renderToStaticMarkup(createElement(AdminNav, { pathname: "/admin/places/1" }));
    expect(markup.indexOf("제보 관리")).toBeLessThan(markup.indexOf("지도 관리"));
    for (const path of ["", "/reports", "/users", "/contents", "/place-submissions", "/places", "/creators", "/refunds", "/settlements",
      "/withdrawals", "/users/suspended", "/comments", "/analytics/inflow", "/analytics/activity", "/analytics/contents", "/sales", "/audit-logs", "/accounts", "/notices", "/status"]) {
      expect(markup).toContain(`href="/admin${path}"`);
    }
    expect(markup.match(/aria-current="page"/g)).toHaveLength(1);
    expect(markup).toMatch(/aria-current="page"[^>]*href="\/admin\/places"|href="\/admin\/places"[^>]*aria-current="page"/);
  });

  it("하위 메뉴에서는 상위 메뉴를 함께 선택하지 않는다", () => {
    const markup = renderToStaticMarkup(createElement(AdminNav, { pathname: "/admin/users/suspended" }));
    expect(markup.match(/aria-current="page"/g)).toHaveLength(1);
  });

  it("방문자 통계를 보여 주고, 불러오지 못하면 숫자를 지어내지 않는다", () => {
    expect(text(html(false))).toContain("1,234명");
    state.statsFailed = true;
    const failed = html(false);
    expect(failed).not.toContain("1,234");
    expect(failed).toContain("통계를 불러오지 못했어요.");
  });

  it("크리에이터 건수는 count API 값만 쓰고 0과 오류를 구분한다", () => {
    state.summary = {
      pendingReports: 1, pendingCreatorApplications: 99, pendingRefunds: 2, scheduledSettlements: 3, sanctionedUsers: 0, hiddenContents: 0,
    };
    state.count = { data: { pendingCreatorApplications: 4 }, isPending: false, isSuccess: true, isError: false };
    const shown = html();
    expect(shown).toContain("10건");
    expect(text(shown)).toContain("대기 4");
    expect(text(shown)).not.toContain("대기 99");
    state.count = { data: { pendingCreatorApplications: 0 }, isPending: false, isSuccess: true, isError: false };
    expect(text(html())).not.toContain("대기 0");
    state.count = { data: undefined, isPending: false, isSuccess: false, isError: true };
    const failed = html();
    expect(failed).toContain("확인 불가");
    expect(failed).toContain("크리에이터 대기 건수를 확인하지 못했어요.");
    expect(text(failed)).not.toContain("대기 0");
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
    expect(text(markup)).toContain("대기 2");
    expect(text(markup)).not.toContain("대기 9");
    expect(markup).toContain('href="/admin/refunds"');
  });
});
