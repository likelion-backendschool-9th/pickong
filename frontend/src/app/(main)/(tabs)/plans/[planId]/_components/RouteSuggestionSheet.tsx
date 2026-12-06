"use client";

import { RotateCcw } from "lucide-react";
import { useMemo, useState } from "react";
import {
  applyOrder,
  fixedTimeOrderIssue,
  moveItem,
  routePath,
  totalTravelEstimate,
  useRouteLegs,
  useRouteSuggestion,
  type PlanItem,
  type RouteSuggestion,
} from "@/entities/plan";
import { errorMessage } from "@/shared/api/errors";
import { boundsOf, type LatLng } from "@/shared/lib/geo";
import { MapView } from "@/shared/map";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice, Skeleton } from "@/shared/ui/display";
import { RouteDraftList } from "./RouteDraftList";

const ids = (items: PlanItem[]) => items.map((i) => i.id);
const orderKey = (items: PlanItem[]) => ids(items).join(",");

/**
 * 동선 추천 (#395): 1번 장소에서 출발해 이동이 가장 짧은 순서를 지도에 번호 핀과 경로선으로 보여 줍니다.
 * 시간과 경로선은 순서마다 구간 API(#405)로 받습니다. 2km 이하는 카카오맵 도보 경로의 실제 걷는 시간 · 길, 더 멀면 직선 어림입니다.
 * 목록을 끌어 옮기면 그 순서의 구간을 받기 전까지 브라우저의 직선 어림으로 바로 보여 주고, 받으면 바꿉니다.
 * ‘이 순서로 바꾸기’를 눌렀을 때만 일정에 저장합니다. 화면이 열 때만 붙이므로(PlanEditor) 열 때마다 새로 추천받습니다.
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
  const suggested = data ? applyOrder(items, data.itemIds) : null;
  /** 손으로 옮긴 순서. 어느 추천에서 시작했는지(suggestionKey)와 함께 두어, 다시 추천받으면 버립니다. */
  const [edit, setEdit] = useState<{ suggestionKey: string; items: PlanItem[] } | null>(null);
  const suggestionKey = data?.itemIds.join(",") ?? "";
  const draft = edit && edit.suggestionKey === suggestionKey ? edit.items : suggested;
  const changed = !!draft && orderKey(draft) !== orderKey(items);

  const close = () => {
    setEdit(null);
    onClose();
  };

  return (
    <BottomSheet
      open={open}
      onClose={close}
      title="동선 추천"
      description="1번 장소에서 출발해 이동이 가장 짧은 순서예요"
      footer={
        changed ? (
          <Button
            block
            onClick={() => {
              onApply(draft!);
              setEdit(null);
            }}
          >
            이 순서로 바꾸기
          </Button>
        ) : (
          <Button block variant="secondary" onClick={close}>
            닫기
          </Button>
        )
      }
    >
      {isPending ? (
        <div className="flex flex-col gap-2" aria-label="동선을 계산하는 중">
          <Skeleton className="h-5 w-40" />
          <Skeleton className="h-[42dvh] min-h-64" />
        </div>
      ) : isError ? (
        <Notice tone="warning">{errorMessage(error)}</Notice>
      ) : !suggested || !draft ? (
        <Notice tone="warning">장소가 바뀌었어요. 시트를 닫고 다시 추천받아 주세요.</Notice>
      ) : (
        <Draft
          planId={planId}
          items={items}
          draft={draft}
          suggested={suggested}
          suggestion={data}
          changed={changed}
          onChange={(next) => setEdit({ suggestionKey, items: next })}
        />
      )}
    </BottomSheet>
  );
}

function Draft({
  planId,
  items,
  draft,
  suggested,
  suggestion,
  changed,
  onChange,
}: {
  planId: string;
  /** 일정의 지금 순서 */
  items: PlanItem[];
  draft: PlanItem[];
  suggested: PlanItem[];
  suggestion: RouteSuggestion;
  /** 일정의 지금 순서와 다른지 (같으면 저장할 것이 없음) */
  changed: boolean;
  onChange: (next: PlanItem[]) => void;
}) {
  /** 추천 순서에서 손으로 옮겼는지 */
  const edited = orderKey(draft) !== orderKey(suggested);
  const currentLegs = useRouteLegs(planId, ids(items));
  const draftLegs = useRouteLegs(planId, ids(draft));
  const current = currentLegs.data?.totalMinutes ?? suggestion.currentMinutes;
  // 이 순서의 구간을 받기 전에는 추천 값이나 직선 어림으로 먼저 보여 줍니다.
  const minutes = draftLegs.data?.totalMinutes ?? (edited ? totalTravelEstimate(draft) : suggestion.suggestedMinutes);
  const basis = sourceText(draftLegs.data?.legs.map((leg) => leg.estimated));
  // 렌더할 때마다 새 배열을 만들면 지도가 선을 계속 다시 그리므로, 받은 구간이 바뀔 때만 이어 붙입니다.
  const walkedPath = useMemo(() => (draftLegs.data ? routePath(draftLegs.data.legs) : null), [draftLegs.data]);
  const orderIssue = fixedTimeOrderIssue(draft);

  return (
    <>
      <div className="flex items-center gap-2">
        <p className="min-w-0 flex-1 text-[13px] font-bold" aria-live="polite">
          {changed ? (
            <>
              이동 약 {current}분 → <span className="text-primary-deep">{minutes}분</span>
              <span className="ml-1 text-[12px] font-normal text-ink-sub">
                {draftLegs.isFetching && !draftLegs.data ? "(계산 중…)" : `(${diffText(current - minutes)})`}
              </span>
            </>
          ) : (
            <>
              {edited || suggestion.improved ? "지금 순서와 같아요" : "지금 순서가 가장 짧아요"}
              <span className="ml-1 text-[12px] font-normal text-ink-sub">(이동 약 {current}분)</span>
            </>
          )}
        </p>
        {edited && (
          <button
            type="button"
            onClick={() => onChange(suggested)}
            className="inline-flex shrink-0 items-center gap-1 text-[12px] font-bold text-primary-deep"
          >
            <RotateCcw size={12} /> 추천 순서로
          </button>
        )}
      </div>

      <RouteMap items={draft} path={walkedPath} />

      <div className="mt-2">
        <RouteDraftList items={draft} onMove={(from, to) => onChange(moveItem(draft, from, to))} />
      </div>
      {!edited && suggestion.improved && suggestion.suggestedMinutes > current && (
        <p className="mt-1.5 text-[11px] font-bold text-primary-deep">지금 순서는 시간이 정해진 곳의 순서가 어긋나 있어서, 시간 순서를 맞춘 동선이에요.</p>
      )}
      {suggestion.walkingLimited && (
        <p className="mt-1.5 text-[11px] font-bold text-warning">
          오늘 쓸 수 있는 도보 경로 조회를 다 써서, 새로 구해야 하는 구간은 직선거리로 어림했어요. 내일 다시 받을 수 있어요.
        </p>
      )}
      {orderIssue && (
        <p className="mt-1.5 text-[11px] font-bold text-warning">
          {orderIssue.earlier.place.name}({orderIssue.earlier.fixedTime})이 {orderIssue.later.place.name}({orderIssue.later.fixedTime})보다 앞에 있어요.
        </p>
      )}
      <p className="mt-1.5 text-[11px] text-ink-faint">
        {basis}끌어서 순서를 바꿔 볼 수 있어요.
      </p>
    </>
  );
}

/** 구간마다 어림값인지에 따라 시간의 근거를 알립니다. 구간을 받기 전이면 직선 어림 */
function sourceText(estimatedLegs: boolean[] | undefined): string {
  if (!estimatedLegs || estimatedLegs.every(Boolean)) return "직선거리로 어림한 이동 시간이에요. ";
  if (estimatedLegs.some(Boolean)) return "카카오맵 도보 경로 기준이고, 2km 넘는 구간 등 일부는 직선거리로 어림했어요. ";
  return "카카오맵 도보 경로 기준이에요. ";
}

const diffText = (saved: number) => (saved > 0 ? `${saved}분 줄어요` : saved < 0 ? `${-saved}분 늘어요` : "시간은 같아요");

/**
 * 동선 지도: 순서대로 번호 핀과 경로선을 그리고, 모든 장소가 보이게 범위를 맞춥니다.
 * 경로선은 받은 구간의 실제 걷는 길이고, 받기 전에는 장소를 이은 직선입니다.
 * 순서만 바뀌면 지도를 움직이지 않고 핀 번호와 선만 다시 그립니다.
 */
function RouteMap({ items, path }: { items: PlanItem[]; path: LatLng[] | null }) {
  const points = useMemo(() => items.map((i) => i.place.location), [items]);
  const bounds = boundsOf(points);
  if (!bounds) return null;
  const placesKey = items
    .map((i) => i.place.id)
    .sort()
    .join(",");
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
      path={path && path.length >= 2 ? path : points}
      pathStyle="solid"
      // 장소가 1곳이면 넓이가 0인 범위라 최대로 확대되므로 그 곳으로만 옮깁니다.
      focus={{ key: placesKey, position: points[0], bounds: points.length > 1 ? bounds : undefined }}
      showZoom={false}
      ariaLabel="동선 지도"
    />
  );
}
