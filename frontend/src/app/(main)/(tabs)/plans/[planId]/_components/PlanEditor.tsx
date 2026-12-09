"use client";

import { CalendarCheck, CalendarDays, CopyPlus, List, Map as MapIcon, Pencil, Plus, Route } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import {
  fixedTimeOrderIssue,
  PLAN_STATUS_LABEL,
  planRoute,
  useChangePlanDate,
  usePlan,
  useSetPlanStatus,
  type Plan,
} from "@/entities/plan";
import { useMe } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatLongDate, formatShortDate } from "@/shared/lib/date";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { usePlanEditor } from "../_hooks/usePlanEditor";
import { PlanList } from "./PlanList";
import { PlanMap } from "./PlanMap";
import { RouteSuggestionSheet } from "./RouteSuggestionSheet";
import { AddPlaceSheet, DateSheet, ItemSheet } from "./sheets";

export function PlanEditor({ planId }: { planId: string }) {
  const { data: plan, isPending, isError, error } = usePlan(planId);
  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;
  return <Editor plan={plan} />;
}

/**
 * 일정 화면
 * - 계획 중 · 계획 완료: 날짜를 눌러 옮길 수 있음(#495, 일정 알림은 새 날짜에 다시 옴)
 * - 계획 중: 장소 순서를 끌어서 정하고(‘동선 추천’으로 이동이 가장 짧은 순서를 받을 수 있음, #395), 장소를 눌러 고정 시간(예약 시간)을 적은 뒤 ‘계획 완료’
 * - 계획 완료: 보기 전용. 방문 기록하기 · 계획 수정
 * - 다녀옴: 방문 기록 고치기(안 간 곳 빼기 · 들른 곳 추가) · 이 장소로 새 일정 만들기(장소만 복사, #375) · 게시물로 공유
 */
function Editor({ plan }: { plan: Plan }) {
  const editor = usePlanEditor(plan);
  const { items } = editor;
  const setStatus = useSetPlanStatus(plan.id);
  const changeDate = useChangePlanDate(plan.id);
  const [view, setView] = useState<"list" | "map">("list");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);
  const [suggesting, setSuggesting] = useState(false);
  const [movingDate, setMovingDate] = useState(false);
  const toast = useToast();
  const router = useRouter();
  const { data: me } = useMe();
  const planning = plan.status === "PLANNING";
  const selected = items.find((i) => i.id === selectedId) ?? null;
  const orderIssue = planning ? fixedTimeOrderIssue(items) : null;
  const route = planRoute(items, plan.routeLegs);
  // 다녀온 날은 기록이라 옮기지 않습니다. 장소 목록 저장 중에는 막습니다: 두 응답이 엇갈려 도착하면 날짜 응답의 이전 장소 목록이 화면을 덮을 수 있습니다.
  const canMoveDate = plan.status !== "DONE";

  const moveDate = (date: string) =>
    changeDate.mutate(date, {
      onSuccess: () => {
        setMovingDate(false);
        toast({ message: `${formatLongDate(date)}로 옮겼어요` });
      },
      onError: (e) => toast({ message: errorMessage(e) }),
    });

  const changeStatus = (status: "PLANNING" | "UPCOMING") =>
    setStatus.mutate(status, {
      onSuccess: () => {
        toast({ message: status === "UPCOMING" ? "계획을 완료했어요" : "다시 수정할 수 있어요" });
        // 계획 완료 후에는 전체 일정 목록(내 프로필 일정 탭)으로 돌아갑니다.
        if (status === "UPCOMING") router.push(me ? routes.myPlans(me.username) : routes.plans());
      },
      onError: (e) => toast({ message: errorMessage(e) }),
    });

  return (
    <div className="flex min-h-[calc(100dvh-76px-env(safe-area-inset-bottom))] flex-col">
      <TopBar
        title={plan.title}
        backHref={routes.plans()}
        right={
          <Chip onClick={() => setView(view === "map" ? "list" : "map")} icon={view === "map" ? <List size={14} /> : <MapIcon size={14} />} className="mr-2">
            {view === "map" ? "목록" : "지도"}
          </Chip>
        }
      />
      <div className="flex-1 px-5 pb-6">
        <div className="flex items-center gap-2">
          <span
            className={cn(
              "rounded-md px-2 py-0.5 text-[12px] font-bold",
              planning ? "bg-warning-soft text-warning" : plan.status === "UPCOMING" ? "bg-selected text-primary-deep" : "bg-fill text-ink-sub",
            )}
          >
            {PLAN_STATUS_LABEL[plan.status]}
          </span>
          <p className="min-w-0 flex-1 truncate text-[13px] text-ink-sub">
            {canMoveDate ? (
              <button
                type="button"
                onClick={() => setMovingDate(true)}
                disabled={editor.saving}
                aria-label={`날짜 바꾸기, 지금 ${formatLongDate(plan.date)}`}
                className="inline-flex items-center gap-0.5 font-bold text-primary-deep disabled:opacity-40"
              >
                <CalendarDays size={13} aria-hidden />
                {formatShortDate(plan.date)}
              </button>
            ) : (
              formatShortDate(plan.date)
            )}
            {plan.region && ` · ${plan.region}`}
            {plan.memo && ` · ${plan.memo}`}
          </p>
        </div>
        {planning && (
          <p className="mt-1 text-[12px] text-ink-faint" aria-live="polite">
            {editor.saving ? "저장 중…" : "끌어서 순서를 바꾸고, 예약이 있는 곳은 눌러서 시간을 적어요"}
          </p>
        )}

        {orderIssue && (
          <Notice tone="warning" className="mt-3">
            {orderIssue.earlier.place.name}({orderIssue.earlier.fixedTime})이 {orderIssue.later.place.name}({orderIssue.later.fixedTime})보다 앞에 있어요.
          </Notice>
        )}

        {planning && items.length >= 3 && (
          <div className="mt-3 flex items-center justify-between gap-2">
            <p className="text-[12px] text-ink-sub">
              이동 약 {route.totalMinutes}분 ({route.allWalked ? "카카오맵 도보" : route.anyWalked ? "일부 직선 어림" : "직선거리 어림"})
            </p>
            <Chip icon={<Route size={14} />} disabled={editor.saving} onClick={() => setSuggesting(true)} className="disabled:opacity-40">
              동선 추천
            </Chip>
          </div>
        )}

        <div className="mt-4">
          {items.length === 0 ? (
            <EmptyState title="아직 넣은 장소가 없어요" description="아래에서 장소를 추가해 보세요." />
          ) : view === "list" ? (
            <PlanList items={items} routeLegs={plan.routeLegs} editable={planning} onMove={editor.move} onSelect={setSelectedId} />
          ) : (
            <PlanMap items={items} routeLegs={plan.routeLegs} />
          )}
        </div>

        {planning && (
          <button
            type="button"
            onClick={() => setAdding(true)}
            className="mt-4 flex h-12 w-full items-center justify-center gap-1.5 rounded-card border border-dashed border-line text-[14px] font-bold text-primary-deep"
          >
            <Plus size={17} /> 장소 추가
          </button>
        )}

        {plan.status === "DONE" && (
          <div className="mt-6 flex flex-col gap-2">
            <ButtonLink href={routes.planVisits(plan.id)} variant="secondary" block icon={<CalendarCheck size={18} />}>
              방문 기록 고치기
            </ButtonLink>
            <ButtonLink href={routes.reusePlan(plan.id)} variant="secondary" block icon={<CopyPlus size={18} />}>
              이 장소로 새 일정 만들기
            </ButtonLink>
            <Link href={`${routes.newPost()}?fromPlan=${plan.id}`} className="py-2 text-center text-[13px] font-bold text-primary-deep">
              다녀온 장소를 게시물로 공유하기 →
            </Link>
          </div>
        )}
      </div>

      {planning && (
        <ActionBar>
          <Button block loading={setStatus.isPending} disabled={items.length === 0 || editor.saving} onClick={() => changeStatus("UPCOMING")}>
            계획 완료
          </Button>
        </ActionBar>
      )}
      {plan.status === "UPCOMING" && (
        <ActionBar className="grid grid-cols-[auto_1fr] gap-2">
          <Button variant="secondary" icon={<Pencil size={16} />} loading={setStatus.isPending} onClick={() => changeStatus("PLANNING")}>
            계획 수정
          </Button>
          <ButtonLink href={routes.planVisits(plan.id)} block icon={<CalendarCheck size={18} />}>
            방문 기록하기
          </ButtonLink>
        </ActionBar>
      )}

      <ItemSheet
        item={selected}
        onClose={() => setSelectedId(null)}
        onSave={(time) => {
          if (selected) editor.setFixedTime(selected.id, time);
          setSelectedId(null);
        }}
        onRemove={() => {
          if (!selected) return;
          editor.remove(selected.id);
          setSelectedId(null);
          toast({ message: `${selected.place.name}을(를) 일정에서 뺐어요` });
        }}
      />
      {/* 열 때만 붙입니다. 계속 붙어 있으면 조회가 남아 다시 열 때 지난 추천이 잠깐 보이고 저장까지 될 수 있습니다. */}
      {suggesting && (
        <RouteSuggestionSheet
          open
          planId={plan.id}
          items={items}
          onClose={() => setSuggesting(false)}
          onApply={(ordered) => {
            editor.reorder(ordered);
            setSuggesting(false);
            toast({ message: "동선 순서를 바꿨어요" });
          }}
        />
      )}
      <DateSheet
        open={movingDate}
        date={plan.date}
        saving={changeDate.isPending}
        onClose={() => setMovingDate(false)}
        onSave={moveDate}
      />
      <AddPlaceSheet
        open={adding}
        items={items}
        onClose={() => setAdding(false)}
        onAdd={(places) => {
          const now = Date.now();
          editor.add(places.map((place, i) => ({ id: `tmp-${now}-${i}`, place, fixedTime: null, visited: false })));
          setAdding(false);
          toast({ message: places.length === 1 ? `${places[0].name}을(를) 맨 뒤에 넣었어요` : `${places.length}곳을 맨 뒤에 넣었어요` });
        }}
      />
    </div>
  );
}

/** 하단 고정 버튼 영역: 이 화면은 하단바가 있어서 하단바 바로 위에 붙습니다. */
function ActionBar({ children, className }: { children: React.ReactNode; className?: string }) {
  return (
    <div className={cn("sticky bottom-[calc(60px+env(safe-area-inset-bottom))] z-20 bg-bg/95 px-5 py-3 backdrop-blur", className)}>{children}</div>
  );
}
