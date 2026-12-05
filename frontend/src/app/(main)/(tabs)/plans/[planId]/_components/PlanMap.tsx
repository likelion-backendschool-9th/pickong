"use client";

import { Clock3 } from "lucide-react";
import { planRoute, type PlanItem, type RouteLeg } from "@/entities/plan";
import { boundsOf } from "@/shared/lib/geo";
import { MapView } from "@/shared/map";

/**
 * 일정 지도: 번호 핀이 목록 순서와 같고, 고정 시간이 있는 곳은 진한 핀으로 표시합니다.
 * 일정 장소가 모두 보이게 범위를 맞추고, 장소를 넣거나 빼면 다시 맞춥니다(순서만 바꾸면 그대로).
 * 저장한 실제 도보 구간(#418)이 있으면 그 길로 그리고, 모든 구간이 도보면 반투명 실선, 아니면 순서를 이은 점선입니다.
 */
export function PlanMap({ items, routeLegs }: { items: PlanItem[]; routeLegs: RouteLeg[] }) {
  const points = items.map((i) => i.place.location);
  const route = planRoute(items, routeLegs);
  const bounds = boundsOf(points);
  const placesKey = items
    .map((i) => i.place.id)
    .sort()
    .join(",");
  return (
    <div>
      <MapView
        className="-mx-5 h-[46dvh] min-h-72"
        center={points[0]}
        // 장소가 1곳이면 넓이가 0인 범위라 최대로 확대되므로 그 곳으로만 옮깁니다.
        focus={bounds ? { key: placesKey, position: points[0], bounds: points.length > 1 ? bounds : undefined } : null}
        markers={items.map((it, i) => ({
          id: it.id,
          position: it.place.location,
          label: String(i + 1),
          title: it.place.name,
          tone: it.fixedTime ? ("fixed" as const) : ("primary" as const),
        }))}
        path={route.path}
        pathStyle={route.allWalked ? "solid" : "dashed"}
        caption={
          route.allWalked
            ? "카카오맵 도보 경로예요"
            : route.anyWalked
              ? "일부는 실제 걷는 길, 나머지는 순서를 이은 선이에요"
              : "예시 지도 · 경로는 순서를 이은 선이에요"
        }
      />
      <ol className="mt-3 divide-y divide-line">
        {items.map((it, i) => (
          <li key={it.id} className="flex items-center gap-3 py-2.5">
            <span className="flex size-6 items-center justify-center rounded-full bg-selected text-[11px] font-bold text-primary-deep">{i + 1}</span>
            <span className="min-w-0 flex-1 truncate text-[14px]">{it.place.name}</span>
            {it.fixedTime && (
              <span className="inline-flex items-center gap-1 text-[12px] font-bold text-primary-deep tabular-nums">
                <Clock3 size={12} /> {it.fixedTime}
              </span>
            )}
          </li>
        ))}
      </ol>
    </div>
  );
}
