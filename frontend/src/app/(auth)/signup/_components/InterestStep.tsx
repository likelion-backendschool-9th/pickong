"use client";

import { useState, type FormEvent } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { ErrorState, Spinner } from "@/shared/ui/display";
import { pillButtonClass } from "../../_components/AuthUi";
import { useInterestCatalog } from "../_api/signupApi";
import { countHint, isInterestSelectionComplete, selectedCount, toggleInterest, type InterestGroup } from "../_lib/interests";
import { InterestIcon } from "./InterestIcon";
import { SignupScreen, type StepFrame } from "./SignupUi";

/**
 * 3단계: 관심사(#595). 장소 취향(첫 묶음)은 1~3개 필수라 바로 보이고, 나머지 묶음은 선택이라 "나를 더 알려주기"에 접어 둠
 * 목록 · 개수는 서버가 정하고, 최대 개수가 찬 묶음에서 더 누르면 안내만 띄움
 */
export function InterestStep({
  frame,
  selected,
  onChange,
  onNext,
}: {
  frame: StepFrame;
  selected: readonly string[];
  onChange: (next: readonly string[]) => void;
  onNext: () => void;
}) {
  const catalog = useInterestCatalog();
  const [moreOpen, setMoreOpen] = useState(false);
  // 최대 개수가 차서 더 고르지 못한 묶음. 그 묶음 안내 문구를 강조함
  const [fullGroup, setFullGroup] = useState<string | null>(null);

  const groups = catalog.data ?? [];
  const [required, ...optional] = groups;
  const complete = isInterestSelectionComplete(groups, selected);
  // 선택 묶음에 고른 게 있으면 접어 두지 않음 (뒤로 왔다가 다시 와도 보이게)
  const showOptional = moreOpen || optional.some((g) => selectedCount(g, selected) > 0);

  const toggle = (group: InterestGroup, code: string) => {
    const next = toggleInterest(groups, selected, code);
    setFullGroup(next === selected ? group.group : null);
    onChange(next);
  };

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (complete) onNext();
  };

  return (
    <SignupScreen
      frame={frame}
      heading="어떤 곳을 찜하고 싶나요?"
      description="고른 취향에 맞는 장소부터 보여 드려요."
      onSubmit={submit}
      footer={
        <button type="submit" disabled={!complete} className={pillButtonClass}>
          다음
        </button>
      }
    >
      {catalog.isPending ? (
        <div className="flex justify-center py-10">
          <Spinner />
        </div>
      ) : catalog.isError ? (
        <ErrorState message={errorMessage(catalog.error)} onRetry={() => catalog.refetch()} />
      ) : (
        <>
          {required && <InterestGroupChips group={required} selected={selected} full={fullGroup === required.group} onToggle={toggle} />}
          {optional.length > 0 &&
            (showOptional ? (
              optional.map((g) => (
                <InterestGroupChips key={g.group} group={g} selected={selected} full={fullGroup === g.group} onToggle={toggle} />
              ))
            ) : (
              <button
                type="button"
                onClick={() => setMoreOpen(true)}
                aria-expanded={false}
                className="w-full rounded-control border border-line py-3 text-[14px] font-bold text-ink-sub active:bg-fill"
              >
                나를 더 알려주기 <span className="font-normal text-ink-faint">(선택)</span>
              </button>
            ))}
        </>
      )}
    </SignupScreen>
  );
}

function InterestGroupChips({
  group,
  selected,
  full,
  onToggle,
}: {
  group: InterestGroup;
  selected: readonly string[];
  /** 최대 개수가 찬 상태에서 더 눌렀으면 true */
  full: boolean;
  onToggle: (group: InterestGroup, code: string) => void;
}) {
  const headingId = `interest-${group.group}`;
  return (
    <section aria-labelledby={headingId}>
      <div className="flex items-baseline justify-between gap-2">
        <h2 id={headingId} className="text-[15px] font-bold text-ink">
          {group.title}
        </h2>
        <span role={full ? "alert" : undefined} className={cn("text-[12px]", full ? "font-bold text-primary" : "text-ink-faint")}>
          {full ? `최대 ${group.max}개까지 고를 수 있어요` : countHint(group)}
        </span>
      </div>
      <div className="mt-2.5 flex flex-wrap gap-2">
        {group.items.map((item) => {
          const on = selected.includes(item.code);
          return (
            <button
              key={item.code}
              type="button"
              aria-pressed={on}
              onClick={() => onToggle(group, item.code)}
              className={cn(
                "inline-flex items-center gap-1.5 rounded-full border px-3.5 py-2 text-[14px] font-medium transition-colors",
                on ? "border-primary bg-primary/60 text-on-primary" : "border-primary/70 text-ink active:bg-fill",
              )}
            >
              <InterestIcon code={item.code} className="size-4 shrink-0" />
              {item.label}
            </button>
          );
        })}
      </div>
    </section>
  );
}
