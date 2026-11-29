import { describe, expect, it } from "vitest";
import { pagedFilterView } from "./pagedFilter";

describe("pagedFilterView", () => {
  it("맞는 항목이 있으면 목록 (다음 페이지가 있든 없든)", () => {
    expect(pagedFilterView(3, true)).toBe("list");
    expect(pagedFilterView(3, false)).toBe("list");
  });

  it("지금까지 받은 페이지에 맞는 항목이 없어도 다음 페이지가 있으면 계속 찾음 (빈 화면을 띄우지 않음)", () => {
    expect(pagedFilterView(0, true)).toBe("searching");
  });

  it("맞는 항목도 없고 더 불러올 페이지도 없으면 빈 화면", () => {
    expect(pagedFilterView(0, false)).toBe("empty");
  });
});
