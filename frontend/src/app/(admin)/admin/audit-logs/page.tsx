import type { Metadata } from "next";
import { AuditLogScreen } from "./AuditLogScreen";

export const metadata: Metadata = { title: "감사 기록 · 관리자" };

export const instant = false;

export default function Page() {
  return <AuditLogScreen />;
}
