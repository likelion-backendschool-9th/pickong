import { useCallback, useEffect, useState } from "react";

/**
 * 무한 스크롤: 돌려받은 ref를 목록 맨 아래 요소에 붙이면, 그 요소가 화면에 보일 때 다음 페이지를 부름
 * TanStack Query useInfiniteQuery의 결과를 그대로 넘기면 됨. 다음 페이지가 없거나 이미 불러오는 중이면 부르지 않음
 *
 * 감지 요소는 callback ref로 받아 state에 둠 → 요소가 바뀌면(필터를 바꿔 목록 ↔ 불러오는 중 화면이 바뀔 때 등)
 * effect가 다시 돌아 새 요소에 Observer를 붙임 (useRef만 쓰면 요소가 바뀌어도 effect가 다시 안 돌아 옛 요소를 계속 봄)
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
  const [element, setElement] = useState<HTMLDivElement | null>(null);
  const ref = useCallback((node: HTMLDivElement | null) => setElement(node), []);
  useEffect(() => {
    if (!element) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0].isIntersecting && hasNextPage && !isFetchingNextPage) fetchNextPage();
      },
      { threshold: 0.1 },
    );
    observer.observe(element);
    return () => observer.disconnect();
  }, [element, fetchNextPage, hasNextPage, isFetchingNextPage]);
  return ref;
}
