import type { Metadata } from "next";
import { Suspense } from "react";
import { SettlementsScreen } from "./SettlementsScreen";

export const metadata: Metadata = { title: "정산 처리 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">정산을 불러오는 중이에요.</p>}><SettlementsScreen /></Suspense>;
}
