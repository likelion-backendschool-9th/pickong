import type { Metadata } from "next";
import { SalesScreen } from "./SalesScreen";

export const metadata: Metadata = { title: "매출 현황 · 관리자" };

export const instant = false;

export default function Page() {
  return <SalesScreen />;
}
