import type { Metadata } from "next";
import { Suspense } from "react";
import { ActivityScreen } from "./ActivityScreen";

export const metadata: Metadata = { title: "활성 및 재방문 | 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">재방문 통계를 불러오는 중이에요.</p>}><ActivityScreen /></Suspense>;
}
