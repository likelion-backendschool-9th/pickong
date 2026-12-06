import type { Metadata } from "next";
import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { SearchScreen } from "./SearchScreen";

export const metadata: Metadata = { title: "검색" };

/** 탭 · 검색어를 주소(searchParams)에서 읽으므로 Suspense 안에서 그립니다. */
export default function SearchPage() {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      <SearchScreen />
    </Suspense>
  );
}
