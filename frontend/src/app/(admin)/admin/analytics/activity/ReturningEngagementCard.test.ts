import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it, vi } from "vitest";
import { useReturningEngagement, type ReturningEngagementReport } from "../_api/trafficApi";
import { ReturningEngagementCard } from "./ReturningEngagementCard";

vi.mock("../_api/trafficApi");

function render(pages: ReturningEngagementReport["pages"]) {
  vi.mocked(useReturningEngagement).mockReturnValue({
    isPending: false,
    isError: false,
    data: { from: "2026-11-08", to: "2026-12-07", status: "AVAILABLE", limited: false, pages },
  } as ReturnType<typeof useReturningEngagement>);
  return renderToStaticMarkup(createElement(ReturningEngagementCard));
}

describe("GA4 참여 시간 비중", () => {
  it("페이지마다 평균 시간이 아닌 총 참여 시간으로 비중을 계산한다", () => {
    const html = render([
      { path: "/map", activeUsers: 2, averageEngagementSeconds: 100, engagementSeconds: 200 },
      { path: "/feed", activeUsers: 8, averageEngagementSeconds: 75, engagementSeconds: 600 },
    ]);
    expect(html).toContain("총 참여 시간 13분 20초의 비율");
    expect(html).toContain("25%");
    expect(html).toContain("75%");
  });

  it("총 시간이 0이면 도넛과 비율을 표시하지 않는다", () => {
    const html = render([{ path: "/map", activeUsers: 2, averageEngagementSeconds: 0, engagementSeconds: 0 }]);
    expect(html).toContain("이 기간에 집계된 참여 시간이 없어요");
    expect(html).not.toContain("0%");
  });
});
