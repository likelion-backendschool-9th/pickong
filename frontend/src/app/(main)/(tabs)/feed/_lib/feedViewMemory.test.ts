import { beforeEach, describe, expect, it } from "vitest";
import {
  feedViewKey,
  getFeedScroll,
  getLastFeedTab,
  resetFeedViewMemory,
  restoredScroll,
  saveFeedScroll,
  setLastFeedTab,
} from "./feedViewMemory";

beforeEach(resetFeedViewMemory);

describe("피드 보던 곳 기억 (#612)", () => {
  it("처음에는 팔로잉이고 기억한 위치가 없음", () => {
    expect(getLastFeedTab()).toBe("following");
    expect(getFeedScroll(feedViewKey("following"))).toBeUndefined();
  });

  it("마지막 탭을 기억함", () => {
    setLastFeedTab("recommended");
    expect(getLastFeedTab()).toBe("recommended");
  });

  it("탭과 지역마다 위치를 따로 기억함", () => {
    saveFeedScroll(feedViewKey("following"), 600);
    saveFeedScroll(feedViewKey("recommended"), 1200);
    saveFeedScroll(feedViewKey("recommended", "서울특별시"), 300);
    expect(getFeedScroll(feedViewKey("following"))).toBe(600);
    expect(getFeedScroll(feedViewKey("recommended"))).toBe(1200);
    expect(getFeedScroll(feedViewKey("recommended", "서울특별시"))).toBe(300);
  });

  describe("restoredScroll", () => {
    it("기억한 위치로 돌아감", () => {
      expect(restoredScroll(600, 5000)).toBe(600);
    });
    it("기억이 없거나 0이면 맨 위", () => {
      expect(restoredScroll(undefined, 5000)).toBe(0);
      expect(restoredScroll(0, 5000)).toBe(0);
    });
    it("지금 목록이 짧아 닿지 못하면 맨 위", () => {
      expect(restoredScroll(6000, 5000)).toBe(0);
    });
  });
});
