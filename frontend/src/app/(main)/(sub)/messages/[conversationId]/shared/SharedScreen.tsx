"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useSharedAttachments, type SharedAttachmentType } from "@/entities/conversation";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { useLoadMore } from "@/shared/lib/useLoadMore";
import { Tabs } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { SharedTiles } from "../../_components/SharedTiles";

type Tab = "images" | "places";

const TABS: { value: Tab; label: string }[] = [
  { value: "images", label: "이미지" },
  { value: "places", label: "장소" },
];

const TAB_TYPE: Record<Tab, SharedAttachmentType> = { images: "IMAGE", places: "PLACE" };
const EMPTY: Record<Tab, string> = { images: "아직 공유한 이미지가 없어요", places: "아직 공유한 장소가 없어요" };

/** 대화방에서 공유한 이미지 · 장소 모아 보기 (최신 순, 3칸 격자, 아래로 내리면 더 불러옴). 탭은 URL(?tab=)에 남깁니다 */
export function SharedScreen({ id }: { id: string }) {
  const router = useRouter();
  const params = useSearchParams();
  const tab = TABS.find((t) => t.value === params.get("tab"))?.value ?? "images";

  return (
    <div className="flex min-h-dvh flex-col">
      <TopBar title="공유한 이미지 · 장소" backHref={routes.conversation(id)} className="border-b border-line" />
      <Tabs
        items={TABS}
        value={tab}
        onChange={(t) => router.replace(routes.conversationShared(id, t), { scroll: false })}
        className="border-b border-line px-5"
      />
      {/* 탭마다 따로 불러오도록 key로 나눔 */}
      <SharedGrid key={tab} id={id} tab={tab} />
    </div>
  );
}

function SharedGrid({ id, tab }: { id: string; tab: Tab }) {
  const query = useSharedAttachments(id, TAB_TYPE[tab]);
  const loadMoreRef = useLoadMore(query);

  if (query.isPending) return <Skeleton className="m-4 aspect-square" />;
  if (query.isError) return <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />;
  if (query.data.length === 0) return <EmptyState title={EMPTY[tab]} className="mt-10" />;
  return (
    <div className="px-1 pt-1 pb-8">
      <SharedTiles messages={query.data} />
      <div ref={loadMoreRef} className="h-4" />
      {query.isFetchingNextPage && <p className="py-3 text-center text-[12px] text-ink-faint">불러오는 중</p>}
    </div>
  );
}
