"use client";

import { useEffect, useSyncExternalStore } from "react";
import { CoachMark, type CoachCallout } from "@/shared/ui/CoachMark";
import {
  FEED_GUIDE_COPY,
  FEED_GUIDE_TARGET,
  FEED_MAP_GUIDE_COPY,
  feedGuideSeen,
  getFeedGuideClient,
  getServerFeedGuide,
  markFeedGuideSeen,
  releaseFeedMenu,
  requestFeedMenu,
  subscribeFeedGuide,
} from "../../../_lib/feedGuide";

const CALLOUTS: CoachCallout[] = [
  { selector: "[data-guide='feed-map']", copy: FEED_MAP_GUIDE_COPY, nudgeX: -48, dotNudgeX: -44 },
  { selector: FEED_GUIDE_TARGET["new-post"], copy: FEED_GUIDE_COPY["new-post"], nudgeX: 48 },
  { selector: FEED_GUIDE_TARGET["new-place"], copy: FEED_GUIDE_COPY["new-place"], nudgeX: 48, nudgeY: -28 },
  { selector: FEED_GUIDE_TARGET.import, copy: FEED_GUIDE_COPY.import, nudgeX: 48, nudgeY: 32 },
];

/** 처음 피드에서 추가 메뉴의 세 갈래를 한꺼번에 비춤 */
export function FeedGuide() {
  const guide = useSyncExternalStore(subscribeFeedGuide, getFeedGuideClient, getServerFeedGuide);
  useEffect(() => {
    if (guide.seen) return;
    requestFeedMenu();
    return () => {
      if (!feedGuideSeen()) releaseFeedMenu();
    };
  }, [guide.seen]);
  if (guide.seen) return null;

  return <CoachMark label="추가하는 방법" callouts={CALLOUTS} onDismiss={markFeedGuideSeen} />;
}
