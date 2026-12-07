"use client";

import { useSyncExternalStore } from "react";
import { CoachMark } from "@/shared/ui/CoachMark";
import {
  acknowledgePostGuide,
  getPostGuideClient,
  getServerPostGuide,
  markPostGuideSeen,
  POST_GUIDE_COPY,
  POST_GUIDE_EMPTY_COPY,
  subscribePostGuide,
  type PostGuideStep,
} from "../_lib/postGuide";

const SCREEN: Record<PostGuideStep, "select" | "items" | "write"> = {
  photos: "select",
  caption: "items",
  place: "items",
  body: "write",
  visibility: "write",
  preview: "write",
  submit: "write",
};

const TARGET: Record<PostGuideStep, string> = {
  photos: "[data-guide='pick-photo']",
  caption: "[data-guide='item-caption']",
  place: "[data-guide='pick-place'], [data-guide='add-text']",
  body: "[data-guide='post-body']",
  visibility: "[data-guide='post-visibility']",
  preview: "[data-guide='post-preview']",
  submit: "[data-guide='post-submit']",
};

/** 새 게시물 작성에서만, 지금 단계의 자리를 한 번 비춤 */
export function PostGuide({
  screen,
  hasItems,
}: {
  screen: "select" | "items" | "write" | "done";
  hasItems: boolean;
}) {
  const guide = useSyncExternalStore(subscribePostGuide, getPostGuideClient, getServerPostGuide);
  if (guide.seen || screen === "done" || SCREEN[guide.step] !== screen) return null;

  return (
    <CoachMark
      label="게시물 작성 안내"
      copy={guide.step === "place" && !hasItems ? POST_GUIDE_EMPTY_COPY : POST_GUIDE_COPY[guide.step]}
      selector={TARGET[guide.step]}
      passThrough={guide.step === "photos" || guide.step === "place"}
      actions={[
        { label: "다음", onClick: () => acknowledgePostGuide(guide.step) },
        { label: "건너뛰기", onClick: markPostGuideSeen },
      ]}
    />
  );
}
