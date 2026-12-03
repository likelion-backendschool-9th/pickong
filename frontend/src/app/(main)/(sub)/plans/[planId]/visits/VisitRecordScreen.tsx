"use client";

import { CheckCircle2, Plus, Undo2, X } from "lucide-react";
import { useState } from "react";
import { categoryLabel, useSavedPlaces, useSavePlaces, type Place } from "@/entities/place";
import { usePlan, useRecordVisits, type Plan } from "@/entities/plan";
import { PlaceSearchPanel } from "@/features/place-search";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatShortDate } from "@/shared/lib/date";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { SelectRow } from "@/shared/ui/controls";
import { ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { remainingCount, unsavedExtras, visitRecordInput } from "./_lib/visitRecord";

/** 일정에 없던 곳을 방문 기록에서 내 지도에 저장할 때의 출처 문구 */
const SAVE_SOURCE = { type: "SEARCH", refId: null, label: "일정 방문 기록에서 추가" } as const;

export function VisitRecordScreen({ planId }: { planId: string }) {
  const { data: plan, isPending, isError, error } = usePlan(planId);
  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;
  return <VisitForm plan={plan} />;
}

/**
 * 방문 기록: 다녀온 곳을 체크하고(전체 선택 가능), 일정에 없었지만 들른 곳도 추가합니다.
 * 다녀온 일정도 이 화면에서 고칩니다(계획했지만 안 간 곳 빼기 · 들른 곳 추가). 기록하면 게시물 공유로 이어집니다.
 * 추가한 곳이 내 지도에 없으면 기록하기 전에 저장할지 묻습니다. 서버는 저장하지 않은 곳을 저장하지 않습니다(common 5.19).
 */
function VisitForm({ plan }: { plan: Plan }) {
  const fixing = plan.status === "DONE";
  const [visited, setVisited] = useState<string[]>(plan.items.filter((i) => i.visited).map((i) => i.id));
  const [removed, setRemoved] = useState<string[]>([]);
  const [extras, setExtras] = useState<Place[]>([]);
  const [adding, setAdding] = useState(false);
  const [askSave, setAskSave] = useState<Place[] | null>(null);
  const [done, setDone] = useState(false);
  const record = useRecordVisits(plan.id);
  const savePlaces = useSavePlaces();
  const { data: saved = [] } = useSavedPlaces();

  const draft = { visited, removed, extras };
  const kept = plan.items.filter((i) => !removed.includes(i.id));
  const removedItems = plan.items.filter((i) => removed.includes(i.id));
  const visitedKept = kept.filter((i) => visited.includes(i.id));
  const notVisited = kept.length - visitedKept.length;
  const total = visitedKept.length + extras.length;
  const allChecked = kept.length > 0 && visitedKept.length === kept.length;
  const canRecord = remainingCount(plan.items, draft) > 0;

  const toggle = (id: string) => setVisited((v) => (v.includes(id) ? v.filter((x) => x !== id) : [...v, id]));
  const toggleAll = () => setVisited(allChecked ? [] : kept.map((i) => i.id));
  const taken = new Set([...kept.map((i) => i.place.id), ...extras.map((p) => p.id)]);
  const savedIds = new Set(saved.map((s) => s.place.id));
  const recent = saved
    .filter((s) => !taken.has(s.place.id))
    .map((s) => ({ place: s.place, note: `${s.place.region} · ${categoryLabel(s.place.category)}` }));

  const submit = () => record.mutate(visitRecordInput(plan.items, draft), { onSuccess: () => setDone(true) });
  const start = () => {
    const unsaved = unsavedExtras(extras, savedIds);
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
            다녀온 곳 {total}곳을 기록했어요. 내 지도에 저장된 곳은 ‘방문 완료’로 바뀌었어요.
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
          <span className="text-[13px] font-bold">일정에 넣은 곳 {kept.length}</span>
          {kept.length > 0 && (
            <button type="button" onClick={toggleAll} aria-pressed={allChecked} className="h-9 rounded-full px-3 text-[13px] font-bold text-primary-deep active:bg-soft">
              {allChecked ? "전체 해제" : "전체 선택"}
            </button>
          )}
        </div>
        <div className="-mx-3 mt-1">
          {kept.map((it) => (
            <SelectRow
              key={it.id}
              checked={visited.includes(it.id)}
              onToggle={() => toggle(it.id)}
              title={it.place.name}
              description={`${categoryLabel(it.place.category)}${it.fixedTime ? ` · ${it.fixedTime}` : ""}`}
              highlight
              trailing={
                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    setRemoved((list) => [...list, it.id]);
                  }}
                  onKeyDown={(e) => e.stopPropagation()}
                  aria-label={`${it.place.name} 일정에서 빼기`}
                  className="inline-flex size-9 shrink-0 items-center justify-center rounded-full text-ink-faint active:bg-fill"
                >
                  <X size={16} />
                </button>
              }
            />
          ))}
        </div>

        {removedItems.length > 0 && (
          <>
            <p className="mt-4 text-[13px] font-bold text-ink-sub">일정에서 뺄 곳 {removedItems.length}</p>
            <ul className="mt-1 divide-y divide-line">
              {removedItems.map((it) => (
                <li key={it.id} className="flex items-center gap-3 py-2.5">
                  <span className="min-w-0 flex-1 truncate text-[14px] text-ink-faint line-through">{it.place.name}</span>
                  <button
                    type="button"
                    onClick={() => setRemoved((list) => list.filter((x) => x !== it.id))}
                    className="inline-flex h-9 items-center gap-1 rounded-full px-3 text-[13px] font-bold text-primary-deep active:bg-soft"
                  >
                    <Undo2 size={14} /> 되돌리기
                  </button>
                </li>
              ))}
            </ul>
          </>
        )}

        <p className="mt-6 text-[13px] font-bold">일정에 없었지만 들른 곳 {extras.length > 0 && extras.length}</p>
        {extras.length > 0 && (
          <ul className="mt-1 divide-y divide-line">
            {extras.map((p) => (
              <li key={p.id} className="flex items-center gap-3 py-2.5">
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-[14px] font-bold">{p.name}</span>
                  <span className="block text-[12px] text-ink-sub">
                    {p.region} · {categoryLabel(p.category)}
                    {!savedIds.has(p.id) && " · 내 지도에 없음"}
                  </span>
                </span>
                <button
                  type="button"
                  onClick={() => setExtras((list) => list.filter((x) => x.id !== p.id))}
                  aria-label={`${p.name} 빼기`}
                  className="inline-flex size-9 items-center justify-center rounded-full text-ink-faint active:bg-fill"
                >
                  <X size={16} />
                </button>
              </li>
            ))}
          </ul>
        )}
        <button
          type="button"
          onClick={() => setAdding(true)}
          className="mt-2 flex h-12 w-full items-center justify-center gap-1.5 rounded-card border border-dashed border-line text-[14px] font-bold text-primary-deep"
        >
          <Plus size={17} /> 다른 곳 추가
        </button>

        <p className="mt-3 text-[12px] text-ink-faint">
          체크하지 않은 곳은 일정에 ‘안 간 곳’으로 남아요. 계획했지만 가지 않은 곳은 ✕로 뺄 수 있어요. 다녀온 곳 중 내 지도에 저장된 곳은 ‘방문 완료’로 바뀌어요.
        </p>
        {!canRecord && <Notice className="mt-3">일정에 장소를 1곳 이상 남겨 주세요.</Notice>}
        {record.isError && <Notice tone="danger" className="mt-3">{errorMessage(record.error)}</Notice>}
      </div>
      <BottomCta>
        <Button block loading={record.isPending} disabled={!canRecord} onClick={start}>
          {fixing ? "기록 저장하기" : `방문 ${total}곳 기록하기`}
        </Button>
      </BottomCta>

      <BottomSheet open={adding} onClose={() => setAdding(false)} title="다른 곳 추가" description="일정에 없었지만 다녀온 곳을 골라요." className="h-[85dvh]">
        {adding && (
          <PlaceSearchPanel
            autoFocus
            recentTitle="내가 저장한 장소"
            recent={recent}
            onSelect={(place) => {
              if (!taken.has(place.id)) setExtras((list) => [...list, place]);
              setAdding(false);
            }}
          />
        )}
      </BottomSheet>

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
              <span className="block text-[12px] text-ink-sub">
                {p.region} · {categoryLabel(p.category)}
              </span>
            </li>
          ))}
        </ul>
        {savePlaces.isError && <Notice tone="danger" className="mt-3">{errorMessage(savePlaces.error)}</Notice>}
      </BottomSheet>
    </Screen>
  );
}
