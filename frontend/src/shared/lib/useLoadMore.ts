import { useEffect, useRef } from "react";

/**
 * 무한 스크롤: 돌려받은 ref를 목록 맨 아래 요소에 붙이면, 그 요소가 화면에 보일 때 다음 페이지를 부름
 * TanStack Query useInfiniteQuery의 결과를 그대로 넘기면 됨. 다음 페이지가 없거나 이미 불러오는 중이면 부르지 않음
 */
export function useLoadMore({
  fetchNextPage,
  hasNextPage,
  isFetchingNextPage,
}: {
  fetchNextPage: () => unknown;
  hasNextPage: boolean;
  isFetchingNextPage: boolean;
}) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0].isIntersecting && hasNextPage && !isFetchingNextPage) fetchNextPage();
      },
      { threshold: 0.1 },
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [fetchNextPage, hasNextPage, isFetchingNextPage]);
  return ref;
}
