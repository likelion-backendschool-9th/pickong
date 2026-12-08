import { describe, expect, it } from "vitest";
import { dotPoint, layoutCallouts } from "./coachMarkLayout";

const size = { width: 168, height: 18 };

describe("안내 선 배치", () => {
  it("넓은 줄은 제목 끝에 점을 두고 곡선으로 문구에 잇는다", () => {
    const targets = [0, 1, 2].map((index) => ({ top: 520 + index * 72, left: 16, width: 350, height: 64 }));
    const layouts = layoutCallouts(targets, targets.map(() => size), { width: 390, height: 800 });

    expect(layouts).toHaveLength(3);
    for (const [index, layout] of layouts.entries()) {
      expect(layout.dot).toEqual(dotPoint(targets[index]));
      expect(layout.line[0]).toEqual(layout.dot);
      expect(layout.line[2].x).toBe(layout.label.left);
      expect(layout.line).toHaveLength(3);
    }
    expect(layouts[0].label.top).toBeLessThan(layouts[0].dot.y);
    expect(layouts[2].label.top).toBeGreaterThan(layouts[2].dot.y - size.height);
  });

  it("문구를 좌우로 더 옮긴다", () => {
    const target = { top: 200, left: 200, width: 350, height: 64 };
    const viewport = { width: 800, height: 800 };
    const base = layoutCallouts([target], [size], viewport);
    const right = layoutCallouts([target], [size], viewport, [{ x: 40 }]);
    expect(right[0].label.left).toBe(base[0].label.left + 40);
  });

  it("오른쪽 작은 버튼의 문구는 왼쪽에 둔다", () => {
    const target = { top: 64, left: 280, width: 72, height: 28 };
    const [layout] = layoutCallouts([target], [size], { width: 390, height: 800 });
    expect(layout.dot).toEqual({ x: 316, y: 78 });
    expect(layout.label.left + layout.label.width).toBeLessThan(layout.dot.x);
    expect(layout.line[2].x).toBe(layout.label.left + layout.label.width);
  });
});
