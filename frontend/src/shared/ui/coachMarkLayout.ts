/** 점은 대상 위에 두고, 곡선은 짧은 문구 끝에만 닿게 배치함 */

export type Rect = { top: number; left: number; width: number; height: number };
export type Point = { x: number; y: number };

export type CalloutLayout = {
  label: Rect;
  dot: Point;
  /** 점, 곡선 조절점, 문구 테두리 */
  line: [Point, Point, Point];
};

const EDGE = 16;
const COLUMN = 480;

function clamp(n: number, min: number, max: number) {
  return Math.max(min, Math.min(max, n));
}

/** 넓은 줄은 제목 끝, 작은 버튼은 한가운데에 점을 둠 */
export function dotPoint(target: Rect): Point {
  if (target.width >= 180) {
    return {
      x: target.left + Math.min(156, target.width * 0.46),
      y: target.top + target.height * 0.38,
    };
  }
  return { x: target.left + target.width / 2, y: target.top + target.height / 2 };
}

function curve(dot: Point, anchor: Point): [Point, Point, Point] {
  const midX = (dot.x + anchor.x) / 2;
  const midY = (dot.y + anchor.y) / 2;
  const dx = anchor.x - dot.x;
  const dy = anchor.y - dot.y;
  const len = Math.hypot(dx, dy) || 1;
  const bend = 8;
  return [dot, { x: midX - (dy / len) * bend, y: midY + (dx / len) * bend }, anchor];
}

export type CalloutNudge = { x?: number; y?: number; dotX?: number };

export function layoutCallouts(
  targets: Rect[],
  labelSizes: { width: number; height: number }[],
  viewport: { width: number; height: number },
  nudges: CalloutNudge[] = [],
): CalloutLayout[] {
  if (targets.length === 0) return [];
  const columnWidth = Math.min(COLUMN, viewport.width);
  const columnLeft = (viewport.width - columnWidth) / 2;
  const innerLeft = columnLeft + EDGE;
  const innerRight = columnLeft + columnWidth - EDGE;

  const wideOrder = targets.flatMap((target, index) => (target.width >= 180 ? [index] : []));

  return targets.map((target, index) => {
    const anchorDot = dotPoint(target);
    const onRight = target.width < 180 && anchorDot.x > columnLeft + columnWidth * 0.55;
    const dot = { x: anchorDot.x + (nudges[index]?.dotX ?? 0), y: anchorDot.y };
    const width = Math.min(labelSizes[index]?.width ?? 160, innerRight - innerLeft);
    const height = labelSizes[index]?.height ?? 20;
    const wideRank = wideOrder.indexOf(index);
    const shift = wideRank === 0 ? -26 : wideRank === wideOrder.length - 1 ? 20 : 0;
    const rawLeft = (onRight ? anchorDot.x - width - 16 : anchorDot.x + 12) + (nudges[index]?.x ?? 0);
    const left = clamp(rawLeft, 8, Math.max(8, viewport.width - width - 8));
    const top = clamp(
      (onRight ? dot.y + 14 : dot.y + shift - height / 2) + (nudges[index]?.y ?? 0),
      EDGE,
      Math.max(EDGE, viewport.height - EDGE - height),
    );
    const label = { top, left, width, height };
    const anchor = onRight
      ? { x: label.left + label.width, y: label.top + label.height / 2 }
      : { x: label.left, y: label.top + label.height / 2 };
    return { label, dot, line: curve(dot, anchor) };
  });
}
