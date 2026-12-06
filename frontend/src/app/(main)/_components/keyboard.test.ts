import { describe, expect, it } from "vitest";
import { opensKeyboard } from "./keyboard";

describe("opensKeyboard", () => {
  it("글자를 입력하는 input · textarea · contenteditable이면 true", () => {
    expect(opensKeyboard({ tagName: "INPUT", type: "search" })).toBe(true);
    expect(opensKeyboard({ tagName: "INPUT", type: "text" })).toBe(true);
    expect(opensKeyboard({ tagName: "INPUT" })).toBe(true);
    expect(opensKeyboard({ tagName: "TEXTAREA" })).toBe(true);
    expect(opensKeyboard({ tagName: "DIV", isContentEditable: true })).toBe(true);
  });

  it("버튼 · 체크박스 같은 input이나 읽기 전용이면 false", () => {
    expect(opensKeyboard({ tagName: "INPUT", type: "checkbox" })).toBe(false);
    expect(opensKeyboard({ tagName: "INPUT", type: "submit" })).toBe(false);
    expect(opensKeyboard({ tagName: "INPUT", type: "text", readOnly: true })).toBe(false);
    expect(opensKeyboard({ tagName: "TEXTAREA", readOnly: true })).toBe(false);
  });

  it("입력 요소가 아니거나 대상이 없으면 false", () => {
    expect(opensKeyboard({ tagName: "BUTTON" })).toBe(false);
    expect(opensKeyboard({ tagName: "A" })).toBe(false);
    expect(opensKeyboard(null)).toBe(false);
  });
});
