"use client";

import { useMemo, useState } from "react";
import { cn } from "@/shared/lib/cn";
import { useRegionShapes, useRegionStats } from "../_api/operationsApi";
import { level, shortName, toOutline, toPaths } from "../_lib/regionMap";

const SCOPES = [
  { label: "서울", prefix: "서울" },
  { label: "경기", prefix: "경기" },
  { label: "부산", prefix: "부산" },
  { label: "전국", prefix: "" },
];

const METRICS = [
  { key: "total", label: "합계" },
  { key: "feeds", label: "게시물" },
  { key: "saves", label: "저장" },
] as const;

// 한 색의 진하기로 크기를 나타냄. 0은 중립색
const FILLS = ["fill-fill", "fill-primary/25", "fill-primary/45", "fill-primary/70", "fill-primary"];
const SWATCHES = ["bg-fill", "bg-primary/25", "bg-primary/45", "bg-primary/70", "bg-primary"];

const W = 560;
const H = 420;

export function RegionMap() {
  const [scope, setScope] = useState("서울");
  const [metric, setMetric] = useState<(typeof METRICS)[number]["key"]>("total");
  const [hover, setHover] = useState<string | null>(null);
  const shapes = useRegionShapes();
  const stats = useRegionStats();

  const outlines = useMemo(() => (shapes.data ?? []).map(toOutline), [shapes.data]);
  const paths = useMemo(() => toPaths(outlines.filter((o) => o.name.startsWith(scope)), W, H), [outlines, scope]);

  const values = new Map((stats.data ?? []).map((r) => [r.name, metric === "total" ? r.feeds + r.saves : r[metric]]));
  const inScope = (stats.data ?? []).filter((r) => r.name.startsWith(scope));
  const max = Math.max(0, ...inScope.map((r) => values.get(r.name) ?? 0));
  const top = [...inScope].sort((a, b) => (values.get(b.name) ?? 0) - (values.get(a.name) ?? 0)).filter((r) => (values.get(r.name) ?? 0) > 0).slice(0, 8);
  const hovered = hover ? (stats.data ?? []).find((r) => r.name === hover) : undefined;
  const chip = (selected: boolean) => cn("rounded-full px-3 py-1 text-[12px]", selected ? "bg-ink font-bold text-white" : "bg-fill text-ink-sub hover:text-ink");

  if (shapes.isError || stats.isError) return <p className="border-t border-line px-5 py-16 text-center text-[13px] text-ink-faint">확인 불가</p>;

  return (
    <div className="border-t border-line">
      <div className="flex flex-wrap items-center justify-between gap-2 px-5 pt-3">
        <div className="flex gap-1.5" role="group" aria-label="지도 범위">
          {SCOPES.map((s) => <button key={s.label} type="button" aria-pressed={scope === s.prefix} className={chip(scope === s.prefix)} onClick={() => setScope(s.prefix)}>{s.label}</button>)}
        </div>
        <div className="flex gap-1.5" role="group" aria-label="지도 값">
          {METRICS.map((m) => <button key={m.key} type="button" aria-pressed={metric === m.key} className={chip(metric === m.key)} onClick={() => setMetric(m.key)}>{m.label}</button>)}
        </div>
      </div>

      <div className="grid gap-4 px-5 py-4 lg:grid-cols-[minmax(0,1fr)_240px]">
        <div className="relative">
          {paths.length === 0 ? (
            <div className="flex aspect-[4/3] items-center justify-center text-[13px] text-ink-faint">{shapes.data ? "지도를 그릴 경계가 없어요" : "불러오는 중"}</div>
          ) : (
            <svg viewBox={`0 0 ${W} ${H}`} className="w-full" role="img" aria-label="지역별 지도" onMouseLeave={() => setHover(null)}>
              {paths.map((p) => (
                <path key={p.name} d={p.d} strokeWidth={hover === p.name ? 1.6 : 0.6} vectorEffect="non-scaling-stroke"
                  className={cn(FILLS[level(values.get(p.name) ?? 0, max)], hover === p.name ? "stroke-ink" : scope ? "stroke-white" : "stroke-line")}
                  onMouseEnter={() => setHover(p.name)} />
              ))}
            </svg>
          )}
          {hover && (
            <p className="pointer-events-none absolute top-0 left-0 rounded-md border border-line bg-bg px-2.5 py-1.5 text-[12px] shadow-sm tabular-nums">
              <b>{hover}</b> 게시물 {(hovered?.feeds ?? 0).toLocaleString()}, 저장 {(hovered?.saves ?? 0).toLocaleString()}
            </p>
          )}
          <div className="mt-1 flex items-center gap-1 text-[11px] text-ink-faint" aria-hidden>
            적음
            {SWATCHES.map((c) => <span key={c} className={cn("size-3 rounded-sm", c)} />)}
            많음
          </div>
        </div>

        <div>
          <p className="text-[12px] text-ink-faint">많은 지역</p>
          {top.length === 0 ? (
            <p className="py-6 text-[13px] text-ink-faint">아직 데이터가 없어요</p>
          ) : (
            <ol className="mt-1">
              {top.map((r, i) => (
                <li key={r.name} className="flex items-center gap-2 border-b border-line py-2 text-[13px] last:border-0" onMouseEnter={() => setHover(r.name)} onMouseLeave={() => setHover(null)}>
                  <span className="w-4 text-ink-faint tabular-nums">{i + 1}</span>
                  <span className="min-w-0 flex-1 truncate">{scope ? shortName(r.name) : r.name}</span>
                  <b className="tabular-nums">{(values.get(r.name) ?? 0).toLocaleString()}</b>
                </li>
              ))}
            </ol>
          )}
        </div>
      </div>
    </div>
  );
}
