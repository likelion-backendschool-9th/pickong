import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it, vi } from "vitest";
import { useAdminSearch } from "../../_lib/useAdminSearch";
import { ActivityScreen } from "./ActivityScreen";

vi.mock("../../_lib/useAdminSearch");
vi.mock("./RetentionScreen", () => ({
  RetentionScreen: () => "회원 재방문 통계 본문",
}));
vi.mock("./ReturningEngagementCard", () => ({
  ReturningEngagementCard: () => "GA4 참여 시간 통계 본문",
}));

describe("활성 및 재방문 탭", () => {
  it.each([
    ["", "회원 재방문 통계 본문", "GA4 참여 시간 통계 본문"],
    ["tab=ga4", "GA4 참여 시간 통계 본문", "회원 재방문 통계 본문"],
    ["tab=unknown", "회원 재방문 통계 본문", "GA4 참여 시간 통계 본문"],
  ])("주소가 %s일 때 선택된 통계만 표시한다", (query, visible, hidden) => {
    vi.mocked(useAdminSearch).mockReturnValue({
      params: new URLSearchParams(query) as ReturnType<typeof useAdminSearch>["params"],
      setParam: vi.fn(),
      setParams: vi.fn(),
    });

    const html = renderToStaticMarkup(createElement(ActivityScreen));
    expect(html).toContain(visible);
    expect(html).not.toContain(hidden);
  });
});
