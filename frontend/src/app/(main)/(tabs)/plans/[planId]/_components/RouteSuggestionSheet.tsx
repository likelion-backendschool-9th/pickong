"use client";

import { Clock3 } from "lucide-react";
import { applyOrder, useRouteSuggestion, type PlanItem } from "@/entities/plan";
import { errorMessage } from "@/shared/api/errors";
import { boundsOf } from "@/shared/lib/geo";
import { MapView } from "@/shared/map";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice, Skeleton } from "@/shared/ui/display";

/**
 * 동선 추천 미리보기 (#395): 1번 장소에서 출발해 이동이 가장 짧은 순서를 지도에 번호 핀과 선으로 그리고 줄어드는 시간을 보여 주고,
 * ‘이 순서로 바꾸기’를 눌렀을 때만 적용합니다. 시트를 열 때마다 새로 계산합니다.
 */
export function RouteSuggestionSheet({
  open,
  planId,
  items,
  onClose,
  onApply,
}: {
  open: boolean;
  planId: string;
  items: PlanItem[];
  onClose: () => void;
  onApply: (ordered: PlanItem[]) => void;
}) {
  const { data, isPending, isError, error } = useRouteSuggestion(planId, open);
  const ordered = data ? applyOrder(items, data.itemIds) : null;
  const canApply = !!data?.improved && !!ordered;

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title="동선 추천"
      description="1번 장소에서 출발해 이동이 가장 짧은 순서예요"
      footer={
        canApply ? (
          <Button block onClick={() => onApply(ordered!)}>
            이 순서로 바꾸기
          </Button>
        ) : (
          <Button block variant="secondary" onClick={onClose}>
            닫기
          </Button>
        )
      }
    >
      <div className="pb-2">
        {isPending ? (
          <div className="flex flex-col gap-2" aria-label="동선을 계산하는 중">
            <Skeleton className="h-5 w-40" />
            <Skeleton className="h-[42dvh] min-h-64" />
          </div>
        ) : isError ? (
          <Notice tone="warning">{errorMessage(error)}</Notice>
        ) : !ordered ? (
          <Notice tone="warning">장소가 바뀌었어요. 시트를 닫고 다시 추천받아 주세요.</Notice>
        ) : (
          <>
            {data.improved ? (
              <p className="text-[13px] font-bold" aria-live="polite">
                이동 약 {data.currentMinutes}분 → <span className="text-primary-deep">{data.suggestedMinutes}분</span>
                <span className="ml-1 text-[12px] font-normal text-ink-sub">
                  ({data.currentMinutes - data.suggestedMinutes}분 줄어요)
                </span>
              </p>
            ) : (
              <p className="text-[13px] font-bold" aria-live="polite">
                지금 순서가 가장 짧아요 <span className="text-[12px] font-normal text-ink-sub">(이동 약 {data.currentMinutes}분)</span>
              </p>
            )}
            <RouteMap items={ordered} routeKey={data.itemIds.join(",")} />
            {data.improved && (
              <ol className="mt-2 flex flex-col gap-1">
                {ordered.map((item, index) => (
                  <li key={item.id} className="flex items-center gap-2 rounded-lg border border-line px-2.5 py-1.5">
                    <span className="flex size-5 shrink-0 items-center justify-center rounded-full bg-primary text-[10px] font-bold text-on-primary">
                      {index + 1}
                    </span>
                    <span className="min-w-0 flex-1 truncate text-[12px] font-bold">{item.place.name}</span>
                    {item.fixedTime && (
                      <span className="inline-flex shrink-0 items-center gap-0.5 text-[11px] font-bold text-primary-deep tabular-nums">
                        <Clock3 size={11} /> {item.fixedTime}
                      </span>
                    )}
                  </li>
                ))}
              </ol>
            )}
            <p className="mt-2 text-[11px] text-ink-faint">
              {data.estimated ? "직선거리로 어림한 이동 시간이에요. " : ""}시간이 정해진 곳은 시간 순서를 지켰어요.
            </p>
          </>
        )}
      </div>
    </BottomSheet>
  );
}

/** 추천 동선 지도: 순서대로 번호 핀과 경로선을 그리고, 모든 장소가 보이게 범위를 맞춥니다. */
function RouteMap({ items, routeKey }: { items: PlanItem[]; routeKey: string }) {
  const points = items.map((i) => i.place.location);
  const bounds = boundsOf(points);
  if (!bounds) return null;
  return (
    <MapView
      className="mt-2 h-[42dvh] min-h-64 rounded-card"
      center={points[0]}
      markers={items.map((it, i) => ({
        id: it.id,
        position: it.place.location,
        label: String(i + 1),
        title: it.place.name,
        tone: it.fixedTime ? ("fixed" as const) : ("primary" as const),
      }))}
      path={points}
      focus={{ key: routeKey, position: points[0], bounds }}
      showZoom={false}
      ariaLabel="추천 동선 지도"
    />
  );
}
