"use client";

import { useCallback, useEffect, useSyncExternalStore } from "react";
import { CoachMark, type CoachCallout } from "@/shared/ui/CoachMark";
import {
  catchUpPostGuide,
  dismissPostGuide,
  getPostGuideClient,
  getServerPostGuide,
  POST_GUIDE_COPY,
  POST_GUIDE_EMPTY_COPY,
  subscribePostGuide,
} from "../_lib/postGuide";

function calloutsFor(screen: "select" | "items" | "write", hasItems: boolean): CoachCallout[] {
  if (screen === "select") {
    return [{ selector: "[data-guide='pick-photo']", copy: POST_GUIDE_COPY.photos }];
  }
  if (screen === "items") {
    return [
      { selector: "[data-guide='item-caption']", copy: POST_GUIDE_COPY.caption },
      hasItems
        ? { selector: "[data-guide='pick-place']", copy: POST_GUIDE_COPY.place }
        : { selector: "[data-guide='add-text']", copy: POST_GUIDE_EMPTY_COPY },
    ];
  }
  return [
    { selector: "[data-guide='post-body']", copy: POST_GUIDE_COPY.body },
    { selector: "[data-guide='post-visibility']", copy: POST_GUIDE_COPY.visibility },
    { selector: "[data-guide='post-preview']", copy: POST_GUIDE_COPY.preview },
    { selector: "[data-guide='post-submit']", copy: POST_GUIDE_COPY.submit },
  ];
}

/** 새 게시물 작성에서만, 지금 화면의 자리를 한꺼번에 비춤 */
export function PostGuide({
  screen,
  hasItems,
}: {
  screen: "select" | "items" | "write" | "done";
  hasItems: boolean;
}) {
  const guide = useSyncExternalStore(subscribePostGuide, getPostGuideClient, getServerPostGuide);
  useEffect(() => {
    if (screen === "select" || screen === "items" || screen === "write") catchUpPostGuide(screen);
  }, [screen]);
  const dismiss = useCallback(() => {
    if (screen === "select" || screen === "items" || screen === "write") dismissPostGuide(screen);
  }, [screen]);
  if (guide.seen || screen === "done" || guide.screen !== screen) return null;

  return (
    <CoachMark
      label="게시물 작성 안내"
      callouts={calloutsFor(screen, hasItems)}
      onDismiss={dismiss}
    />
  );
}
