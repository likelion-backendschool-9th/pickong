"use client";

import { useSearchParams } from "next/navigation";
import { applySearchChanges, type SearchChange } from "./urlParams";

/** 검색, 탭, 필터를 주소에 둠. 여러 칸도 한 번만 바꿔 이전 값이 빠지지 않음 */
export function useAdminSearch() {
  const params = useSearchParams();
  const setParams = (changes: readonly SearchChange[]) => {
    const url = new URL(window.location.href);
    const search = applySearchChanges(url.search, changes);
    window.history.replaceState(null, "", url.pathname + (search ? `?${search}` : "") + url.hash);
  };
  const setParam = (name: string, value: string, defaultValue = "") => setParams([{ name, value, defaultValue }]);
  return { params, setParam, setParams };
}
