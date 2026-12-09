"use client";

import { List, Map as MapIcon, Search } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { useFeed, postKeys, type FeedTab } from "@/entities/post";
import { useQueryClient } from "@tanstack/react-query";
import { PostCard } from "@/widgets/post-card";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { HOME_RESELECT_EVENT } from "@/shared/lib/events";
import { useLoadMore } from "@/shared/lib/useLoadMore";
import { ButtonLink } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { PullToRefresh } from "@/shared/ui/PullToRefresh";
import { FeedMap } from "./FeedMap";
import { NotificationBell } from "./NotificationBell";
import { RegionDropdown } from "./RegionDropdown";
import {
  feedViewKey,
  getFeedScroll,
  getLastFeedTab,
  restoredScroll,
  saveFeedScroll,
  setLastFeedTab,
} from "../_lib/feedViewMemory";
import { homeReselectAction } from "../_lib/homeReselect";

/**
 * 홈 피드. 목록 · 지도 전환은 주소(?view=map)에 남기므로, 하단바 홈(/feed)을 누르면 언제나 피드 목록으로 돌아옵니다.
 */
export function FeedScreen() {
  // 다른 탭에 갔다 돌아오면 보던 탭(팔로잉 · 추천)으로 시작함 (#612)
  const [tab, setTabState] = useState<FeedTab>(getLastFeedTab);
  const setTab = (next: FeedTab) => {
    setLastFeedTab(next);
    setTabState(next);
  };
  const params = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();
  const mode = params.get("view") === "map" ? "map" : "list";
  /** 쉼표 구분 지역 목록. "" = 전체 */
  const region = params.get("region") ?? "";

  const setMode = (m: "list" | "map") => {
    const sp = new URLSearchParams(params.toString());
    if (m === "map") sp.set("view", "map"); else sp.delete("view");
    router.replace(`${pathname}?${sp.toString()}`.replace(/\?$/, ""), { scroll: false });
  };

  const setRegion = (r: string) => {
    const sp = new URLSearchParams(params.toString());
    if (!r) sp.delete("region"); else sp.set("region", r);
    router.replace(`${pathname}?${sp.toString()}`.replace(/\?$/, ""), { scroll: false });
  };

  return (
    <div>
      <header className="sticky top-0 z-30 bg-bg">
        <div className="flex h-14 items-center pr-3 pl-5">
          {/* 워드마크: Noto Sans KR Black 30px, 자간 -2.1px + 연두 점 */}
          <h1 className="flex items-end text-[30px] leading-[45px] font-black tracking-[-2.1px] text-ink">
            찜콩
            <span className="mb-[11px] ml-[3px] size-[6px] rounded-full bg-primary" aria-hidden />
          </h1>
          <div className="ml-auto flex items-center gap-1">
            <Link href={routes.search()} aria-label="검색" className="inline-flex size-10 items-center justify-center rounded-full text-ink active:bg-fill">
              <Search size={21} strokeWidth={1.8} />
            </Link>
            <NotificationBell />
          </div>
        </div>
        <div className="flex items-center border-b border-line px-5">
          <Tabs
            items={[
              { value: "following", label: "팔로잉" },
              { value: "recommended", label: "추천" },
            ]}
            value={tab}
            onChange={(t) => { setTab(t); if (t === "following") setRegion(""); }}
          />
          {/* 추천 탭 바로 옆에 위치 */}
          {tab === "recommended" && (
            <div className="ml-2">
              <RegionDropdown value={region} onChange={setRegion} />
            </div>
          )}
          <div className="ml-auto">
            <button
              type="button"
              data-guide="feed-map"
              onClick={() => setMode(mode === "map" ? "list" : "map")}
              aria-pressed={mode === "map"}
              className="inline-flex h-7 items-center gap-1.5 rounded-full bg-accent-soft px-3 text-[12px] font-bold text-primary-deep active:brightness-95"
            >
              {mode === "map" ? <List size={14} /> : <MapIcon size={14} />}
              {mode === "map" ? "목록" : "지도"}
            </button>
          </div>
        </div>
      </header>

      {mode === "map" ? (
        <FeedMap tab={tab} region={tab === "recommended" && region ? region : undefined} />
      ) : (
        <FeedList tab={tab} region={tab === "recommended" && region ? region : undefined} />
      )}
    </div>
  );
}

function FeedList({ tab, region }: { tab: FeedTab; region?: string }) {
  const regionParam = region || undefined;
  const qc = useQueryClient();
  const {
    data,
    isPending,
    isError,
    error,
    fetchNextPage,
    hasNextPage,
    isFetchingNextPage,
  } = useFeed(tab, regionParam);
  const [refreshSignal, setRefreshSignal] = useState(0);

  // 페이지들을 하나의 배열로 합침
  const posts = data?.pages.flatMap((p) => p.items) ?? [];

  // 무한 스크롤: 목록 맨 아래 감지 요소가 보이면 다음 페이지 요청 (다음 페이지가 없거나 불러오는 중이면 부르지 않음)
  const loadMoreRef = useLoadMore({ fetchNextPage, hasNextPage, isFetchingNextPage });

  const viewKey = feedViewKey(tab, regionParam);
  const refreshingRef = useRef(false);

  // 위치 기억 (#612): 목록이 보이는 동안만 저장함. 스켈레톤으로 바뀌며 페이지가 줄어 생기는 스크롤 값은 저장하지 않음
  const trackedKey = useRef<string | null>(null);
  useLayoutEffect(() => {
    trackedKey.current = isPending ? null : viewKey;
  });
  useEffect(() => {
    let frame = 0;
    const onScroll = () => {
      if (frame) return;
      frame = requestAnimationFrame(() => {
        frame = 0;
        if (trackedKey.current) saveFeedScroll(trackedKey.current, window.scrollY);
      });
    };
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => {
      window.removeEventListener("scroll", onScroll);
      cancelAnimationFrame(frame);
    };
  }, []);

  // 목록이 처음 보일 때(다른 탭에서 돌아옴 · 팔로잉/추천 전환) 그 탭에서 보던 위치로 이동함
  const restoredFor = useRef<string | null>(null);
  useLayoutEffect(() => {
    if (isPending) {
      restoredFor.current = null;
      return;
    }
    if (restoredFor.current === viewKey) return;
    restoredFor.current = viewKey;
    const maxScroll = document.documentElement.scrollHeight - window.innerHeight;
    window.scrollTo(0, restoredScroll(getFeedScroll(viewKey), maxScroll));
  });

  // 피드에서 홈 버튼을 다시 누르면: 스크롤돼 있으면 맨 위로만, 이미 맨 위면 새로고침 한 번 (#612)
  useEffect(() => {
    const onReselect = () => {
      const action = homeReselectAction({ scrollY: window.scrollY, refreshing: refreshingRef.current });
      if (action === "scroll-top") window.scrollTo({ top: 0, behavior: "smooth" });
      else if (action === "refresh") setRefreshSignal((n) => n + 1);
    };
    window.addEventListener(HOME_RESELECT_EVENT, onReselect);
    return () => window.removeEventListener(HOME_RESELECT_EVENT, onReselect);
  }, []);

  // pull-to-refresh: 캐시를 초기화하고 1페이지부터 다시 불러옴
  // resetQueries는 Promise를 반환해 스피너가 데이터 로드 완료까지 유지됨. 끝날 때까지 홈 재탭은 무시함
  const handleRefresh = () => {
    refreshingRef.current = true;
    return qc
      .resetQueries({ queryKey: postKeys.feed(tab, regionParam), exact: true })
      .finally(() => {
        refreshingRef.current = false;
      });
  };

  if (isPending) {
    return (
      <div className="space-y-3 py-3">
        <div className="flex items-center gap-2.5 px-4">
          <Skeleton className="size-9 rounded-full" />
          <Skeleton className="h-4 w-24" />
        </div>
        <Skeleton className="aspect-[13/10] w-full rounded-none" />
        <Skeleton className="mx-4 h-4 w-2/3" />
      </div>
    );
  }

  return (
    <PullToRefresh onRefresh={handleRefresh} refreshSignal={refreshSignal}>
      {isError ? (
        <ErrorState message={errorMessage(error)} onRetry={handleRefresh} />
      ) : posts.length === 0 ? (
        <EmptyState title="아직 볼 게시물이 없어요" description="추천 탭에서 마음에 드는 사람을 팔로우해 보세요.">
          <ButtonLink href={routes.search()} variant="secondary" block>
            사람 · 장소 찾아보기
          </ButtonLink>
        </EmptyState>
      ) : (
        <>
          <div className="divide-y divide-line">
            {posts.map((post, i) => (
              <PostCard key={post.id} post={post} priority={i === 0} />
            ))}
          </div>
          {/* 다음 페이지 로딩 스피너 */}
          {isFetchingNextPage && (
            <div className="space-y-3 py-3">
              <Skeleton className="aspect-[13/10] w-full rounded-none" />
            </div>
          )}
          {/* 이 div가 화면에 들어오면 다음 페이지 요청 (useLoadMore) */}
          <div ref={loadMoreRef} className="h-1" />
        </>
      )}
    </PullToRefresh>
  );
}
