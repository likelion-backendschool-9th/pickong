// @vitest-environment happy-dom
import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Dropdown } from "./Dropdown";

const options = [
  { value: "a", label: "가" },
  { value: "b", label: "나" },
] as const;

function renderDropdown(disabled: boolean) {
  return <Dropdown value="a" options={[...options]} onChange={vi.fn()} trigger="열기" ariaLabel="보기" disabled={disabled} />;
}

describe("Dropdown", () => {
  it("열린 채 막히면 닫히고, 막기가 풀려도 저절로 다시 열리지 않는다 (#593 리뷰)", () => {
    const { rerender } = render(renderDropdown(false));
    fireEvent.click(screen.getByRole("button", { name: "보기" }));
    expect(screen.queryByRole("listbox")).not.toBeNull();

    rerender(renderDropdown(true));
    expect(screen.queryByRole("listbox")).toBeNull();
    expect((screen.getByRole("button", { name: "보기" }) as HTMLButtonElement).disabled).toBe(true);

    rerender(renderDropdown(false));
    expect(screen.queryByRole("listbox")).toBeNull();
  });
});
