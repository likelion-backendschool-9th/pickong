import { describe, expect, it } from "vitest";
import { countHint, groupTitle, interestEmoji, isInterestSelectionComplete, selectedCount, toggleInterest, type InterestGroup } from "./interests";

const item = (code: string) => ({ code, label: code, emoji: "" });
const GROUPS: InterestGroup[] = [
  { group: "PLACE", title: "", min: 1, max: 3, items: ["A", "B", "C", "D"].map(item) },
  { group: "MOOD", title: "", min: 0, max: 3, items: ["M1", "M2", "M3", "M4"].map(item) },
];

describe("toggleInterest", () => {
  it("안 고른 태그는 넣고, 고른 태그는 뺀다", () => {
    expect(toggleInterest(GROUPS, [], "A")).toEqual(["A"]);
    expect(toggleInterest(GROUPS, ["A", "M1"], "A")).toEqual(["M1"]);
  });

  it("묶음 최대 개수가 찼으면 넣지 않고 같은 배열을 돌려준다 (다른 묶음은 영향 없음)", () => {
    const full = ["A", "B", "C"];
    expect(toggleInterest(GROUPS, full, "D")).toBe(full);
    expect(toggleInterest(GROUPS, full, "M1")).toEqual(["A", "B", "C", "M1"]);
  });

  it("목록에 없는 코드는 넣지 않는다", () => {
    const selected = ["A"];
    expect(toggleInterest(GROUPS, selected, "NOPE")).toBe(selected);
  });
});

describe("isInterestSelectionComplete", () => {
  it("장소 취향이 1~3개면 완료, 0개면 미완료 (선택 묶음은 0개여도 됨)", () => {
    expect(isInterestSelectionComplete(GROUPS, [])).toBe(false);
    expect(isInterestSelectionComplete(GROUPS, ["M1"])).toBe(false);
    expect(isInterestSelectionComplete(GROUPS, ["A"])).toBe(true);
    expect(isInterestSelectionComplete(GROUPS, ["A", "B", "C", "M1", "M2", "M3"])).toBe(true);
  });

  it("개수를 넘었거나 목록이 비었으면 미완료", () => {
    expect(isInterestSelectionComplete(GROUPS, ["A", "B", "C", "D"])).toBe(false);
    expect(isInterestSelectionComplete([], ["A"])).toBe(false);
  });
});

describe("문구", () => {
  it("필수 묶음은 범위, 선택 묶음은 최대 개수로 안내한다", () => {
    expect(countHint(GROUPS[0])).toBe("1~3개 골라 주세요");
    expect(countHint(GROUPS[1])).toBe("3개까지 고를 수 있어요");
  });

  it("모르는 묶음 · 코드는 코드 그대로 · 이모지 없이 보여 준다", () => {
    expect(groupTitle("PLACE")).toBe("어떤 곳을 좋아하나요?");
    expect(groupTitle("NEW_GROUP")).toBe("NEW_GROUP");
    expect(interestEmoji("CAFE_TOUR")).toBe("☕");
    expect(interestEmoji("NEW_CODE")).toBe("");
    expect(selectedCount(GROUPS[0], ["A", "M1"])).toBe(1);
  });
});
