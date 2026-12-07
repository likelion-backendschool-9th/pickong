import type { Metadata } from "next";
import { Suspense } from "react";
import { AuditLogScreen } from "./AuditLogScreen";

export const metadata: Metadata = { title: "감사 기록 · 관리자" };

export const instant = false;

export default function Page() {
  return <Suspense fallback={<p className="p-5">감사 기록을 불러오는 중이에요.</p>}><AuditLogScreen /></Suspense>;
}
