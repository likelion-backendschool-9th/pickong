import type { Metadata } from "next";
import { VocScreen } from "./VocScreen";

export const metadata: Metadata = { title: "VOC 분석 · 관리자" };

export const instant = false;

export default function Page() {
  return <VocScreen />;
}
