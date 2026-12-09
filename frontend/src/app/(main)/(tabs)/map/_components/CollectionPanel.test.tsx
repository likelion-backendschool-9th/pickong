// @vitest-environment happy-dom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it } from "vitest";
import type { Collection } from "@/entities/collection";
import { CollectionChips } from "./CollectionChips";
import { CollectionPanel } from "./CollectionPanel";

afterEach(cleanup);

const collections = Array.from({ length: 12 }, (_, i) => ({ id: `c${i + 1}`, title: `컬렉션 ${i + 1}`, placeCount: i }) as Collection);

/** 지도 화면처럼 상단 칩 줄과 펼침 패널이 같은 선택을 씁니다 */
function Harness() {
  const [selectedId, setSelectedId] = useState("ALL");
  const [open, setOpen] = useState(false);
  return (
    <header>
      <div data-testid="row">
        <CollectionChips collections={collections} selectedId={selectedId} total={30} onSelect={setSelectedId} />
      </div>
      <button type="button" onClick={() => setOpen(true)}>
        펼치기
      </button>
      <CollectionPanel
        open={open}
        onClose={() => setOpen(false)}
        collections={collections}
        selectedId={selectedId}
        total={30}
        onSelect={setSelectedId}
      />
    </header>
  );
}

const openPanel = () => {
  const opener = screen.getByRole("button", { name: "펼치기" });
  opener.focus();
  fireEvent.click(opener);
  return { opener, panel: screen.getByRole("dialog", { name: /내 컬렉션/ }) };
};

describe("CollectionPanel (#576)", () => {
  it("펼치면 전체 · 모든 컬렉션 · 컬렉션 없음을 보여 주고, 고른 칩에 포커스를 둔다", () => {
    render(<Harness />);
    const { panel } = openPanel();
    const chips = Array.from(panel.querySelectorAll("button[aria-pressed]")).map((el) => el.textContent);
    expect(chips).toEqual(["전체 30", ...collections.map((c) => `${c.title} ${c.placeCount}`), "컬렉션 없음"]);
    expect(document.activeElement?.textContent).toBe("전체 30");
  });

  it("칩을 고르면 상단 칩 줄에도 반영되고 패널이 닫히며 포커스가 돌아간다", () => {
    render(<Harness />);
    const { opener, panel } = openPanel();
    const last = Array.from(panel.querySelectorAll("button")).find((el) => el.textContent === "컬렉션 12 11")!;
    fireEvent.click(last);

    expect(screen.queryByRole("dialog")).toBeNull();
    const row = screen.getByTestId("row");
    expect(row.querySelector('[aria-pressed="true"]')?.textContent).toBe("컬렉션 12 11");
    expect(document.activeElement).toBe(opener);
  });

  it("바깥을 누르거나 Esc · 접기 버튼을 누르면 선택을 바꾸지 않고 닫힌다", () => {
    render(<Harness />);
    openPanel();
    fireEvent.pointerDown(screen.getByTestId("row"));
    expect(screen.queryByRole("dialog")).toBeNull();

    openPanel();
    fireEvent.keyDown(window, { key: "Escape" });
    expect(screen.queryByRole("dialog")).toBeNull();

    openPanel();
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 접기" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByTestId("row").querySelector('[aria-pressed="true"]')?.textContent).toBe("전체 30");
  });

  it("열려 있는 동안 Tab · Shift+Tab은 패널 안에서만 돈다", () => {
    render(<Harness />);
    const { panel } = openPanel();
    const buttons = Array.from(panel.querySelectorAll("button"));
    const first = buttons[0];
    const last = buttons[buttons.length - 1];

    last.focus();
    fireEvent.keyDown(window, { key: "Tab" });
    expect(document.activeElement).toBe(first);

    fireEvent.keyDown(window, { key: "Tab", shiftKey: true });
    expect(document.activeElement).toBe(last);

    // 패널 밖(상단 칩 줄)에 포커스가 가 있어도 Tab이면 패널로 돌아온다
    screen.getByTestId("row").querySelector("button")!.focus();
    fireEvent.keyDown(window, { key: "Tab" });
    expect(document.activeElement).toBe(first);
  });

  it("열려 있는 동안 페이지 스크롤을 막고, 닫으면 되돌린다", () => {
    render(<Harness />);
    openPanel();
    expect(document.body.style.overflow).toBe("hidden");
    fireEvent.click(screen.getByRole("button", { name: "컬렉션 접기" }));
    expect(document.body.style.overflow).toBe("");
  });
});
