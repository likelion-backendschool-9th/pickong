import type { Metadata } from "next";
import { SettlementsScreen } from "./SettlementsScreen";

export const metadata: Metadata = { title: "정산 처리 · 관리자" };

export const instant = false;

export default function Page() {
  return <SettlementsScreen />;
}
