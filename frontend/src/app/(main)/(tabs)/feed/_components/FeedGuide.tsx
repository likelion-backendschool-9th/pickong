"use client";

import { useSyncExternalStore } from "react";
import { CoachMark } from "@/shared/ui/CoachMark";
import {
  advanceFeedGuide,
  FEED_GUIDE_COPY,
  FEED_GUIDE_TARGET,
  getFeedGuideClient,
  getServerFeedGuide,
  markFeedGuideSeen,
  subscribeFeedGuide,
} from "../../../_lib/feedGuide";

/** 처음 피드에서 추가 버튼과 세 갈래를 차례로 비춤 */
export function FeedGuide() {
  const guide = useSyncExternalStore(subscribeFeedGuide, getFeedGuideClient, getServerFeedGuide);
  if (guide.seen) return null;
  const last = guide.step === "import";

  return (
    <CoachMark
      label="추가하는 방법"
      copy={FEED_GUIDE_COPY[guide.step]}
      selector={FEED_GUIDE_TARGET[guide.step]}
      round={guide.step === "compose"}
      passThrough={guide.step === "compose"}
      actions={[
        { label: "건너뛰기", onClick: markFeedGuideSeen },
        { label: last ? "시작하기" : "다음", onClick: last ? markFeedGuideSeen : advanceFeedGuide },
      ]}
    />
  );
}
