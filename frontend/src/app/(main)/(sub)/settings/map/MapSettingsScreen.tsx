"use client";

import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { SelectRow } from "@/shared/ui/controls";
import { ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useMapSettings, useSaveMapSettings, type MapVisibility } from "../_api/accountApi";

const OPTIONS: { value: MapVisibility; title: string; description: string; toast: string }[] = [
  {
    value: "PUBLIC",
    title: "전체 공개",
    description: "내가 저장한 장소와 게시물에 첨부한 장소가 다른 사람의 지도에 보여요",
    toast: "내 장소를 다른 사람의 지도에 보여 줘요",
  },
  {
    value: "PRIVATE",
    title: "나만 보기",
    description: "내 장소가 다른 사람의 지도에 보이지 않아요. 내 지도에서는 그대로 보여요",
    toast: "내 장소를 다른 사람의 지도에서 숨겼어요",
  },
];

export function MapSettingsScreen() {
  const { data, isPending, isError, error, refetch } = useMapSettings();
  const save = useSaveMapSettings();
  const toast = useToast();

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />;

  const choose = (option: (typeof OPTIONS)[number]) => {
    // 요청 중에는 막아 바꾸는 요청이 겹치지 않게 합니다.
    if (save.isPending || option.value === data.mapVisibility) return;
    save.mutate({ mapVisibility: option.value }, { onSuccess: () => toast({ message: option.toast }) });
  };

  return (
    <div className="pb-10">
      <TopBar title="지도 공개 범위" backHref={routes.settings()} />
      <div className="px-5 pt-2">
        <p className="text-[13px] text-ink-sub">내가 저장하거나 게시물에 첨부한 장소를 다른 사람의 지도에 보여 줄지 정해요.</p>
        <div role="radiogroup" aria-label="지도 공개 범위" className="mt-4 flex flex-col gap-1">
          {OPTIONS.map((option) => (
            <SelectRow
              key={option.value}
              type="radio"
              highlight
              checked={data.mapVisibility === option.value}
              disabled={save.isPending}
              onToggle={() => choose(option)}
              title={option.title}
              description={option.description}
            />
          ))}
        </div>
        {save.isError && <Notice tone="danger" className="mt-4">{errorMessage(save.error)}</Notice>}
      </div>
    </div>
  );
}
