import type { Metadata } from "next";
import { Suspense } from "react";
import { CreatorReviewScreen } from "./CreatorReviewScreen";

export const metadata: Metadata = { title: "크리에이터 심사 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">크리에이터 신청을 불러오는 중이에요.</p>}><CreatorReviewScreen /></Suspense>;
}
