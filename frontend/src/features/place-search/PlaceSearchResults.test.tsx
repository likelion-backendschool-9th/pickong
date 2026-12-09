// @vitest-environment happy-dom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PLACE_SEARCH_TOO_SHORT_MESSAGE, type Place } from "@/entities/place";
import { placeMeta, PlaceSearchResults } from "./PlaceSearchResults";

afterEach(cleanup);

const place = (id: string, name: string, region: string) => ({ id, name, region, address: "", category: "CAFE" }) as unknown as Place;
const results = [place("a", "Salt Coffee", "성수동"), place("b", "이름만", "")];

describe("PlaceSearchResults", () => {
  it("검색어가 없으면 아무것도 그리지 않는다", () => {
    const { container } = render(<PlaceSearchResults query="" results={results} isFetching={false} onSelect={() => {}} />);
    expect(container.textContent).toBe("");
  });

  it("자음 한 글자면 더 입력하라고 안내한다", () => {
    render(<PlaceSearchResults query="ㅂ" results={undefined} isFetching={false} onSelect={() => {}} />);
    expect(screen.getByText(PLACE_SEARCH_TOO_SHORT_MESSAGE)).toBeTruthy();
  });

  it("결과가 없으면 찾는 중이 아닐 때만 결과 없음을 보여 준다", () => {
    const { rerender } = render(<PlaceSearchResults query="없는곳" results={[]} isFetching onSelect={() => {}} />);
    expect(screen.queryByText(/검색 결과가 없어요/)).toBeNull();
    rerender(<PlaceSearchResults query="없는곳" results={[]} isFetching={false} onSelect={() => {}} />);
    expect(screen.getByText("‘없는곳’ 검색 결과가 없어요.")).toBeTruthy();
  });

  it("결과를 누르면 그 장소를 고른다", () => {
    const onSelect = vi.fn();
    render(<PlaceSearchResults query="salt" results={results} isFetching={false} onSelect={onSelect} />);
    fireEvent.click(screen.getByText("Salt Coffee"));
    expect(onSelect).toHaveBeenCalledWith(results[0]);
  });
});

describe("placeMeta", () => {
  it("지역 · 카테고리, 지역이 비면 카테고리만", () => {
    expect(placeMeta(results[0])).toMatch(/^성수동 · .+/);
    expect(placeMeta(results[1])).not.toContain("·");
  });
});
