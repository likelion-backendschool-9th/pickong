import type { Metadata } from "next";
import { InflowScreen } from "./InflowScreen";

export const metadata: Metadata = { title: "유입 분석 · 관리자" };

export const instant = false;

export default function Page() {
  return <InflowScreen />;
}
