"use client";

import { CheckCircle2, Plus, Undo2 } from "lucide-react";
import { useState } from "react";
import { useSavedPlaces, useSavePlaces, type Place } from "@/entities/place";
import { usePlan, useRecordVisits, type Plan, type PlanItem } from "@/entities/plan";
import { PlaceMultiPickerSheet } from "@/features/place-search";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatShortDate } from "@/shared/lib/date";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import {
  moveRow,
  rowOfExtra,
  rowOfItem,
  setAllVisited,
  toggleRow,
  unsavedExtras,
  visitRecordInput,
  type VisitRow,
} from "./_lib/visitRecord";
import { VisitRows } from "./VisitRows";

/** 일정에 없던 곳을 방문 기록에서 내 지도에 저장할 때의 출처 문구 */
const SAVE_SOURCE = { type: "SEARCH", refId: null, label: "일정 방문 기록에서 추가" } as const;

export function VisitRecordScreen({ planId }: { planId: string }) {
  const { data: plan, isPending, isError, error } = usePlan(planId);
  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;
  return <VisitForm plan={plan} />;
}

/**
 * 방문 기록: 다녀온 곳을 체크하고(전체 선택 가능), 핸들을 끌어 실제로 다닌 순서로 옮기고, 일정에 없었지만 들른 곳도 추가합니다.
 * 다녀온 일정도 이 화면에서 고칩니다(순서 옮기기 · 계획했지만 안 간 곳 빼기 · 들른 곳 추가). 기록하면 게시물 공유로 이어집니다.
 * 추가한 곳이 내 지도에 없으면 기록하기 전에 저장할지 묻습니다. 서버는 저장하지 않은 곳을 저장하지 않습니다(common 5.19).
 */
function VisitForm({ plan }: { plan: Plan }) {
  const fixing = plan.status === "DONE";
  const [rows, setRows] = useState<VisitRow[]>(() => plan.items.map(rowOfItem));
  const [removed, setRemoved] = useState<PlanItem[]>([]);
  const [adding, setAdding] = useState(false);
  const [askSave, setAskSave] = useState<Place[] | null>(null);
  const [done, setDone] = useState(false);
  const record = useRecordVisits(plan.id);
  const savePlaces = useSavePlaces();
  const { data: saved = [] } = useSavedPlaces();

  const planned = rows.filter((r) => r.itemId !== null);
  const visitedCount = rows.filter((r) => r.visited).length;
  const notVisited = planned.filter((r) => !r.visited).length;
  const allChecked = planned.length > 0 && notVisited === 0;
  const savedIds = new Set(saved.map((s) => s.place.id));
  // ✕로 뺀 곳도 다시 고르지 못하게 막습니다. 새로 넣으면 원래 항목이 지워지고 '들른 곳'으로 다시 생겨 순서 · 고정 시간이 사라지므로 '되돌리기'를 씁니다.
  const taken = new Set([...rows.map((r) => r.place.id), ...removed.map((it) => it.place.id)]);

  const remove = (row: VisitRow) => {
    setRows((list) => list.filter((r) => r.key !== row.key));
    // 일정에 있던 곳은 되돌릴 수 있게 남겨 둡니다. 새로 추가한 곳은 그냥 없앱니다.
    const item = plan.items.find((i) => i.id === row.itemId);
    if (item) setRemoved((list) => [...list, item]);
  };
  const restore = (item: PlanItem) => {
    setRemoved((list) => list.filter((i) => i.id !== item.id));
    setRows((list) => [...list, rowOfItem(item)]);
  };

  const submit = () => record.mutate(visitRecordInput(rows), { onSuccess: () => setDone(true) });
  const start = () => {
    const unsaved = unsavedExtras(rows, savedIds);
    if (unsaved.length > 0) setAskSave(unsaved);
    else submit();
  };
  const saveThenSubmit = (places: Place[]) =>
    savePlaces.mutate(
      { placeIds: places.map((p) => p.id), collectionIds: [], source: SAVE_SOURCE },
      {
        onSuccess: () => {
          setAskSave(null);
          submit();
        },
      },
    );

  if (done) {
    return (
      <Screen>
        <TopBar title="방문 기록" backHref={routes.plan(plan.id)} />
        <div className="flex flex-1 flex-col items-center px-6 pt-16 text-center">
          <CheckCircle2 size={44} className="text-primary-deep" />
          <h2 className="mt-4 text-[20px] font-bold">{fixing ? "방문 기록을 고쳤어요" : "방문 기록을 남겼어요"}</h2>
          <p className="mt-2 text-[13px] text-ink-sub">
            다녀온 곳 {visitedCount}곳을 기록했어요. 내 지도에 저장된 곳은 ‘방문 완료’로 바뀌었어요.
            {notVisited > 0 && ` 가지 못한 ${notVisited}곳은 일정에 ‘안 간 곳’으로 남아요.`}
          </p>
        </div>
        <BottomCta className="space-y-2">
          <ButtonLink href={`${routes.newPost()}?fromPlan=${plan.id}`} block replace>
            다녀온 장소를 게시물로 공유하기
          </ButtonLink>
          <ButtonLink href={routes.plan(plan.id)} variant="secondary" block replace>
            일정으로 돌아가기
          </ButtonLink>
        </BottomCta>
      </Screen>
    );
  }

  return (
    <Screen>
      <TopBar title={fixing ? "방문 기록 고치기" : "방문 기록"} backHref={routes.plan(plan.id)} />
      <div className="px-5 pt-2 pb-6">
        <h2 className="text-[20px] font-bold">어떤 곳에 다녀왔나요?</h2>
        <p className="mt-1 text-[13px] text-ink-sub">
          {formatShortDate(plan.date)} · {plan.title}
        </p>
        <div className="mt-4 flex items-center justify-between">
          <span className="text-[13px] font-bold">다녀온 순서 {rows.length}</span>
          {planned.length > 0 && (
            <button
              type="button"
              onClick={() => setRows((list) => setAllVisited(list, !allChecked))}
              aria-pressed={allChecked}
              className="h-9 rounded-full px-3 text-[13px] font-bold text-primary-deep active:bg-soft"
            >
              {allChecked ? "전체 해제" : "전체 선택"}
            </button>
          )}
        </div>
        <div className="mt-1">
          <VisitRows
            rows={rows}
            onMove={(from, to) => setRows((list) => moveRow(list, from, to))}
            onToggle={(key) => setRows((list) => toggleRow(list, key))}
            onRemove={remove}
          />
        </div>

        <button
          type="button"
          onClick={() => setAdding(true)}
          className="mt-3 flex h-12 w-full items-center justify-center gap-1.5 rounded-card border border-dashed border-line text-[14px] font-bold text-primary-deep"
        >
          <Plus size={17} /> 일정에 없었지만 들른 곳 추가
        </button>

        {removed.length > 0 && (
          <>
            <p className="mt-5 text-[13px] font-bold text-ink-sub">일정에서 뺄 곳 {removed.length}</p>
            <ul className="mt-1 divide-y divide-line">
              {removed.map((it) => (
                <li key={it.id} className="flex items-center gap-3 py-2.5">
                  <span className="min-w-0 flex-1 truncate text-[14px] text-ink-faint line-through">{it.place.name}</span>
                  <button
                    type="button"
                    onClick={() => restore(it)}
                    className="inline-flex h-9 items-center gap-1 rounded-full px-3 text-[13px] font-bold text-primary-deep active:bg-soft"
                  >
                    <Undo2 size={14} /> 되돌리기
                  </button>
                </li>
              ))}
            </ul>
          </>
        )}

        <p className="mt-3 text-[12px] text-ink-faint">
          핸들을 끌어 실제로 다닌 순서로 옮길 수 있어요. 체크하지 않은 곳은 일정에 ‘안 간 곳’으로 남고, ✕로 뺄 수 있어요. 다녀온 곳 중 내 지도에 저장된 곳은 ‘방문 완료’로 바뀌어요.
        </p>
        {rows.length === 0 && <Notice className="mt-3">일정에 장소를 1곳 이상 남겨 주세요.</Notice>}
        {record.isError && <Notice tone="danger" className="mt-3">{errorMessage(record.error)}</Notice>}
      </div>
      <BottomCta>
        <Button block loading={record.isPending} disabled={rows.length === 0} onClick={start}>
          {fixing ? "기록 저장하기" : `방문 ${visitedCount}곳 기록하기`}
        </Button>
      </BottomCta>

      <PlaceMultiPickerSheet
        open={adding}
        onClose={() => setAdding(false)}
        title="일정에 없었지만 들른 곳"
        description="체크해서 한 번에 넣어요. 맨 뒤에 붙고, 끌어서 순서를 옮길 수 있어요."
        excludeIds={taken}
        onConfirm={(places) => {
          setRows((list) => [...list, ...places.filter((p) => !taken.has(p.id)).map(rowOfExtra)]);
          setAdding(false);
        }}
      />

      <BottomSheet
        open={askSave !== null}
        onClose={() => setAskSave(null)}
        title="내 지도에 저장할까요?"
        description="일정에 없던 곳 중 내 지도에 없는 곳이 있어요. 저장하면 ‘방문 완료’로 표시돼요."
        footer={
          <div className="space-y-2">
            <Button block loading={savePlaces.isPending} onClick={() => askSave && saveThenSubmit(askSave)}>
              저장하고 기록하기
            </Button>
            <Button
              block
              variant="secondary"
              disabled={savePlaces.isPending}
              onClick={() => {
                setAskSave(null);
                submit();
              }}
            >
              저장하지 않고 기록하기
            </Button>
          </div>
        }
      >
        <ul className="divide-y divide-line">
          {askSave?.map((p) => (
            <li key={p.id} className="py-2.5">
              <span className="block truncate text-[14px] font-bold">{p.name}</span>
              <span className="block text-[12px] text-ink-sub">{p.region}</span>
            </li>
          ))}
        </ul>
        {savePlaces.isError && <Notice tone="danger" className="mt-3">{errorMessage(savePlaces.error)}</Notice>}
      </BottomSheet>
    </Screen>
  );
}
