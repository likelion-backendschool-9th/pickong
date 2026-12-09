// @vitest-environment happy-dom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Collection } from "../model";
import { CollectionChips } from "./CollectionChips";

afterEach(cleanup);

const collections = Array.from({ length: 12 }, (_, i) => ({ id: `c${i + 1}`, title: `컬렉션 ${i + 1}`, placeCount: i }) as Collection);

/** 칩 줄을 그리고, 가로로 넘치는 줄처럼 보이게 폭을 정합니다 (happy-dom은 레이아웃을 계산하지 않음) */
function renderRow(onSelect = vi.fn(), wrap = false) {
  render(<CollectionChips collections={collections} selectedId="ALL" total={30} onSelect={onSelect} wrap={wrap} />);
  const row = screen.getByText("전체 30").parentElement!;
  Object.defineProperty(row, "scrollWidth", { configurable: true, value: 1200 });
  Object.defineProperty(row, "clientWidth", { configurable: true, value: 360 });
  return { row, onSelect };
}

const mouse = { pointerType: "mouse", pointerId: 1, button: 0 };

describe("CollectionChips 마우스 끌기 (#605)", () => {
  it("끌면 줄이 포인터를 따라 움직이고, 놓은 직후의 클릭은 칩을 고르지 않는다", () => {
    const { row, onSelect } = renderRow();
    const chip = screen.getByText("컬렉션 3 2");

    fireEvent.pointerDown(chip, { ...mouse, clientX: 300 });
    fireEvent.pointerMove(chip, { ...mouse, clientX: 200 });
    expect(row.scrollLeft).toBe(100);
    expect(row.hasAttribute("data-dragging")).toBe(true);

    fireEvent.pointerUp(chip, { ...mouse, clientX: 200 });
    fireEvent.click(chip);
    expect(onSelect).not.toHaveBeenCalled();
    expect(row.hasAttribute("data-dragging")).toBe(false);
  });

  it("조금만 움직이고 놓으면 그냥 클릭이라 칩을 고른다", () => {
    const { row, onSelect } = renderRow();
    const chip = screen.getByText("컬렉션 3 2");

    fireEvent.pointerDown(chip, { ...mouse, clientX: 300 });
    fireEvent.pointerMove(chip, { ...mouse, clientX: 297 });
    fireEvent.pointerUp(chip, { ...mouse, clientX: 297 });
    fireEvent.click(chip);
    expect(onSelect).toHaveBeenCalledWith("c3");
    expect(row.scrollLeft).toBe(0);
  });

  it("터치는 브라우저 기본 스크롤에 맡기고 건드리지 않는다", () => {
    const { row } = renderRow();
    const chip = screen.getByText("컬렉션 3 2");

    fireEvent.pointerDown(chip, { pointerType: "touch", pointerId: 2, button: 0, clientX: 300 });
    fireEvent.pointerMove(chip, { pointerType: "touch", pointerId: 2, button: 0, clientX: 200 });
    expect(row.scrollLeft).toBe(0);
  });

  it("여러 줄로 감았을 때는 끌기를 쓰지 않는다", () => {
    const { row, onSelect } = renderRow(vi.fn(), true);
    const chip = screen.getByText("컬렉션 3 2");

    fireEvent.pointerDown(chip, { ...mouse, clientX: 300 });
    fireEvent.pointerMove(chip, { ...mouse, clientX: 200 });
    fireEvent.pointerUp(chip, { ...mouse, clientX: 200 });
    fireEvent.click(chip);
    expect(row.scrollLeft).toBe(0);
    expect(onSelect).toHaveBeenCalledWith("c3");
  });
});
