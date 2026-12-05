import type { Metadata } from "next";
import { PerformanceScreen } from "./PerformanceScreen";

export const metadata: Metadata = { title: "콘텐츠 성과 · 관리자" };

export const instant = false;

export default function Page() {
  return <PerformanceScreen />;
}
