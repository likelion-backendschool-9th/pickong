import { useEffect, useRef, useState } from "react";
import { won } from "../_lib/salesReport";

const H = 240;
const PAD = { top: 22, right: 8, bottom: 22, left: 76 };

/** 눈금이 깔끔한 숫자가 되도록 올림 */
function niceMax(value: number) {
  if (value <= 0) return 0;
  const unit = 10 ** Math.floor(Math.log10(value));
  return Math.ceil(value / unit) * unit;
}

/**
 * 월별 값 꺾은선. 계열이 하나라 범례 없이 제목으로 구분
 * 0 아래 점은 빨간색, 진행 중인 달로 가는 선은 점선. 정확한 값은 아래 매출표
 */
export function MonthlyLine({ months, label }: { months: { month: string; value: number; closed: boolean }[]; label: string }) {
  const [hover, setHover] = useState<number | null>(null);
  const box = useRef<HTMLDivElement>(null);
  const [W, setWidth] = useState(1000);
  useEffect(() => {
    if (!box.current) return;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(320, Math.round(entry.contentRect.width))));
    observer.observe(box.current);
    return () => observer.disconnect();
  }, []);

  const max = niceMax(Math.max(0, ...months.map((m) => m.value)));
  const min = -niceMax(Math.max(0, ...months.map((m) => -m.value)));
  const span = max - min || 1;
  const y = (v: number) => PAD.top + (H - PAD.top - PAD.bottom) * ((max - v) / span);
  const slot = (W - PAD.left - PAD.right) / months.length;
  const x = (i: number) => PAD.left + slot * (i + 0.5);
  const peak = months.reduce((best, m, i) => (m.value > months[best].value ? i : best), 0);
  const point = hover === null ? null : months[hover];

  const path = (from: number, to: number) => months.slice(from, to).map((m, i) => `${i ? "L" : "M"}${x(from + i)},${y(m.value)}`).join("");
  // 마감한 달까지는 실선, 진행 중인 달은 앞 점에서 점선
  const open = months.findIndex((m) => !m.closed);
  const solid = open < 0 ? months.length : open;

  return (
    <div ref={box} className="relative">
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full" role="img" aria-label={`월별 ${label} 그래프`} onMouseLeave={() => setHover(null)}>
        {[...new Set([max, max / 2, 0, min])].map((tick) => (
          <g key={tick}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(tick)} y2={y(tick)} className={tick === 0 ? "stroke-ink-faint" : "stroke-line"} />
            <text x={PAD.left - 8} y={y(tick) + 4} textAnchor="end" className="fill-ink-faint text-[11px] tabular-nums">
              {Math.round(tick).toLocaleString()}
            </text>
          </g>
        ))}
        {solid > 1 && <path d={`${path(0, solid)}L${x(solid - 1)},${y(0)}L${x(0)},${y(0)}Z`} fill="currentColor" className="text-primary" opacity={0.08} />}
        <path d={path(0, solid)} fill="none" stroke="currentColor" strokeWidth={2} strokeLinejoin="round" className="text-primary" />
        {open > 0 && <path d={path(open - 1, months.length)} fill="none" stroke="currentColor" strokeWidth={2} strokeDasharray="4 4" className="text-primary" />}
        {point && hover !== null && <line x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={H - PAD.bottom} className="stroke-ink-faint" strokeDasharray="3 3" />}
        {months.map((m, i) => (
          <g key={m.month}>
            <circle cx={x(i)} cy={y(m.value)} r={hover === i ? 5 : 4} strokeWidth={2} fill="currentColor"
              className={`stroke-bg ${m.value < 0 ? "text-danger" : "text-primary"}`} />
            <text x={x(i)} y={H - 6} textAnchor="middle" className="fill-ink-faint text-[11px] tabular-nums">
              {Number(m.month.slice(5))}월{!m.closed && " (진행 중)"}
            </text>
            <rect x={PAD.left + slot * i} y={0} width={slot} height={H} fill="transparent" onMouseEnter={() => setHover(i)} />
          </g>
        ))}
        {months[peak]?.value > 0 && (
          <text x={x(peak)} y={y(months[peak].value) - 10} textAnchor="middle" className="pointer-events-none fill-ink text-[11px] font-bold tabular-nums">
            {won(months[peak].value)}
          </text>
        )}
      </svg>
      {point && hover !== null && (
        <div
          className="pointer-events-none absolute top-0 -translate-x-1/2 rounded-md border border-line bg-bg px-2.5 py-1.5 text-[12px] whitespace-nowrap shadow-sm tabular-nums"
          style={{ left: `${Math.min(90, Math.max(10, (x(hover) / W) * 100))}%` }}
        >
          <span className="text-ink-faint">{point.month}{!point.closed && " 진행 중"}</span> <b>{won(point.value)}</b>
        </div>
      )}
    </div>
  );
}
