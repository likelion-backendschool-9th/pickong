import type { Metadata } from "next";
import { Suspense } from "react";
import { PerformanceScreen } from "./PerformanceScreen";

export const metadata: Metadata = { title: "콘텐츠 성과 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">콘텐츠 성과를 불러오는 중이에요.</p>}><PerformanceScreen /></Suspense>;
}
