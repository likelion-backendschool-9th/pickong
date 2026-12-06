import { useEffect, useRef, useState } from "react";

const H = 260;
const BASE_PAD = { top: 12, right: 8, bottom: 24 };

/** 눈금이 깔끔한 숫자가 되도록 최댓값을 올림 */
function niceMax(value: number) {
  const unit = 10 ** Math.floor(Math.log10(Math.max(value, 4)));
  return Math.ceil(Math.max(value, 4) / unit) * unit;
}

/** 일별 값 꺾은선. 계열이 하나라 범례 없이 위의 선택한 지표 이름으로 구분 */
export function TrendChart({ days, label, unit }: { days: { date: string; count: number }[]; label: string; unit: string }) {
  const [hover, setHover] = useState<number | null>(null);
  const box = useRef<HTMLDivElement>(null);
  const [W, setWidth] = useState(1100);
  useEffect(() => {
    if (!box.current) return;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(320, Math.round(entry.contentRect.width))));
    observer.observe(box.current);
    return () => observer.disconnect();
  }, []);
  if (days.length === 0) return <p className="flex h-[260px] items-center justify-center text-[13px] text-ink-faint">기록이 없어요</p>;

  const max = niceMax(Math.max(...days.map((d) => d.count)));
  // 큰 금액의 눈금이 잘리지 않게 왼쪽 여백을 글자 수에 맞춤
  const PAD = { ...BASE_PAD, left: Math.max(36, max.toLocaleString().length * 7 + 12) };
  const step = (W - PAD.left - PAD.right) / Math.max(1, days.length - 1);
  const x = (i: number) => PAD.left + i * step;
  const y = (v: number) => PAD.top + (H - PAD.top - PAD.bottom) * (1 - v / max);
  const line = days.map((d, i) => `${i ? "L" : "M"}${x(i)},${y(d.count)}`).join("");
  const point = hover === null ? null : days[hover];

  return (
    <div ref={box} className="relative">
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full text-primary-deep" role="img" aria-label={`일별 ${label} 그래프`} onMouseLeave={() => setHover(null)}>
        {[0, 0.5, 1].map((r) => (
          <g key={r}>
            <line x1={PAD.left} x2={W - PAD.right} y1={y(max * r)} y2={y(max * r)} className="stroke-line" />
            <text x={PAD.left - 8} y={y(max * r) + 4} textAnchor="end" className="fill-ink-faint text-[11px] tabular-nums">
              {Math.round(max * r).toLocaleString()}
            </text>
          </g>
        ))}
        <defs>
          <linearGradient id="trend-fill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="currentColor" stopOpacity={0.16} />
            <stop offset="100%" stopColor="currentColor" stopOpacity={0} />
          </linearGradient>
        </defs>
        <path d={`${line}L${x(days.length - 1)},${y(0)}L${x(0)},${y(0)}Z`} fill="url(#trend-fill)" />
        <path d={line} fill="none" stroke="currentColor" strokeWidth={2} strokeLinejoin="round" />
        {point && hover !== null && (
          <g>
            <line x1={x(hover)} x2={x(hover)} y1={PAD.top} y2={y(0)} className="stroke-ink-faint" strokeDasharray="3 3" />
            <circle cx={x(hover)} cy={y(point.count)} r={4} fill="currentColor" stroke="white" strokeWidth={2} />
          </g>
        )}
        {days.map((d, i) => (
          <rect key={d.date} x={x(i) - step / 2} y={0} width={step} height={H} fill="transparent" onMouseEnter={() => setHover(i)} />
        ))}
        {[0, Math.floor((days.length - 1) / 2), days.length - 1].map((i) => (
          <text key={i} x={x(i)} y={H - 6} textAnchor={i === 0 ? "start" : i === days.length - 1 ? "end" : "middle"} className="fill-ink-faint text-[11px] tabular-nums">
            {days[i].date.slice(5)}
          </text>
        ))}
      </svg>
      {point && hover !== null && (
        <div
          className="pointer-events-none absolute top-0 -translate-x-1/2 rounded-md border border-line bg-bg px-2.5 py-1.5 text-[12px] whitespace-nowrap shadow-sm tabular-nums"
          style={{ left: `${Math.min(92, Math.max(8, (x(hover) / W) * 100))}%` }}
        >
          <span className="text-ink-faint">{point.date.slice(5)}</span> <b>{point.count.toLocaleString()}{unit}</b>
        </div>
      )}
    </div>
  );
}
