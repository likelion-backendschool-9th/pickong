"use client";

import { Tabs } from "@/shared/ui/controls";
import { ReportPage } from "../../_components/Report";
import { useAdminSearch } from "../../_lib/useAdminSearch";
import { oneOf } from "../../_lib/urlParams";
import { RetentionScreen } from "./RetentionScreen";
import { ReturningEngagementCard } from "./ReturningEngagementCard";

const DEFAULT_TAB = "retention";
const tabs = [
  { value: DEFAULT_TAB, label: "회원 재방문" },
  { value: "ga4", label: "GA4 페이지 참여 시간" },
] as const;
const tabValues = tabs.map(({ value }) => value);

export function ActivityScreen() {
  const { params, setParam } = useAdminSearch();
  const tab = oneOf(params.get("tab"), tabValues, DEFAULT_TAB);
  const isRetention = tab === DEFAULT_TAB;

  return (
    <ReportPage title="활성 및 재방문">
      <Tabs items={[...tabs]} value={tab} onChange={(value) => setParam("tab", value, DEFAULT_TAB)}
        className="border-b border-line" />
      <div role="tabpanel" aria-label={isRetention ? tabs[0].label : tabs[1].label}>
        {isRetention ? <RetentionScreen /> : <ReturningEngagementCard />}
      </div>
    </ReportPage>
  );
}
