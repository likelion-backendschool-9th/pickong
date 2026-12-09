// @vitest-environment happy-dom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ViewSpeedDial } from "./ViewSpeedDial";

afterEach(cleanup);

const setup = (view: "map" | "list") => {
  const onToggleView = vi.fn();
  const onOpenCollections = vi.fn();
  render(<ViewSpeedDial view={view} onToggleView={onToggleView} onOpenCollections={onOpenCollections} />);
  return { onToggleView, onOpenCollections, trigger: screen.getByRole("button", { name: "보기 메뉴 열기" }) };
};

describe("ViewSpeedDial (#576)", () => {
  it("닫혀 있다가 누르면 지금 보기의 반대쪽 전환과 컬렉션 펼치기가 나온다", () => {
    const { trigger } = setup("map");
    expect(screen.queryByRole("group")).toBeNull();

    fireEvent.click(trigger);

    expect(trigger.getAttribute("aria-expanded")).toBe("true");
    expect(trigger.getAttribute("aria-haspopup")).toBeNull();
    expect(Array.from(screen.getByRole("group", { name: "보기 메뉴" }).querySelectorAll("button")).map((el) => el.textContent)).toEqual(["목록으로 보기", "컬렉션 펼치기"]);
  });

  it("목록 보기에서는 지도로 보기가 나온다", () => {
    fireEvent.click(setup("list").trigger);
    expect(screen.getByRole("button", { name: "지도로 보기" })).toBeTruthy();
  });

  it("항목을 고르면 그 동작을 하고 닫힌다", () => {
    const { trigger, onToggleView, onOpenCollections } = setup("map");
    fireEvent.click(trigger);
    fireEvent.click(screen.getByRole("button", { name: "목록으로 보기" }));
    expect(onToggleView).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole("group")).toBeNull();

    fireEvent.click(trigger);
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 펼치기" }));
    expect(onOpenCollections).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole("group")).toBeNull();
    expect(document.activeElement).toBe(trigger);
  });

  it("바깥을 누르거나 Esc를 누르면 아무것도 하지 않고 닫힌다", () => {
    const { trigger, onToggleView, onOpenCollections } = setup("map");
    fireEvent.click(trigger);
    fireEvent.pointerDown(document.body);
    expect(screen.queryByRole("group")).toBeNull();

    fireEvent.click(trigger);
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("group")).toBeNull();
    expect(onToggleView).not.toHaveBeenCalled();
    expect(onOpenCollections).not.toHaveBeenCalled();
  });
});
