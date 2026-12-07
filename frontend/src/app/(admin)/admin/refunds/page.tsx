import type { Metadata } from "next";
import { Suspense } from "react";
import { RefundsScreen } from "./RefundsScreen";

export const metadata: Metadata = { title: "환불 처리 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">환불 요청을 불러오는 중이에요.</p>}><RefundsScreen /></Suspense>;
}
