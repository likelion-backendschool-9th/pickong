"use client";

import { useDefaultVisibility, useSaveDefaultVisibility, type DefaultVisibility } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { VISIBILITY_OPTIONS } from "@/shared/config/visibility";
import { SelectRow } from "@/shared/ui/controls";
import { ErrorState, Notice, SectionTitle, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";

const TARGETS: { key: keyof DefaultVisibility; title: string; desc: string }[] = [
  { key: "post", title: "새 게시물", desc: "게시물을 쓸 때 처음 선택돼 있는 공개 범위예요" },
  { key: "collection", title: "새 컬렉션", desc: "장소를 저장하다 바로 만드는 컬렉션도 이 값으로 만들어져요" },
];

/** 새 게시물 · 새 컬렉션의 기본 공개 범위 (#482). 고르면 바로 저장하고, 만들 때마다 바꿀 수 있습니다. */
export function DefaultVisibilityScreen() {
  const { data, isPending, isError, error, refetch } = useDefaultVisibility();
  const save = useSaveDefaultVisibility();

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;

  // 저장 중에는 그 값을 먼저 보여 줌 (실패하면 원래 값으로 돌아감)
  const current = save.isPending && save.variables ? save.variables : data;

  return (
    <div className="pb-10">
      <TopBar title="기본 공개 범위" backHref={routes.settings()} />
      <div className="px-5 pt-2">
        <p className="text-[13px] text-ink-sub">새로 만들 때 처음 선택돼 있는 값이에요. 이미 올린 게시물 · 컬렉션은 바뀌지 않아요.</p>
        {TARGETS.map((t) => (
          <section key={t.key} className="mt-6">
            <SectionTitle className="mb-0.5">{t.title}</SectionTitle>
            <p className="mb-2 text-[12px] text-ink-faint">{t.desc}</p>
            <div role="radiogroup" aria-label={`${t.title} 기본 공개 범위`} className="space-y-1">
              {VISIBILITY_OPTIONS.map((opt) => (
                <SelectRow
                  key={opt.value}
                  type="radio"
                  checked={current[t.key] === opt.value}
                  disabled={save.isPending}
                  onToggle={() => current[t.key] !== opt.value && save.mutate({ ...current, [t.key]: opt.value })}
                  title={opt.label}
                  description={opt.description}
                  highlight
                />
              ))}
            </div>
          </section>
        ))}
        <p className="mt-4 text-[12px] text-ink-faint">유료 컬렉션은 이 값과 상관없이 전체 공개로만 판매할 수 있어요.</p>
        {save.isError && <Notice tone="danger" className="mt-4">{errorMessage(save.error)}</Notice>}
      </div>
    </div>
  );
}
