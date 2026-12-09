// @vitest-environment happy-dom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it } from "vitest";
import type { Collection } from "@/entities/collection";
import { PickerCollectionChips } from "./PickerCollectionChips";

afterEach(cleanup);

const collections = Array.from({ length: 12 }, (_, i) => ({ id: `c${i + 1}`, title: `컬렉션 ${i + 1}`, placeCount: i }) as Collection);

function Harness() {
  const [selectedId, setSelectedId] = useState("ALL");
  return <PickerCollectionChips collections={collections} selectedId={selectedId} total={30} onSelect={setSelectedId} />;
}

const toggle = () => screen.getByRole("button", { name: /컬렉션 (펼치기|접기)/ });
const chips = () => Array.from(document.querySelectorAll("button[aria-pressed]"));

describe("PickerCollectionChips (#604)", () => {
  it("전체와 모든 컬렉션을 보여 주고, 컬렉션 없음 칩은 없다", () => {
    render(<Harness />);
    expect(chips().map((el) => el.textContent)).toEqual(["전체 30", ...collections.map((c) => `${c.title} ${c.placeCount}`)]);
  });

  it("펼치기를 누르면 여러 줄로 펼치고, 다시 누르면 접는다", () => {
    render(<Harness />);
    expect(toggle().getAttribute("aria-expanded")).toBe("false");
    expect(chips()[0].parentElement?.className).not.toContain("flex-wrap");

    fireEvent.click(toggle());
    expect(toggle().getAttribute("aria-expanded")).toBe("true");
    expect(toggle().getAttribute("aria-label")).toBe("컬렉션 접기");
    expect(chips()[0].parentElement?.className).toContain("flex-wrap");

    fireEvent.click(toggle());
    expect(toggle().getAttribute("aria-expanded")).toBe("false");
  });

  it("펼친 상태에서 칩을 고르면 선택되고 접힌다", () => {
    render(<Harness />);
    fireEvent.click(toggle());
    fireEvent.click(chips().find((el) => el.textContent === "컬렉션 12 11")!);

    expect(chips().find((el) => el.getAttribute("aria-pressed") === "true")?.textContent).toBe("컬렉션 12 11");
    expect(toggle().getAttribute("aria-expanded")).toBe("false");
  });
});
